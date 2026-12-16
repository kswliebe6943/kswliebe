import Foundation
import UIKit
import Combine

/// 화면 단계. 뒤로가기·앞으로가기는 이 값의 기록으로 움직인다.
enum Page: Equatable {
    /// 홈: 사진 넣기
    case home
    /// 인식 결과 확인·수정
    case review
    /// 저장 결과
    case result
}

/// 하단 탭. 화면 왼쪽부터 스캔·내역조회·최종내역 순서다.
enum Tab: CaseIterable, Equatable {
    /// 영수증 촬영·갤러리 선택과 인식
    case scan
    /// 저장된 지출 내역과 직원명
    case history
    /// 누적 요약과 엑셀 파일
    case final
}

/// 사용자가 화면에서 고치는 값. 금액은 글자로 들고 있다가 저장할 때 숫자로 바꾼다.
struct Draft: Equatable {
    var date: String = ""
    var item: String = ""
    var description: String = ""
    var vendor: String = ""
    var amountText: String = ""

    var amount: Int? {
        Int(amountText.filter { $0.isNumber })
    }

    func toFields() -> ReceiptFields {
        ReceiptFields(
            date: date.trimmingCharacters(in: .whitespacesAndNewlines),
            item: item.trimmingCharacters(in: .whitespacesAndNewlines),
            description: description.trimmingCharacters(in: .whitespacesAndNewlines),
            vendor: vendor.trimmingCharacters(in: .whitespacesAndNewlines),
            amount: amount ?? 0
        )
    }

    static func from(_ fields: ReceiptFields) -> Draft {
        Draft(
            date: fields.date,
            item: fields.item,
            description: fields.description,
            vendor: fields.vendor,
            amountText: fields.amount == 0 ? "" : String(fields.amount)
        )
    }
}

/// 뒤로가기·앞으로가기 기록 한 칸. 탭과 화면 단계를 같이 기억한다.
struct Spot: Equatable {
    let tab: Tab
    let page: Page
}

/// 카드 한 장의 상태
enum ItemSave: Equatable {
    case pending
    case reading
    case saving
    case saved
    case failed(String)
}

/// 확인 화면의 영수증 한 장
struct DraftItem: Identifiable {
    let key: Int
    var index: Int = 0
    var fileName: String = ""
    var draft: Draft = Draft()
    var preview: UIImage? = nil
    var sourceData: Data? = nil
    var readError: String? = nil
    var included: Bool = true
    var save: ItemSave = .pending
    /// 어느 사진에서 왔는지 가리는 표식
    var photoHash: String = ""
    /// 같은 내용이 이미 있으면 그 안내 글자
    var duplicate: String? = nil
    /// 사용자가 "그래도 저장" 을 눌렀는지
    var duplicateAllowed: Bool = false

    var id: Int { key }

    var saved: Bool {
        if case .saved = save { return true }
        return false
    }

    var saving: Bool {
        if case .saving = save { return true }
        return false
    }

    var reading: Bool {
        if case .reading = save { return true }
        return false
    }

    /// 중복 안내가 떠 있고 아직 허락하지 않은 상태
    var blocked: Bool { duplicate != nil && !duplicateAllowed }

    var saveable: Bool {
        if saved || saving { return false }
        return readError != nil || (draft.toFields().valid && !blocked)
    }
}

/// 저장 결과 요약
struct SaveSummary {
    var savedCount: Int = 0
    var failedCount: Int = 0
    var fileName: String? = nil
    var filePath: String? = nil
    var writtenDate: String? = nil
    var period: String? = nil
    var totalCount: Int = 0
    var totalAmount: Int = 0
    var messages: [String] = []
}

/// 마지막 엑셀 생성·갱신 결과. 최종내역 화면의 배너에 쓴다.
struct ExcelExportResult: Equatable {
    let success: Bool
    let message: String
    let timeLabel: String
    var path: String? = nil
}

/// 사진을 차례로 읽는 중인 상태
struct Analyzing: Equatable {
    let done: Int
    let total: Int
    let label: String
}

/// 사용자가 고른 사진 한 장
struct PickedImage {
    let data: Data
    let fileName: String
}

@MainActor
final class MainViewModel: ObservableObject {

    private let settings = AppSettings()
    private let store = EntryStore()

    @Published var employeeName: String
    @Published var page: Page = .home
    /// 지금 보고 있는 하단 탭
    @Published var tab: Tab = .scan
    /// 다크 모드 여부. 기본은 다크이고, 바꾸면 폰에 저장한다.
    @Published var darkTheme: Bool

    /// 확인 화면의 카드 목록
    @Published var items: [DraftItem] = []
    /// 폰에 쌓인 내역 전체
    @Published var entries: [Entry] = []

    @Published var busy = false
    @Published var progress: String? = nil
    /// 사진을 읽는 중이면 nil 이 아니다.
    @Published var analyzing: Analyzing? = nil
    /// 사진을 넣지 못했을 때의 안내
    @Published var failure: String? = nil
    /// 중복 사진처럼 잠깐 보여줄 안내
    @Published var notice: String? = nil
    /// 화면 아래에 잠깐 띄우는 안내
    @Published var message: String? = nil
    /// 마지막 저장 결과
    @Published var summary: SaveSummary? = nil
    /// Documents 폴더에 있는 마지막 xlsx
    @Published var outputFile: SavedFile? = nil
    /// 엑셀 파일을 만드는 중인지
    @Published var isCreatingExcel: Bool = false
    /// 마지막 엑셀 생성·갱신 결과
    @Published var lastExcelExport: ExcelExportResult? = nil

    let apiReady: Bool = GeminiReceipt.keyReady

    /// 뒤로 갈 곳. 마지막 값이 바로 앞 화면이다.
    private var backStack: [Spot] = []
    /// 앞으로 갈 곳.
    private var forwardStack: [Spot] = []
    private var keySeed = 0
    private var messageTask: Task<Void, Never>?
    private var fileTask: Task<Void, Never>?

    var canGoBack: Bool { !backStack.isEmpty }
    var canGoForward: Bool { !forwardStack.isEmpty }

    var totalAmount: Int { entries.reduce(0) { $0 + $1.amount } }

    var writtenDate: String {
        if let latest = entries.map({ $0.savedAt }).max() {
            return ReceiptFormat.writtenDate(ReceiptFormat.localDate(millis: latest))
        }
        return ReceiptFormat.writtenDate(Date())
    }

    var period: String {
        ReceiptFormat.periodText(entries: entries, today: Date())
    }

    /// 저장하면 만들어질 파일 이름
    var nextFileName: String {
        ReceiptFormat.fileName(employee: employeeName, date: Date())
    }

    /// 화면에 보여줄 저장 위치. 만들 파일이 아니라 실제로 있는 파일을 먼저 보여준다.
    var savedPath: String {
        outputFile?.path ?? XlsxReport.displayPath(name: nextFileName)
    }

    /// 저장할 카드 수 (중복 의심 카드는 빼고 센다)
    var includedCount: Int {
        items.filter { $0.included && !$0.saved && !$0.blocked }.count
    }

    var includedAmount: Int {
        items.filter { $0.included && !$0.saved && !$0.blocked }
            .reduce(0) { $0 + ($1.draft.amount ?? 0) }
    }

    /// 중복 안내가 떠 있는 카드 수
    var duplicateCount: Int {
        items.filter { $0.blocked && !$0.saved }.count
    }

    /// 아직 저장하지 않은 카드 수
    var draftCount: Int {
        items.filter { !$0.saved }.count
    }

    var canSave: Bool {
        !employeeName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    init() {
        employeeName = settings.employeeName
        darkTheme = settings.darkMode

        entries = store.load()
        outputFile = XlsxReport.findSaved(employee: employeeName)

        // 옛 형식으로 남은 파일이 있으면 지금 양식으로 다시 만든다.
        if let saved = outputFile, !entries.isEmpty {
            var saveErrorMessage: String? = nil
            let entriesCopy = entries
            let name = employeeName
            Task.detached(priority: .utility) {
                _ = XlsxReport.refresh(entries: entriesCopy, saved: saved, employee: name)
            }
        }
        refreshDuplicates()
    }

    // ---------------------------------------------------------------- 이동

    private func here() -> Spot { Spot(tab: tab, page: page) }

    private func moveTo(_ next: Spot) {
        if next == here() { return }
        backStack.append(here())
        tab = next.tab
        page = next.page
        forwardStack.removeAll()
    }

    func goBack() {
        if backStack.isEmpty { return }
        forwardStack.insert(here(), at: 0)
        let prev = backStack.removeLast()
        tab = prev.tab
        page = prev.page
    }

    func goForward() {
        if forwardStack.isEmpty { return }
        backStack.append(here())
        let next = forwardStack.removeFirst()
        tab = next.tab
        page = next.page
    }

    private func navigate(_ next: Page) {
        moveTo(Spot(tab: tab, page: next))
    }

    /// 하단 탭을 바꾼다. 뒤로가기·앞으로가기 기록에 남는다.
    func selectTab(_ next: Tab) {
        moveTo(Spot(tab: next, page: next == .scan ? page : .home))
    }

    /// 내역조회에서 확인 화면으로 간다.
    func openReviewFromHistory() {
        if items.isEmpty { return }
        moveTo(Spot(tab: .scan, page: .review))
    }

    /// 홈에서 작성 중인 내역을 다시 연다.
    func openReview() {
        if !items.isEmpty {
            moveTo(Spot(tab: .scan, page: .review))
        }
    }

    /// 처음 화면으로 돌아가 새 영수증을 받을 준비를 한다.
    func startOver() {
        items = []
        failure = nil
        notice = nil
        backStack.removeAll()
        forwardStack.removeAll()
        page = .home
        tab = .scan
    }

    func dismissNotice() {
        notice = nil
    }

    // ---------------------------------------------------------------- 테마

    /// 다크 ↔ 화이트 모드를 바꾸고 폰에 저장한다.
    func toggleTheme() {
        darkTheme.toggle()
        settings.darkMode = darkTheme
    }

    // ---------------------------------------------------------------- 설정

    func updateEmployeeName(_ value: String) {
        employeeName = value
        settings.employeeName = value
        fileTask?.cancel()
        fileTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 300_000_000)
            guard let self, !Task.isCancelled else { return }
            let name = self.employeeName
            let found = await Task.detached(priority: .utility) {
                XlsxReport.findSaved(employee: name)
            }.value
            if !Task.isCancelled {
                self.outputFile = found
            }
        }
    }

    // ---------------------------------------------------------------- 인식

    /// 갤러리/카메라 사진 여러 장. 한 장씩 차례로 분석한다.
    /// 이미 넣은 사진과 같은 사진이면 Gemini 를 부르지 않고 한 장만 남긴다.
    func submitImages(_ picked: [PickedImage]) {
        if picked.isEmpty || busy || analyzing != nil { return }
        if !apiReady {
            failure = "앱에 Gemini API 키가 없다. 빌드 설정의 GEMINI_API_KEY 를 확인한다."
            return
        }

        failure = nil
        notice = nil
        items = []
        analyzing = Analyzing(done: 0, total: picked.count, label: "사진을 읽는 중")

        Task {
            var results: [DraftItem] = []
            // 이미 저장한 사진 + 이번에 넣은 사진의 표식
            var knownHashes = Set(entries.compactMap { $0.photoHash.isEmpty ? nil : $0.photoHash })
            var skipped = 0

            for (index, img) in picked.enumerated() {
                let key = nextKey()
                analyzing = Analyzing(done: index, total: picked.count, label: "사진을 여는 중")
                let fileName = img.fileName.isEmpty ? "사진 \(index + 1)" : img.fileName

                let preview = Self.decodePreview(img.data)
                let hash = PhotoHash.of(img.data)
                if !hash.isEmpty && !knownHashes.insert(hash).inserted {
                    // 같은 사진은 한 번만 읽는다. API 를 부르지 않는다.
                    skipped += 1
                    analyzing = Analyzing(done: index + 1, total: picked.count, label: "같은 사진은 건너뜀")
                    continue
                }

                analyzing = Analyzing(done: index, total: picked.count, label: "분석 중: \(fileName)")
                let data = img.data
                let outcome = await Task.detached(priority: .userInitiated) {
                    await GeminiReceipt.analyze(imageData: data)
                }.value
                let fields = outcome.fields
                results.append(
                    DraftItem(
                        key: key,
                        index: index,
                        fileName: fileName,
                        draft: fields.map(Draft.from) ?? Draft(),
                        preview: preview,
                        sourceData: img.data,
                        readError: (outcome.success && fields != nil) ? nil : (outcome.error ?? "인식에 실패했다."),
                        included: outcome.success && fields != nil,
                        save: outcome.success ? .pending : .failed(outcome.error ?? "인식에 실패했다."),
                        photoHash: hash
                    )
                )

                items = results
                refreshDuplicates()
                analyzing = Analyzing(done: index + 1, total: picked.count, label: "분석 중")
                if index < picked.count - 1 {
                    try? await Task.sleep(nanoseconds: 600_000_000)
                }
            }

            analyzing = nil
            refreshDuplicates()
            if skipped > 0 {
                notice = "같은 사진 \(skipped)장을 건너뛰었습니다. 한 장만 남겼습니다."
            }
            if items.isEmpty {
                failure = skipped > 0
                    ? "새 사진이 없습니다. 다른 사진을 넣어 주세요."
                    : "영수증 사진을 읽지 못했다."
            } else {
                navigate(.review)
            }
        }
    }

    /// 한 장만. 같은 흐름을 쓴다.
    func submitImage(_ image: PickedImage) {
        submitImages([image])
    }

    /// 인식에 실패한 카드를 다시 분석한다.
    func retryItem(_ key: Int) {
        if busy { return }
        guard let target = items.first(where: { $0.key == key }) else { return }
        guard let data = target.sourceData else {
            enableManual(key)
            return
        }

        busy = true
        Task {
            setItem(key) { item in
                var copy = item
                copy.save = .reading
                return copy
            }
            let outcome = await Task.detached(priority: .userInitiated) {
                await GeminiReceipt.analyze(imageData: data)
            }.value
            let fields = outcome.fields
            setItem(key) { item in
                var copy = item
                if outcome.success, let fields {
                    copy.draft = Draft.from(fields)
                    copy.preview = Self.decodePreview(data)
                    if copy.photoHash.isEmpty {
                        copy.photoHash = PhotoHash.of(data)
                    }
                    copy.readError = nil
                    copy.included = true
                    copy.save = .pending
                } else {
                    let message = outcome.error ?? "사진을 열 수 없다."
                    copy.save = .failed(message)
                    if copy.readError == nil {
                        copy.readError = message
                    }
                }
                return copy
            }
            refreshDuplicates()
            busy = false
        }
    }

    /// 실패한 카드를 직접 입력할 수 있게 연다.
    func enableManual(_ key: Int) {
        setItem(key) { item in
            var copy = item
            copy.readError = nil
            copy.included = true
            copy.save = .pending
            return copy
        }
        refreshDuplicates()
    }

    // ---------------------------------------------------------------- 수정

    func updateDraft(_ key: Int, _ draft: Draft) {
        setItem(key) { item in
            var copy = item
            copy.draft = draft
            return copy
        }
        refreshDuplicates()
    }

    func toggleIncluded(_ key: Int) {
        setItem(key) { item in
            if item.saved { return item }
            var copy = item
            copy.included.toggle()
            return copy
        }
    }

    /// 중복 안내를 봤으니 이번에는 그대로 저장한다.
    func allowDuplicate(_ key: Int) {
        setItem(key) { item in
            var copy = item
            copy.duplicateAllowed = true
            return copy
        }
    }

    func removeItem(_ key: Int) {
        items.removeAll { $0.key == key }
        refreshDuplicates()
        if items.isEmpty {
            backStack.removeAll()
            forwardStack.removeAll()
            page = .home
        }
    }

    // ---------------------------------------------------------------- 저장

    func saveAll() {
        saveItems(items.filter { $0.included && $0.saveable })
    }

    func saveOne(_ key: Int) {
        guard let target = items.first(where: { $0.key == key }) else { return }
        if target.included && target.saveable {
            saveItems([target])
        }
    }

    private func saveItems(_ targets: [DraftItem]) {
        if busy || targets.isEmpty { return }
        if !canSave { return }

        busy = true
        Task {
            let keys = targets.map { $0.key }
            for key in keys {
                setItem(key) { item in
                    var copy = item
                    copy.save = .saving
                    return copy
                }
            }

            let now = Date()
            let nowMillis = Int64(now.timeIntervalSince1970 * 1000)
            var id = store.nextId()
            let newEntries: [Entry] = targets.map { item in
                let fields = item.draft.toFields()
                let entry = Entry(
                    id: id,
                    date: fields.date,
                    item: fields.item,
                    description: fields.description,
                    vendor: fields.vendor,
                    amount: fields.amount,
                    savedAt: nowMillis,
                    photoHash: item.photoHash
                )
                id += 1
                return entry
            }

            let all = store.append(newEntries)
            progress = "엑셀 파일을 여는 중"
            var saved: SavedFile? = nil
            var saveErrorMessage: String? = nil
            let name = employeeName
            do {
                saved = try await Task.detached(priority: .userInitiated) {
                    try XlsxReport.write(entries: all, employee: name, savedAt: now)
                }.value
                outputFile = saved
                settings.lastFilePath = saved?.path
            } catch {
                saveErrorMessage = "엑셀 파일을 만들지 못했다: \(error.localizedDescription)"
            }
            progress = nil
            busy = false
            refreshDuplicates()

            summary = SaveSummary(
                savedCount: targets.count,
                failedCount: saved == nil ? 1 : 0,
                fileName: saved?.name,
                filePath: saved?.path,
                writtenDate: ReceiptFormat.writtenDate(now),
                period: ReceiptFormat.periodText(entries: all, today: now),
                totalCount: all.count,
                totalAmount: all.reduce(0) { $0 + $1.amount },
                messages: saveErrorMessage.map { [$0] } ?? []
            )
            moveTo(Spot(tab: .scan, page: .result))
        }
    }

    /// 이미 저장된 내역 전체로 Documents 폴더의 엑셀을 다시 만든다.
    /// 같은 이름이면 덮어쓰고, 날짜가 다른 옛 파일은 지운다.
    func exportAll() {
        if busy || isCreatingExcel || analyzing != nil { return }
        if entries.isEmpty {
            showMessage("먼저 저장한 내역이 있어야 엑셀을 만들 수 있습니다.")
            return
        }
        if !canSave {
            showMessage("먼저 내역조회에서 내 이름을 넣으세요. 이름으로 파일을 만듭니다.")
            return
        }

        busy = true
        isCreatingExcel = true
        progress = "Documents 폴더에 엑셀 파일을 쓰는 중"
        Task {
            let all = entries
            let now = Date()
            let name = employeeName
            var saved: SavedFile? = nil
            var errorText: String? = nil
            do {
                saved = try await Task.detached(priority: .userInitiated) {
                    try XlsxReport.write(entries: all, employee: name, savedAt: now)
                }.value
                outputFile = saved
                settings.lastFilePath = saved?.path
            } catch {
                errorText = "엑셀 파일을 만들지 못했다: \(error.localizedDescription)"
            }
            let doneAt = Date()
            let timeLabel = Self.exportTimeLabel(doneAt)
            progress = nil
            busy = false
            isCreatingExcel = false

            if let saved {
                lastExcelExport = ExcelExportResult(
                    success: true,
                    message: "엑셀 파일이 생성되었습니다.",
                    timeLabel: timeLabel,
                    path: saved.path
                )
                showMessage("엑셀 파일이 생성되었습니다.\n\(saved.path)")
            } else {
                let failureMessage = errorText ?? "엑셀 파일을 만들지 못했다."
                lastExcelExport = ExcelExportResult(
                    success: false,
                    message: failureMessage,
                    timeLabel: timeLabel
                )
                showMessage(failureMessage)
            }

            summary = SaveSummary(
                savedCount: saved == nil ? 0 : all.count,
                failedCount: saved == nil ? 1 : 0,
                fileName: saved?.name,
                filePath: saved?.path,
                writtenDate: ReceiptFormat.writtenDate(now),
                period: ReceiptFormat.periodText(entries: all, today: now),
                totalCount: all.count,
                totalAmount: all.reduce(0) { $0 + $1.amount },
                messages: errorText.map { [$0] } ?? []
            )
        }
    }

    /// 엑셀 생성 완료 시각을 `yyyy-MM-dd HH:mm` 로 적는다.
    private static func exportTimeLabel(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "ko_KR")
        formatter.dateFormat = "yyyy-MM-dd HH:mm"
        return formatter.string(from: date)
    }

    /// 최신 엑셀 파일을 만든 뒤 공유 창을 연다.
    /// 카카오톡·문자·메일·드라이브 같은 기기의 공유 앱 목록이 뜬다.
    func shareOutput() {
        if busy || analyzing != nil { return }
        if entries.isEmpty {
            showMessage("먼저 저장한 내역이 있어야 공유할 수 있습니다.")
            return
        }
        if !canSave {
            showMessage("먼저 내역조회에서 내 이름을 넣으세요. 이름으로 파일을 만듭니다.")
            return
        }

        busy = true
        progress = "공유할 엑셀 파일을 준비하는 중"
        Task {
            let all = entries
            let name = employeeName
            let now = Date()
            var url: URL? = nil
            var errorText: String? = nil
            do {
                url = try await Task.detached(priority: .userInitiated) {
                    try XlsxReport.shareURL(entries: all, employee: name, savedAt: now)
                }.value
                if url == nil {
                    errorText = "공유할 파일을 만들지 못했다."
                }
            } catch {
                errorText = "공유할 파일을 만들지 못했다: \(error.localizedDescription)"
            }
            if url != nil {
                outputFile = await Task.detached(priority: .utility) {
                    XlsxReport.findSaved(employee: name)
                }.value
            }
            progress = nil
            busy = false

            guard let shareUrl = url else {
                showMessage(errorText ?? "공유할 파일을 만들지 못했다.")
                return
            }
            let subject = ReceiptFormat.fileName(employee: name, date: now)
            SystemActions.share(items: [shareUrl], subject: subject)
        }
    }

    // ---------------------------------------------------------------- 엑셀 열기 · 출력

    /// Documents 폴더에 저장한 엑셀을 다른 앱에서 연다. 없으면 안내한다.
    func openOutput() {
        if busy { return }
        let name = employeeName
        Task {
            let url = await Task.detached(priority: .userInitiated) {
                XlsxReport.openURL(employee: name)
            }.value
            guard let url else {
                showMessage(name.trimmingCharacters(in: .whitespaces).isEmpty
                    ? "먼저 내 이름을 넣으세요. 이름으로 파일을 찾습니다."
                    : "아직 저장한 엑셀 파일이 없습니다. 먼저 저장하세요.")
                return
            }
            if !SystemActions.openDocument(url: url) {
                showMessage("엑셀 파일을 열지 못했습니다. 파일 앱에서 열어 주세요.")
            }
        }
    }

    /// 기존 엑셀 양식 구조와 데이터로 인쇄 화면을 연다.
    func printOutput() {
        if busy || analyzing != nil { return }
        if entries.isEmpty {
            showMessage("먼저 저장한 내역이 있어야 출력할 수 있습니다.")
            return
        }
        if !canSave {
            showMessage("먼저 내역조회에서 내 이름을 넣으세요. 이름으로 파일을 만듭니다.")
            return
        }
        let html = PrintReport.html(entries: entries, employee: employeeName, date: Date())
        SystemActions.printHtml(html, jobName: nextFileName.replacingOccurrences(of: ".xlsx", with: ""))
    }

    /// 화면 아래 안내를 띄운다. 잠시 뒤 저절로 사라진다.
    func showMessage(_ text: String) {
        message = text
        messageTask?.cancel()
        messageTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 3_200_000_000)
            guard let self, !Task.isCancelled else { return }
            self.message = nil
        }
    }

    /// 안내를 닫는다.
    func clearMessage() {
        messageTask?.cancel()
        message = nil
    }

    func cameraUnavailable() {
        showMessage("카메라를 열 수 없습니다.")
    }

    // ---------------------------------------------------------------- 중복 확인

    /// 카드의 날짜·지출처명·금액이 이미 저장된 내역이나 다른 카드와 같으면 안내를 붙인다.
    /// 저장은 막되, "그래도 저장" 을 누르면 풀린다.
    private func refreshDuplicates() {
        if items.isEmpty { return }
        let savedKeys = Set(entries.compactMap { $0.contentKey() })
        var seenInBatch = Set<String>()

        items = items.map { item in
            if item.saved { return item }
            let fields = item.draft.toFields()
            if !fields.valid {
                var copy = item
                copy.duplicate = nil
                return copy
            }

            let key = "\(ReceiptFormat.normalizeDate(fields.date))|" +
                "\(fields.vendor.trimmingCharacters(in: .whitespaces).lowercased())|\(fields.amount)"
            let message: String?
            if savedKeys.contains(key) {
                message = "이미 저장된 내역과 같습니다. 같은 내용입니다. 다시 확인하세요."
            } else if !seenInBatch.insert(key).inserted {
                message = "이번에 넣은 다른 사진과 내용이 같습니다. 다시 확인하세요."
            } else {
                message = nil
            }
            var copy = item
            copy.duplicate = message
            return copy
        }
    }

    // ---------------------------------------------------------------- 내부

    private func nextKey() -> Int {
        keySeed += 1
        return keySeed
    }

    private func setItem(_ key: Int, _ change: (DraftItem) -> DraftItem) {
        items = items.map { item in
            if item.key == key { return change(item) }
            return item
        }
    }

    private static func decodePreview(_ data: Data) -> UIImage? {
        guard let image = UIImage(data: data) else { return nil }
        let longest = max(image.size.width, image.size.height)
        let limit: CGFloat = 720
        if longest <= limit { return image }
        let ratio = limit / longest
        let size = CGSize(width: image.size.width * ratio, height: image.size.height * ratio)
        return image.preparingThumbnail(of: size) ?? image
    }
}
