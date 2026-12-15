"""로컬 테스트용 CLI.

사용법:
    python main.py                       # 기본 테스트 이미지로 실행
    python main.py 사진.jpg              # 다른 이미지
    python main.py 사진.jpg --analyze     # 양식 구조만 출력
    python main.py 사진.jpg --dry-run     # 추출만, 저장 안 함
"""
import argparse
import json
import sys
from pathlib import Path

from dotenv import load_dotenv
from openpyxl import load_workbook

import config
import form_layout
from excel_writer import (
    combined_text,
    fill_receipt,
    output_path_for,
    prepare_output,
    resolve_source,
    written_date_text,
)
from extractor import extract_receipt


def show_form_structure() -> None:
    source = resolve_source()
    target = prepare_output(source, output_path_for(source))
    ws = load_workbook(target).active
    info = form_layout.analyze(ws)
    print(f"원본: {source}")
    print(f"결과 파일: {target}")
    print(form_layout.describe(info))
    print()


def main() -> int:
    load_dotenv()

    parser = argparse.ArgumentParser(description="영수증 이미지 -> 지출결의서 기입")
    parser.add_argument("image", nargs="?", default=str(config.DEFAULT_TEST_IMAGE),
                        help="영수증 이미지 경로")
    parser.add_argument("--source", help="원본 양식 경로 (.xls/.xlsx)")
    parser.add_argument("--output", help="결과 파일 경로 (기본: 원본_기입본.xlsx)")
    parser.add_argument("--analyze", action="store_true", help="양식 구조만 출력")
    parser.add_argument("--dry-run", action="store_true", help="추출만 하고 저장 안 함")
    args = parser.parse_args()

    show_form_structure()

    if args.analyze:
        return 0

    image_path = Path(args.image)
    if not image_path.exists():
        print(f"이미지가 없다: {image_path}", file=sys.stderr)
        return 1

    data = extract_receipt(image_path.read_bytes())
    print("추출 결과:")
    print(json.dumps(data.model_dump(), ensure_ascii=False, indent=2))
    print(f"양식에 쓸 문장: {combined_text(data)}")
    print(f"작성일: {written_date_text()}")

    if args.dry_run:
        return 0

    result = fill_receipt(data, args.source, args.output)
    print(f"저장 완료: {result['output']} (내역 {result['row']}행)")
    print(f"작성일 / 기간: {result['written_date']} / {result['period']}")
    print(f"셀: {result['cells']}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
