"""설정 상수. 경로와 모델명은 이 파일에서만 바꾼다."""
import os
from pathlib import Path

# --- AI 엔진 ---
# 무료 티어 Flash 계열. 바꾸려면 이 값만 수정하거나 환경변수 MODEL_NAME 사용.
# 다른 후보: gemini-3.5-flash, gemini-3.8-flash, gemini-3.1-flash-lite
MODEL_NAME = os.getenv("MODEL_NAME", "gemini-3.5-flash-lite")

# 모델에 보내기 전 이미지 긴 변을 이 픽셀로 줄인다. 글자 인식에는 충분하다.
MAX_IMAGE_SIDE = int(os.getenv("MAX_IMAGE_SIDE", "1600"))

# --- 파일 ---
BASE_DIR = Path(__file__).resolve().parent

# 원본 양식 (.xls 든 .xlsx 든 된다). 원본은 절대 수정하지 않는다.
SOURCE_PATH = Path(
    os.getenv("SOURCE_PATH", str(BASE_DIR / "지출결의서_260209.xls"))
)

# 결과 파일 이름에 붙는 말. 원본 옆에 만든다.
OUTPUT_SUFFIX = "_기입본"

# 로컬 테스트 기본 이미지
DEFAULT_TEST_IMAGE = BASE_DIR / "KakaoTalk_20261214_141415767.jpg"

# --- 양식 해석 ---
# 머리글 글자로 열을 찾는다. 공백은 무시한다.
# text 가 있으면 날짜+품목+적요를 한 칸에 합쳐 쓴다 (예: "11/3 중식(...) - ...").
COLUMN_HEADERS = {
    "text": ["품목및적요"],
    "date": ["날짜", "일자", "날자", "date"],
    "item": ["품목", "항목", "구분", "item"],
    "description": ["적요", "내역", "상세", "description"],
    "vendor": ["지출처명", "지출처", "사용처", "상호", "거래처", "vendor"],
    "amount": ["금액", "지출금액", "amount"],
}

# 작성일 / 지출내역(해당월) 칸을 찾을 때 쓰는 이름표
WRITTEN_DATE_LABELS = ["작성일"]
PERIOD_LABELS = ["지출내역", "정산기간", "사용기간"]

# 표의 끝을 알리는 글자 (합계 행). 이 행은 건드리지 않는다.
TOTAL_MARKERS = ["합계", "총계", "소계"]
