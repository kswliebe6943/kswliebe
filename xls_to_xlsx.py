"""xls_to_xlsx.py — .xls 를 .xlsx 로 변환한다 (서식 유지)."""
import shutil
import subprocess
import sys
from pathlib import Path


def _convert_with_excel(src: Path, dst: Path) -> None:
    import win32com.client  # pywin32. Windows + Excel 필요.

    excel = win32com.client.DispatchEx("Excel.Application")
    excel.Visible = False
    excel.DisplayAlerts = False
    try:
        wb = excel.Workbooks.Open(str(src.resolve()))
        wb.SaveAs(str(dst.resolve()), FileFormat=51)  # 51 = xlOpenXMLWorkbook
        wb.Close(SaveChanges=False)
    finally:
        excel.Quit()


def _convert_with_libreoffice(src: Path, dst: Path) -> None:
    soffice = shutil.which("soffice") or shutil.which("libreoffice")
    if not soffice:
        raise RuntimeError(
            "LibreOffice(soffice)가 없다. Excel(pywin32)을 쓰거나 .xlsx 로 저장해 둔다."
        )
    subprocess.run(
        [soffice, "--headless", "--convert-to", "xlsx",
         "--outdir", str(dst.parent), str(src)],
        check=True,
    )


def convert(src: str | Path, dst: str | Path) -> Path:
    """src(.xls) 를 dst(.xlsx) 로 저장한다. dst 가 이미 있으면 그대로 둔다."""
    src, dst = Path(src), Path(dst)
    if dst.exists():
        return dst
    try:
        _convert_with_excel(src, dst)
    except Exception:
        _convert_with_libreoffice(src, dst)
    if not dst.exists():
        raise RuntimeError(f"변환에 실패했다: {src}")
    return dst


if __name__ == "__main__":
    if len(sys.argv) < 3:
        print("사용법: python xls_to_xlsx.py 원본.xls 결과.xlsx")
        raise SystemExit(1)
    print(convert(sys.argv[1], sys.argv[2]))
