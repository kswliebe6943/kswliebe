"""양식에 값을 기록한다.

- 원본(.xls/.xlsx)은 건드리지 않는다. 항상 `_기입본.xlsx` 결과 파일에 쓴다.
- 결과 파일이 이미 있으면 그 파일에 이어서 쓴다.
- 병합, 테두리, 서식, 수식은 그대로 둔다.
"""
import calendar
import datetime as dt
import os
import shutil
import tempfile
from copy import copy
from pathlib import Path

from openpyxl import load_workbook

import config
import form_layout
import xls_to_xlsx
from schemas import ReceiptData


# ---------------------------------------------------------------- 경로
def resolve_source(path: str | Path | None = None) -> Path:
    """원본 양식 경로. 없으면 폴더에서 찾는다."""
    if path:
        candidate = Path(path)
        if not candidate.is_absolute():
            candidate = Path(os.getcwd()) / candidate
        if not candidate.exists():
            raise FileNotFoundError(f"양식 파일이 없다: {candidate}")
        return candidate

    if config.SOURCE_PATH.exists():
        return config.SOURCE_PATH

    for pattern in ("*.xls", "*.xlsx", "*.xlsm"):
        for file in sorted(config.BASE_DIR.glob(pattern)):
            if file.name.startswith("~$") or config.OUTPUT_SUFFIX in file.stem:
                continue
            return file
    raise FileNotFoundError("양식 파일을 찾을 수 없다. SOURCE_PATH 로 지정한다.")


def output_path_for(source: Path, output: str | Path | None = None) -> Path:
    if output:
        target = Path(output)
        return target if target.is_absolute() else Path(os.getcwd()) / target
    return source.with_name(source.stem + config.OUTPUT_SUFFIX + ".xlsx")


def prepare_output(source: Path, output: Path) -> Path:
    """결과 파일이 없으면 원본을 복사/변환해서 만든다."""
    if output.exists():
        return output
    if source.suffix.lower() == ".xls":
        return xls_to_xlsx.convert(source, output)
    shutil.copy2(source, output)
    return output


# ---------------------------------------------------------------- 값 만들기
def written_date_text(today: dt.date | None = None) -> str:
    today = today or dt.date.today()
    return f"{today.year}년     {today.month:02d}월     {today.day:02d}일"


def _parse_month_day(date_text: str) -> tuple[int | None, int | None]:
    digits = [part for part in date_text.replace("-", "/").replace(".", "/").split("/") if part.strip()]
    if len(digits) >= 2 and digits[-1].strip().isdigit() and digits[-2].strip().isdigit():
        return int(digits[-2]), int(digits[-1])
    return None, None


def period_text(existing: str | None, month: int | None, today: dt.date | None = None) -> str:
    """'경비정산 (2026년  02월  01일 ~  28일)' 형태로 만든다."""
    today = today or dt.date.today()
    if month is None:
        return existing or ""

    year = today.year if month <= today.month else today.year - 1
    last_day = calendar.monthrange(year, month)[1]
    prefix = "경비정산 "
    if existing and "(" in existing:
        prefix = existing.split("(")[0]
    return f"{prefix}({year}년  {month:02d}월  01일 ~  {last_day}일)"


def combined_text(data: ReceiptData) -> str:
    """'11/3 중식(홍길동,김프로,시공팀전원) - ...' 형태."""
    head = " ".join(part for part in (data.date, data.item) if part.strip()).strip()
    detail = data.description.strip()
    if not detail:
        return head
    separator = "" if detail[0] in "([{<" else " "
    return f"{head}{separator}{detail}" if head else detail


# ---------------------------------------------------------------- 쓰기
def _write_cell(ws, row: int, column: int, value) -> None:
    cell = ws.cell(row=row, column=column)
    if not cell.has_style:
        reference = ws.cell(row=row - 1, column=column)
        if reference.has_style:
            cell.font = copy(reference.font)
            cell.border = copy(reference.border)
            cell.fill = copy(reference.fill)
            cell.alignment = copy(reference.alignment)
            cell.protection = copy(reference.protection)
            cell.number_format = reference.number_format
    if cell.number_format == "General" and isinstance(value, (int, float)):
        cell.number_format = "#,##0"
    cell.value = value


def _replace_with_retry(tmp_name: str, target_file: Path, attempts: int = 6) -> None:
    """임시 파일을 결과 파일로 바꾼다.

    Windows 는 엑셀 등 다른 프로그램이 파일을 잡고 있으면 바로 실패한다.
    잠시 기다렸다 다시 시도하고, 그래도 안 되면 알아보기 쉬운 오류를 낸다.
    """
    import time

    for attempt in range(attempts):
        try:
            os.replace(tmp_name, target_file)
            return
        except PermissionError:
            if attempt == attempts - 1:
                raise PermissionError(
                    f"'{target_file.name}' 파일을 다른 프로그램이 잡고 있다. "
                    "엑셀에서 닫고 다시 저장한다."
                ) from None
            time.sleep(0.5 * (attempt + 1))


def fill_receipt(
    data: ReceiptData,
    source: str | Path | None = None,
    output: str | Path | None = None,
    today: dt.date | None = None,
) -> dict:
    """작성일·기간을 채우고, 내역 표의 첫 빈 행에 값을 쓴다."""
    today = today or dt.date.today()
    source_file = resolve_source(source)
    target_file = prepare_output(source_file, output_path_for(source_file, output))

    wb = load_workbook(
        target_file,
        data_only=False,
        keep_vba=target_file.suffix.lower() == ".xlsm",
    )
    ws = wb.active
    info = form_layout.analyze(ws)

    # 1) 작성일
    written = written_date_text(today)
    if info["written_date"]["cell"]:
        ws[info["written_date"]["cell"]].value = written

    # 2) 지출내역 기간 (영수증의 지출 월)
    month, day = _parse_month_day(data.date)
    period = period_text(info["period"]["value"], month, today)
    if info["period"]["cell"] and period:
        ws[info["period"]["cell"]].value = period

    # 3) 내역 표의 첫 빈 행
    target = None
    for table in info["tables"]:
        row = form_layout.first_empty_row(ws, table)
        if row is not None:
            target = (table, row)
            break
    if target is None:
        raise RuntimeError("양식에 빈 행이 없다. 새 양식(연도별)을 준비한다.")

    table, row = target
    columns = table["columns"]

    if "text" in columns:
        values = {"text": combined_text(data)}
    else:
        values = {
            "date": data.date,
            "item": data.item,
            "description": data.description,
        }
    values["vendor"] = data.vendor
    values["amount"] = data.amount

    for field, value in values.items():
        _write_cell(ws, row, columns[field], value)

    # 원본 손상을 막기 위해 임시 파일에 저장하고 바꾼다.
    fd, tmp_name = tempfile.mkstemp(suffix=target_file.suffix, dir=str(target_file.parent))
    os.close(fd)
    try:
        wb.save(tmp_name)
        _replace_with_retry(tmp_name, target_file)
    finally:
        if os.path.exists(tmp_name):
            os.remove(tmp_name)

    return {
        "row": row,
        "output": str(target_file),
        "written_date": written,
        "period": period,
        "cells": {
            "date": f"{form_layout.get_column_letter(columns.get('date'))}{row}"
            if "date" in columns
            else None,
            "text": f"{form_layout.get_column_letter(columns.get('text'))}{row}"
            if "text" in columns
            else None,
            "vendor": f"{form_layout.get_column_letter(columns['vendor'])}{row}",
            "amount": f"{form_layout.get_column_letter(columns['amount'])}{row}",
        },
    }
