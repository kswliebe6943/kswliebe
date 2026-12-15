# 지출정산 iOS 앱 (`ios/`)

기존 안드로이드 앱(`android/`)과 같은 기능을 SwiftUI 로 만든 iPhone 앱이다.
Xcode 프로젝트는 `project.yml` 로 정의하고, XcodeGen 이 `.xcodeproj` 를 만든다.
(생성된 `.xcodeproj` 는 `.gitignore` 에 있어서 저장소에 올리지 않는다.)

## 구조

| 파일 | 역할 |
| --- | --- |
| `project.yml` | XcodeGen 프로젝트 정의 (iOS 16+, ZIPFoundation 패키지) |
| `ZoomReceipt/App/ZoomReceiptApp.swift` | 앱 진입점, 다크/화이트 모드 적용 |
| `ZoomReceipt/App/Theme.swift` | 다크·화이트 팔레트 |
| `ZoomReceipt/Data/GeminiReceipt.swift` | Gemini REST 직접 호출, 프롬프트, 구조화 출력, 이미지 축소·회전 |
| `ZoomReceipt/Data/Models.swift` | `ReceiptFields`, `Entry` 등 모델 |
| `ZoomReceipt/Data/ReceiptFormat.swift` | 날짜·기간·파일명·한글 금액 규칙 |
| `ZoomReceipt/Data/EntryStore.swift` | 누적 내역을 `Application Support/entries.json` 에 저장 |
| `ZoomReceipt/Data/PhotoHash.swift` | 사진 SHA-256 앞 8바이트 표식 |
| `ZoomReceipt/Data/AppSettings.swift` | 직원명, 다크 모드(기본 다크), 마지막 파일 경로 |
| `ZoomReceipt/Data/XlsxReport.swift` | 템플릿 기반 xlsx 생성·갱신·이전 파일 삭제·공유용 파일 |
| `ZoomReceipt/Data/PrintReport.swift` | 엑셀 양식 구조를 따르는 인쇄용 HTML |
| `ZoomReceipt/UI/MainViewModel.swift` | 사진 선택 → 순차 분석 → 확인·수정 → 저장·공유·출력 |
| `ZoomReceipt/UI/ReceiptScreen.swift` | 하단 3탭, 상단 뒤로/앞으로/테마 버튼, 하단 액션 바 |
| `ZoomReceipt/UI/ScanViews.swift` | 사진 넣기, 스캔 모션 프레임, 확인 카드, 저장 결과 |
| `ZoomReceipt/UI/HistoryFinalViews.swift` | 내역조회 탭, 최종내역 탭(저장·공유·출력·열기) |
| `ZoomReceipt/UI/Components.swift` | 눌림 스프링·햅틱 버튼, 카드, 입력 칸 |
| `ZoomReceipt/Resources/form_template.xlsx` | 회사 지출결의서 양식 (안드로이드 양식 복사본) |

## API 키

빌드 설정 `GEMINI_API_KEY` 가 `Info.plist` 의 `GEMINI_API_KEY` 로 들어간다.

- GitHub Actions: 저장소 Settings → Secrets and variables → Actions 에
  `GEMINI_API_KEY` 를 추가한다.
- 로컬 빌드: `xcodebuild ... GEMINI_API_KEY="발급받은키"` 또는 Xcode 의
  Build Settings 에서 `GEMINI_API_KEY` 를 설정한다.

키가 없으면 앱이 경고 카드를 보여준다.

## 저장 위치

iOS 는 Android 의 `Download` 폴더에 직접 쓸 수 없다.
대신 앱 Documents 폴더에 `지출결의서_YYMMDD_[직원명].xlsx` 를 만든다.
파일 앱의 `내 iPhone > ZoomReceipt` 에서 보인다.
같은 이름이면 덮어쓰고, 직원 이름이 같고 날짜가 다른 옛 파일은 지운다.
앱을 열 때 저장된 파일이 있으면 현재 양식으로 자동 갱신한다.

## macOS 에서 직접 빌드

```bash
brew install xcodegen
cd ios
xcodegen generate
open ZoomReceipt.xcodeproj
```

Xcode 에서 팀(개인 Apple ID 가능)을 고르고 iPhone 을 연결해 Run 한다.
