package com.zoomtech.receipt.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * `지출결의서_YYMMDD_[직원명].xlsx` 를 만든다.
 *
 * 회사 양식(`지출결의서_260209.xls`)의 구조를 그대로 쓴다.
 * 양식은 `assets/form_template.xlsx` 에 있다. (원본 .xls 를 Excel 로 .xlsx 로 바꾼 것)
 * 글꼴·테두리·숫자 서식·인쇄 설정은 양식 파일 것을 그대로 쓰고,
 * 시트(sheet1.xml)만 내역에 맞춰 새로 그려 넣는다.
 *
 * 양식 구조
 *  - 1면 A~I: 제목, 결재란, 일금, 작성일, 지출내역, 예수금, 내역 표(10~33행), 1면 합계, 회사명
 *  - 2면 K~S: 내역 표(5~33행)와 2면 합계  (인쇄 2장)
 *  - 3면 U~AC: 내역 표(5~33행)와 3면 합계 (인쇄 3장)
 *  - G3 = 1·2·3면 합계, A3 = 한글 일금
 */
object XlsxReport {

    private const val TEMPLATE_ASSET = "form_template.xlsx"
    private const val SHEET_PART = "xl/worksheets/sheet1.xml"
    private const val STYLES_PART = "xl/styles.xml"
    private const val WORKBOOK_PART = "xl/workbook.xml"
    private const val WORKBOOK_RELS = "xl/_rels/workbook.xml.rels"
    private const val CONTENT_TYPES = "[Content_Types].xml"
    private const val CALC_CHAIN = "xl/calcChain.xml"

    /** 시트 탭 이름 (양식의 `예시안` 을 바꾼다) */
    private const val SHEET_NAME = "지출결의서"

    private const val PREFIX = "지출결의서_"
    private const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private const val FOLDER = "Download"

    // 내역이 놓이는 행. 1면은 10~33행, 2면과 3면은 5~33행.
    private const val ROW_FIRST_1 = 10
    private const val ROWS_1 = 24
    private const val ROW_FIRST_2 = 5
    private const val ROWS_SIDE = 29

    // 양식 파일의 셀 서식 번호 (styles.xml 의 cellXfs 순번)
    private const val S_TITLE = 12 // 제목 16pt
    private const val S_APPROVAL = 2 // 결재 서명 칸
    private const val S_LABEL = 3 // 보통 이름표
    private const val S_LABEL_BOX = 28 // 표 이름표 (가운데)
    private const val S_WRITER = 29 // 작성인 (오른쪽)
    private const val S_PERIOD = 30 // 지출내역 (기간)
    private const val S_ADDRESS = 30 // 주소 칸 (기간 칸과 같은 테두리)
    private const val S_ACCOUNT = 32 // 계좌 번호
    private const val S_HEAD = 6 // 머리 칸 (가운데, 테두리)
    private const val S_HEAD_BLANK = 7 // 머리 칸 빈 자리
    private const val S_TEXT = 18 // 내역 글자 (왼쪽)
    private const val S_SUM_LABEL = 24 // 합계 줄 이름표
    private const val S_FOOTER = 46 // 회사명 줄
    private const val S_APPROVAL_TITLE = 10 // 결재
    private const val S_TITLE_LINE = 13 // 제목 줄 나머지
    private const val S_TITLE_TOP = 15
    private const val S_TITLE_MID = 16
    private const val S_TITLE_END = 17
    private const val S_BOLD_BOX = 31 // 지출일 칸 (굵게)
    private const val S_FAINT = 11 // 결재 서명 줄

    /** 합계·금액 칸에 쓸 서식. 양식 styles.xml 에 하나 더한다. */
    private const val NUMBER_FORMAT_XF =
        "<xf numFmtId=\"3\" fontId=\"4\" fillId=\"0\" borderId=\"1\" xfId=\"0\" " +
            "applyNumberFormat=\"1\" applyFont=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" +
            "<alignment horizontal=\"center\" vertical=\"center\"/></xf>"

    // ---------------------------------------------------------------- 공개 함수

    /** 화면에 보여줄 저장 위치. 예: Download/지출결의서_261214_홍길동.xlsx */
    fun displayPath(name: String): String = "$FOLDER/$name"

    /**
     * 누적 내역 전체를 양식에 담아 Download 폴더에 쓴다.
     * 같은 이름의 파일이 있으면 덮어쓴다. 날짜가 다른 옛 파일은 지운다.
     */
    fun write(
        context: Context,
        entries: List<Entry>,
        employee: String,
        savedAt: LocalDate = LocalDate.now(),
    ): SavedFile {
        val name = ReceiptFormat.fileName(employee, savedAt)
        val bytes = buildBook(context, entries, employee, savedAt)
        // 옛 파일을 덮어쓸 수 없으면 MediaStore 가 이름을 바꿔 새로 만든다.
        // 그때는 실제로 만들어진 이름을 돌려준다.
        val finalName = saveBytes(context, name, bytes)
        deleteOtherFiles(context, employee, finalName)
        return SavedFile(finalName, displayPath(finalName))
    }

    /**
     * 이미 있는 파일을 **같은 이름으로 다시 만든다.**
     *
     * 양식을 만드는 코드가 바뀐 뒤에 옛 형식으로 남은 파일을 고칠 때 쓴다.
     * 파일 이름에 든 날짜(YYMMDD)는 그대로 두고 내용만 현재 양식으로 바꾼다.
     * 옛 날짜 파일을 지우지는 않는다.
     */
    fun refresh(
        context: Context,
        entries: List<Entry>,
        saved: SavedFile,
        employee: String,
    ): SavedFile? {
        if (entries.isEmpty()) return null
        val date = dateOfName(saved.name) ?: return null
        val bytes = buildBook(context, entries, employee, date)
        saveBytes(context, saved.name, bytes)
        return saved
    }

    /** 파일 이름 `지출결의서_YYMMDD_이름.xlsx` 에서 날짜를 읽는다. */
    private fun dateOfName(name: String): LocalDate? {
        val digits = name.removePrefix(PREFIX).take(6)
        if (digits.length != 6 || digits.any { !it.isDigit() }) return null
        return runCatching {
            LocalDate.of(
                2000 + digits.substring(0, 2).toInt(),
                digits.substring(2, 4).toInt(),
                digits.substring(4, 6).toInt(),
            )
        }.getOrNull()
    }

    /** Download 폴더에 있는 그 직원의 지출결의서. 없으면 null. */
    fun findSaved(context: Context, employee: String): SavedFile? {
        val name = fileNamesOf(context, employee).maxOrNull() ?: return null
        return SavedFile(name, displayPath(name))
    }

    /**
     * 최신 내역으로 파일을 다시 만들어 Download 에 쓰고, 공유용 사본의 URI 를 준다.
     * 공유용 사본은 cache/share 에 두고 FileProvider 로 넘긴다.
     */
    fun shareUri(
        context: Context,
        entries: List<Entry>,
        employee: String,
        savedAt: LocalDate = LocalDate.now(),
    ): Uri? {
        if (entries.isEmpty() || employee.isBlank()) return null
        val name = ReceiptFormat.fileName(employee, savedAt)
        val bytes = buildBook(context, entries, employee, savedAt)
        val finalName = saveBytes(context, name, bytes)
        deleteOtherFiles(context, employee, finalName)
        return shareCacheUri(context, finalName, bytes)
    }

    /** 공유용 사본을 cache/share 에 쓰고 FileProvider URI 를 돌려준다. */
    private fun shareCacheUri(context: Context, name: String, bytes: ByteArray): Uri? {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { runCatching { it.delete() } }
        val file = File(dir, name)
        file.writeBytes(bytes)
        return runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
        }.getOrNull()
    }

    /**
     * 저장된 지출결의서를 다른 앱에서 열 때 쓸 URI. 파일이 없으면 null.
     * Android 10 이상은 MediaStore URI, 그 아래는 FileProvider URI 를 준다.
     */
    fun openUri(context: Context, employee: String): Uri? {
        if (employee.isBlank()) return null
        val name = fileNamesOf(context, employee).maxOrNull() ?: return null
        val stored = downloadFiles(context).firstOrNull { it.name == name } ?: return null
        stored.uri?.let { return it }
        val file = stored.file ?: return null
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
        }.getOrNull()
    }

    // ---------------------------------------------------------------- 파일 만들기

    private fun buildBook(
        context: Context,
        entries: List<Entry>,
        employee: String,
        savedAt: LocalDate,
    ): ByteArray {
        val layout = Layout(entries)
        val parts = LinkedHashMap<String, ByteArray>()
        val template = context.assets.open(TEMPLATE_ASSET).use { it.readBytes() }
        readZip(template) { name, data -> parts[name] = data }

        val styles = parts[STYLES_PART]?.toString(Charsets.UTF_8)
            ?: throw IllegalStateException("양식 파일에 styles.xml 이 없다.")
        val amountStyle = addNumberFormat(styles) { parts[STYLES_PART] = it }

        parts[WORKBOOK_PART]?.let { parts[WORKBOOK_PART] = patchWorkbook(it, layout.footerRow) }
        parts[WORKBOOK_RELS]?.let { parts[WORKBOOK_RELS] = removeCalcChainRef(it) }
        parts[CONTENT_TYPES]?.let { parts[CONTENT_TYPES] = removeCalcChainType(it) }
        parts.remove(CALC_CHAIN)
        parts[SHEET_PART] = sheet(layout, employee, savedAt, amountStyle).toByteArray(Charsets.UTF_8)

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            parts.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun readZip(bytes: ByteArray, onEntry: (String, ByteArray) -> Unit) {
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    val data = zip.readBytes()
                    onEntry(entry.name, data)
                }
                zip.closeEntry()
            }
        }
    }

    /** 금액 서식(`#,##0`) 칸을 양식 서식 목록에 하나 더한다. 그 번호를 돌려준다. */
    private fun addNumberFormat(styles: String, save: (ByteArray) -> Unit): Int {
        val count = Regex("<cellXfs count=\"(\\d+)\">").find(styles)
            ?.groupValues?.get(1)?.toIntOrNull()
            ?: throw IllegalStateException("양식의 셀 서식 목록을 읽을 수 없다.")
        val patched = styles
            .replace("<cellXfs count=\"$count\">", "<cellXfs count=\"${count + 1}\">")
            .replace("</cellXfs>", NUMBER_FORMAT_XF + "</cellXfs>")
        save(patched.toByteArray(Charsets.UTF_8))
        return count
    }

    /** 인쇄 영역과 시트 이름을 우리 파일에 맞춘다. (양식은 인쇄 3장이다) */
    private fun patchWorkbook(data: ByteArray, footerRow: Int): ByteArray {
        val printArea = "'$SHEET_NAME'!\$A\$1:\$I\$$footerRow," +
            "'$SHEET_NAME'!\$K\$3:\$S\$35," +
            "'$SHEET_NAME'!\$U\$3:\$AC\$35"
        val printAreaPattern = Regex("(<definedName name=\"_xlnm.Print_Area\"[^>]*>).*?(</definedName>)")
        val xml = data.toString(Charsets.UTF_8)
            .replace("name=\"예시안\"", "name=\"$SHEET_NAME\"")
            .replace(printAreaPattern) { match ->
                match.groupValues[1] + printArea + match.groupValues[2]
            }
        return xml.toByteArray(Charsets.UTF_8)
    }

    /** 계산 사슬은 새 시트와 맞지 않으므로 뺀다. */
    private fun removeCalcChainRef(data: ByteArray): ByteArray =
        data.toString(Charsets.UTF_8)
            .replace(Regex("<Relationship[^>]*calcChain\\.xml\"/>"), "")
            .toByteArray(Charsets.UTF_8)

    private fun removeCalcChainType(data: ByteArray): ByteArray =
        data.toString(Charsets.UTF_8)
            .replace(Regex("<Override[^>]*calcChain\\.xml\"/>"), "")
            .toByteArray(Charsets.UTF_8)

    // ---------------------------------------------------------------- 시트

    private class Layout(entries: List<Entry>) {
        val first: List<Entry>
        val second: List<Entry>
        val third: List<Entry>
        val firstRows: Int
        val sumRow: Int
        val footerRow: Int

        init {
            // 82건(24+29+29)까지는 양식 그대로. 넘으면 1면을 아래로 늘린다.
            firstRows = maxOf(ROWS_1, entries.size - ROWS_SIDE * 2)
            first = entries.take(firstRows)
            second = entries.drop(firstRows).take(ROWS_SIDE)
            third = entries.drop(firstRows + ROWS_SIDE).take(ROWS_SIDE)
            sumRow = ROW_FIRST_1 + firstRows
            footerRow = sumRow + 1
        }

        val all: List<Entry> get() = first + second + third
    }

    /** 2면·3면의 열 위치. 두 면은 모양이 같고 옆으로만 옮겨져 있다. */
    private class Side(
        val text: String,
        val textMids: List<String>,
        val extra: String,
        val vendor: String,
        val vendorEnd: String,
        val amount: String,
        val amountEnd: String,
        val last: String,
        val sumLabel: String,
    ) {
        companion object {
            val SECOND = Side(
                text = "K",
                textMids = listOf("L", "M", "N"),
                extra = "O",
                vendor = "P",
                vendorEnd = "Q",
                amount = "R",
                amountEnd = "S",
                last = "S",
                sumLabel = "2면 합계",
            )
            val THIRD = Side(
                text = "U",
                textMids = listOf("V", "W", "X"),
                extra = "Y",
                vendor = "Z",
                vendorEnd = "AA",
                amount = "AB",
                amountEnd = "AC",
                last = "AC",
                sumLabel = "3면 합계",
            )
        }
    }

    private fun sheet(layout: Layout, employee: String, savedAt: LocalDate, amountStyle: Int): String {
        val total = layout.all.sumOf { it.amount }
        val firstTotal = layout.first.sumOf { it.amount }
        val secondTotal = layout.second.sumOf { it.amount }
        val thirdTotal = layout.third.sumOf { it.amount }

        val cells = StringBuilder()
        val merges = mutableListOf(
            "A1:E2", "F1:F2", "A3:F3", "G3:I3", "B4:E4", "G4:I4", "B5:I5", "B6:E6",
            "G6:I6", "C7:D7", "G7:I7", "A8:I8", "A9:E9", "F9:G9", "H9:I9",
            "K3:S3", "K4:O4", "P4:Q4", "R4:S4", "K35:S35",
            "U3:AC3", "U4:Y4", "Z4:AA4", "AB4:AC4", "U35:AC35",
        )
        for (r in ROW_FIRST_1 until layout.sumRow) {
            merges += listOf("A$r:E$r", "F$r:G$r", "H$r:I$r")
        }
        merges += listOf(
            "A${layout.sumRow}:E${layout.sumRow}",
            "F${layout.sumRow}:G${layout.sumRow}",
            "H${layout.sumRow}:I${layout.sumRow}",
            "A${layout.footerRow}:I${layout.footerRow}",
        )
        for (r in ROW_FIRST_2..33) {
            merges += listOf("K$r:O$r", "P$r:Q$r", "R$r:S$r", "U$r:Y$r", "Z$r:AA$r", "AB$r:AC$r")
        }
        merges += listOf("K34:O34", "P34:Q34", "R34:S34", "U34:Y34", "Z34:AA34", "AB34:AC34")

        for (r in 1..layout.footerRow) {
            val row = StringBuilder()
            firstPage(row, r, layout, employee, savedAt, firstTotal, total, amountStyle)
            sidePage(row, r, layout.second, Side.SECOND, secondTotal, amountStyle)
            sidePage(row, r, layout.third, Side.THIRD, thirdTotal, amountStyle)
            if (row.isEmpty()) continue
            val height = when (r) {
                1 -> "21"
                2 -> "45.75"
                else -> "23.25"
            }
            cells.append("""<row r="$r" ht="$height" customHeight="1">""")
            cells.append(row)
            cells.append("</row>")
        }

        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append(
            """<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"""" +
                """ xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""",
        )
        sb.append("""<sheetPr><pageSetUpPr fitToPage="1"/></sheetPr>""")
        sb.append("""<dimension ref="A1:AC${layout.footerRow}"/>""")
        sb.append("""<sheetViews><sheetView tabSelected="1" workbookViewId="0"/></sheetViews>""")
        sb.append("""<sheetFormatPr defaultRowHeight="13.5"/>""")
        sb.append(COLS)
        sb.append("<sheetData>")
        sb.append(cells)
        sb.append("</sheetData>")
        sb.append("""<mergeCells count="${merges.size}">""")
        merges.forEach { sb.append("""<mergeCell ref="$it"/>""") }
        sb.append("</mergeCells>")
        sb.append("""<phoneticPr fontId="2" type="noConversion"/>""")
        sb.append("""<printOptions horizontalCentered="1"/>""")
        sb.append(
            """<pageMargins left="0.07874015748031496" right="0.07874015748031496"""" +
                """ top="0.7480314960629921" bottom="0.7480314960629921"""" +
                """ header="0.3149606299212598" footer="0.3149606299212598"/>""",
        )
        sb.append("""<pageSetup paperSize="9" scale="87" orientation="portrait" r:id="rId1"/>""")
        sb.append("""<headerFooter alignWithMargins="0"/>""")
        sb.append("""<rowBreaks count="1" manualBreakCount="1"><brk id="20" max="16383" man="1"/></rowBreaks>""")
        sb.append(
            """<colBreaks count="2" manualBreakCount="2">""" +
                """<brk id="10" max="1048575" man="1"/><brk id="19" max="1048575" man="1"/></colBreaks>""",
        )
        sb.append("</worksheet>")
        return sb.toString()
    }

    /** 1면 (A~I) */
    private fun firstPage(
        row: StringBuilder,
        r: Int,
        layout: Layout,
        employee: String,
        savedAt: LocalDate,
        firstTotal: Int,
        total: Int,
        amountStyle: Int,
    ) {
        val period = ReceiptFormat.periodText(layout.all, savedAt)
        when {
            r == 1 -> {
                row.append(text("A1", S_TITLE, "지   출   결   의   서"))
                blanks(row, listOf("B", "C", "D", "E"), r, S_TITLE_LINE)
                row.append(text("F1", S_APPROVAL_TITLE, "결\n\n재"))
                row.append(text("G1", S_LABEL, "작  성"))
                row.append(text("H1", S_LABEL, "검  토"))
                row.append(text("I1", S_LABEL, "승   인"))
            }

            r == 2 -> {
                row.append(blank("A2", S_TITLE_TOP))
                blanks(row, listOf("B", "C", "D"), r, S_TITLE_MID)
                row.append(blank("E2", S_TITLE_END))
                row.append(blank("F2", S_FAINT))
                blanks(row, listOf("G", "H", "I"), r, S_APPROVAL)
            }

            r == 3 -> {
                row.append(text("A3", S_HEAD, "일 금   :   ${ReceiptFormat.koreanAmount(total)}"))
                blanks(row, listOf("B", "C", "D", "E", "F"), r, S_HEAD_BLANK)
                row.append(numFormula("G3", amountStyle, "SUM(H${layout.sumRow},R34,AB34)", total))
                row.append(blank("H3", amountStyle))
                row.append(blank("I3", amountStyle))
            }

            r == 4 -> {
                row.append(text("A4", S_LABEL, "작 성 일"))
                row.append(text("B4", S_LABEL_BOX, formDate(savedAt)))
                blanks(row, listOf("C", "D", "E"), r, S_LABEL_BOX)
                row.append(text("F4", S_LABEL, "작 성 인"))
                row.append(text("G4", S_WRITER, "$employee                (서 명)"))
                blanks(row, listOf("H", "I"), r, S_WRITER)
            }

            r == 5 -> {
                row.append(text("A5", S_LABEL, "지출내역"))
                row.append(text("B5", S_PERIOD, period))
                blanks(row, listOf("C", "D", "E", "F", "G", "H", "I"), r, S_PERIOD)
            }

            r == 6 -> {
                row.append(text("A6", S_LABEL, "지 출 일"))
                blanks(row, listOf("B", "C", "D", "E"), r, S_BOLD_BOX)
                row.append(text("F6", S_LABEL, "주 의 사 항"))
                blanks(row, listOf("G", "H", "I"), r, S_ADDRESS)
            }

            r == 7 -> {
                row.append(text("A7", S_LABEL, "예 금 주"))
                row.append(text("B7", S_LABEL, "김경태"))
                row.append(text("C7", S_LABEL_BOX, "은행명"))
                row.append(blank("D7", S_LABEL_BOX))
                row.append(text("E7", S_LABEL, "기업은행"))
                row.append(text("F7", S_LABEL, "계 좌 번 호"))
                row.append(text("G7", S_ACCOUNT, "01062126943"))
                blanks(row, listOf("H", "I"), r, S_ACCOUNT)
            }

            r == 8 -> {
                row.append(text("A8", S_HEAD, "지 출 상 세 내 역"))
                blanks(row, listOf("B", "C", "D", "E", "F", "G", "H", "I"), r, S_HEAD)
            }

            r == 9 -> {
                row.append(text("A9", S_LABEL_BOX, "품 목 및 적 요"))
                blanks(row, listOf("B", "C", "D", "E"), r, S_LABEL_BOX)
                row.append(text("F9", S_LABEL_BOX, "지 출 처 명"))
                row.append(blank("G9", S_LABEL_BOX))
                row.append(text("H9", S_LABEL_BOX, "금   액"))
                row.append(blank("I9", S_LABEL_BOX))
            }

            r in ROW_FIRST_1 until layout.sumRow -> {
                val entry = layout.first.getOrNull(r - ROW_FIRST_1)
                row.append(
                    text("A$r", S_TEXT, entry?.let { ReceiptFormat.combinedText(it.toFields()) }),
                )
                blanks(row, listOf("B", "C", "D", "E"), r, S_TEXT)
                row.append(text("F$r", S_TEXT, entry?.vendor))
                row.append(blank("G$r", S_TEXT))
                row.append(amountCell("H$r", amountStyle, entry?.amount))
                row.append(blank("I$r", amountStyle))
            }

            r == layout.sumRow -> {
                blanks(row, listOf("A", "B", "C", "D", "E"), r, S_SUM_LABEL)
                row.append(text("F$r", S_SUM_LABEL, "1면 합계"))
                row.append(blank("G$r", S_SUM_LABEL))
                row.append(numFormula("H$r", amountStyle, "SUM(H$ROW_FIRST_1:I${r - 1})", firstTotal))
                row.append(blank("I$r", amountStyle))
            }

            r == layout.footerRow -> {
                row.append(text("A$r", S_FOOTER, "ZOOMTECH CO.,LTD."))
                blanks(row, listOf("B", "C", "D", "E", "F", "G", "H", "I"), r, S_FOOTER)
            }
        }
    }

    /** 2면·3면 (내역 표만 있는 이어지는 장) */
    private fun sidePage(
        row: StringBuilder,
        r: Int,
        entries: List<Entry>,
        side: Side,
        sum: Int,
        amountStyle: Int,
    ) {
        when {
            r == 3 -> {
                row.append(text("${side.text}$r", S_HEAD, "지 출 상 세 내 역"))
                blanks(row, side.textMids + side.extra + side.vendor + side.vendorEnd + side.amount + side.amountEnd, r, S_HEAD)
            }

            r == 4 -> {
                row.append(text("${side.text}$r", S_HEAD, "품 목 및 적 요"))
                blanks(row, side.textMids + side.extra, r, S_HEAD)
                row.append(text("${side.vendor}$r", S_HEAD, "지 출 처 명"))
                row.append(blank("${side.vendorEnd}$r", S_HEAD))
                row.append(text("${side.amount}$r", S_HEAD, "금   액"))
                row.append(blank("${side.amountEnd}$r", S_HEAD))
            }

            r in ROW_FIRST_2..33 -> {
                val entry = entries.getOrNull(r - ROW_FIRST_2)
                row.append(
                    text(
                        "${side.text}$r",
                        S_TEXT,
                        entry?.let { ReceiptFormat.combinedText(it.toFields()) },
                    ),
                )
                blanks(row, side.textMids + side.extra, r, S_TEXT)
                row.append(text("${side.vendor}$r", S_TEXT, entry?.vendor))
                row.append(blank("${side.vendorEnd}$r", S_TEXT))
                row.append(amountCell("${side.amount}$r", amountStyle, entry?.amount))
                row.append(blank("${side.amountEnd}$r", amountStyle))
            }

            r == 34 -> {
                blanks(row, listOf(side.text) + side.textMids + side.extra, r, S_SUM_LABEL)
                row.append(text("${side.vendor}$r", S_SUM_LABEL, side.sumLabel))
                row.append(blank("${side.vendorEnd}$r", S_SUM_LABEL))
                row.append(
                    numFormula(
                        "${side.amount}$r",
                        amountStyle,
                        "SUM(${side.amount}$ROW_FIRST_2:${side.amountEnd}33)",
                        sum,
                    ),
                )
                row.append(blank("${side.amountEnd}$r", amountStyle))
            }

            r == 35 -> {
                row.append(text("${side.text}$r", S_FOOTER, "ZOOMTECH CO.,LTD."))
                blanks(
                    row,
                    side.textMids + side.extra + side.vendor + side.vendorEnd + side.amount + side.amountEnd,
                    r,
                    S_FOOTER,
                )
            }
        }
    }

    private fun blanks(row: StringBuilder, columns: List<String>, r: Int, style: Int) {
        columns.forEach { column -> row.append(blank("$column$r", style)) }
    }

    // ---------------------------------------------------------------- XML 조각

    private fun text(ref: String, style: Int, value: String?): String =
        if (value.isNullOrEmpty()) {
            """<c r="$ref" s="$style"/>"""
        } else {
            """<c r="$ref" s="$style" t="inlineStr"><is><t xml:space="preserve">""" +
                escape(value) + "</t></is></c>"
        }

    private fun blank(ref: String, style: Int): String = """<c r="$ref" s="$style"/>"""

    private fun amountCell(ref: String, style: Int, amount: Int?): String =
        if (amount == null) blank(ref, style) else """<c r="$ref" s="$style"><v>$amount</v></c>"""

    private fun numFormula(ref: String, style: Int, formula: String, cached: Int): String =
        """<c r="$ref" s="$style"><f>${escape(formula)}</f><v>$cached</v></c>"""

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("\n", "&#10;")

    /** 양식의 작성일 칸 모양: `2026년     12월     14일` */
    private fun formDate(date: LocalDate): String = java.lang.String.format(
        java.util.Locale.KOREA,
        "%d년     %02d월     %02d일",
        date.year,
        date.monthValue,
        date.dayOfMonth,
    )

    // ---------------------------------------------------------------- 양식 열 너비

    private const val COLS =
        """<cols><col min="1" max="1" width="8.88671875" style="1"/>""" +
            """<col min="2" max="2" width="13.88671875" style="1" customWidth="1"/>""" +
            """<col min="3" max="3" width="3.88671875" style="1" customWidth="1"/>""" +
            """<col min="4" max="4" width="3.109375" style="1" customWidth="1"/>""" +
            """<col min="5" max="5" width="25.109375" style="1" customWidth="1"/>""" +
            """<col min="6" max="6" width="13.5546875" style="1" customWidth="1"/>""" +
            """<col min="7" max="9" width="10.77734375" style="1" customWidth="1"/>""" +
            """<col min="10" max="14" width="8.88671875" style="1"/>""" +
            """<col min="15" max="15" width="13.5546875" style="1" customWidth="1"/>""" +
            """<col min="16" max="16" width="8.88671875" style="1"/>""" +
            """<col min="17" max="17" width="15.88671875" style="1" customWidth="1"/>""" +
            """<col min="18" max="18" width="8.88671875" style="1"/>""" +
            """<col min="19" max="19" width="11.21875" style="1" customWidth="1"/>""" +
            """<col min="20" max="24" width="8.88671875" style="1"/>""" +
            """<col min="25" max="25" width="9.6640625" style="1" customWidth="1"/>""" +
            """<col min="26" max="26" width="8.88671875" style="1"/>""" +
            """<col min="27" max="27" width="16.6640625" style="1" customWidth="1"/>""" +
            """<col min="28" max="28" width="8.88671875" style="1"/>""" +
            """<col min="29" max="29" width="11.88671875" style="1" customWidth="1"/>""" +
            """<col min="30" max="16384" width="8.88671875" style="1"/></cols>"""

    // ---------------------------------------------------------------- Download 폴더

    /** 파일을 쓰고, 실제로 만들어진 파일 이름을 돌려준다. */
    private fun saveBytes(context: Context, name: String, bytes: ByteArray): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToDownloads(context, name, bytes)
        } else {
            saveToPublicFolder(name, bytes)
            name
        }
    }

    /** Android 10 이상. 같은 이름이 있으면 내용만 바꾼다. */
    private fun saveToDownloads(context: Context, name: String, bytes: ByteArray): String {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        val existing = downloadFiles(context).firstOrNull { it.name == name }
        val existingUri = existing?.uri
        if (existing != null && existingUri != null) {
            // "wt" 는 기존 내용을 지우고 새로 쓴다.
            val replaced = runCatching {
                resolver.openOutputStream(existingUri, "wt")?.use { it.write(bytes) }
            }.getOrNull()
            if (replaced != null) return name
            // 다른 앱(또는 오래전 설치)이 만든 파일이라 지우지 못할 수 있다.
            remove(context, existing)
        }

        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, MIME)
            put(MediaStore.Downloads.RELATIVE_PATH, "$FOLDER/")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Download 폴더에 파일을 만들 수 없다.")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("Download 폴더에 파일을 쓸 수 없다.")
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                null,
                null,
            )
        } catch (e: Exception) {
            remove(context, StoredFile(name, uri, null))
            throw e
        }
        // MediaStore 가 이름을 바꿔 저장했을 수 있다. (예: "... (1).xlsx")
        return displayNameOf(context, uri) ?: name
    }

    /** MediaStore 에 실제로 적힌 파일 이름. */
    private fun displayNameOf(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(MediaStore.Downloads.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    /** Android 9 이하. Download 폴더에 직접 쓴다. */
    private fun saveToPublicFolder(name: String, bytes: ByteArray) {
        val folder = publicFolder()
        if (!folder.exists() && !folder.mkdirs()) {
            throw IllegalStateException("Download 폴더를 만들 수 없다.")
        }
        val target = File(folder, name)
        val temp = File(folder, "$name.part")
        temp.writeBytes(bytes)
        if (target.exists() && !target.delete()) {
            temp.delete()
            throw IllegalStateException("기존 파일을 바꿀 수 없다.")
        }
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
    }

    /** 같은 직원의 날짜가 다른 옛 파일을 지운다. 새 파일이 전체 내역을 갖고 있다. */
    private fun deleteOtherFiles(context: Context, employee: String, keep: String) {
        val suffix = suffixOf(employee)
        downloadFiles(context)
            .filter { it.name != keep && it.name.startsWith(PREFIX) && it.name.endsWith(suffix) }
            .forEach { remove(context, it) }
    }

    private data class StoredFile(val name: String, val uri: Uri?, val file: File?)

    private fun suffixOf(employee: String): String = "_${ReceiptFormat.sanitizeName(employee)}.xlsx"

    private fun fileNamesOf(context: Context, employee: String): List<String> {
        if (employee.isBlank()) return emptyList()
        val suffix = suffixOf(employee)
        return downloadFiles(context)
            .map { it.name }
            .filter { it.startsWith(PREFIX) && it.endsWith(suffix) }
    }

    private fun downloadFiles(context: Context): List<StoredFile> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return publicFolder().listFiles()
                ?.map { StoredFile(it.name, null, it) }
                .orEmpty()
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
        )
        val selection = "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?"
        val files = mutableListOf<StoredFile>()
        context.contentResolver
            .query(collection, projection, selection, arrayOf("$FOLDER%"), null)
            ?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameColumn) ?: continue
                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(idColumn))
                    files += StoredFile(name, uri, null)
                }
            }
        return files
    }

    private fun remove(context: Context, file: StoredFile): Boolean {
        val uri = file.uri
        if (uri != null) {
            return runCatching { context.contentResolver.delete(uri, null, null) }
                .getOrDefault(0) > 0
        }
        return file.file?.delete() == true
    }

    @Suppress("DEPRECATION")
    private fun publicFolder(): File =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
}
