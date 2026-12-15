import Foundation
import UIKit

/// 앱에서 Gemini API 를 직접 호출한다. 서버가 필요 없다.
/// 키는 빌드할 때 Info.plist 의 `GEMINI_API_KEY` 로 들어간다.
enum GeminiReceipt {

    /// 무료 티어에서 동작하는 모델.
    static let model = "gemini-3.5-flash-lite"

    private static let endpoint = "https://generativelanguage.googleapis.com/v1beta/models"
    private static let maxSide: CGFloat = 1600
    private static let jpegQuality: CGFloat = 0.88

    static var apiKey: String {
        let raw = Bundle.main.object(forInfoDictionaryKey: "GEMINI_API_KEY") as? String ?? ""
        return raw.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static var keyReady: Bool { !apiKey.isEmpty }

    private static let prompt = """
        이 이미지는 영수증 사진이다. 두 종류의 글자가 있다.
        1) 인쇄된 영수증 텍스트 (날짜, 상호명, 금액 등)
        2) 사람이 볼펜으로 직접 쓴 한글 손글씨 메모 (보통 위쪽이나 여백에 있다)

        아래 규칙으로 값을 뽑아라.

        - date: 인쇄된 결제일을 영수증에 적힌 표기 그대로. 예: "11/3" 또는 "2026-11-03"
        - item: 손글씨 메모 앞부분의 지출 항목만. 예: 손글씨가
          "중식(홍길동,김프로,시공팀전원) - 화랑골프 연습장 타석 AS" 이면 item 은 "중식".
        - description: 품목 뒤의 상세 내역 전체를 원문 그대로. 위 예시에서는
          "(홍길동,김프로,시공팀전원) - 화랑골프 연습장 타석 AS".
        - vendor: 영수증에 인쇄된 상호명. 예: "풍년칼국수"
        - amount: 결제 금액을 숫자만. 쉼표, 원, 공백 제거. 예: 10,000원 -> 10000

        규칙:
        - 손글씨가 없으면 item 과 description 은 빈 문자열로 둔다.
        - 값을 확신할 수 없으면 빈 문자열(금액은 0)로 두고, 추측해서 채우지 않는다.
        - description 에서 품목(item) 부분은 빼고 적는다.
        """

    /// 이미지 한 장을 분석한다. 실패해도 예외를 던지지 않고 결과에 담는다.
    static func analyze(imageData: Data) async -> AnalyzeOutcome {
        if !keyReady {
            return AnalyzeOutcome(
                success: false,
                error: "앱에 Gemini API 키가 없다. 빌드 설정에 GEMINI_API_KEY 를 넣는다."
            )
        }

        let jpeg: Data
        do {
            jpeg = try prepareImage(imageData)
        } catch {
            return AnalyzeOutcome(success: false, error: "사진을 읽을 수 없다: \(error.localizedDescription)")
        }

        guard let url = URL(string: "\(endpoint)/\(model):generateContent") else {
            return AnalyzeOutcome(success: false, error: "요청 주소가 올바르지 않다.")
        }
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.timeoutInterval = 120
        request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        request.setValue(apiKey, forHTTPHeaderField: "x-goog-api-key")
        request.httpBody = body(jpeg: jpeg)

        do {
            let (data, response) = try await URLSession.shared.data(for: request)
            let code = (response as? HTTPURLResponse)?.statusCode ?? 0
            let text = String(data: data, encoding: .utf8) ?? ""
            if !(200...299).contains(code) {
                return AnalyzeOutcome(success: false, error: describeError(code: code, body: text))
            }
            return parse(raw: text)
        } catch {
            return AnalyzeOutcome(success: false, error: "인터넷 연결을 확인한다: \(error.localizedDescription)")
        }
    }

    // ---------------------------------------------------------------- 요청

    private static func body(jpeg: Data) -> Data? {
        let inlineData: [String: Any] = [
            "mime_type": "image/jpeg",
            "data": jpeg.base64EncodedString(),
        ]
        let parts: [[String: Any]] = [
            ["text": prompt],
            ["inline_data": inlineData],
        ]
        let config: [String: Any] = [
            "temperature": 0,
            "responseMimeType": "application/json",
            "responseSchema": schema(),
        ]
        let root: [String: Any] = [
            "contents": [
                [
                    "role": "user",
                    "parts": parts,
                ],
            ],
            "generationConfig": config,
        ]
        return try? JSONSerialization.data(withJSONObject: root, options: [])
    }

    private static func schema() -> [String: Any] {
        func field(_ description: String) -> [String: Any] {
            ["type": "STRING", "description": description]
        }
        let properties: [String: Any] = [
            "date": field("영수증에 인쇄된 결제일. 예: '11/3'"),
            "item": field("손글씨 메모 앞부분의 지출 항목. 예: '중식'"),
            "description": field("품목 뒤의 상세 내역 전체"),
            "vendor": field("영수증에 인쇄된 상호명. 예: '풍년칼국수'"),
            "amount": [
                "type": "INTEGER",
                "description": "결제 금액 숫자만. 예: 10000",
            ] as [String: Any],
        ]
        let order = ["date", "item", "description", "vendor", "amount"]
        return [
            "type": "OBJECT",
            "properties": properties,
            "required": order,
            "propertyOrdering": order,
        ]
    }

    /// 보내기 전에 사진을 줄이고 방향을 바로잡는다.
    private static func prepareImage(_ bytes: Data) throws -> Data {
        guard let source = UIImage(data: bytes) else {
            throw NSError(
                domain: "GeminiReceipt",
                code: 1,
                userInfo: [NSLocalizedDescriptionKey: "이미지를 열 수 없다."]
            )
        }

        // 회전 정보(EXIF)를 반영해 바른 방향으로 다시 그린다.
        let upright: UIImage = {
            if source.imageOrientation == .up { return source }
            let format = UIGraphicsImageRendererFormat.default()
            format.scale = 1.0
            format.opaque = true
            let renderer = UIGraphicsImageRenderer(size: source.size, format: format)
            return renderer.image { _ in
                source.draw(in: CGRect(origin: .zero, size: source.size))
            }
        }()

        let longest = max(upright.size.width, upright.size.height)
        var targetSize = upright.size
        if longest > maxSide {
            let ratio = maxSide / longest
            targetSize = CGSize(
                width: max(1, (upright.size.width * ratio).rounded()),
                height: max(1, (upright.size.height * ratio).rounded())
            )
        }

        let format = UIGraphicsImageRendererFormat.default()
        format.scale = 1.0
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: targetSize, format: format)
        let scaled = renderer.image { _ in
            upright.draw(in: CGRect(origin: .zero, size: targetSize))
        }

        guard let jpeg = scaled.jpegData(compressionQuality: jpegQuality) else {
            throw NSError(
                domain: "GeminiReceipt",
                code: 2,
                userInfo: [NSLocalizedDescriptionKey: "JPEG 로 바꿀 수 없다."]
            )
        }
        return jpeg
    }

    // ---------------------------------------------------------------- 응답

    private static func parse(raw: String) -> AnalyzeOutcome {
        guard let data = raw.data(using: .utf8),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return AnalyzeOutcome(success: false, error: "응답을 읽을 수 없다.")
        }

        guard let candidates = json["candidates"] as? [[String: Any]], let first = candidates.first else {
            return AnalyzeOutcome(success: false, error: "모델이 답을 주지 않았다. 사진을 다시 찍어 본다.")
        }
        let content = first["content"] as? [String: Any]
        let parts = content?["parts"] as? [[String: Any]]
        let text = parts?.first?["text"] as? String ?? ""
        if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return AnalyzeOutcome(success: false, error: "모델이 빈 답을 줬다. 사진을 다시 찍어 본다.")
        }

        guard let fieldsData = text.data(using: .utf8),
              let fields = try? JSONSerialization.jsonObject(with: fieldsData) as? [String: Any] else {
            return AnalyzeOutcome(success: false, error: "답을 해석할 수 없다.")
        }

        let amountValue = fields["amount"] as? Int ?? Int(fields["amount"] as? String ?? "") ?? 0
        return AnalyzeOutcome(
            success: true,
            fields: ReceiptFields(
                date: ReceiptFormat.normalizeDate(fields["date"] as? String ?? ""),
                item: (fields["item"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
                description: (fields["description"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
                vendor: (fields["vendor"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
                amount: amountValue
            )
        )
    }

    private static func describeError(code: Int, body: String) -> String {
        var message: String?
        if let data = body.data(using: .utf8),
           let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let error = json["error"] as? [String: Any] {
            message = error["message"] as? String
        }
        let reason: String
        switch code {
        case 400: reason = "요청이 잘못됐다"
        case 401, 403: reason = "API 키가 올바르지 않다"
        case 404: reason = "모델을 찾을 수 없다 (\(model))"
        case 429: reason = "무료 호출 한도를 넘었다. 잠시 뒤 다시 해 본다"
        case 500...599: reason = "구글 서버에 문제가 있다"
        default: reason = "오류"
        }
        let detail = message ?? String(body.prefix(160))
        return "\(reason) (HTTP \(code)) · \(detail)"
    }
}
