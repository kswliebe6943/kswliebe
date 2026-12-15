# 영수증 자동 입력 백엔드

영수증 사진(인쇄 글자 + 볼펜 손글씨)에서 5개 항목을 뽑아
`지출결의서_260209.xls` 양식에 한 줄씩 기입한다.
AI 는 Google Gen AI SDK(`google-genai`) + Gemini 무료 티어 Flash 모델을 쓴다.

## 두 가지 사용 방법

| 방법 | 설명 |
| --- | --- |
| 안드로이드 앱 (`android/`) | **서버가 필요 없다.** 앱이 Gemini 를 직접 부르고 xlsx 까지 폰에서 만든다. |
| PC 백엔드 (이 폴더) | CLI 와 FastAPI. PC 에 있는 원본 `.xls` 양식에 이어 쓴다. |

아래 서버 절과 CLI 는 PC 백엔드에만 해당한다. 앱은 서버 없이 혼자 동작한다.

## 준비

```bash
pip install -r requirements.txt
cp .env.example .env    # GEMINI_API_KEY 입력
```

키 발급: https://aistudio.google.com/apikey

## 양식 구조 (분석 결과)

`python main.py --analyze` 로 언제든 다시 볼 수 있다.

| 위치 | 내용 |
| --- | --- |
| A4 (이름표) → B4 | 작성일. 예: `2026년     02월     09일` |
| A5 (이름표) → B5 | 지출내역(해당월). 예: `경비정산 (2026년  01월  01일 ~  30일)` |
| 1면 | 머리글 9행, 내역 10~33행. 품목및적요 A열, 지출처명 F열, 금액 H열 |
| 2면 | 머리글 4행, 내역 5~33행. 품목및적요 K열, 지출처명 P열, 금액 R열 |
| 3면 | 머리글 4행, 내역 5~33행. 품목및적요 U열, 지출처명 Z열, 금액 AB열 |
| 합계 | H34 `=SUM(H10:I33)`, R34, AB34, G3 `=SUM(H34,R34,AB34)` |

1면이 차면 2면, 그다음 3면으로 이어 쓴다.

**날짜/품목/적요는 A열 한 칸에 합쳐 쓴다.** 양식이 `품목 및 적요` 로 병합되어 있고,
기존 입력도 `1/6 톨비(쏘렌토 9724) - ...` 처럼 한 칸이기 때문이다.
그래서 결과는 `12/7 중식(이재현,김경태) - 키오스크 납품 및 설치` 가 된다.

## 저장 방식

- 원본 `.xls` 는 절대 고치지 않는다.
- 원본을 Excel COM(없으면 LibreOffice)으로 `지출결의서_260209_기입본.xlsx` 로 변환해 쓴다.
- 여러 번 실행하면 결과 파일에 계속 이어 쓴다.
- 병합 281개, 테두리, 수식(G3, H34, R34, AB34)은 그대로 남는다.
  Excel 로 열어 합계와 `일 금 : 이십삼만구천삼백원` 자동 계산까지 확인했다.

## 실행

```bash
python main.py                      # 기본 이미지(KakaoTalk_20261214_141415767.jpg)
python main.py 사진.jpg              # 다른 이미지
python main.py 사진.jpg --dry-run    # 추출만, 저장 안 함
python main.py --analyze            # 양식 구조만 출력
python main.py 사진.jpg --output 결과.xlsx
```

파일명은 상관없다. 확장자와 내용만 본다.

## 서버 (선택 · PC 에서 쓸 때)

```bash
uvicorn app:app --host 0.0.0.0 --port 8000
```

### `POST /api/receipt` — 분석만

파일 이름과 무관하게 `UploadFile` 로 이미지를 받는다. 양식에는 쓰지 않는다.

```bash
curl -X POST http://127.0.0.1:8000/api/receipt -F "file=@사진.jpg"
```

```json
{
  "success": true,
  "data": {
    "date": "12/7",
    "item": "중식",
    "description": "(이재현,김경태) - 키오스크 납품 및 설치",
    "vendor": "보배반점 충주호암점",
    "amount": 28500
  },
  "form_text": "12/7 중식(이재현,김경태) - 키오스크 납품 및 설치",
  "today": "2026년     12월     14일"
}
```

### `POST /api/receipt/batch` — 여러 장 한 번에 분석

같은 이름 `files` 필드로 여러 장을 보낸다. 서버는 무료 호출 제한을 지키려고 **한 장씩 차례로** 처리한다.
파일 한 건이 실패해도 전체는 200 이고, 그 항목에만 `error` 가 담긴다. 한 번에 20장까지.

```bash
curl -X POST http://127.0.0.1:8000/api/receipt/batch \
  -F "files=@사진1.jpg" -F "files=@사진2.jpg" -F "files=@메모.txt;type=text/plain"
```

```json
{
  "success": true,
  "count": 3,
  "succeeded": 2,
  "failed": 1,
  "items": [
    {"index": 0, "file_name": "사진1.jpg", "success": true, "data": {"date": "12/7", "item": "중식", "description": "(이재현,김경태) - 키오스크 납품 및 설치", "vendor": "보배반점 충주호암점", "amount": 28500}, "form_text": "12/7 중식(이재현,김경태) - 키오스크 납품 및 설치", "error": null},
    {"index": 1, "file_name": "사진2.jpg", "success": true, "data": {...}, "form_text": "...", "error": null},
    {"index": 2, "file_name": "메모.txt", "success": false, "data": null, "form_text": null, "error": "이미지 파일만 올릴 수 있다."}
  ],
  "today": "2026년     12월     14일"
}
```

`index` 는 올린 순서(0부터), `file_name` 은 앱이 보낸 원본 이름이다.

### `POST /api/receipt/confirm` — 확인 후 저장

앱에서 사용자가 고친 값을 그대로 보낸다.

```json
{
  "date": "12/7",
  "item": "중식",
  "description": "(이재현,김경태) - 키오스크 납품 및 설치",
  "vendor": "보배반점 충주호암점",
  "amount": 28500
}
```

응답: `{"success": true, "row": 16, "output": "...", "written_date": "...", "period": "...", "cells": {...}}`

여러 건을 연달아 보내도 된다. 서버는 잠금 안에서 빈 행을 찾고 바로 저장하므로
행 번호가 겹치지 않는다. 앱은 목록 순서대로 하나씩 보낸다.
임시 파일로 3건을 연달아 확인한 결과 16, 17, 18행에 차례로 들어갔다.

### 기타

- `GET /health` : 상태, 모델명, 원본 경로
- `GET /api/form` : 양식 구조 요약
- 오류: 이미지 아님 415, 빈 파일 400, 10MB 초과 413, 추출 실패 502, 저장 실패 500

## 설정 (`config.py`)

| 이름 | 뜻 |
| --- | --- |
| `MODEL_NAME` | Gemini 모델명. 기본 `gemini-3.5-flash-lite` |
| `MAX_IMAGE_SIDE` | 보내기 전 이미지 긴 변(px). 기본 1600 |
| `SOURCE_PATH` | 원본 양식 경로 |
| `OUTPUT_SUFFIX` | 결과 파일 접미사 `_기입본` |

모델은 `MODEL_NAME` 한 줄만 바꾸면 된다. `gemini-3.5-flash`, `gemini-3.8-flash` 도 쓸 수 있다.

## 안드로이드 앱 (`android/`) — 서버 없이 단독 동작

Android Studio 로 `android` 폴더를 연다. Kotlin + Jetpack Compose, minSdk 26, targetSdk 35.
이제 앱이 Gemini 를 직접 호출한다. PC 서버를 띄울 필요가 없다.

| 파일 | 역할 |
| --- | --- |
| `MainActivity.kt` | Compose 화면 시작 |
| `data/GeminiReceipt.kt` | Gemini REST 직접 호출, 프롬프트, 구조화 출력 스키마, 이미지 축소·회전 |
| `data/Models.kt` | `ReceiptFields`(5개 항목), `AnalyzeOutcome`, `Entry`(저장 내역) |
| `data/ReceiptFormat.kt` | 양식 글자 만들기 (날짜/기간/파일명/한글 금액) |
| `data/EntryStore.kt` | 누적 내역을 `filesDir/entries.json` 에 저장 |
| `data/PhotoHash.kt` | 사진 바이트의 SHA-256 앞부분 → 같은 사진 표식 (16자) |
| `data/AppSettings.kt` | 직원명, 마지막 파일 경로 저장 (SharedPreferences) |
| `data/XlsxReport.kt` | 앱에서 직접 `.xlsx` 생성 (zip 에 OOXML 을 직접 쓴다) |
| `ui/MainViewModel.kt` | 사진 선택 → 순차 분석 → 확인/수정 → 저장 |
| `ui/ReceiptScreen.kt` | 이름, 사진 넣기, 확인 카드, 저장 요약, 누적 내역 화면 |
| `ui/AppIcons.kt` | 앱 전용 아이콘 (`ImageVector` 를 직접 그린다) |

### API 키 (빌드에 고정)

`android/local.properties` 에 키를 둔다. `local.properties` 는 git 에 올라가지 않는다.

```properties
GEMINI_API_KEY=발급받은키
```

없으면 환경변수 `GEMINI_API_KEY` 를 읽는다. Gradle 이 이 값을 `BuildConfig.GEMINI_API_KEY` 로 넣는다.
앱에서 키를 입력하지 않는다. 키가 없으면 앱이 경고 카드를 보여준다.

### 화면 흐름

화면은 **홈 → 확인 → 저장 완료** 세 단계다. 위 막대의 `←` `→` 와 기기 뒤로가기 버튼이
같은 기록(스택)을 쓴다. 갈 곳이 없으면 `←` 는 흐리고, 기기 뒤로가기는 앱을 닫는다.

1. 본인 이름(직원명)을 적는다. 바로 폰에 저장되어 다음 실행에도 남는다. 파일 이름에 쓰인다.
2. `여러 장 고르기`(최대 15장), `카메라 촬영`, `갤러리 1장` 중 하나로 사진을 넣는다.
3. 사진을 **한 장씩 차례로** 분석한다(호출 사이 0.6초 쉼). 진행 상황 `n/총장수` 를 보여준다.
4. 확인 화면에서 5개 칸을 카드별로 고친다. `제외하기`/`삭제`, `다시 분석`, `직접 입력`,
   `이 항목만 저장` 을 쓸 수 있다. 한 장이 실패해도 나머지는 계속 처리한다.
5. `Download 폴더에 저장` → 폰에 누적 저장 + `지출결의서_YYMMDD_[직원명].xlsx` 생성.
6. 저장 완료 화면과 `저장된 내역` 카드에서 누적 건수, 작성일, 기간, 합계,
   파일 이름과 저장 위치, 전체 목록을 본다.
7. `엑셀 파일 열기`(요약 카드에서는 `저장한 엑셀 열기`) 를 누르면 폰의 엑셀·문서 앱에서
   방금 만든 xlsx 를 바로 연다. 파일이 없거나 열 앱이 없으면 화면 아래 안내가 뜬다.

### 중복 사진 · 중복 내역 막기

사진을 넣으면 먼저 `SHA-256` 앞 16자를 만든다(`data/PhotoHash.kt`).
사진 원본은 저장하지 않는다. 표식만 `entries.json` 의 `photoHash` 에 남는다.

- **같은 사진**: 이미 넣은 사진이나 예전에 저장한 사진과 표식이 같으면 Gemini 를 부르지 않고
  건너뛴다. 화면에 "같은 사진 N장을 건너뛰었습니다" 카드가 뜬다. (API 호출·요금 절약)
- **같은 내역**: 사진이 달라도 `날짜` + `지출처명` + `금액` 이 누적 내역이나 이번 배치의 다른
  카드와 같으면 그 카드에 **"같은 내용입니다. 다시 확인하세요"** 경고가 붙고 저장에서 빠진다.
  - `빼기` 로 목록에서 지우거나, 정말 다른 지출이면 `그래도 저장` 을 누른다.
  - 경고가 붙은 카드는 `저장할 N건` 합계에 들어가지 않는다.
  - 값(날짜·지출처명·금액)을 고치면 경고가 바로 다시 계산된다.
- 날짜는 `12/7`, `2026-12-07`, `12월 7일` 을 모두 같은 날로 본다(`ReceiptFormat.normalizeDate`).

### 아이콘

기본 `Icons.Default` 대신 앱 전용 아이콘을 쓴다(`ui/AppIcons.kt`).
외부 아이콘 팩을 쓰지 않고 `ImageVector` 를 직접 그린다. 모두 24칸에 둥근 선(1.85)으로 그렸다.

| 아이콘 | 쓰는 곳 |
| --- | --- |
| `Receipt` | 홈 누적 합계 카드, 새 영수증 넣기 |
| `Camera` / `Photo` / `Gallery` | 카메라, 갤러리 1장, 여러 장 고르기 |
| `Excel` | 엑셀 파일 열기 |
| `Open` | 저장한 엑셀 열기 |
| `Export` | Download 폴더에 저장 |
| `Save` | 항목만 저장 |
| `Warning` | 중복 경고, API 키·오류 안내 |
| `Back` / `Forward` | 위 막대 뒤로·앞으로, 돌아가기 |
| `Retry` / `Edit` | 다시 분석, 직접 입력 |
| `Check` / `Delete` | 그래도 저장, 목록에서 빼기 |

### 엑셀 파일 바로 열기

- `data/XlsxReport.kt` 의 `openUri()` 가 Download 폴더의 최신 `지출결의서_YYMMDD_[직원명].xlsx` URI 를 찾는다.
  - Android 10 이상: `MediaStore` URI
  - Android 9 이하: `FileProvider` URI (`res/xml/file_paths.xml` 의 `downloads`)
- `MainViewModel.openOutput()` 이 `Intent.ACTION_VIEW` +
  `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` 로 연다.
  `FLAG_GRANT_READ_URI_PERMISSION` 을 붙인다.
- 열 수 있는 앱이 있는지 먼저 확인한다(매니페스트의 `<queries>`). 없으면 시스템 창 대신
  "이 폰에는 엑셀 파일을 열 수 있는 앱이 없습니다" 라는 안내를 화면 아래에 보여 준다.
  파일이 아직 없으면 "아직 저장한 엑셀 파일이 없습니다" 라고 알린다.

### 파일 이름과 저장 위치

- 이름: `지출결의서_YYMMDD_[직원명].xlsx` — `YYMMDD` 는 **마지막 저장·수정일**
  (예: 2026-12-14 저장 → `지출결의서_261214_홍길동.xlsx`).
- 이름에 `/ \ : * ? " < > |` 가 있으면 `_` 로 바꾼다. 앞뒤 공백도 지운다.
- 날짜가 바뀌어 다시 저장하면 누적 내역 전체를 새 날짜 이름의 파일로 다시 만든다.
  같은 직원의 **날짜가 다른 옛 파일은 지운다** (새 파일이 전체 내역을 갖고 있으므로).
- 저장 위치: **폰 최상위 `Download` 폴더** — `/storage/emulated/0/Download/지출결의서_YYMMDD_[직원명].xlsx`
  - Android 10 이상: `MediaStore.Downloads` 로 쓴다. 권한이 필요 없다.
  - Android 9 이하: 같은 폴더에 직접 쓴다. 처음 저장할 때 저장 권한을 묻는다.
- 같은 이름의 파일이 이미 있으면 **새 항목을 만들지 않고 내용만 바꾼다** (`(1)` 이 붙지 않는다).
  - 예전 설치나 다른 앱이 만든 같은 이름 파일은 앱이 바꾸지 못할 수 있다.
    그때는 `(1)` 이 붙은 새 파일이 만들어지고, 화면에는 **실제로 만들어진 이름**이 나온다.
- 앱을 열 때 Download 에 그 직원의 파일이 있으면 **지금 양식으로 다시 만든다**.
  저장을 누르지 않아도 옛 날짜·옛 형식 파일이 회사 양식으로 바뀐다.
  (`XlsxReport.refresh()` — 파일 이름과 날짜는 그대로 둔다)
- 파일 관리자 앱의 `다운로드` 폴더, 또는 PC 를 USB 로 연결해 `내부 저장소/Download` 에서 열 수 있다.


### xlsx 모양 — 회사 양식 그대로

양식은 `app/src/main/assets/form_template.xlsx` 에 있다.
원본 `지출결의서_260209.xls` 를 Excel 로 `.xlsx` 로 바꾼 것이다.
앱은 이 파일의 **글꼴·테두리·숫자 서식·인쇄 설정**을 그대로 쓰고, 시트 내용만 내역으로 채운다.

**1면 (A~I열, 인쇄 1장)**

| 위치 | 내용 |
| --- | --- |
| A1:E2 | `지   출   결   의   서` 제목 (16pt) |
| F1:F2, G1~I1 | `결 재` 칸과 `작 성` / `검 토` / `승 인` 서명 칸 |
| A3:F3 | `일 금   :   십구만구천오백원` |
| G3:I3 | 전체 합계 |
| B4 | 작성일 (마지막 저장일) · G4 작성인 이름 + `(서 명)` |
| B5 | `경비정산 (2026년  12월  01일 ~  31일)` |
| B7 / E7 / G7 | 예금주 / 은행명 / 계좌 번호 (양식 값) |
| A9~I9 | 머리글: `품 목 및 적 요` / `지 출 처 명` / `금   액` |
| 10~33행 | 내역. `12/7 중식(이재현,김경태) - 키오스크 납품 및 설치` |
| F34:H34 | `1면 합계` + `=SUM(H10:I33)` |
| A35 | `ZOOMTECH CO.,LTD.` |

**2면 (K~S열, 인쇄 2장)** — 같은 열 구성의 내역 표 5~33행 + `2면 합계`
**3면 (U~AC열, 인쇄 3장)** — 같은 열 구성의 내역 표 5~33행 + `3면 합계`

- G3 합계 = 1·2·3면 합계의 합. A3 한글 일금은 그 값을 글자로 써 넣는다.
- 금액 칸 서식은 `#,##0` 이다.
- 내역이 82건(24+29+29)을 넘으면 1면 표를 아래로 늘리고 합계·회사명 줄을 옮긴다.
- 시트 탭 이름은 `지출결의서` 다.

### 빌드와 설치

```bash
cd android
./gradlew assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 참고

- 작성일은 마지막 저장일이다. 기간은 저장된 내역의 가장 큰 달로 만든다.
  연도는 오늘 연도를 쓰고, 그 달이 이번 달보다 크면 작년으로 본다.
- 손글씨 이름은 모델이 `이재현`/`이재헌` 처럼 흔들릴 수 있다. 그래서 앱에서 고치는 단계를 둔다.
- 앱은 `.xls` 원본을 직접 읽지 않는다. Excel 로 바꾼 `assets/form_template.xlsx` 를 쓰고,
  시트만 새로 그려 넣는다. 그래서 Android 에서 병합·수식·서식이 깨지지 않는다.
- 양식을 바꾸려면 `form_template.xlsx` 만 바꿔 넣으면 된다. 단, 앱이 쓰는 셀 서식 번호는
  `XlsxReport.kt` 의 상수와 맞아야 한다.
- `openpyxl` 은 이미지·차트·매크로를 보존하지 못한다. 이 양식에는 해당 요소가 없다.
- PC 서버는 한 프로세스만 띄운다. 엑셀 쓰기는 프로세스 안에서만 잠근다.
