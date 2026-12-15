import Foundation

/// 기존 엑셀 양식(지출결의서) 구조와 데이터로 인쇄용 HTML 을 만든다.
/// 1면: 제목·결재란·일금·작성일·작성인·지출내역·계좌 정보·내역 표·합계·회사명
enum PrintReport {

    static func html(entries: [Entry], employee: String, date: Date = Date()) -> String {
        let total = entries.reduce(0) { $0 + $1.amount }
        let d = ReceiptFormat.ymd(date)
        let formDate = String(format: "%d년     %02d월     %02d일", d.year, d.month, d.day)
        let period = ReceiptFormat.periodText(entries: entries, today: date)
        let writtenDate = ReceiptFormat.writtenDate(date)

        // 양식처럼 내역 표를 1면 24행까지 채운다. 남는 줄은 빈 줄로 둔다.
        let rowCount = max(24, entries.count)
        var rowsHtml = ""
        for index in 0..<rowCount {
            let entry = entries[safe: index]
            let itemText = entry.map { escape(ReceiptFormat.combinedText($0.toFields())) } ?? ""
            let vendor = entry.map { escape($0.vendor) } ?? ""
            let amount = entry.map { ReceiptFormat.formattedNumber($0.amount) } ?? ""
            rowsHtml += "<tr><td class=\"item\">\(itemText)</td><td class=\"vendor\">\(vendor)</td>" +
                "<td class=\"amount\">\(amount)</td></tr>"
        }

        return """
        <!DOCTYPE html>
        <html lang="ko">
        <head>
        <meta charset="utf-8">
        <style>
        @page { size: A4 portrait; margin: 14mm 10mm; }
        * { box-sizing: border-box; }
        body { font-family: -apple-system, "Apple SD Gothic Neo", sans-serif; font-size: 9pt; color: #000; margin: 0; }
        .title { text-align: center; font-size: 18pt; font-weight: bold; letter-spacing: 8px; padding: 8px 0; border: 1px solid #000; border-bottom: none; }
        table.layout { width: 100%; border-collapse: collapse; }
        table.layout td { border: 1px solid #000; padding: 4px 6px; vertical-align: middle; }
        .label { text-align: center; font-weight: bold; width: 15%; background: #f4f4f4; }
        .center { text-align: center; }
        .right { text-align: right; }
        .amount-text { font-weight: bold; font-size: 10pt; }
        .head { text-align: center; font-weight: bold; background: #f0f0f0; }
        .item { width: 60%; text-align: left; word-break: break-all; }
        .vendor { width: 25%; text-align: left; word-break: break-all; }
        .amount { width: 15%; text-align: right; font-variant-numeric: tabular-nums; }
        .sum { font-weight: bold; background: #f7f7f7; }
        .footer { text-align: left; font-size: 8pt; padding-top: 6px; }
        </style>
        </head>
        <body>
        <div class="title">지 출 결 의 서</div>
        <table class="layout">
          <tr>
            <td class="label" rowspan="2">결<br><br>재</td>
            <td class="label">작 성</td>
            <td class="label">검 토</td>
            <td class="label">승 인</td>
            <td colspan="2" class="center">작성일</td>
            <td colspan="2" class="center">\(escape(formDate))</td>
          </tr>
          <tr>
            <td style="height:38px"></td>
            <td style="height:38px"></td>
            <td style="height:38px"></td>
            <td colspan="2" class="center">작성인</td>
            <td colspan="2">\(escape(employee))&nbsp;&nbsp;&nbsp;(서 명)</td>
          </tr>
          <tr>
            <td class="label">일 금</td>
            <td colspan="4" class="amount-text">일 금 : \(escape(ReceiptFormat.koreanAmount(total)))</td>
            <td colspan="3" class="right sum">\(ReceiptFormat.formattedNumber(total))</td>
          </tr>
          <tr>
            <td class="label">지출내역</td>
            <td colspan="7">\(escape(period))</td>
          </tr>
          <tr>
            <td class="label">예 금 주</td>
            <td>김경태</td>
            <td class="label">은행명</td>
            <td>기업은행</td>
            <td class="label">계좌번호</td>
            <td colspan="3">01062126943</td>
          </tr>
          <tr>
            <td colspan="8" class="head">지 출 상 세 내 역</td>
          </tr>
          <tr>
            <td colspan="5" class="head">품 목 및 적 요</td>
            <td class="head">지 출 처 명</td>
            <td colspan="2" class="head">금   액</td>
          </tr>
          \(rowsHtml)
          <tr class="sum">
            <td colspan="5"></td>
            <td>1면 합계</td>
            <td colspan="2" class="right">\(ReceiptFormat.formattedNumber(total))</td>
          </tr>
        </table>
        <div class="footer">ZOOMTECH CO.,LTD. · 작성일 \(escape(writtenDate))</div>
        </body>
        </html>
        """
    }

    private static func escape(_ value: String) -> String {
        value
            .replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
            .replacingOccurrences(of: "\"", with: "&quot;")
    }
}
