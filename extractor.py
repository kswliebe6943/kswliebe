"""Gemini 로 영수증 이미지에서 항목을 추출한다."""
import io
import json
import os
import re

from google import genai
from google.genai import types
from PIL import Image, ImageOps

from config import MAX_IMAGE_SIDE, MODEL_NAME
from schemas import ReceiptData

PROMPT = """이 이미지는 영수증 사진이다. 두 종류의 글자가 있다.
1) 인쇄된 영수증 텍스트 (날짜, 상호명, 금액 등)
2) 사람이 볼펜으로 직접 쓴 한글 손글씨 메모 (보통 위쪽이나 여백에 있다)

아래 규칙으로 값을 뽑아라.

- date: 인쇄된 결제일을 영수증에 적힌 표기 그대로. 예: "11/3" 또는 "2026-11-03"
- item: 손글씨 메모 앞부분의 지출 항목만. 예: 손글씨가
  "중식(홍길동,김프로,시공팀전원) - 화랑골프 연습장 타석 AS" 이면 item 은 "중식".
- description: 품목 뒤의 상세 내역 전체를 원문 그대로. 위 예시에서는
  "(홍길동,김프로,시공팀전원) - 화랑골프 연습장 타석 AS".
- vendor: 영수증에 인쇄된 상호명. 예: "풍년칼국수"
- amount: 결제 금액을 숫자만. 쉼표, 원, 공백 제거. 예: 10,000원 -> 10000

규칙:
- 손글씨가 없으면 item 과 description 은 빈 문자열로 둔다.
- 값을 확신할 수 없으면 빈 문자열(금액은 0)로 두고, 추측해서 채우지 않는다.
- description 에서 품목(item) 부분은 빼고 적는다.
"""

_client: genai.Client | None = None


def _get_client() -> genai.Client:
    global _client
    if _client is None:
        api_key = os.getenv("GEMINI_API_KEY")
        if not api_key:
            raise RuntimeError("환경변수 GEMINI_API_KEY 가 없다.")
        _client = genai.Client(api_key=api_key)
    return _client


def _prepare_image(image_bytes: bytes) -> tuple[bytes, str]:
    """긴 변이 MAX_IMAGE_SIDE 를 넘으면 줄인다. 사진 방향도 바로잡는다."""
    try:
        image = Image.open(io.BytesIO(image_bytes))
        image = ImageOps.exif_transpose(image).convert("RGB")
    except Exception:  # noqa: BLE001 - 열 수 없으면 원본 그대로 보낸다
        return image_bytes, "image/jpeg"

    longest = max(image.size)
    if longest > MAX_IMAGE_SIDE:
        scale = MAX_IMAGE_SIDE / longest
        image = image.resize((int(image.width * scale), int(image.height * scale)))

    buffer = io.BytesIO()
    image.save(buffer, format="JPEG", quality=88)
    return buffer.getvalue(), "image/jpeg"


def _normalize_date(text: str) -> str:
    """'2026-12-07' -> '12/7' 처럼 양식에 쓰는 짧은 표기로 바꾼다."""
    match = re.search(r"(\d{4})?\s*[-./년]?\s*(\d{1,2})\s*[-./월]\s*(\d{1,2})", text)
    if not match:
        return text.strip()
    month, day = int(match.group(2)), int(match.group(3))
    if 1 <= month <= 12 and 1 <= day <= 31:
        return f"{month}/{day}"
    return text.strip()


def extract_receipt(image_bytes: bytes, mime_type: str = "image/jpeg") -> ReceiptData:
    """이미지 바이트로 ReceiptData 를 만든다."""
    image_bytes, mime_type = _prepare_image(image_bytes)

    response = _get_client().models.generate_content(
        model=MODEL_NAME,
        contents=[
            types.Part.from_bytes(data=image_bytes, mime_type=mime_type),
            PROMPT,
        ],
        config=types.GenerateContentConfig(
            temperature=0,
            response_mime_type="application/json",
            response_schema=ReceiptData,
        ),
    )

    if getattr(response, "parsed", None) is not None:
        data = response.parsed
    elif response.text:
        data = ReceiptData.model_validate(json.loads(response.text))
    else:
        raise RuntimeError("모델이 빈 응답을 돌려줬다.")

    data.date = _normalize_date(data.date)
    return data
