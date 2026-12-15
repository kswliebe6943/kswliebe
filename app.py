"""FastAPI 서버.

- POST /api/receipt          : 이미지 한 장 분석. 양식에 쓰지 않고 JSON 만 돌려준다.
- POST /api/receipt/batch    : 이미지 여러 장을 차례로 분석. 파일별 결과 리스트를 돌려준다.
- POST /api/receipt/confirm  : 앱에서 확인/수정한 값으로 양식에 저장한다.
"""
import asyncio
import logging
import threading
from pathlib import Path

from fastapi import FastAPI, File, HTTPException, UploadFile
from fastapi.responses import JSONResponse

import extractor
import form_layout
from config import MODEL_NAME
from excel_writer import (
    combined_text,
    fill_receipt,
    resolve_source,
    written_date_text,
)
from schemas import (
    BatchItem,
    BatchResponse,
    ReceiptData,
    ReceiptResponse,
    SaveResponse,
)

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

app = FastAPI(title="영수증 지출 기록 API")

# 결과 파일은 한 번에 한 요청만 쓴다.
# 여러 건을 차례로 저장할 때 빈 행 계산과 저장이 겹치지 않는다.
_write_lock = threading.Lock()

MAX_BYTES = 10 * 1024 * 1024
MAX_BATCH_FILES = 20
IMAGE_SUFFIXES = {".jpg", ".jpeg", ".png", ".webp", ".heic", ".heif", ".bmp"}


def _is_image(file: UploadFile) -> bool:
    """파일명은 보지 않는다. MIME 이나 확장자 중 하나만 맞으면 이미지로 본다."""
    if (file.content_type or "").lower().startswith("image/"):
        return True
    return Path(file.filename or "").suffix.lower() in IMAGE_SUFFIXES


async def _read_image(file: UploadFile) -> bytes:
    """업로드 파일을 읽고 크기·종류를 검사한다."""
    if not _is_image(file):
        raise HTTPException(status_code=415, detail="이미지 파일만 올릴 수 있다.")

    data = await file.read()
    if not data:
        raise HTTPException(status_code=400, detail="빈 파일이다.")
    if len(data) > MAX_BYTES:
        raise HTTPException(status_code=413, detail="파일이 10MB 를 넘는다.")
    return data


@app.get("/health")
def health() -> dict:
    source = None
    try:
        source = str(resolve_source())
    except FileNotFoundError:
        pass
    return {"status": "ok", "model": MODEL_NAME, "source": source}


@app.get("/api/form")
def form_summary() -> dict:
    """양식 구조 요약. 앱에서 미리보기할 때 쓸 수 있다."""
    from openpyxl import load_workbook

    from excel_writer import prepare_output, output_path_for

    source = resolve_source()
    ws = load_workbook(prepare_output(source, output_path_for(source))).active
    info = form_layout.analyze(ws)
    return {"success": True, "summary": form_layout.describe(info)}


@app.post("/api/receipt", response_model=ReceiptResponse, response_model_exclude_none=True)
async def analyze_receipt(file: UploadFile = File(...)):
    """이미지 한 장을 분석해 5개 항목을 JSON 으로 돌려준다. 저장은 하지 않는다."""
    image_bytes = await _read_image(file)

    try:
        data = await asyncio.to_thread(
            extractor.extract_receipt,
            image_bytes,
            file.content_type or "image/jpeg",
        )
    except Exception as exc:  # noqa: BLE001
        logger.exception("추출 실패")
        return JSONResponse(
            status_code=502,
            content=ReceiptResponse(success=False, error=f"추출 실패: {exc}").model_dump(),
        )

    return ReceiptResponse(
        success=True,
        data=data,
        form_text=combined_text(data),
        today=written_date_text(),
    )


async def _extract_one(index: int, name: str, image_bytes: bytes,
                      mime_type: str) -> BatchItem:
    """파일 한 건을 분석한다. 실패해도 예외를 올리지 않고 결과에 담는다."""
    try:
        data = await asyncio.to_thread(
            extractor.extract_receipt,
            image_bytes,
            mime_type,
        )
    except Exception as exc:  # noqa: BLE001
        logger.exception("추출 실패: %s", name)
        return BatchItem(
            index=index,
            file_name=name,
            success=False,
            error=f"추출 실패: {exc}",
        )

    return BatchItem(
        index=index,
        file_name=name,
        success=True,
        data=data,
        form_text=combined_text(data),
    )


@app.post("/api/receipt/batch", response_model=BatchResponse)
async def analyze_receipt_batch(files: list[UploadFile] = File(...)):
    """이미지 여러 장을 차례로 분석한다. 무료 호출 제한을 지키려고 동시성은 1이다."""
    if not files:
        return JSONResponse(
            status_code=400,
            content=BatchResponse(
                success=False, count=0, succeeded=0, failed=0,
                error="파일이 없다.",
            ).model_dump(),
        )
    if len(files) > MAX_BATCH_FILES:
        return JSONResponse(
            status_code=413,
            content=BatchResponse(
                success=False, count=len(files), succeeded=0, failed=len(files),
                error=f"한 번에 {MAX_BATCH_FILES}장까지 올릴 수 있다.",
            ).model_dump(),
        )

    items: list[BatchItem] = []
    for index, file in enumerate(files):
        name = file.filename or f"file_{index + 1}.jpg"
        try:
            image_bytes = await _read_image(file)
        except HTTPException as exc:
            items.append(
                BatchItem(index=index, file_name=name, success=False,
                          error=str(exc.detail))
            )
            continue

        items.append(
            await _extract_one(
                index,
                name,
                image_bytes,
                file.content_type or "image/jpeg",
            )
        )

    succeeded = sum(1 for item in items if item.success)
    return BatchResponse(
        success=succeeded > 0,
        count=len(items),
        succeeded=succeeded,
        failed=len(items) - succeeded,
        items=items,
        today=written_date_text(),
        error=None if succeeded else "모든 파일의 인식에 실패했다.",
    )


@app.post("/api/receipt/confirm", response_model=SaveResponse, response_model_exclude_none=True)
async def confirm_receipt(data: ReceiptData):
    """앱에서 확인/수정한 값으로 양식에 저장한다.

    잠금 안에서 빈 행을 찾고 바로 저장한다. 앱이 여러 건을 차례로 보내도
    행 계산이 겹치지 않는다.
    """
    try:
        with _write_lock:
            result = await asyncio.to_thread(fill_receipt, data)
    except Exception as exc:  # noqa: BLE001
        logger.exception("양식 저장 실패")
        return JSONResponse(
            status_code=500,
            content=SaveResponse(
                success=False, error=f"양식 저장 실패: {exc}"
            ).model_dump(exclude_none=True),
        )

    return SaveResponse(
        success=True,
        row=result["row"],
        output=result["output"],
        written_date=result["written_date"],
        period=result["period"],
        cells=result["cells"],
    )
