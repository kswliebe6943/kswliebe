"""양식 구조 분석: 작성일 칸, 지출내역(기간) 칸, 내역 표의 행·열 좌표."""
from openpyxl.utils import get_column_letter

import config

HEADER_SCAN_ROWS = 15
FIELDS = ["date", "item", "description", "vendor", "amount"]


def norm(value) -> str:
    return str(value).strip().replace(" ", "") if value is not None else ""


def _match_field(raw) -> str | None:
    """머리글 글자 -> 필드 이름. 정확히 맞는 것을 먼저 본다."""
    text = norm(raw).lower()
    if not text:
        return None
    for field, names in config.COLUMN_HEADERS.items():
        if text in [norm(n).lower() for n in names]:
            return field
    for field, names in config.COLUMN_HEADERS.items():
        if any(norm(n).lower() in text for n in names):
            return field
    return None


def _label_value_cell(ws, labels: list[str]):
    """이름표 글자를 찾아 (이름표 셀, 값 셀) 을 돌려준다."""
    for row in ws.iter_rows(min_row=1, max_row=min(ws.max_row, 20)):
        for cell in row:
            text = norm(cell.value)
            if not text:
                continue
            if any(norm(label) == text or norm(label) in text for label in labels):
                # 같은 행에서 오른쪽의 첫 값/병합 시작 칸
                for offset in range(1, 4):
                    candidate = ws.cell(row=cell.row, column=cell.column + offset)
                    if candidate.value is not None or _is_merge_start(ws, candidate):
                        return cell, candidate
    return None, None


def _is_merge_start(ws, cell) -> bool:
    for merged in ws.merged_cells.ranges:
        if merged.min_row == cell.row and merged.min_col == cell.column:
            return merged.max_col > merged.min_col
    return False


def _tables(ws) -> list[dict]:
    """한 행에 표가 여러 개 있으면(1면/2면/3면) 나눠서 본다."""
    tables = []
    for row in range(1, min(ws.max_row, HEADER_SCAN_ROWS) + 1):
        # 한 행의 머리글을 왼쪽부터 모은다.
        headers_found: list[tuple[int, str, str]] = []
        for cell in ws[row]:
            field = _match_field(cell.value)
            if field:
                headers_found.append((cell.column, field, str(cell.value).strip()))

        # 같은 필드가 다시 나오면 새 표가 시작된 것이다.
        groups: list[list[tuple[int, str, str]]] = []
        for item in headers_found:
            if not groups or item[1] in {g[1] for g in groups[-1]}:
                groups.append([item])
            else:
                groups[-1].append(item)

        for group in groups:
            columns = {field: column for column, field, _ in group}
            headers = {field: text for _, field, text in group}

            has_text = "text" in columns
            has_split = {"date", "item", "description"} <= columns.keys()
            if not (has_text or has_split):
                continue
            if "vendor" not in columns or "amount" not in columns:
                continue
            if has_text:
                for field in ("date", "item", "description"):
                    columns.pop(field, None)

            tables.append(_describe_table(ws, row, columns, headers))

    return sorted(tables, key=lambda t: min(t["columns"].values()))


def _describe_table(ws, header_row: int, columns: dict[str, int],
                    headers: dict[str, str]) -> dict:
    first_row = header_row + 1
    last_row = ws.max_row

    for row in range(first_row, ws.max_row + 1):
        hit = False
        for column in columns.values():
            value = ws.cell(row=row, column=column).value
            if isinstance(value, str) and value.startswith("="):
                hit = True
            elif norm(value) and any(m in norm(value) for m in config.TOTAL_MARKERS):
                hit = True
            if hit:
                break
        if hit:
            last_row = row - 1
            break

    return {
        "header_row": header_row,
        "columns": columns,
        "headers": headers,
        "first_data_row": first_row,
        "last_data_row": max(last_row, header_row),
    }


def analyze(ws) -> dict:
    """워크시트 구조를 딕셔너리로 돌려준다."""
    written_label, written_value = _label_value_cell(ws, config.WRITTEN_DATE_LABELS)
    period_label, period_value = _label_value_cell(ws, config.PERIOD_LABELS)

    formulas = {
        f"{c.coordinate}": c.value
        for row in ws.iter_rows()
        for c in row
        if isinstance(c.value, str) and c.value.startswith("=")
    }

    return {
        "sheet": ws.title,
        "dimensions": ws.dimensions,
        "written_date": {
            "label": written_label.coordinate if written_label else None,
            "cell": written_value.coordinate if written_value else None,
            "value": written_value.value if written_value else None,
        },
        "period": {
            "label": period_label.coordinate if period_label else None,
            "cell": period_value.coordinate if period_value else None,
            "value": period_value.value if period_value else None,
        },
        "tables": _tables(ws),
        "formulas": formulas,
        "merged_count": len(ws.merged_cells.ranges),
    }


def describe(info: dict) -> str:
    """분석 결과를 사람이 읽는 글로 만든다."""
    lines = [f"시트: {info['sheet']}  범위: {info['dimensions']}"]

    for key, title in (("written_date", "작성일"), ("period", "지출내역(해당월)")):
        item = info[key]
        if item["cell"]:
            lines.append(
                f"{title}: 셀 {item['label']} -> {item['cell']}  "
                f"현재 값: {item['value']!r}"
            )
        else:
            lines.append(f"{title}: 찾지 못했다")

    for index, table in enumerate(info["tables"], start=1):
        lines.append(
            f"[{index}면] 머리글 {table['header_row']}행, "
            f"내역 {table['first_data_row']}~{table['last_data_row']}행"
        )
        for field, column in table["columns"].items():
            header = table["headers"].get(field, "")
            letter = get_column_letter(column)
            lines.append(f"    {field:<11} {letter}열  ({header})")

    if info["formulas"]:
        shown = ", ".join(f"{k}={v}" for k, v in list(info["formulas"].items())[:6])
        lines.append(f"수식 {len(info['formulas'])}개: {shown}")
    lines.append(f"병합 셀: {info['merged_count']}개")
    return "\n".join(lines)


def first_empty_row(ws, table: dict) -> int | None:
    columns = list(table["columns"].values())
    for row in range(table["first_data_row"], table["last_data_row"] + 1):
        if all(_blank(ws.cell(row=row, column=c).value) for c in columns):
            return row
    return None


def _blank(value) -> bool:
    return value is None or (isinstance(value, str) and not value.strip())
