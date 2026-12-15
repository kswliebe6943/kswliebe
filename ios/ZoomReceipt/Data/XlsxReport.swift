import Foundation
import ZIPFoundation

/// `지출결의서_YYMMDD_[직원명].xlsx` 를 만든다.
///
/// 회사 양식(`지출결의서_260209.xls`)의 구조를 그대로 쓴다.
/// 양식은 `form_template.xlsx` 에 있다. (원본 .xls 를 Excel 로 .xlsx 로 바꾼 것)
/// 글꼴·테두리·숫자 서식·인쇄 설정은 양식 파일 것을 그대로 쓰고,
/// 시트(sheet1.xml)만 내역에 맞춰 새로 그려 넣는다.
///
/// 양식 구조
///  - 1면 A~I: 제목, 결재란, 일금, 작성일, 지출내역, 예수금, 내역 표(10~33행), 1면 합계, 회사명
///  - 2면 K~S: 내역 표(5~33행)와 2면 합계  (인쇄 2장)
///  - 3면 U~AC: 내역 표(5~33행)와 3면 합계 (인쇄 3장)
///  - G3 = 1·2·3면 합계, A3 = 한글 일금
enum XlsxReport {

    private static let templateAsset = "form_template"
    private static let sheetPart = "xl/worksheets/sheet1.xml"
    private static let stylesPart = "xl/styles.xml"
    private static let workbookPart = "xl/workbook.xml"
    private static let workbookRels = "xl/_rels/workbook.xml.rels"
    private static let contentTypes = "[Content_Types].xml"
    private static let calcChain = "xl/calcChain.xml"

    /// 시트 탭 이름 (양식의 `예시안` 을 바꾼다)
    private static let sheetName = "지출결의서"

    private static let prefix = "지출결의서_"
    static let xlsxMime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private static let folderDisplay = "내 iPhone"

    // 내역이 놓이는 행. 1면은 10~33행, 2면과 3면은 5~33행.
    private static let rowFirst1 = 10
    private static let rows1 = 24
    private static let rowFirst2 = 5
    private static let rowsSide = 29

    // 양식 파일의 셀 서식 번호 (styles.xml 의 cellXfs 순번)
    private static let sTitle = 12
    private static let sApproval = 2
    private static let sLabel = 3
    private static let sLabelBox = 28
    private static let sWriter = 29
    private static let sPeriod = 30
    private static let sAddress = 30
    private static let sAccount = 32
    private static let sHead = 6
    private static let sHeadBlank = 7
    private static let sText = 18
    private static let sSumLabel = 24
    private static let sFooter = 46
    private static let sApprovalTitle = 10
    private static let sTitleLine = 13
    private static let sTitleTop = 15
    private static let sTitleMid = 16
    private static let sTitleEnd = 17
    private static let sBoldBox = 31
    private static let sFaint = 11

    /// 합계·금액 칸에 쓸 서식. 양식 styles.xml 에 하나 더한다.
    private static let numberFormatXF =
        "<xf numFmtId=\"3\" fontId=\"4\" fillId=\"0\" borderId=\"1\" xfId=\"0\" " +
        "applyNumberFormat=\"1\" applyFont=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" +
        "<alignment horizontal=\"center\" vertical=\"center\"/></xf>"

    enum XlsxError: LocalizedError {
        case message(String)
        var errorDescription: String? {
            switch self {
            case .message(let text): return text
            }
        }
    }

    // ---------------------------------------------------------------- 공개 함수

    /// 화면에 보여줄 저장 위치. 앱의 Documents 폴더는 파일 앱에 보인다.
    static func displayPath(name: String) -> String {
        "\(folderDisplay)/\(name)"
    }

    /// 누적 내역 전체를 양식에 담아 Documents 폴더에 쓴다.
    /// 같은 이름의 파일이 있으면 덮어쓴다. 날짜가 다른 옛 파일은 지운다.
    static func write(entries: [Entry], employee: String, savedAt: Date = Date()) throws -> SavedFile {
        let name = ReceiptFormat.fileName(employee: employee, date: savedAt)
        let bytes = try buildBook(entries: entries, employee: employee, savedAt: savedAt)
        try save(name: name, bytes: bytes)
        deleteOtherFiles(employee: employee, keep: name)
        return SavedFile(name: name, path: displayPath(name: name))
    }

    /// 이미 있는 파일을 **같은 이름으로 다시 만든다.**
    /// 파일 이름에 든 날짜(YYMMDD)는 그대로 두고 내용만 현재 양식으로 바꾼다.
    static func refresh(entries: [Entry], saved: SavedFile, employee: String) -> SavedFile? {
        if entries.isEmpty { return nil }
        guard let date = dateOfName(saved.name) else { return nil }
        guard let bytes = try? buildBook(entries: entries, employee: employee, savedAt: date) else { return nil }
        do {
            try save(name: saved.name, bytes: bytes)
        } catch {
            return nil
        }
        return saved
    }

    /// 파일 이름 `지출결의서_YYMMDD_이름.xlsx` 에서 날짜를 읽는다.
    private static func dateOfName(_ name: String) -> Date? {
        let stripped = name.hasPrefix(prefix) ? String(name.dropFirst(prefix.count)) : name
        let digits = String(stripped.prefix(6))
        if digits.count != 6 || !digits.allSatisfy({ $0.isNumber }) { return nil }
        let year = Int(digits.prefix(2)) ?? 0
        let month = Int(digits.dropFirst(2).prefix(2)) ?? 0
        let day = Int(digits.dropFirst(4).prefix(2)) ?? 0
        var comps = DateComponents()
        comps.year = 2000 + year
        comps.month = month
        comps.day = day
        guard let date = Calendar.current.date(from: comps) else { return nil }
        let check = ReceiptFormat.ymd(date)
        if check.year != 2000 + year || check.month != month || check.day != day { return nil }
        return date
    }

    /// Documents 폴더에 있는 그 직원의 지출결의서. 없으면 nil.
    static func findSaved(employee: String) -> SavedFile? {
        guard let name = fileNames(employee: employee).sorted().last else { return nil }
        return SavedFile(name: name, path: displayPath(name: name))
    }

    /// 최신 내역으로 파일을 다시 만들어 Documents 에 쓰고, 공유용 URL 을 준다.
    static func shareURL(entries: [Entry], employee: String, savedAt: Date = Date()) throws -> URL? {
        if entries.isEmpty || employee.trimmingCharacters(in: .whitespaces).isEmpty { return nil }
        let name = ReceiptFormat.fileName(employee: employee, date: savedAt)
        let bytes = try buildBook(entries: entries, employee: employee, savedAt: savedAt)
        try save(name: name, bytes: bytes)
        deleteOtherFiles(employee: employee, keep: name)
        let dir = try documentsDirectory()
        return dir.appendingPathComponent(name)
    }

    /// 저장된 지출결의서의 URL. 파일이 없으면 nil.
    static func openURL(employee: String) -> URL? {
        if employee.trimmingCharacters(in: .whitespaces).isEmpty { return nil }
        guard let name = fileNames(employee: employee).sorted().last else { return nil }
        let url = documentsDirectory().appendingPathComponent(name)
        return FileManager.default.fileExists(atPath: url.path) ? url : nil
    }

    // ---------------------------------------------------------------- 파일 만들기

    private static func buildBook(entries: [Entry], employee: String, savedAt: Date) throws -> Data {
        let layout = Layout(entries: entries)
        guard let templateURL = Bundle.main.url(forResource: templateAsset, withExtension: "xlsx") else {
            throw XlsxError.message("양식 파일(form_template.xlsx)을 찾을 수 없다.")
        }
        let archive = try Archive(url: templateURL, accessMode: .read)

        var parts: [String: Data] = [:]
        var order: [String] = []
        for entry in archive {
            guard entry.type == .file else { continue }
            let path = entry.path
            var data = Data()
            _ = try archive.extract(entry) { chunk in
                data.append(chunk)
            }
            parts[path] = data
            order.append(path)
        }

        guard let stylesData = parts[stylesPart],
              let styles = String(data: stylesData, encoding: .utf8) else {
            throw XlsxError.message("양식 파일에 styles.xml 이 없다.")
        }
        let amountStyle = try addNumberFormat(styles: styles) { patched in
            parts[stylesPart] = patched
        }

        if let wb = parts[workbookPart] {
            parts[workbookPart] = patchWorkbook(data: wb, footerRow: layout.footerRow)
        }
        if let rels = parts[workbookRels] {
            parts[workbookRels] = removeCalcChainRef(data: rels)
        }
        if let types = parts[contentTypes] {
            parts[contentTypes] = removeCalcChainType(data: types)
        }
        parts.removeValue(forKey: calcChain)
        parts[sheetPart] = Data(sheet(layout: layout, employee: employee, savedAt: savedAt, amountStyle: amountStyle).utf8)
        if !order.contains(sheetPart) { order.append(sheetPart) }

        let outURL = FileManager.default.temporaryDirectory
            .appendingPathComponent("report-\(UUID().uuidString).xlsx")
        try? FileManager.default.removeItem(at: outURL)
        let outArchive = try Archive(url: outURL, accessMode: .create)
        for path in order where path != calcChain {
            guard let data = parts[path] else { continue }
            try outArchive.addEntry(
                with: path,
                type: .file,
                uncompressedSize: Int64(data.count),
                provider: { position, size in
                    let start = Int(position)
                    let end = min(start + size, data.count)
                    return data.subdata(in: start..<end)
                }
            )
        }
        let result = try Data(contentsOf: outURL)
        try? FileManager.default.removeItem(at: outURL)
        return result
    }

    /// 금액 서식(`#,##0`) 칸을 양식 서식 목록에 하나 더한다. 그 번호를 돌려준다.
    private static func addNumberFormat(styles: String, save: (Data) -> Void) throws -> Int {
        let pattern = "<cellXfs count=\"(\\d+)\">"
        guard let regex = try? NSRegularExpression(pattern: pattern) else {
            throw XlsxError.message("양식의 셀 서식 목록을 읽을 수 없다.")
        }
        let ns = styles as NSString
        guard let match = regex.firstMatch(in: styles, range: NSRange(location: 0, length: ns.length)),
              match.numberOfRanges > 1,
              let count = Int(ns.substring(with: match.range(at: 1))) else {
            throw XlsxError.message("양식의 셀 서식 목록을 읽을 수 없다.")
        }
        let patched = styles
            .replacingOccurrences(of: "<cellXfs count=\"\(count)\">", with: "<cellXfs count=\"\(count + 1)\">")
            .replacingOccurrences(of: "</cellXfs>", with: numberFormatXF + "</cellXfs>")
        save(Data(patched.utf8))
        return count
    }

    /// 인쇄 영역과 시트 이름을 우리 파일에 맞춘다. (양식은 인쇄 3장이다)
    private static func patchWorkbook(data: Data, footerRow: Int) -> Data {
        let printArea = "'\(sheetName)'!$A$1:$I$\(footerRow)," +
            "'\(sheetName)'!$K$3:$S$35," +
            "'\(sheetName)'!$U$3:$AC$35"
        var xml = String(decoding: data, as: UTF8.self)
        xml = xml.replacingOccurrences(of: "name=\"예시안\"", with: "name=\"\(sheetName)\"")
        if let openRange = xml.range(of: "<definedName name=\"_xlnm.Print_Area\""),
           let closeRange = xml.range(of: "</definedName>", range: openRange.upperBound..<xml.endIndex),
           let tagEnd = xml.range(of: ">", range: openRange.upperBound..<closeRange.lowerBound) {
            xml = String(xml[..<tagEnd.upperBound]) + printArea + String(xml[closeRange.lowerBound...])
        }
        return Data(xml.utf8)
    }

    /// 계산 사슬은 새 시트와 맞지 않으므로 뺀다.
    private static func removeCalcChainRef(data: Data) -> Data {
        let text = String(decoding: data, as: UTF8.self)
        let cleaned = replaceRegex(text, pattern: "<Relationship[^>]*calcChain\\.xml\"/>", with: "")
        return Data(cleaned.utf8)
    }

    private static func removeCalcChainType(data: Data) -> Data {
        let text = String(decoding: data, as: UTF8.self)
        let cleaned = replaceRegex(text, pattern: "<Override[^>]*calcChain\\.xml\"/>", with: "")
        return Data(cleaned.utf8)
    }

    private static func replaceRegex(_ text: String, pattern: String, with replacement: String) -> String {
        guard let regex = try? NSRegularExpression(pattern: pattern) else { return text }
        let range = NSRange(location: 0, length: (text as NSString).length)
        return regex.stringByReplacingMatches(in: text, range: range, withTemplate: replacement)
    }

    // ---------------------------------------------------------------- 시트

    private final class Layout {
        let first: [Entry]
        let second: [Entry]
        let third: [Entry]
        let firstRows: Int
        let sumRow: Int
        let footerRow: Int

        init(entries: [Entry]) {
            // 82건(24+29+29)까지는 양식 그대로. 넘으면 1면을 아래로 늘린다.
            let firstRows = max(XlsxReport.rows1, entries.count - XlsxReport.rowsSide * 2)
            self.firstRows = firstRows
            first = Array(entries.prefix(firstRows))
            second = Array(entries.dropFirst(firstRows).prefix(XlsxReport.rowsSide))
            third = Array(entries.dropFirst(firstRows + XlsxReport.rowsSide).prefix(XlsxReport.rowsSide))
            sumRow = XlsxReport.rowFirst1 + firstRows
            footerRow = sumRow + 1
        }

        var all: [Entry] { first + second + third }
    }

    /// 2면·3면의 열 위치. 두 면은 모양이 같고 옆으로만 옮겨져 있다.
    private struct Side {
        let text: String
        let textMids: [String]
        let extra: String
        let vendor: String
        let vendorEnd: String
        let amount: String
        let amountEnd: String
        let last: String
        let sumLabel: String

        static let second = Side(
            text: "K",
            textMids: ["L", "M", "N"],
            extra: "O",
            vendor: "P",
            vendorEnd: "Q",
            amount: "R",
            amountEnd: "S",
            last: "S",
            sumLabel: "2면 합계"
        )
        static let third = Side(
            text: "U",
            textMids: ["V", "W", "X"],
            extra: "Y",
            vendor: "Z",
            vendorEnd: "AA",
            amount: "AB",
            amountEnd: "AC",
            last: "AC",
            sumLabel: "3면 합계"
        )
    }

    private static func sheet(layout: Layout, employee: String, savedAt: Date, amountStyle: Int) -> String {
        let total = layout.all.reduce(0) { $0 + $1.amount }
        let firstTotal = layout.first.reduce(0) { $0 + $1.amount }
        let secondTotal = layout.second.reduce(0) { $0 + $1.amount }
        let thirdTotal = layout.third.reduce(0) { $0 + $1.amount }

        var cells = ""
        var merges: [String] = [
            "A1:E2", "F1:F2", "A3:F3", "G3:I3", "B4:E4", "G4:I4", "B5:I5", "B6:E6",
            "G6:I6", "C7:D7", "G7:I7", "A8:I8", "A9:E9", "F9:G9", "H9:I9",
            "K3:S3", "K4:O4", "P4:Q4", "R4:S4", "K35:S35",
            "U3:AC3", "U4:Y4", "Z4:AA4", "AB4:AC4", "U35:AC35",
        ]
        for r in rowFirst1..<layout.sumRow {
            merges += ["A\(r):E\(r)", "F\(r):G\(r)", "H\(r):I\(r)"]
        }
        merges += [
            "A\(layout.sumRow):E\(layout.sumRow)",
            "F\(layout.sumRow):G\(layout.sumRow)",
            "H\(layout.sumRow):I\(layout.sumRow)",
            "A\(layout.footerRow):I\(layout.footerRow)",
        ]
        for r in rowFirst2...33 {
            merges += ["K\(r):O\(r)", "P\(r):Q\(r)", "R\(r):S\(r)", "U\(r):Y\(r)", "Z\(r):AA\(r)", "AB\(r):AC\(r)"]
        }
        merges += ["K34:O34", "P34:Q34", "R34:S34", "U34:Y34", "Z34:AA34", "AB34:AC34"]

        for r in 1...layout.footerRow {
            var row = ""
            firstPage(
                row: &row, r: r, layout: layout, employee: employee,
                savedAt: savedAt, firstTotal: firstTotal, total: total, amountStyle: amountStyle
            )
            sidePage(row: &row, r: r, entries: layout.second, side: .second, sum: secondTotal, amountStyle: amountStyle)
            sidePage(row: &row, r: r, entries: layout.third, side: .third, sum: thirdTotal, amountStyle: amountStyle)
            if row.isEmpty { continue }
            let height: String
            switch r {
            case 1: height = "21"
            case 2: height = "45.75"
            default: height = "23.25"
            }
            cells += "<row r=\"\(r)\" ht=\"\(height)\" customHeight=\"1\">"
            cells += row
            cells += "</row>"
        }

        var sb = ""
        sb += "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
        sb += "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
        sb += " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
        sb += "<sheetPr><pageSetUpPr fitToPage=\"1\"/></sheetPr>"
        sb += "<dimension ref=\"A1:AC\(layout.footerRow)\"/>"
        sb += "<sheetViews><sheetView tabSelected=\"1\" workbookViewId=\"0\"/></sheetViews>"
        sb += "<sheetFormatPr defaultRowHeight=\"13.5\"/>"
        sb += cols
        sb += "<sheetData>"
        sb += cells
        sb += "</sheetData>"
        sb += "<mergeCells count=\"\(merges.count)\">"
        for merge in merges { sb += "<mergeCell ref=\"\(merge)\"/>" }
        sb += "</mergeCells>"
        sb += "<phoneticPr fontId=\"2\" type=\"noConversion\"/>"
        sb += "<printOptions horizontalCentered=\"1\"/>"
        sb += "<pageMargins left=\"0.07874015748031496\" right=\"0.07874015748031496\""
        sb += " top=\"0.7480314960629921\" bottom=\"0.7480314960629921\""
        sb += " header=\"0.3149606299212598\" footer=\"0.3149606299212598\"/>"
        sb += "<pageSetup paperSize=\"9\" scale=\"87\" orientation=\"portrait\" r:id=\"rId1\"/>"
        sb += "<headerFooter alignWithMargins=\"0\"/>"
        sb += "<rowBreaks count=\"1\" manualBreakCount=\"1\"><brk id=\"20\" max=\"16383\" man=\"1\"/></rowBreaks>"
        sb += "<colBreaks count=\"2\" manualBreakCount=\"2\">"
        sb += "<brk id=\"10\" max=\"1048575\" man=\"1\"/><brk id=\"19\" max=\"1048575\" man=\"1\"/></colBreaks>"
        sb += "</worksheet>"
        return sb
    }

    /// 1면 (A~I)
    private static func firstPage(
        row: inout String,
        r: Int,
        layout: Layout,
        employee: String,
        savedAt: Date,
        firstTotal: Int,
        total: Int,
        amountStyle: Int
    ) {
        let period = ReceiptFormat.periodText(entries: layout.all, today: savedAt)
        if r == 1 {
            row += text("A1", sTitle, "지   출   결   의   서")
            row += blanks(["B", "C", "D", "E"], r, sTitleLine)
            row += text("F1", sApprovalTitle, "결\n\n재")
            row += text("G1", sLabel, "작  성")
            row += text("H1", sLabel, "검  토")
            row += text("I1", sLabel, "승   인")
        } else if r == 2 {
            row += blank("A2", sTitleTop)
            row += blanks(["B", "C", "D"], r, sTitleMid)
            row += blank("E2", sTitleEnd)
            row += blank("F2", sFaint)
            row += blanks(["G", "H", "I"], r, sApproval)
        } else if r == 3 {
            row += text("A3", sHead, "일 금   :   \(ReceiptFormat.koreanAmount(total))")
            row += blanks(["B", "C", "D", "E", "F"], r, sHeadBlank)
            row += numFormula("G3", amountStyle, "SUM(H\(layout.sumRow),R34,AB34)", total)
            row += blank("H3", amountStyle)
            row += blank("I3", amountStyle)
        } else if r == 4 {
            row += text("A4", sLabel, "작 성 일")
            row += text("B4", sLabelBox, formDate(savedAt))
            row += blanks(["C", "D", "E"], r, sLabelBox)
            row += text("F4", sLabel, "작 성 인")
            row += text("G4", sWriter, "\(employee)                (서 명)")
            row += blanks(["H", "I"], r, sWriter)
        } else if r == 5 {
            row += text("A5", sLabel, "지출내역")
            row += text("B5", sPeriod, period)
            row += blanks(["C", "D", "E", "F", "G", "H", "I"], r, sPeriod)
        } else if r == 6 {
            row += text("A6", sLabel, "지 출 일")
            row += blanks(["B", "C", "D", "E"], r, sBoldBox)
            row += text("F6", sLabel, "주 의 사 항")
            row += blanks(["G", "H", "I"], r, sAddress)
        } else if r == 7 {
            row += text("A7", sLabel, "예 금 주")
            row += text("B7", sLabel, "김경태")
            row += text("C7", sLabelBox, "은행명")
            row += blank("D7", sLabelBox)
            row += text("E7", sLabel, "기업은행")
            row += text("F7", sLabel, "계 좌 번 호")
            row += text("G7", sAccount, "01062126943")
            row += blanks(["H", "I"], r, sAccount)
        } else if r == 8 {
            row += text("A8", sHead, "지 출 상 세 내 역")
            row += blanks(["B", "C", "D", "E", "F", "G", "H", "I"], r, sHead)
        } else if r == 9 {
            row += text("A9", sLabelBox, "품 목 및 적 요")
            row += blanks(["B", "C", "D", "E"], r, sLabelBox)
            row += text("F9", sLabelBox, "지 출 처 명")
            row += blank("G9", sLabelBox)
            row += text("H9", sLabelBox, "금   액")
            row += blank("I9", sLabelBox)
        } else if r >= rowFirst1 && r < layout.sumRow {
            let entry = layout.first[safe: r - rowFirst1]
            row += text("A\(r)", sText, entry.map { ReceiptFormat.combinedText($0.toFields()) })
            row += blanks(["B", "C", "D", "E"], r, sText)
            row += text("F\(r)", sText, entry?.vendor)
            row += blank("G\(r)", sText)
            row += amountCell("H\(r)", amountStyle, entry?.amount)
            row += blank("I\(r)", amountStyle)
        } else if r == layout.sumRow {
            row += blanks(["A", "B", "C", "D", "E"], r, sSumLabel)
            row += text("F\(r)", sSumLabel, "1면 합계")
            row += blank("G\(r)", sSumLabel)
            row += numFormula("H\(r)", amountStyle, "SUM(H\(rowFirst1):I\(r - 1))", firstTotal)
            row += blank("I\(r)", amountStyle)
        } else if r == layout.footerRow {
            row += text("A\(r)", sFooter, "ZOOMTECH CO.,LTD.")
            row += blanks(["B", "C", "D", "E", "F", "G", "H", "I"], r, sFooter)
        }
    }

    /// 2면·3면 (내역 표만 있는 이어지는 장)
    private static func sidePage(
        row: inout String,
        r: Int,
        entries: [Entry],
        side: Side,
        sum: Int,
        amountStyle: Int
    ) {
        let tail = side.textMids + [side.extra, side.vendor, side.vendorEnd, side.amount, side.amountEnd]
        if r == 3 {
            row += text("\(side.text)\(r)", sHead, "지 출 상 세 내 역")
            row += blanks(tail, r, sHead)
        } else if r == 4 {
            row += text("\(side.text)\(r)", sHead, "품 목 및 적 요")
            row += blanks(side.textMids + [side.extra], r, sHead)
            row += text("\(side.vendor)\(r)", sHead, "지 출 처 명")
            row += blank("\(side.vendorEnd)\(r)", sHead)
            row += text("\(side.amount)\(r)", sHead, "금   액")
            row += blank("\(side.amountEnd)\(r)", sHead)
        } else if r >= rowFirst2 && r <= 33 {
            let entry = entries[safe: r - rowFirst2]
            row += text("\(side.text)\(r)", sText, entry.map { ReceiptFormat.combinedText($0.toFields()) })
            row += blanks(side.textMids + [side.extra], r, sText)
            row += text("\(side.vendor)\(r)", sText, entry?.vendor)
            row += blank("\(side.vendorEnd)\(r)", sText)
            row += amountCell("\(side.amount)\(r)", amountStyle, entry?.amount)
            row += blank("\(side.amountEnd)\(r)", amountStyle)
        } else if r == 34 {
            row += blanks([side.text] + side.textMids + [side.extra], r, sSumLabel)
            row += text("\(side.vendor)\(r)", sSumLabel, side.sumLabel)
            row += blank("\(side.vendorEnd)\(r)", sSumLabel)
            row += numFormula(
                "\(side.amount)\(r)",
                amountStyle,
                "SUM(\(side.amount)\(rowFirst2):\(side.amountEnd)33)",
                sum
            )
            row += blank("\(side.amountEnd)\(r)", amountStyle)
        } else if r == 35 {
            row += text("\(side.text)\(r)", sFooter, "ZOOMTECH CO.,LTD.")
            row += blanks(tail, r, sFooter)
        }
    }

    private static func blanks(_ columns: [String], _ r: Int, _ style: Int) -> String {
        columns.map { blank("\($0)\(r)", style) }.joined()
    }

    // ---------------------------------------------------------------- XML 조각

    private static func text(_ ref: String, _ style: Int, _ value: String?) -> String {
        guard let value, !value.isEmpty else {
            return "<c r=\"\(ref)\" s=\"\(style)\"/>"
        }
        return "<c r=\"\(ref)\" s=\"\(style)\" t=\"inlineStr\"><is><t xml:space=\"preserve\">" +
            escape(value) + "</t></is></c>"
    }

    private static func blank(_ ref: String, _ style: Int) -> String {
        "<c r=\"\(ref)\" s=\"\(style)\"/>"
    }

    private static func amountCell(_ ref: String, _ style: Int, _ amount: Int?) -> String {
        if let amount {
            return "<c r=\"\(ref)\" s=\"\(style)\"><v>\(amount)</v></c>"
        }
        return blank(ref, style)
    }

    private static func numFormula(_ ref: String, _ style: Int, _ formula: String, _ cached: Int) -> String {
        "<c r=\"\(ref)\" s=\"\(style)\"><f>\(escape(formula))</f><v>\(cached)</v></c>"
    }

    private static func escape(_ value: String) -> String {
        value
            .replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
            .replacingOccurrences(of: "\"", with: "&quot;")
            .replacingOccurrences(of: "\n", with: "&#10;")
    }

    /// 양식의 작성일 칸 모양: `2026년     12월     14일`
    private static func formDate(_ date: Date) -> String {
        let d = ReceiptFormat.ymd(date)
        return String(format: "%d년     %02d월     %02d일", d.year, d.month, d.day)
    }

    // ---------------------------------------------------------------- 양식 열 너비

    private static let cols =
        "<cols><col min=\"1\" max=\"1\" width=\"8.88671875\" style=\"1\"/>" +
        "<col min=\"2\" max=\"2\" width=\"13.88671875\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"3\" max=\"3\" width=\"3.88671875\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"4\" max=\"4\" width=\"3.109375\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"5\" max=\"5\" width=\"25.109375\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"6\" max=\"6\" width=\"13.5546875\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"7\" max=\"9\" width=\"10.77734375\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"10\" max=\"14\" width=\"8.88671875\" style=\"1\"/>" +
        "<col min=\"15\" max=\"15\" width=\"13.5546875\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"16\" max=\"16\" width=\"8.88671875\" style=\"1\"/>" +
        "<col min=\"17\" max=\"17\" width=\"15.88671875\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"18\" max=\"18\" width=\"8.88671875\" style=\"1\"/>" +
        "<col min=\"19\" max=\"19\" width=\"11.21875\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"20\" max=\"24\" width=\"8.88671875\" style=\"1\"/>" +
        "<col min=\"25\" max=\"25\" width=\"9.6640625\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"26\" max=\"26\" width=\"8.88671875\" style=\"1\"/>" +
        "<col min=\"27\" max=\"27\" width=\"16.6640625\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"28\" max=\"28\" width=\"8.88671875\" style=\"1\"/>" +
        "<col min=\"29\" max=\"29\" width=\"11.88671875\" style=\"1\" customWidth=\"1\"/>" +
        "<col min=\"30\" max=\"16384\" width=\"8.88671875\" style=\"1\"/></cols>"

    // ---------------------------------------------------------------- 파일 저장

    private static func documentsDirectory() -> URL {
        let url = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }

    private static func save(name: String, bytes: Data) throws {
        let dir = documentsDirectory()
        let target = dir.appendingPathComponent(name)
        try bytes.write(to: target, options: .atomic)
    }

    /// 같은 직원의 날짜가 다른 옛 파일을 지운다. 새 파일이 전체 내역을 갖고 있다.
    private static func deleteOtherFiles(employee: String, keep: String) {
        let suffix = suffixOf(employee)
        let dir = documentsDirectory()
        let files = (try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)) ?? []
        for url in files {
            let name = url.lastPathComponent
            if name != keep && name.hasPrefix(prefix) && name.hasSuffix(suffix) {
                try? FileManager.default.removeItem(at: url)
            }
        }
    }

    private static func suffixOf(_ employee: String) -> String {
        "_\(ReceiptFormat.sanitizeName(employee)).xlsx"
    }

    private static func fileNames(employee: String) -> [String] {
        if employee.trimmingCharacters(in: .whitespaces).isEmpty { return [] }
        let suffix = suffixOf(employee)
        let dir = documentsDirectory()
        let files = (try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)) ?? []
        return files
            .map { $0.lastPathComponent }
            .filter { $0.hasPrefix(prefix) && $0.hasSuffix(suffix) }
    }
}
