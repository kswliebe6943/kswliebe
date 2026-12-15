package com.zoomtech.receipt.data

/** 영수증에서 뽑은 5개 항목. 백엔드 Pydantic 모델과 필드가 같다. */
data class ReceiptFields(
    val date: String = "",
    val item: String = "",
    val description: String = "",
    val vendor: String = "",
    val amount: Int = 0,
) {
    val valid: Boolean
        get() = date.isNotBlank() && vendor.isNotBlank() && amount > 0
}

/** AI 분석 결과 한 건 */
data class AnalyzeOutcome(
    val success: Boolean,
    val fields: ReceiptFields? = null,
    val error: String? = null,
)

/** Download 폴더에 저장한 xlsx 파일 */
data class SavedFile(
    val name: String,
    /** 화면에 보여줄 위치. 예: Download/지출결의서_261214_홍길동.xlsx */
    val path: String,
)

/** 저장된 지출 한 건. 폰 안(entries.json)에 남는다. */
data class Entry(
    val id: Long,
    val date: String,
    val item: String,
    val description: String,
    val vendor: String,
    val amount: Int,
    val savedAt: Long,
    /** 어느 사진에서 왔는지 가리는 표식. 사진 원본은 저장하지 않는다. */
    val photoHash: String = "",
) {
    fun toFields() = ReceiptFields(date, item, description, vendor, amount)

    /** 같은 내용인지 볼 때 쓰는 값. 날짜·지출처명·금액이 같으면 같은 건으로 본다. */
    fun contentKey(): String? {
        val fields = toFields()
        if (!fields.valid) return null
        return "${ReceiptFormat.normalizeDate(fields.date)}|" +
            "${fields.vendor.trim().lowercase()}|${fields.amount}"
    }
}
