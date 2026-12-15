import Foundation

/// 영수증에서 뽑은 5개 항목. 안드로이드 앱과 필드가 같다.
struct ReceiptFields: Equatable {
    var date: String = ""
    var item: String = ""
    var description: String = ""
    var vendor: String = ""
    var amount: Int = 0

    var valid: Bool {
        !date.trimmingCharacters(in: .whitespaces).isEmpty &&
            !vendor.trimmingCharacters(in: .whitespaces).isEmpty &&
            amount > 0
    }
}

/// AI 분석 결과 한 건
struct AnalyzeOutcome {
    let success: Bool
    let fields: ReceiptFields?
    let error: String?

    init(success: Bool, fields: ReceiptFields? = nil, error: String? = nil) {
        self.success = success
        self.fields = fields
        self.error = error
    }
}

/// Documents 폴더에 저장한 xlsx 파일
struct SavedFile: Equatable {
    let name: String
    /// 화면에 보여줄 위치. 예: 내 iPhone/지출결의서_261214_홍길동.xlsx
    let path: String
}

/// 저장된 지출 한 건. 앱 안(entries.json)에 남는다.
struct Entry: Identifiable, Codable, Equatable {
    let id: Int
    var date: String
    var item: String
    var description: String
    var vendor: String
    var amount: Int
    /// 저장 시각 (밀리초)
    var savedAt: Int64
    /// 어느 사진에서 왔는지 가리는 표식. 사진 원본은 저장하지 않는다.
    var photoHash: String = ""

    func toFields() -> ReceiptFields {
        ReceiptFields(date: date, item: item, description: description, vendor: vendor, amount: amount)
    }

    /// 같은 내용인지 볼 때 쓰는 값. 날짜·지출처명·금액이 같으면 같은 건으로 본다.
    func contentKey() -> String? {
        let fields = toFields()
        if !fields.valid { return nil }
        return "\(ReceiptFormat.normalizeDate(fields.date))|" +
            "\(fields.vendor.trimmingCharacters(in: .whitespaces).lowercased())|\(fields.amount)"
    }

    init(
        id: Int,
        date: String,
        item: String,
        description: String,
        vendor: String,
        amount: Int,
        savedAt: Int64,
        photoHash: String = ""
    ) {
        self.id = id
        self.date = date
        self.item = item
        self.description = description
        self.vendor = vendor
        self.amount = amount
        self.savedAt = savedAt
        self.photoHash = photoHash
    }

    private enum CodingKeys: String, CodingKey {
        case id, date, item, description, vendor, amount, savedAt, photoHash
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        id = (try? container.decode(Int.self, forKey: .id)) ?? 0
        date = (try? container.decode(String.self, forKey: .date)) ?? ""
        item = (try? container.decode(String.self, forKey: .item)) ?? ""
        description = (try? container.decode(String.self, forKey: .description)) ?? ""
        vendor = (try? container.decode(String.self, forKey: .vendor)) ?? ""
        amount = (try? container.decode(Int.self, forKey: .amount)) ?? 0
        savedAt = (try? container.decode(Int64.self, forKey: .savedAt)) ?? 0
        photoHash = (try? container.decode(String.self, forKey: .photoHash)) ?? ""
    }
}

extension Array {
    subscript(safe index: Int) -> Element? {
        indices.contains(index) ? self[index] : nil
    }
}
