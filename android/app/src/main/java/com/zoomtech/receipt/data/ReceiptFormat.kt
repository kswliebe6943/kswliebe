package com.zoomtech.receipt.data

import java.time.LocalDate
import java.time.ZoneId

/**
 * 양식에 쓰는 글자 모양을 만든다.
 * PC 백엔드(`excel_writer.py`)의 규칙과 같게 맞췄다.
 */
object ReceiptFormat {

    private val FORBIDDEN = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    /** "12/7 중식(이재현,김경태) - 키오스크 납품 및 설치" */
    fun combinedText(fields: ReceiptFields): String {
        val head = listOf(fields.date, fields.item)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        val detail = fields.description.trim()
        if (detail.isEmpty()) return head
        if (head.isEmpty()) return detail
        val separator = if (detail.first() in "([{<") "" else " "
        return "$head$separator$detail"
    }

    /** "2026-12-07" -> "12/7" */
    fun normalizeDate(raw: String): String {
        val match = Regex("(\\d{4})?\\s*[-./년]?\\s*(\\d{1,2})\\s*[-./월]\\s*(\\d{1,2})").find(raw)
            ?: return raw.trim()
        val month = match.groupValues[2].toIntOrNull()
        val day = match.groupValues[3].toIntOrNull()
        if (month == null || day == null) return raw.trim()
        if (month !in 1..12 || day !in 1..31) return raw.trim()
        return "$month/$day"
    }

    /** "12/7" -> 12, 7 */
    fun monthDay(dateText: String): Pair<Int?, Int?> {
        val parts = dateText.replace("-", "/").replace(".", "/")
            .split("/")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.size < 2) return null to null
        val month = parts[parts.size - 2].toIntOrNull()
        val day = parts[parts.size - 1].toIntOrNull()
        return month to day
    }

    /** "2026년 12월 14일" */
    fun writtenDate(date: LocalDate): String =
        "${date.year}년 ${date.monthValue}월 ${date.dayOfMonth}일"

    /** 내역의 달로 만든 정산 기간 문장 */
    fun periodText(entries: List<Entry>, today: LocalDate): String {
        val months = entries.mapNotNull { monthDay(it.date).first }
        val month = months.maxOrNull() ?: today.monthValue
        val year = if (month <= today.monthValue) today.year else today.year - 1
        val lastDay = java.time.YearMonth.of(year, month).lengthOfMonth()
        return java.lang.String.format(
            java.util.Locale.KOREA,
            "경비정산 (%d년  %02d월  01일 ~  %d일)",
            year,
            month,
            lastDay,
        )
    }

    /** 저장 시각 -> YYMMDD */
    fun stamp(date: LocalDate): String = java.lang.String.format(
        java.util.Locale.KOREA,
        "%02d%02d%02d",
        date.year % 100,
        date.monthValue,
        date.dayOfMonth,
    )

    fun localDateOf(millis: Long): LocalDate =
        java.time.Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

    /** 파일 이름에 쓸 수 없는 글자를 지운다. */
    fun sanitizeName(raw: String): String {
        var name = raw.trim()
        FORBIDDEN.forEach { name = name.replace(it, '_') }
        name = name.replace(Regex("\\s+"), " ").trim()
        return name.ifBlank { "직원" }
    }

    /** 지출결의서_261214_홍길동.xlsx */
    fun fileName(employee: String, date: LocalDate): String =
        "지출결의서_${stamp(date)}_${sanitizeName(employee)}.xlsx"

    /** 28500 -> 이만팔천오백원 */
    fun koreanAmount(amount: Int): String {
        if (amount <= 0) return "영원"
        val digits = arrayOf("", "일", "이", "삼", "사", "오", "육", "칠", "팔", "구")
        val small = arrayOf("", "십", "백", "천")
        val big = arrayOf("", "만", "억", "조")
        val text = StringBuilder()
        var value = amount
        var groupIndex = 0
        while (value > 0) {
            val group = value % 10000
            if (group != 0) {
                val part = StringBuilder()
                var rest = group
                var position = 0
                while (rest > 0) {
                    val digit = rest % 10
                    // 1 은 십/백/천 앞에서 읽지 않는다. 예: 114000 -> 십일만사천원
                    if (digit != 0) {
                        val head = if (digit == 1 && position > 0) "" else digits[digit]
                        part.insert(0, head + small[position])
                    }
                    rest /= 10
                    position++
                }
                text.insert(0, part.toString() + big[groupIndex])
            }
            value /= 10000
            groupIndex++
        }
        return text.toString() + "원"
    }
}
