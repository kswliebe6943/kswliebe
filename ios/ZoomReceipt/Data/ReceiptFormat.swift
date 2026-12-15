import Foundation

/// 양식에 쓰는 글자 모양을 만든다. 안드로이드 앱과 같은 규칙이다.
enum ReceiptFormat {

    private static let forbidden: [Character] = ["/", "\\", ":", "*", "?", "\"", "<", ">", "|"]

    /// "12/7 중식(이재현,김경태) - 키오스크 납품 및 설치"
    static func combinedText(_ fields: ReceiptFields) -> String {
        let head = [fields.date, fields.item]
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
            .joined(separator: " ")
        let detail = fields.description.trimmingCharacters(in: .whitespaces)
        if detail.isEmpty { return head }
        if head.isEmpty { return detail }
        let first = detail.first.map { String($0) } ?? ""
        let separator = "([{<".contains(first) ? "" : " "
        return head + separator + detail
    }

    /// "2026-12-07" -> "12/7"
    static func normalizeDate(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespaces)
        let pattern = "(\\d{4})?\\s*[-./년]?\\s*(\\d{1,2})\\s*[-./월]\\s*(\\d{1,2})"
        guard let regex = try? NSRegularExpression(pattern: pattern) else { return trimmed }
        let ns = trimmed as NSString
        guard let match = regex.firstMatch(in: trimmed, range: NSRange(location: 0, length: ns.length)),
              match.numberOfRanges > 3 else {
            return trimmed
        }
        guard let month = Int(ns.substring(with: match.range(at: 2))),
              let day = Int(ns.substring(with: match.range(at: 3))),
              (1...12).contains(month),
              (1...31).contains(day) else {
            return trimmed
        }
        return "\(month)/\(day)"
    }

    /// "12/7" -> (12, 7)
    static func monthDay(_ dateText: String) -> (month: Int?, day: Int?) {
        let parts = dateText
            .replacingOccurrences(of: "-", with: "/")
            .replacingOccurrences(of: ".", with: "/")
            .split(separator: "/")
            .map { String($0).trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
        if parts.count < 2 { return (nil, nil) }
        return (Int(parts[parts.count - 2]), Int(parts[parts.count - 1]))
    }

    /// 날짜의 연·월·일
    static func ymd(_ date: Date) -> (year: Int, month: Int, day: Int) {
        let comps = Calendar.current.dateComponents([.year, .month, .day], from: date)
        return (comps.year ?? 2026, comps.month ?? 1, comps.day ?? 1)
    }

    /// "2026년 12월 14일"
    static func writtenDate(_ date: Date) -> String {
        let d = ymd(date)
        return "\(d.year)년 \(d.month)월 \(d.day)일"
    }

    /// 내역의 달로 만든 정산 기간 문장
    static func periodText(entries: [Entry], today: Date) -> String {
        let t = ymd(today)
        let months = entries.compactMap { monthDay($0.date).month }
        let month = months.max() ?? t.month
        let year = month <= t.month ? t.year : t.year - 1
        let comps = DateComponents(year: year, month: month, day: 1)
        let calendar = Calendar.current
        let lastDay: Int
        if let first = calendar.date(from: comps),
           let range = calendar.range(of: .day, in: .month, for: first) {
            lastDay = range.count
        } else {
            lastDay = 30
        }
        return String(format: "경비정산 (%d년  %02d월  01일 ~  %d일)", year, month, lastDay)
    }

    /// 저장 시각 -> YYMMDD
    static func stamp(_ date: Date) -> String {
        let d = ymd(date)
        return String(format: "%02d%02d%02d", d.year % 100, d.month, d.day)
    }

    static func localDate(millis: Int64) -> Date {
        Date(timeIntervalSince1970: Double(millis) / 1000.0)
    }

    /// 파일 이름에 쓸 수 없는 글자를 지운다.
    static func sanitizeName(_ raw: String) -> String {
        var name = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        for ch in forbidden {
            name = name.replacingOccurrences(of: String(ch), with: "_")
        }
        name = name.replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return name.isEmpty ? "직원" : name
    }

    /// 지출결의서_261214_홍길동.xlsx
    static func fileName(employee: String, date: Date) -> String {
        "지출결의서_\(stamp(date))_\(sanitizeName(employee)).xlsx"
    }

    /// 28500 -> 이만팔천오백원
    static func koreanAmount(_ amount: Int) -> String {
        if amount <= 0 { return "영원" }
        let digits = ["", "일", "이", "삼", "사", "오", "육", "칠", "팔", "구"]
        let small = ["", "십", "백", "천"]
        let big = ["", "만", "억", "조"]
        var text = ""
        var value = amount
        var groupIndex = 0
        while value > 0 {
            let group = value % 10000
            if group != 0 {
                var part = ""
                var rest = group
                var position = 0
                while rest > 0 {
                    let digit = rest % 10
                    if digit != 0 {
                        // 1 은 십/백/천 앞에서 읽지 않는다. 예: 114000 -> 십일만사천원
                        let head = (digit == 1 && position > 0) ? "" : digits[digit]
                        part = head + small[position] + part
                    }
                    rest /= 10
                    position += 1
                }
                text = part + big[groupIndex] + text
            }
            value /= 10000
            groupIndex += 1
        }
        return text + "원"
    }

    /// 숫자에 쉼표를 넣는다. 예: 28500 -> 28,500
    static func formattedNumber(_ value: Int) -> String {
        let formatter = NumberFormatter()
        formatter.numberStyle = .decimal
        formatter.locale = Locale(identifier: "ko_KR")
        return formatter.string(from: NSNumber(value: value)) ?? "\(value)"
    }
}
