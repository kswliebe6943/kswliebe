package com.zoomtech.receipt.ui

import android.app.Application
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zoomtech.receipt.data.AppSettings
import com.zoomtech.receipt.data.Entry
import com.zoomtech.receipt.data.EntryStore
import com.zoomtech.receipt.data.GeminiReceipt
import com.zoomtech.receipt.data.PhotoHash
import com.zoomtech.receipt.data.ReceiptFields
import com.zoomtech.receipt.data.ReceiptFormat
import com.zoomtech.receipt.data.SavedFile
import com.zoomtech.receipt.data.XlsxReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** 화면 단계. 뒤로가기·앞으로가기는 이 값의 기록으로 움직인다. */
enum class Page {
    /** 홈: 사진 넣기와 누적 내역 */
    Home,

    /** 인식 결과 확인·수정 */
    Review,

    /** 저장 결과 */
    Result,
}

/** 하단 탭. 화면 왼쪽부터 스캔·내역조회·최종내역 순서다. */
enum class Tab {
    /** 영수증 촬영·갤러리 선택과 인식 */
    Scan,

    /** 저장된 지출 내역과 직원명 */
    History,

    /** 누적 요약과 엑셀 파일 */
    Final,
}

/** 사용자가 화면에서 고치는 값. 금액은 글자로 들고 있다가 저장할 때 숫자로 바꾼다. */
data class Draft(
    val date: String = "",
    val item: String = "",
    val description: String = "",
    val vendor: String = "",
    val amountText: String = "",
) {
    val amount: Int? get() = amountText.filter { it.isDigit() }.toIntOrNull()

    fun toFields(): ReceiptFields = ReceiptFields(
        date = date.trim(),
        item = item.trim(),
        description = description.trim(),
        vendor = vendor.trim(),
        amount = amount ?: 0,
    )

    companion object {
        fun from(fields: ReceiptFields) = Draft(
            date = fields.date,
            item = fields.item,
            description = fields.description,
            vendor = fields.vendor,
            amountText = if (fields.amount == 0) "" else fields.amount.toString(),
        )
    }
}

/** 뒤로가기·앞으로가기 기록 한 칸. 탭과 화면 단계를 같이 기억한다. */
data class Spot(val tab: Tab, val page: Page)

/** 카드 한 장의 상태 */
sealed interface ItemSave {
    data object Pending : ItemSave
    data object Reading : ItemSave
    data object Saving : ItemSave
    data object Saved : ItemSave
    data class Failed(val message: String) : ItemSave
}

/** 확인 화면의 영수증 한 장 */
data class DraftItem(
    val key: Long,
    val index: Int = 0,
    val fileName: String = "",
    val draft: Draft = Draft(),
    val preview: Bitmap? = null,
    val sourceUri: Uri? = null,
    val readError: String? = null,
    val included: Boolean = true,
    val save: ItemSave = ItemSave.Pending,
    /** 어느 사진에서 왔는지 가리는 표식 */
    val photoHash: String = "",
    /** 같은 내용이 이미 있으면 그 안내 글자 */
    val duplicate: String? = null,
    /** 사용자가 "그래도 저장" 을 눌렀는지 */
    val duplicateAllowed: Boolean = false,
) {
    val saved: Boolean get() = save is ItemSave.Saved

    /** 중복 안내가 떠 있고 아직 허락하지 않은 상태 */
    val blocked: Boolean get() = duplicate != null && !duplicateAllowed

    val saveable: Boolean
        get() = !saved && save !is ItemSave.Saving &&
            (readError != null || (draft.toFields().valid && !blocked))
}

/** 저장 결과 요약 */
data class SaveSummary(
    val savedCount: Int = 0,
    val failedCount: Int = 0,
    val fileName: String? = null,
    val filePath: String? = null,
    val writtenDate: String? = null,
    val period: String? = null,
    val totalCount: Int = 0,
    val totalAmount: Int = 0,
    val messages: List<String> = emptyList(),
)

/** 마지막 엑셀 생성·갱신 결과. 최종내역 화면의 상태 안내에 쓴다. */
data class ExcelExportResult(
    val success: Boolean,
    val message: String,
    val timeLabel: String,
    val path: String? = null,
)

/** 사진을 차례로 읽는 중인 상태 */
data class Analyzing(val done: Int, val total: Int, val label: String)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val settings = AppSettings(app)
    private val store = EntryStore(app)

    var employeeName by mutableStateOf(settings.employeeName)
        private set

    var page by mutableStateOf(Page.Home)
        private set

    /** 지금 보고 있는 하단 탭 */
    var tab by mutableStateOf(Tab.Scan)
        private set

    /** 다크 모드 여부. 기본은 다크이고, 바꾸면 폰에 저장한다. */
    var darkTheme by mutableStateOf(settings.darkMode)
        private set

    /** 뒤로 갈 곳. 마지막 값이 바로 앞 화면이다. */
    private val backStack = mutableStateListOf<Spot>()

    /** 앞으로 갈 곳. */
    private val forwardStack = mutableStateListOf<Spot>()

    val canGoBack: Boolean get() = backStack.isNotEmpty()

    val canGoForward: Boolean get() = forwardStack.isNotEmpty()

    /** 확인 화면의 카드 목록 */
    var items by mutableStateOf<List<DraftItem>>(emptyList())
        private set

    /** 폰에 쌓인 내역 전체 */
    var entries by mutableStateOf<List<Entry>>(emptyList())
        private set

    var busy by mutableStateOf(false)
        private set

    var progress by mutableStateOf<String?>(null)
        private set

    /** 사진을 읽는 중이면 null 이 아니다. */
    var analyzing by mutableStateOf<Analyzing?>(null)
        private set

    /** 사진을 넣지 못했을 때의 안내 */
    var failure by mutableStateOf<String?>(null)
        private set

    /** 중복 사진처럼 잠깐 보여줄 안내 */
    var notice by mutableStateOf<String?>(null)
        private set

    /** 화면 아래에 잠깐 띄우는 안내. 엑셀 열기 결과를 알린다. */
    var message by mutableStateOf<String?>(null)
        private set

    /** 마지막 저장 결과 */
    var summary by mutableStateOf<SaveSummary?>(null)
        private set

    /** Download 폴더에 있는 마지막 xlsx */
    var outputFile by mutableStateOf<SavedFile?>(null)
        private set

    /** 엑셀 파일을 만드는 중인지 */
    var isCreatingExcel by mutableStateOf(false)
        private set

    /** 마지막 엑셀 생성·갱신 결과 */
    var lastExcelExport by mutableStateOf<ExcelExportResult?>(null)
        private set

    val apiReady: Boolean = GeminiReceipt.keyReady

    private var keySeed = 0L
    private var fileJob: Job? = null

    val totalAmount: Int get() = entries.sumOf { it.amount }

    val writtenDate: String
        get() = entries.maxOfOrNull { it.savedAt }
            ?.let { ReceiptFormat.writtenDate(ReceiptFormat.localDateOf(it)) }
            ?: ReceiptFormat.writtenDate(LocalDate.now())

    val period: String get() = ReceiptFormat.periodText(entries, LocalDate.now())

    /** 저장하면 만들어질 파일 이름 */
    val nextFileName: String
        get() = ReceiptFormat.fileName(employeeName, LocalDate.now())

    /** 화면에 보여줄 저장 위치. 만들 파일이 아니라 실제로 있는 파일을 먼저 보여준다. */
    val savedPath: String
        get() = outputFile?.path ?: XlsxReport.displayPath(nextFileName)

    /** 저장할 카드 수 (중복 의심 카드는 빼고 센다) */
    val includedCount: Int get() = items.count { it.included && !it.saved && !it.blocked }

    val includedAmount: Int
        get() = items.filter { it.included && !it.saved && !it.blocked }
            .sumOf { it.draft.amount ?: 0 }

    /** 중복 안내가 떠 있는 카드 수 */
    val duplicateCount: Int get() = items.count { it.blocked && !it.saved }

    /** 아직 저장하지 않은 카드 수 */
    val draftCount: Int get() = items.count { it.save !is ItemSave.Saved }

    val canSave: Boolean get() = employeeName.isNotBlank()

    init {
        AppPalette.apply(darkTheme)
        viewModelScope.launch {
            entries = withContext(Dispatchers.IO) { store.load() }
            val saved = withContext(Dispatchers.IO) {
                XlsxReport.findSaved(getApplication(), employeeName)
            }
            outputFile = saved
            // 옛 형식으로 남은 파일이 있으면 지금 양식으로 다시 만든다.
            // 저장을 누르지 않아도 Download 의 파일이 회사 양식으로 맞춰진다.
            if (saved != null && entries.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        XlsxReport.refresh(getApplication(), entries, saved, employeeName)
                    }
                }
            }
            refreshDuplicates()
        }
    }

    // ---------------------------------------------------------------- 이동

    private fun here(): Spot = Spot(tab, page)

    private fun moveTo(next: Spot) {
        if (next == here()) return
        backStack.add(here())
        tab = next.tab
        page = next.page
        forwardStack.clear()
    }

    fun goBack() {
        if (backStack.isEmpty()) return
        forwardStack.add(0, here())
        val prev = backStack.removeAt(backStack.lastIndex)
        tab = prev.tab
        page = prev.page
    }

    fun goForward() {
        if (forwardStack.isEmpty()) return
        backStack.add(here())
        val next = forwardStack.removeAt(0)
        tab = next.tab
        page = next.page
    }

    private fun navigate(next: Page) = moveTo(Spot(tab, next))

    /** 하단 탭을 바꾼다. 뒤로가기·앞으로가기 기록에 남는다. */
    fun selectTab(next: Tab) {
        moveTo(Spot(next, if (next == Tab.Scan) page else Page.Home))
    }

    /** 내역조회에서 확인 화면으로 간다. */
    fun openReviewFromHistory() {
        if (items.isEmpty()) return
        moveTo(Spot(Tab.Scan, Page.Review))
    }

    /** 홈에서 작성 중인 내역을 다시 연다. */
    fun openReview() {
        if (items.isNotEmpty()) moveTo(Spot(Tab.Scan, Page.Review))
    }

    /** 처음 화면으로 돌아가 새 영수증을 받을 준비를 한다. */
    fun startOver() {
        items = emptyList()
        failure = null
        notice = null
        backStack.clear()
        forwardStack.clear()
        page = Page.Home
        tab = Tab.Scan
    }

    fun dismissNotice() {
        notice = null
    }

    // ---------------------------------------------------------------- 테마

    /** 다크 ↔ 화이트 모드를 바꾸고 폰에 저장한다. */
    fun toggleTheme() {
        darkTheme = !darkTheme
        settings.darkMode = darkTheme
        AppPalette.apply(darkTheme)
    }

    // ---------------------------------------------------------------- 설정

    fun updateEmployeeName(value: String) {
        employeeName = value
        settings.employeeName = value
        refreshFileInfo()
    }

    private fun refreshFileInfo() {
        fileJob?.cancel()
        fileJob = viewModelScope.launch {
            delay(300)
            outputFile = withContext(Dispatchers.IO) {
                XlsxReport.findSaved(getApplication(), employeeName)
            }
        }
    }

    // ---------------------------------------------------------------- 인식

    /**
     * 갤러리/카메라 사진 여러 장. 한 장씩 차례로 분석한다.
     *
     * 이미 넣은 사진과 같은 사진이면 Gemini 를 부르지 않고 한 장만 남긴다.
     */
    fun submitImages(uris: List<Uri>) {
        if (uris.isEmpty() || busy || analyzing != null) return
        if (!apiReady) {
            failure = "앱에 Gemini API 키가 없다. android/local.properties 의 GEMINI_API_KEY 를 확인한다."
            return
        }

        failure = null
        notice = null
        items = emptyList()
        analyzing = Analyzing(0, uris.size, "사진을 읽는 중")

        viewModelScope.launch {
            val results = mutableListOf<DraftItem>()
            // 이미 저장한 사진 + 이번에 넣은 사진의 표식
            val knownHashes = entries.mapNotNull { it.photoHash.takeIf(String::isNotBlank) }.toMutableSet()
            var skipped = 0

            for ((index, uri) in uris.withIndex()) {
                val key = nextKey()
                analyzing = Analyzing(index, uris.size, "사진을 여는 중")

                val attempt = withContext(Dispatchers.IO) { runCatching { readImage(uri, index) } }
                val image = attempt.getOrNull()
                if (image == null) {
                    val reason = "사진을 열 수 없다: " +
                        (attempt.exceptionOrNull()?.message ?: "알 수 없는 오류")
                    results += DraftItem(
                        key = key,
                        index = index,
                        fileName = "사진 ${index + 1}",
                        readError = reason,
                        included = false,
                        save = ItemSave.Failed(reason),
                    )
                    items = results.toList()
                    analyzing = Analyzing(index + 1, uris.size, "분석 중")
                    continue
                }

                val hash = PhotoHash.of(image.bytes)
                if (hash.isNotEmpty() && !knownHashes.add(hash)) {
                    // 같은 사진은 한 번만 읽는다. API 를 부르지 않는다.
                    skipped++
                    analyzing = Analyzing(index + 1, uris.size, "같은 사진은 건너뜀")
                    continue
                }

                analyzing = Analyzing(index, uris.size, "분석 중: ${image.fileName}")
                val outcome = withContext(Dispatchers.IO) { GeminiReceipt.analyze(image.bytes) }
                val fields = outcome.fields
                results += DraftItem(
                    key = key,
                    index = index,
                    fileName = image.fileName,
                    draft = fields?.let { Draft.from(it) } ?: Draft(),
                    preview = image.bitmap,
                    sourceUri = uri,
                    photoHash = hash,
                    readError = if (outcome.success && fields != null) null
                    else (outcome.error ?: "인식에 실패했다."),
                    included = outcome.success && fields != null,
                    save = if (outcome.success) ItemSave.Pending
                    else ItemSave.Failed(outcome.error ?: "인식에 실패했다."),
                )

                items = results.toList()
                refreshDuplicates()
                analyzing = Analyzing(index + 1, uris.size, "분석 중")
                if (index < uris.lastIndex) delay(GAP_MS)
            }

            analyzing = null
            refreshDuplicates()
            if (skipped > 0) {
                notice = "같은 사진 ${skipped}장을 건너뛰었습니다. 한 장만 남겼습니다."
            }
            if (items.isEmpty()) {
                failure = if (skipped > 0) {
                    "새 사진이 없습니다. 다른 사진을 넣어 주세요."
                } else {
                    "영수증 사진을 읽지 못했다."
                }
            } else {
                navigate(Page.Review)
            }
        }
    }

    /** 한 장만. 같은 흐름을 쓴다. */
    fun submitImage(uri: Uri) = submitImages(listOf(uri))

    /** 인식에 실패한 카드를 다시 분석한다. */
    fun retryItem(key: Long) {
        if (busy) return
        val target = items.firstOrNull { it.key == key } ?: return
        val uri = target.sourceUri
        if (uri == null) {
            enableManual(key)
            return
        }

        busy = true
        viewModelScope.launch {
            setItem(target.key) { it.copy(save = ItemSave.Reading) }
            val image = withContext(Dispatchers.IO) { runCatching { readImage(uri, target.index) }.getOrNull() }
            val outcome = image?.let { withContext(Dispatchers.IO) { GeminiReceipt.analyze(it.bytes) } }
            val fields = outcome?.fields
            setItem(target.key) {
                if (outcome != null && outcome.success && fields != null) {
                    it.copy(
                        draft = Draft.from(fields),
                        preview = image?.bitmap,
                        photoHash = it.photoHash.ifBlank { image?.bytes?.let(PhotoHash::of) ?: "" },
                        readError = null,
                        included = true,
                        save = ItemSave.Pending,
                    )
                } else {
                    val message = outcome?.error ?: "사진을 열 수 없다."
                    it.copy(save = ItemSave.Failed(message), readError = it.readError ?: message)
                }
            }
            refreshDuplicates()
            busy = false
        }
    }

    /** 실패한 카드를 직접 입력할 수 있게 연다. */
    fun enableManual(key: Long) {
        setItem(key) { it.copy(readError = null, included = true, save = ItemSave.Pending) }
        refreshDuplicates()
    }

    // ---------------------------------------------------------------- 수정

    fun updateDraft(key: Long, draft: Draft) {
        setItem(key) { it.copy(draft = draft) }
        refreshDuplicates()
    }

    fun toggleIncluded(key: Long) {
        setItem(key) { if (it.saved) it else it.copy(included = !it.included) }
    }

    /** 중복 안내를 봤으니 이번에는 그대로 저장한다. */
    fun allowDuplicate(key: Long) {
        setItem(key) { it.copy(duplicateAllowed = true) }
    }

    fun removeItem(key: Long) {
        items = items.filterNot { it.key == key }
        refreshDuplicates()
        if (items.isEmpty()) {
            backStack.clear()
            forwardStack.clear()
            page = Page.Home
        }
    }

    // ---------------------------------------------------------------- 저장

    fun saveAll() {
        saveItems(items.filter { it.included && it.saveable })
    }

    fun saveOne(key: Long) {
        val target = items.firstOrNull { it.key == key } ?: return
        if (target.included && target.saveable) saveItems(listOf(target))
    }

    private fun saveItems(targets: List<DraftItem>) {
        if (busy || targets.isEmpty()) return
        if (!canSave) return

        busy = true
        viewModelScope.launch {
            targets.forEach { setItem(it.key) { item -> item.copy(save = ItemSave.Saving) } }

            val now = System.currentTimeMillis()
            var id = withContext(Dispatchers.IO) { store.nextId() }
            val newEntries = targets.map { item ->
                val fields = item.draft.toFields()
                Entry(
                    id = id++,
                    date = fields.date,
                    item = fields.item,
                    description = fields.description,
                    vendor = fields.vendor,
                    amount = fields.amount,
                    savedAt = now,
                    photoHash = item.photoHash,
                )
            }

            val all = withContext(Dispatchers.IO) { store.append(newEntries) }
            entries = all
            targets.forEach { setItem(it.key) { item -> item.copy(save = ItemSave.Saved) } }

            progress = "Download 폴더에 엑셀 파일을 쓰는 중"
            var saved: SavedFile? = null
            var error: String? = null
            try {
                saved = withContext(Dispatchers.IO) {
                    XlsxReport.write(getApplication(), all, employeeName)
                }
                outputFile = saved
                settings.lastFilePath = saved.path
            } catch (e: Exception) {
                error = "엑셀 파일을 만들지 못했다: ${e.message ?: "알 수 없는 오류"}"
            }
            progress = null
            busy = false
            refreshDuplicates()

            summary = SaveSummary(
                savedCount = targets.size,
                failedCount = if (saved == null) 1 else 0,
                fileName = saved?.name,
                filePath = saved?.path,
                writtenDate = ReceiptFormat.writtenDate(ReceiptFormat.localDateOf(now)),
                period = ReceiptFormat.periodText(all, ReceiptFormat.localDateOf(now)),
                totalCount = all.size,
                totalAmount = all.sumOf { it.amount },
                messages = listOfNotNull(error),
            )
            moveTo(Spot(Tab.Scan, Page.Result))
        }
    }

    /**
     * 이미 저장된 내역 전체로 Download 폴더의 엑셀을 다시 만든다.
     * 같은 이름이면 덮어쓰고, 날짜가 다른 옛 파일은 지운다.
     */
    fun exportAll() {
        if (busy || isCreatingExcel || analyzing != null) return
        if (entries.isEmpty()) {
            message = "먼저 저장한 내역이 있어야 엑셀을 만들 수 있습니다."
            return
        }
        if (!canSave) {
            message = "먼저 내역조회에서 내 이름을 넣으세요. 이름으로 파일을 만듭니다."
            return
        }

        busy = true
        isCreatingExcel = true
        progress = "Download 폴더에 엑셀 파일을 쓰는 중"
        viewModelScope.launch {
            val all = entries
            val now = System.currentTimeMillis()
            var saved: SavedFile? = null
            var error: String? = null
            try {
                saved = withContext(Dispatchers.IO) {
                    XlsxReport.write(getApplication(), all, employeeName)
                }
                outputFile = saved
                settings.lastFilePath = saved.path
            } catch (e: Exception) {
                error = "엑셀 파일을 만들지 못했다: ${e.message ?: "알 수 없는 오류"}"
            }
            val doneAt = System.currentTimeMillis()
            val timeLabel = java.time.Instant.ofEpochMilli(doneAt)
                .atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
            progress = null
            busy = false
            isCreatingExcel = false

            if (saved != null) {
                lastExcelExport = ExcelExportResult(
                    success = true,
                    message = "엑셀 파일이 생성되었습니다.",
                    timeLabel = timeLabel,
                    path = saved.path,
                )
                message = "엑셀 파일이 생성되었습니다.\n${saved.path}"
            } else {
                val failureMessage = error ?: "엑셀 파일을 만들지 못했다."
                lastExcelExport = ExcelExportResult(
                    success = false,
                    message = failureMessage,
                    timeLabel = timeLabel,
                )
                message = failureMessage
            }

            summary = SaveSummary(
                savedCount = if (saved == null) 0 else all.size,
                failedCount = if (saved == null) 1 else 0,
                fileName = saved?.name,
                filePath = saved?.path,
                writtenDate = ReceiptFormat.writtenDate(ReceiptFormat.localDateOf(now)),
                period = ReceiptFormat.periodText(all, ReceiptFormat.localDateOf(now)),
                totalCount = all.size,
                totalAmount = all.sumOf { it.amount },
                messages = listOfNotNull(error),
            )
        }
    }

    /**
     * 최신 엑셀 파일을 만든 뒤 공유 창을 연다.
     * 카카오톡·문자·메일·드라이브 같은 기기의 공유 앱 목록이 뜬다.
     */
    fun shareOutput() {
        if (busy || analyzing != null) return
        if (entries.isEmpty()) {
            message = "먼저 저장한 내역이 있어야 공유할 수 있습니다."
            return
        }
        if (!canSave) {
            message = "먼저 내역조회에서 내 이름을 넣으세요. 이름으로 파일을 만듭니다."
            return
        }

        busy = true
        progress = "공유할 엑셀 파일을 준비하는 중"
        viewModelScope.launch {
            val app = getApplication<Application>()
            var uri: Uri? = null
            var error: String? = null
            try {
                uri = withContext(Dispatchers.IO) {
                    XlsxReport.shareUri(app, entries, employeeName)
                }
                if (uri == null) error = "공유할 파일을 만들지 못했다."
            } catch (e: Exception) {
                error = "공유할 파일을 만들지 못했다: ${e.message ?: "알 수 없는 오류"}"
            }
            if (uri != null) {
                outputFile = withContext(Dispatchers.IO) {
                    XlsxReport.findSaved(app, employeeName)
                }
            }
            progress = null
            busy = false

            val shareUri = uri
            if (shareUri == null) {
                message = error ?: "공유할 파일을 만들지 못했다."
                return@launch
            }

            val send = Intent(Intent.ACTION_SEND).apply {
                type = XLSX_MIME
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_SUBJECT, nextFileName)
                putExtra(Intent.EXTRA_TITLE, nextFileName)
                clipData = ClipData.newUri(app.contentResolver, nextFileName, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, "지출결의서 공유").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val opened = runCatching { app.startActivity(chooser) }.isSuccess
            if (!opened) {
                message = "공유 창을 열지 못했습니다."
            }
        }
    }

    // ---------------------------------------------------------------- 엑셀 열기

    /** Download 폴더에 저장한 엑셀을 다른 앱에서 연다. 없거나 열 앱이 없으면 안내한다. */
    fun openOutput() {
        if (busy) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) { XlsxReport.openUri(app, employeeName) }
            if (uri == null) {
                message = if (employeeName.isBlank()) {
                    "먼저 내 이름을 넣으세요. 이름으로 파일을 찾습니다."
                } else {
                    "아직 저장한 엑셀 파일이 없습니다. 먼저 저장하세요."
                }
                return@launch
            }

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, XLSX_MIME)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            // 열 수 있는 앱이 있는지 먼저 본다. 없으면 시스템 창 대신 우리 안내를 띄운다.
            val canOpen = withContext(Dispatchers.IO) {
                app.packageManager
                    .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    .isNotEmpty()
            }
            if (!canOpen) {
                message = "이 폰에는 엑셀 파일을 열 수 있는 앱이 없습니다. " +
                    "Download 폴더에서 열어 주세요."
                return@launch
            }

            val opened = runCatching {
                app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess

            if (!opened) {
                message = "엑셀 파일을 열지 못했습니다. Download 폴더에서 열어 주세요."
            }
        }
    }

    /** 안내를 닫는다. */
    fun clearMessage() {
        message = null
    }

    // ---------------------------------------------------------------- 중복 확인

    /**
     * 카드의 날짜·지출처명·금액이 이미 저장된 내역이나 다른 카드와 같으면 안내를 붙인다.
     * 저장은 막되, "그래도 저장" 을 누르면 풀린다.
     */
    private fun refreshDuplicates() {
        if (items.isEmpty()) return
        val savedKeys = entries.mapNotNull { it.contentKey() }.toSet()
        val seenInBatch = HashSet<String>()

        items = items.map { item ->
            if (item.saved) return@map item
            val fields = item.draft.toFields()
            if (!fields.valid) return@map item.copy(duplicate = null)

            val key = "${ReceiptFormat.normalizeDate(fields.date)}|" +
                "${fields.vendor.trim().lowercase()}|${fields.amount}"
            val message = when {
                key in savedKeys ->
                    "이미 저장된 내역과 같습니다. 같은 내용입니다. 다시 확인하세요."

                !seenInBatch.add(key) ->
                    "이번에 넣은 다른 사진과 내용이 같습니다. 다시 확인하세요."

                else -> null
            }
            item.copy(duplicate = message)
        }
    }

    // ---------------------------------------------------------------- 내부

    private fun nextKey(): Long = ++keySeed

    private fun setItem(key: Long, change: (DraftItem) -> DraftItem) {
        items = items.map { if (it.key == key) change(it) else it }
    }

    private data class LoadedImage(
        val bytes: ByteArray,
        val fileName: String,
        val bitmap: Bitmap?,
    )

    private fun readImage(uri: Uri, index: Int): LoadedImage {
        val resolver = getApplication<Application>().contentResolver
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("이미지를 읽을 수 없다.")

        val name = uri.lastPathSegment?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() && it.contains('.') }
            ?: "receipt_${index + 1}.jpg"

        return LoadedImage(bytes, name, decodePreview(bytes))
    }

    private fun decodePreview(bytes: ByteArray): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 720 || bounds.outHeight / sample > 720) {
            sample *= 2
        }
        BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }.getOrNull()

    /** 카메라 촬영용 임시 파일 Uri 를 만든다. */
    fun newCameraUri(): Uri {
        val dir = File(getApplication<Application>().cacheDir, "images").apply { mkdirs() }
        val file = File.createTempFile("receipt_", ".jpg", dir)
        return androidx.core.content.FileProvider.getUriForFile(
            getApplication(),
            "${getApplication<Application>().packageName}.fileprovider",
            file,
        )
    }

    private companion object {
        /** 무료 호출 한도를 넘지 않게 사진 사이에 쉰다. */
        const val GAP_MS = 600L

        /** xlsx 파일 형식 이름. 다른 앱에 알려 준다. */
        const val XLSX_MIME =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    }
}
