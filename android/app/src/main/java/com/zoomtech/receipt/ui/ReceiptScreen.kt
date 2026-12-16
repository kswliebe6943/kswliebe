package com.zoomtech.receipt.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zoomtech.receipt.R
import com.zoomtech.receipt.data.ReceiptFormat
import kotlinx.coroutines.launch

/** 한 번에 고를 수 있는 사진 수 */
private const val MAX_PICK = 15

/** 둥근 카드 모서리 */
private val CardShape = RoundedCornerShape(20.dp)

private val PanelShape = RoundedCornerShape(14.dp)

private val FieldShape = RoundedCornerShape(12.dp)

/** 버튼이 눌렸을 때 줄어드는 크기 */
private const val PRESS_SCALE = 0.96f

/** 스캔 라인이 위에서 아래로 내려가는 시간 */
private const val SCAN_SWEEP_MS = 1700

@Composable
fun ReceiptScreen(vm: MainViewModel) {
    val context = LocalContext.current
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val saveWithPermission = rememberStorageGate()
    val snackbar = remember { SnackbarHostState() }

    // 사진 넣기 결과처럼 잠깐 보여주는 안내
    val message = vm.message
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            vm.clearMessage()
        }
    }

    // 엑셀 생성·갱신이 끝나면 Toast 로도 결과를 알린다.
    val exportResult = vm.lastExcelExport
    LaunchedEffect(exportResult) {
        if (exportResult != null) {
            Toast.makeText(context, exportResult.message, Toast.LENGTH_LONG).show()
        }
    }

    val multiLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)
    ) { uris ->
        if (uris.isNotEmpty()) vm.submitImages(uris)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) vm.submitImage(uri)
    }

    val takePhoto: () -> Unit = {
        val uri = runCatching { vm.newCameraUri() }.getOrNull()
        if (uri == null) {
            Toast.makeText(context, "카메라를 열 수 없습니다.", Toast.LENGTH_SHORT).show()
        } else {
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }
    }
    val pickMany: () -> Unit = { pick(multiLauncher) }

    // 뒤로가기는 하위 화면에서만 동작한다. 저장하지 않은 입력이 있으면 먼저 확인한다.
    val subScreen = vm.tab == Tab.Scan && vm.page != Page.Home
    val hasUnsavedInput = vm.items.any { it.save !is ItemSave.Saved }
    var confirmLeave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val leave: (() -> Unit) -> Unit = { action ->
        if (subScreen && hasUnsavedInput) confirmLeave = action else action()
    }
    val requestBack: () -> Unit = { if (vm.canGoBack) leave { vm.goBack() } }
    BackHandler(enabled = subScreen) { requestBack() }

    val inputEnabled = !vm.busy && vm.analyzing == null

    Scaffold(
        containerColor = AppPalette.Background,
        topBar = { AppHeader(vm, onBack = requestBack, onForward = vm::goForward) },
        bottomBar = {
            Column {
                if (vm.tab == Tab.Scan) {
                    when (vm.page) {
                        Page.Home -> Unit

                        Page.Review -> BottomActionBar {
                            PressButton(
                                onClick = { saveWithPermission { vm.saveAll() } },
                                enabled = !vm.busy && vm.includedCount > 0 && vm.canSave,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(AppIcons.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Download 폴더에 저장 (${vm.includedCount}건)")
                            }
                        }

                        Page.Result -> BottomActionBar {
                            PressButton(
                                onClick = vm::openOutput,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(AppIcons.Excel, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("엑셀 파일 열기")
                            }
                        }
                    }
                }
                BottomTabBar(
                    current = vm.tab,
                    onSelect = { next ->
                        if (next != vm.tab) leave { vm.selectTab(next) } else vm.selectTab(next)
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (vm.tab) {
                Tab.Scan -> when (vm.page) {
                    Page.Home -> HomeContent(
                        vm = vm,
                        onCamera = takePhoto,
                        onPick = pickMany,
                        inputEnabled = inputEnabled,
                    )

                    Page.Review -> ReviewContent(vm, saveWithPermission)
                    Page.Result -> ResultContent(vm, onNew = { leave { vm.startOver() } })
                }

                Tab.History -> HistoryContent(vm)
                Tab.Final -> FinalContent(vm)
            }
        }
    }

    confirmLeave?.let { action ->
        AlertDialog(
            onDismissRequest = { confirmLeave = null },
            title = { Text("저장하지 않은 입력이 있습니다") },
            text = { Text("저장하지 않고 나가시겠습니까?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLeave = null
                        action()
                    },
                ) {
                    Text("나가기", color = AppPalette.Mint)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = null }) {
                    Text("취소", color = AppPalette.TextSecondary)
                }
            },
        )
    }
}

/**
 * 화면을 채우는 세로 스크롤 영역.
 * 내용이 짧으면 최소 높이를 화면 높이로 잡아 남는 공간을 weight 요소가 채운다.
 * 내용이 길면 그대로 스크롤된다.
 */
@Composable
private fun FillingColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight)
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/**
 * 카드 안을 화면 높이에 맞춰 채우는 세로 스크롤 영역.
 * 내용이 짧으면 카드 높이만큼 늘어나 weight 요소가 남는 공간을 채운다.
 */
@Composable
private fun FillingCardColumn(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val viewportHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight)
                .padding(contentPadding),
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}

@Composable
private fun HomeContent(
    vm: MainViewModel,
    onCamera: () -> Unit,
    onPick: () -> Unit,
    inputEnabled: Boolean,
) {
    // 사진 넣기 카드는 내용 높이에 맞춘다.
    FillingColumn {
        if (!vm.apiReady) ApiKeyWarningCard()
        vm.failure?.let { NoticeCard(it) }
        vm.notice?.let { PhotoNoticeCard(it, vm::dismissNotice) }
        PhotoCard(
            onCamera = onCamera,
            onPick = onPick,
            enabled = inputEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
        vm.analyzing?.let { state -> AnalyzingCard(state) }
        if (vm.draftCount > 0 && vm.analyzing == null) {
            DraftCard(vm.draftCount, vm::openReview)
        }
        SettlementStatusCard(vm)
    }
}

@Composable
private fun ReviewContent(vm: MainViewModel, saveWithPermission: (() -> Unit) -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            vm.notice?.let { message -> item { PhotoNoticeCard(message, vm::dismissNotice) } }
            item { ReviewHeaderCard(vm) }
            items(vm.items, key = { it.key }) { item ->
                ItemCard(
                    vm = vm,
                    item = item,
                    onSaveOne = { saveWithPermission { vm.saveOne(item.key) } },
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        ) {
            SaveAllCard(vm, onSaveAll = { saveWithPermission { vm.saveAll() } })
        }
    }
}

@Composable
private fun ResultContent(vm: MainViewModel, onNew: () -> Unit) {
    val summary = vm.summary ?: return
    FillingColumn {
        ResultCard(summary)
        Spacer(Modifier.weight(1f))
        ResultActions(
            onOpen = vm::openOutput,
            onNew = onNew,
            onBack = vm::goBack,
        )
    }
}

@Composable
private fun HistoryContent(vm: MainViewModel) {
    val duplicateGroups = vm.entries
        .filter { it.contentKey() != null }
        .groupBy { it.contentKey() ?: "" }
        .values
        .filter { it.size > 1 }
    val onAddReceipt = { vm.selectTab(Tab.Scan) }
    if (vm.entries.isEmpty()) {
        FillingColumn {
            EmployeeNameCard(vm, modifier = Modifier.fillMaxWidth())
            vm.notice?.let { PhotoNoticeCard(it, vm::dismissNotice) }
            if (vm.duplicateCount > 0) {
                DuplicateDraftCard(vm.duplicateCount, vm::openReviewFromHistory)
            }
            EmptyHistoryCard(onAdd = onAddReceipt, modifier = Modifier.fillMaxWidth().weight(1f))
        }
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { EmployeeNameCard(vm, modifier = Modifier.fillMaxWidth()) }
            vm.notice?.let { message ->
                item { PhotoNoticeCard(message, vm::dismissNotice) }
            }
            if (vm.duplicateCount > 0) {
                item { DuplicateDraftCard(vm.duplicateCount, vm::openReviewFromHistory) }
            }
            if (duplicateGroups.isNotEmpty()) {
                item { SavedDuplicateCard(duplicateGroups) }
            }
            item { SavedEntriesCard(vm, modifier = Modifier.fillMaxWidth()) }
            item {
                Text(
                    "상세 내역 (${vm.entries.size}건)",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = AppPalette.TextPrimary,
                    modifier = Modifier.padding(start = 2.dp, top = 2.dp),
                )
            }
            itemsIndexed(vm.entries.reversed()) { index, entry ->
                HistoryEntryCard(
                    entry = entry,
                    number = vm.entries.size - index,
                    highlight = index == 0,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
        ) {
            PressButton(
                onClick = onAddReceipt,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
            ) {
                Icon(AppIcons.Scan, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("영수증 추가", style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp))
            }
        }
    }
}

@Composable
private fun FinalContent(vm: MainViewModel) {
    val saveWithPermission = rememberStorageGate()
    FillingColumn {
        FinalSummaryCard(vm, modifier = Modifier.fillMaxWidth())
        FinalStatusCard(vm)
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            vm.lastExcelExport?.let {
                ExcelExportBanner(it, modifier = Modifier.fillMaxWidth())
            }
            PressButton(
                onClick = { saveWithPermission { vm.exportAll() } },
                enabled = !vm.busy && !vm.isCreatingExcel && vm.entries.isNotEmpty() && vm.canSave,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
            ) {
                if (vm.isCreatingExcel) {
                    CircularProgressIndicator(
                        color = LocalContentColor.current,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "엑셀 만드는 중...",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                    )
                } else {
                    Icon(AppIcons.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "엑셀 파일 만들기 · 갱신",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                    )
                }
            }
            PressButton(
                onClick = vm::shareOutput,
                enabled = !vm.busy && vm.entries.isNotEmpty() && vm.canSave,
                container = AppPalette.Share,
                contentColor = AppPalette.OnShare,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
            ) {
                Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("엑셀 파일 공유", style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp))
            }
            PressOutlinedButton(
                onClick = vm::openOutput,
                accent = AppPalette.TextSecondary,
                contentColor = AppPalette.TextPrimary,
                container = AppPalette.SurfaceCard,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
            ) {
                Icon(
                    AppIcons.Open,
                    contentDescription = null,
                    tint = AppPalette.Mint,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("저장한 엑셀 열기", style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp))
            }
            Text(
                "공유를 누르면 최신 엑셀을 다시 만든 뒤 카카오톡·문자·메일 등으로 공유합니다.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp),
                color = AppPalette.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun pick(launcher: ActivityResultLauncher<PickVisualMediaRequest>) {
    launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
}

/**
 * Android 9 이하에서만 저장 권한을 묻는다. Android 10 이상은 MediaStore 로 권한이 필요 없다.
 */
@Composable
private fun rememberStorageGate(): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pending
        pending = null
        if (granted) {
            action?.invoke()
        } else {
            Toast.makeText(
                context,
                "저장 권한이 없어 Download 폴더에 쓸 수 없습니다.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    return remember(context, launcher) {
        val gate: (() -> Unit) -> Unit = { action ->
            val granted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                action()
            } else {
                pending = action
                launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        gate
    }
}

// ---------------------------------------------------------------- 눌림 손맛

/**
 * 주요 CTA 버튼. 누르면 스프링으로 0.96 배 줄어들고, 바탕색이 밝아지며 진동이 울린다.
 */
@Composable
private fun PressButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: Color = AppPalette.Emerald,
    contentColor: Color = AppPalette.OnEmerald,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) PRESS_SCALE else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 750f),
        label = "pressScale",
    )
    val tint by animateColorAsState(
        targetValue = when {
            !enabled -> container.copy(alpha = 0.28f)
            pressed -> container.copy(alpha = 0.78f)
            else -> container
        },
        label = "pressTint",
    )
    LaunchedEffect(pressed) {
        if (pressed) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(FieldShape)
            .background(tint)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (enabled) contentColor else contentColor.copy(alpha = 0.55f),
        ) {
            content()
        }
    }
}

/** 테두리만 두르는 보조 버튼. 누르면 민트빛이 살짝 깔리고 같은 스프링 손맛을 준다. */
@Composable
private fun PressOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = AppPalette.Mint,
    contentColor: Color = AppPalette.TextPrimary,
    container: Color = Color.Transparent,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) PRESS_SCALE else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 750f),
        label = "pressScale",
    )
    val tint by animateColorAsState(
        targetValue = if (pressed && enabled) accent.copy(alpha = 0.16f) else container,
        label = "pressTint",
    )
    LaunchedEffect(pressed) {
        if (pressed) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(FieldShape)
            .background(tint)
            .border(
                width = 1.dp,
                color = accent.copy(alpha = if (enabled) 0.6f else 0.22f),
                shape = FieldShape,
            )
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (enabled) contentColor else contentColor.copy(alpha = 0.45f),
        ) {
            content()
        }
    }
}

/** 아이콘 버튼에도 눌림 스프링과 진동을 준다 */
@Composable
private fun PressIconButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 750f),
        label = "iconPressScale",
    )
    LaunchedEffect(pressed) {
        if (pressed) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        content = content,
    )
}

/**
 * 카드를 누르면 살짝 줄어들고 반투명해지며 진동이 울린다.
 * 카드 안의 버튼을 누를 때는 버튼 쪽에서 먼저 처리하므로 이 효과가 겹치지 않는다.
 */
@Composable
private fun Modifier.cardPress(): Modifier {
    val haptics = LocalHapticFeedback.current
    val scale = remember { Animatable(1f) }
    val pressed = remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    return this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            alpha = if (pressed.value) 0.94f else 1f
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    pressed.value = true
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch {
                        scale.animateTo(
                            targetValue = PRESS_SCALE,
                            animationSpec = spring(dampingRatio = 0.42f, stiffness = 750f),
                        )
                    }
                    tryAwaitRelease()
                    pressed.value = false
                    scope.launch {
                        scale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.42f, stiffness = 700f),
                        )
                    }
                },
            )
        }
}

// ---------------------------------------------------------------- 상단 바

@Composable
private fun AppHeader(vm: MainViewModel, onBack: () -> Unit, onForward: () -> Unit) {
    Surface(color = AppPalette.BottomBar, shadowElevation = 10.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                AppPalette.Emerald.copy(alpha = 0.28f),
                                AppPalette.SurfaceSummary,
                                AppPalette.BottomBar,
                            ),
                        ),
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, AppPalette.CardBorder),
                ) {
                    Image(
                        painter = painterResource(R.drawable.zoomtech_first_logo_original),
                        contentDescription = "ZOOMTECH 로고",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .height(48.dp)
                            .width(120.dp),
                    )
                }
                Spacer(Modifier.width(9.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        "지출 정산",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 19.sp),
                        color = AppPalette.TextPrimary,
                        maxLines = 1,
                    )
                    Text(
                        screenLabel(vm),
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 14.sp),
                        color = AppPalette.Mint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PressIconButton(
                        onClick = onBack,
                        enabled = vm.canGoBack,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            AppIcons.Back,
                            contentDescription = "뒤로 가기",
                            tint = if (vm.canGoBack) AppPalette.TextPrimary
                            else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    PressIconButton(
                        onClick = onForward,
                        enabled = vm.canGoForward,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            AppIcons.Forward,
                            contentDescription = "앞으로 가기",
                            tint = if (vm.canGoForward) AppPalette.TextPrimary
                            else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    PressIconButton(
                        onClick = vm::toggleTheme,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            if (vm.darkTheme) AppIcons.Sun else AppIcons.Moon,
                            contentDescription = if (vm.darkTheme) "화이트 모드로 바꾸기" else "다크 모드로 바꾸기",
                            tint = AppPalette.Mint,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
            HorizontalDivider(color = AppPalette.CardBorder)
        }
    }
}

/** 화면 아래에 고정되는 액션 바. 핵심 버튼이 엄지 닿는 곳에 온다. */
@Composable
private fun BottomActionBar(content: @Composable RowScope.() -> Unit) {
    Surface(color = AppPalette.BottomBar, shadowElevation = 18.dp) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = AppPalette.CardBorder)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

private fun screenLabel(vm: MainViewModel): String = when (vm.tab) {
    Tab.Scan -> pageLabel(vm.page)
    Tab.History -> "내역조회 · 저장된 내역"
    Tab.Final -> "최종내역 · 누적 요약"
}

private fun pageLabel(page: Page): String = when (page) {
    Page.Home -> "스캔 · 영수증 넣기"
    Page.Review -> "확인 · 값 고치기"
    Page.Result -> "저장 완료"
}

// ---------------------------------------------------------------- 하단 3탭

/** 하단 고정 탭 바. 스캔·내역조회·최종내역 세 탭을 아이콘과 짧은 이름으로 보여준다. */
@Composable
private fun BottomTabBar(current: Tab, onSelect: (Tab) -> Unit) {
    Surface(color = AppPalette.BottomBar, shadowElevation = 12.dp) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = AppPalette.CardBorder)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomTabItem(
                    label = "스캔",
                    icon = AppIcons.Scan,
                    selected = current == Tab.Scan,
                    onClick = { onSelect(Tab.Scan) },
                    modifier = Modifier.weight(1f),
                )
                BottomTabItem(
                    label = "내역조회",
                    icon = AppIcons.Receipt,
                    selected = current == Tab.History,
                    onClick = { onSelect(Tab.History) },
                    modifier = Modifier.weight(1f),
                )
                BottomTabItem(
                    label = "최종내역",
                    icon = AppIcons.Excel,
                    selected = current == Tab.Final,
                    onClick = { onSelect(Tab.Final) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomTabItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESS_SCALE else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 750f),
        label = "tabPressScale",
    )
    val tint by animateColorAsState(
        targetValue = if (selected) AppPalette.Emerald.copy(alpha = 0.18f) else Color.Transparent,
        label = "tabTint",
    )
    LaunchedEffect(pressed) {
        if (pressed) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(FieldShape)
            .background(tint)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (selected) AppPalette.Mint else AppPalette.TextSecondary,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) AppPalette.Mint else AppPalette.TextSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

// ---------------------------------------------------------------- 내역조회 탭

@Composable
private fun EmployeeNameCard(vm: MainViewModel, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = PanelShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceCard),
        border = BorderStroke(1.dp, AppPalette.CardBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.width(82.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box {
                    if (vm.employeeName.isBlank()) {
                        Text(
                            "이름",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = AppPalette.TextSecondary.copy(alpha = 0.55f),
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = vm.employeeName,
                        onValueChange = vm::updateEmployeeName,
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppPalette.TextPrimary,
                        ),
                        singleLine = true,
                        cursorBrush = SolidColor(AppPalette.Mint),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    "직원명",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    color = AppPalette.TextSecondary,
                )
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 10.dp)
                    .width(1.dp)
                    .height(38.dp)
                    .background(AppPalette.CardBorder),
            )
            Icon(
                AppIcons.Excel,
                contentDescription = null,
                tint = AppPalette.Mint,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                vm.nextFileName,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = AppPalette.Mint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Tag(
                text = if (vm.entries.isNotEmpty()) "저장 완료" else "준비 중",
                container = AppPalette.Emerald.copy(alpha = 0.18f),
                content = AppPalette.Mint,
            )
        }
    }
}

/** 확인 화면에 남아 있는 중복 의심 카드 안내 */
@Composable
private fun DuplicateDraftCard(count: Int, onOpen: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    AppIcons.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "저장 전 카드 중 중복 의심 ${count}건이 있습니다. 같은 내용입니다. 다시 확인하세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            PressOutlinedButton(
                onClick = onOpen,
                accent = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(AppIcons.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("확인 화면 열기")
            }
        }
    }
}

/** 저장된 내역 중 날짜·지출처명·금액이 같은 건 경고 */
@Composable
private fun SavedDuplicateCard(groups: List<List<com.zoomtech.receipt.data.Entry>>) {
    val count = groups.sumOf { it.size }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    AppIcons.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "저장된 내역 중 같은 내용이 ${groups.size}쌍(${count}건) 있습니다. 다시 확인하세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            groups.forEach { group ->
                val first = group.first()
                Text(
                    "${ReceiptFormat.combinedText(first.toFields())} · ${first.vendor} · ${"%,d".format(first.amount)}원 (${group.size}건)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }
}

@Composable
private fun EmptyHistoryCard(onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceCard),
        border = BorderStroke(1.dp, AppPalette.CardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AppPalette.Emerald.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Receipt,
                        contentDescription = null,
                        tint = AppPalette.Mint,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "저장된 내역이 없습니다",
                    style = MaterialTheme.typography.titleMedium,
                    color = AppPalette.TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "스캔 탭에서 영수증 사진을 넣고 저장하면 여기에 쌓입니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppPalette.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = AppPalette.CardBorder)
            Spacer(Modifier.height(10.dp))
            PressButton(
                onClick = onAdd,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(AppIcons.Scan, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("영수증 추가", style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp))
            }
        }
    }
}

// ---------------------------------------------------------------- 최종내역 탭

@Composable
private fun FinalSummaryCard(vm: MainViewModel, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.cardPress(),
        shape = PanelShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceSummary),
        border = BorderStroke(1.dp, AppPalette.Emerald.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(AppPalette.Emerald.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Excel,
                        contentDescription = null,
                        tint = AppPalette.Mint,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Spacer(Modifier.width(9.dp))
                Text(
                    "누적 지출 요약",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = AppPalette.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Tag(
                    text = "${vm.entries.size}건",
                    container = AppPalette.Emerald.copy(alpha = 0.20f),
                    content = AppPalette.Mint,
                )
            }
            Text(
                text = "${"%,d".format(vm.totalAmount)} 원",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 30.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = AppPalette.Mint,
            )
            Text(
                "지금까지 저장된 내역 전체",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = AppPalette.TextSecondary,
            )
            HorizontalDivider(color = AppPalette.CardBorder, modifier = Modifier.padding(vertical = 2.dp))
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                InfoRow("직원명", vm.employeeName.ifBlank { "아직 없음" })
                InfoRow("작성일", vm.writtenDate)
                InfoRow("기간", vm.period)
                InfoRow("파일 이름", vm.nextFileName, mono = true)
                InfoRow(
                    if (vm.outputFile != null) "저장 위치" else "저장할 위치",
                    vm.savedPath,
                    mono = true,
                )
            }
            if (!vm.canSave) {
                Text(
                    "먼저 내역조회 탭에서 내 이름을 넣어 주세요. 이름으로 파일을 만듭니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            vm.progress?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = AppPalette.TextSecondary,
                )
            }
            if (vm.busy) {
                LinearProgressIndicator(
                    color = AppPalette.Emerald,
                    trackColor = AppPalette.BottomBar,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}

@Composable
private fun ExcelExportBanner(result: ExcelExportResult, modifier: Modifier = Modifier) {
    val accent = if (result.success) AppPalette.Emerald else MaterialTheme.colorScheme.error
    Card(
        modifier = modifier,
        shape = PanelShape,
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.12f)),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (result.success) AppIcons.Check else AppIcons.Warning,
                contentDescription = null,
                tint = if (result.success) AppPalette.Mint else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(9.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    if (result.success) "방금 생성됨 · ${result.timeLabel}" else "생성 실패 · ${result.timeLabel}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (result.success) AppPalette.Mint else MaterialTheme.colorScheme.error,
                )
                Text(
                    result.path ?: result.message,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp),
                    color = AppPalette.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FinalStatusCard(vm: MainViewModel) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = PanelShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceCard),
        border = BorderStroke(1.dp, AppPalette.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "내역 검증 및 상태",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = AppPalette.TextPrimary,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Check,
                    contentDescription = null,
                    tint = AppPalette.Mint,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "영수증 스캔 완료 (${vm.entries.size}건)",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = AppPalette.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                MoneyText(
                    amount = vm.totalAmount,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = AppPalette.TextPrimary,
                )
            }
            if (vm.entries.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(start = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    vm.entries.take(3).forEach { entry ->
                        Text(
                            "${entry.date} ${entry.item.ifBlank { entry.vendor }} (${"%,d".format(entry.amount)}원)",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                            color = AppPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (vm.entries.size > 3) {
                        Text(
                            "외 ${vm.entries.size - 3}건",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                            color = AppPalette.TextSecondary,
                        )
                    }
                }
            }
            StatusCheckRow("엑셀 서식 데이터 매핑 완료")
            StatusCheckRow("내보내기 준비 완료")
        }
    }
}

@Composable
private fun StatusCheckRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            AppIcons.Check,
            contentDescription = null,
            tint = AppPalette.Mint,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            color = AppPalette.TextPrimary,
        )
    }
}

@Composable
private fun ApiKeyWarningCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "Gemini API 키가 없습니다",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                "android/local.properties 파일에 GEMINI_API_KEY 를 적고 앱을 다시 빌드하세요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun NoticeCard(message: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                AppIcons.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

/** 같은 사진을 건너뛴다는 잠깐 안내 */
@Composable
private fun PhotoNoticeCard(message: String, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "사진 확인",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) {
                    Text("닫기", color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(end = 12.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- 사진 넣기

@Composable
private fun PhotoCard(
    onCamera: () -> Unit,
    onPick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = PanelShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceCard),
        border = BorderStroke(1.dp, AppPalette.CardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Camera,
                    contentDescription = null,
                    tint = AppPalette.Mint,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "영수증 사진 넣기",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = AppPalette.TextPrimary,
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                "인쇄된 글자와 볼펜 메모가 같이 보이게 찍어 주세요.\n" +
                    "사진은 한 장씩 차례로 읽으며, 고르기는 한 번에 ${MAX_PICK}장까지입니다.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = AppPalette.TextSecondary,
            )
            Spacer(Modifier.height(10.dp))
            PhotoScanFrame(
                onCamera = onCamera,
                onPick = onPick,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .heightIn(min = 190.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PressButton(
                    onClick = onCamera,
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Icon(
                        AppIcons.Camera,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        "영수증 스캔",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                    )
                }
                PressOutlinedButton(
                    onClick = onPick,
                    enabled = enabled,
                    accent = AppPalette.CardBorder,
                    contentColor = AppPalette.TextPrimary,
                    container = AppPalette.SurfaceSummary,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Icon(
                        AppIcons.Gallery,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        "영수증 고르기",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoScanFrame(
    onCamera: () -> Unit,
    onPick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "photoSweep")
    val progress = transition.animateFloat(
        initialValue = 0.1f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = SCAN_SWEEP_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "photoSweepProgress",
    )
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(AppPalette.ScanPanel)
            .border(1.dp, AppPalette.CardBorder, shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onCamera,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val inset = 14.dp.toPx()
            val arm = 26.dp.toPx()
            val sw = 2.5.dp.toPx()
            val color = AppPalette.Mint
            val w = size.width
            val h = size.height
            drawLine(color, Offset(inset, inset), Offset(inset + arm, inset), sw, StrokeCap.Round)
            drawLine(color, Offset(inset, inset), Offset(inset, inset + arm), sw, StrokeCap.Round)
            drawLine(color, Offset(w - inset, inset), Offset(w - inset - arm, inset), sw, StrokeCap.Round)
            drawLine(color, Offset(w - inset, inset), Offset(w - inset, inset + arm), sw, StrokeCap.Round)
            drawLine(color, Offset(inset, h - inset), Offset(inset + arm, h - inset), sw, StrokeCap.Round)
            drawLine(color, Offset(inset, h - inset), Offset(inset, h - inset - arm), sw, StrokeCap.Round)
            drawLine(color, Offset(w - inset, h - inset), Offset(w - inset - arm, h - inset), sw, StrokeCap.Round)
            drawLine(color, Offset(w - inset, h - inset), Offset(w - inset, h - inset - arm), sw, StrokeCap.Round)

            val lineY = h * progress.value
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        color.copy(alpha = 0f),
                        color.copy(alpha = 0.85f),
                        AppPalette.ScanLineCore,
                        color.copy(alpha = 0.85f),
                        color.copy(alpha = 0f),
                    ),
                    startX = inset,
                    endX = w - inset,
                ),
                start = Offset(inset + 4.dp.toPx(), lineY),
                end = Offset(w - inset - 4.dp.toPx(), lineY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AppPalette.SurfaceCard.copy(alpha = 0.92f))
                    .border(1.dp, AppPalette.Mint.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Receipt,
                    contentDescription = null,
                    tint = AppPalette.Mint,
                    modifier = Modifier.size(36.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "여기에 영수증을 맞춰 촬영해 주세요",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = AppPalette.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "+ 영수증 가져오기",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = AppPalette.Mint,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = enabled, onClick = onPick)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun SettlementStatusCard(vm: MainViewModel) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = PanelShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceCard),
        border = BorderStroke(1.dp, AppPalette.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppPalette.Emerald.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Check,
                        contentDescription = null,
                        tint = AppPalette.Mint,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    "실시간 정산 현황",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = AppPalette.TextPrimary,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "작성자: ${vm.employeeName.ifBlank { "미입력" }}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = AppPalette.TextSecondary,
                    maxLines = 1,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "대상: ${vm.nextFileName}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = AppPalette.Mint,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "현재 저장 내역: ",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = AppPalette.TextSecondary,
                )
                Text(
                    "${vm.entries.size}건 · 총 ${"%,d".format(vm.totalAmount)} 원",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = AppPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (vm.entries.isEmpty()) {
                Text(
                    "아직 저장된 내역이 없습니다.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = AppPalette.TextSecondary,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    vm.entries.take(4).forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AppPalette.SurfaceSummary,
                            border = BorderStroke(1.dp, AppPalette.CardBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${entry.date} ${entry.item.ifBlank { entry.vendor }} ${"%,d".format(entry.amount)}원",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = AppPalette.TextPrimary,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.width(5.dp))
                                Icon(
                                    AppIcons.Check,
                                    contentDescription = null,
                                    tint = AppPalette.Mint,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    "촬영 팁: ",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = AppPalette.Mint,
                )
                Text(
                    "영수증을 평평하게 펴고 위에서 수직으로 찍으면 인식률이 높아집니다.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp),
                    color = AppPalette.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AnalyzingCard(state: Analyzing) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceCard),
        border = BorderStroke(1.dp, AppPalette.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Scan,
                    contentDescription = null,
                    tint = AppPalette.Mint,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "영수증을 읽는 중",
                        style = MaterialTheme.typography.titleMedium,
                        color = AppPalette.TextPrimary,
                    )
                    Text(
                        state.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = AppPalette.TextSecondary,
                    )
                }
                Tag(
                    text = "${state.done} / ${state.total}",
                    container = AppPalette.Emerald.copy(alpha = 0.18f),
                    content = AppPalette.Mint,
                )
            }

            ScanMotionFrame(
                accent = AppPalette.Mint,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp),
            )

            val fraction = if (state.total == 0) 0f else state.done.toFloat() / state.total
            LinearProgressIndicator(
                progress = { fraction },
                color = AppPalette.Emerald,
                trackColor = AppPalette.BottomBar,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )
        }
    }
}

/**
 * 스캔 모션 프레임
 *
 * `rememberInfiniteTransition` 으로 스캔 라인을 위에서 아래로, 다시 아래에서 위로 왕복시킨다.
 * 라인 주위에 빔 잔광을 옅게 그리며 가운데 작은 영수증 아이콘을 둔다.
 */
@Composable
private fun ScanMotionFrame(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "scanSweep")
    val progress = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = SCAN_SWEEP_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scanSweepProgress",
    )
    val pulse = transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scanPulse",
    )
    val travel = progress.value

    Box(
        modifier = modifier
            .clip(FieldShape)
            .background(AppPalette.ScanPanel),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // 0f 이면 위 맨 끝, 1f 이면 아래 맨 끝
            val lineY = h * travel

            // 1) 라인 주위로 길게 번지는 은은한 잔광
            val bandHalf = h * 0.34f
            val bandTop = (lineY - bandHalf).coerceIn(0f, h)
            val bandBottom = (lineY + bandHalf).coerceIn(0f, h)
            if (bandBottom - bandTop > 1f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0f),
                            accent.copy(alpha = 0.10f),
                            accent.copy(alpha = 0.30f),
                            accent.copy(alpha = 0.10f),
                            accent.copy(alpha = 0f),
                        ),
                        startY = bandTop,
                        endY = bandBottom,
                    ),
                    topLeft = Offset(0f, bandTop),
                    size = Size(w, bandBottom - bandTop),
                )
            }

            // 2) 라인 양옆 짧고 진한 잔광 띠
            val nearHalf = 18.dp.toPx()
            val nearTop = (lineY - nearHalf).coerceIn(0f, h)
            val nearBottom = (lineY + nearHalf).coerceIn(0f, h)
            if (nearBottom - nearTop > 1f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0f),
                            accent.copy(alpha = 0.45f),
                            accent.copy(alpha = 0.45f),
                            accent.copy(alpha = 0f),
                        ),
                        startY = nearTop,
                        endY = nearBottom,
                    ),
                    topLeft = Offset(0f, nearTop),
                    size = Size(w, nearBottom - nearTop),
                )
            }

            // 3) 스캔 라인. 가운데가 밝고 양끝은 투명하게 사라진다.
            val lineHeight = 3.dp.toPx()
            val lineTop = (lineY - lineHeight / 2f).coerceIn(0f, (h - lineHeight).coerceAtLeast(0f))
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0f),
                        accent.copy(alpha = 0.85f),
                        AppPalette.ScanLineCore,
                        accent.copy(alpha = 0.85f),
                        accent.copy(alpha = 0f),
                    ),
                ),
                topLeft = Offset(0f, lineTop),
                size = Size(w, lineHeight),
            )
        }

        // 가운데 작은 영수증 스캔 이미지
        Surface(
            modifier = Modifier.graphicsLayer {
                scaleX = pulse.value
                scaleY = pulse.value
            },
            shape = RoundedCornerShape(14.dp),
            color = AppPalette.SurfaceCard.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        ) {
            Icon(
                AppIcons.Receipt,
                contentDescription = null,
                tint = accent,
                modifier = Modifier
                    .padding(10.dp)
                    .size(28.dp),
            )
        }
    }
}

@Composable
private fun DraftCard(count: Int, onOpen: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceCard),
        border = BorderStroke(1.dp, AppPalette.CardBorder),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "확인하지 않은 내역 ${count}건",
                    style = MaterialTheme.typography.titleSmall,
                    color = AppPalette.TextPrimary,
                )
                Text(
                    "인식 결과를 고치고 저장하세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppPalette.TextSecondary,
                )
            }
            PressButton(onClick = onOpen) {
                Text("확인하기")
            }
        }
    }
}

// ---------------------------------------------------------------- 확인

@Composable
private fun ReviewHeaderCard(vm: MainViewModel) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceCard),
        border = BorderStroke(1.dp, AppPalette.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "인식 결과 ${vm.items.size}건",
                style = MaterialTheme.typography.titleMedium,
                color = AppPalette.TextPrimary,
            )
            Text(
                "손글씨는 틀릴 수 있습니다. 값을 고치고, 필요 없는 항목은 제외한 뒤 저장하세요.",
                style = MaterialTheme.typography.bodySmall,
                color = AppPalette.TextSecondary,
            )
            if (vm.duplicateCount > 0) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        AppIcons.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        "중복 의심 ${vm.duplicateCount}건입니다. 같은 내용입니다. 다시 확인하세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            HorizontalDivider(color = AppPalette.CardBorder)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "저장할 ${vm.includedCount}건",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppPalette.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                MoneyText(
                    amount = vm.includedAmount,
                    style = MaterialTheme.typography.titleMedium,
                    color = AppPalette.Mint,
                )
            }
        }
    }
}

@Composable
private fun ItemCard(vm: MainViewModel, item: DraftItem, onSaveOne: () -> Unit) {
    val draft = item.draft
    val saved = item.saved
    val error = item.readError
    val saving = item.save is ItemSave.Saving || item.save is ItemSave.Reading
    val editable = item.included && !saved && !vm.busy

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = when {
                saved -> MaterialTheme.colorScheme.secondaryContainer
                error != null -> MaterialTheme.colorScheme.errorContainer
                item.blocked -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                item.included -> AppPalette.SurfaceCard
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ),
        border = BorderStroke(
            1.dp,
            when {
                saved -> AppPalette.Emerald.copy(alpha = 0.5f)
                error != null || item.blocked -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                else -> AppPalette.CardBorder
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "#${item.index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        item.fileName,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                    )
                }
                Tag(
                    text = statusText(item),
                    container = AppPalette.Emerald.copy(alpha = 0.18f),
                    content = AppPalette.Mint,
                )
                PressIconButton(onClick = { vm.removeItem(item.key) }, enabled = !saved) {
                    Icon(
                        AppIcons.Delete,
                        contentDescription = "목록에서 빼기",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (error != null) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PressButton(
                        onClick = { vm.retryItem(item.key) },
                        enabled = !vm.busy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(AppIcons.Retry, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("다시 분석")
                    }
                    PressOutlinedButton(
                        onClick = { vm.enableManual(item.key) },
                        enabled = !vm.busy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(AppIcons.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("직접 입력")
                    }
                }
                return@Column
            }

            item.preview?.let { bitmap ->
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "영수증 미리보기",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(FieldShape),
                    contentScale = ContentScale.Fit,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = draft.date,
                    onValueChange = { vm.updateDraft(item.key, draft.copy(date = it)) },
                    label = { Text("날짜") },
                    placeholder = { Text("12/7") },
                    singleLine = true,
                    enabled = editable,
                    shape = FieldShape,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = draft.amountText,
                    onValueChange = { text ->
                        vm.updateDraft(item.key, draft.copy(amountText = text.filter { it.isDigit() }))
                    },
                    label = { Text("금액") },
                    placeholder = { Text("0") },
                    singleLine = true,
                    enabled = editable,
                    shape = FieldShape,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }

            Field("품목", draft.item, "예: 중식", editable) {
                vm.updateDraft(item.key, draft.copy(item = it))
            }
            Field("적요", draft.description, "예: (이재현,김경태) - 키오스크 납품 및 설치", editable, lines = 2) {
                vm.updateDraft(item.key, draft.copy(description = it))
            }
            Field("지출처명", draft.vendor, "예: 보배반점 충주호암점", editable) {
                vm.updateDraft(item.key, draft.copy(vendor = it))
            }

            val amount = draft.amount
            Text(
                if (amount == null) "금액을 숫자로 넣으세요." else "${"%,d".format(amount)} 원",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!saved && item.included && !saving && !draft.toFields().valid) {
                Text(
                    "날짜, 지출처명, 금액은 반드시 있어야 합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (item.blocked) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(FieldShape)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            AppIcons.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            item.duplicate ?: "같은 내용입니다. 다시 확인하세요.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PressOutlinedButton(
                            onClick = { vm.removeItem(item.key) },
                            enabled = !vm.busy,
                            accent = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(AppIcons.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("빼기")
                        }
                        PressButton(
                            onClick = { vm.allowDuplicate(item.key) },
                            enabled = !vm.busy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("그래도 저장")
                        }
                    }
                }
            }

            if (saving) {
                LinearProgressIndicator(
                    color = AppPalette.Emerald,
                    trackColor = AppPalette.BottomBar,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                )
            }

            if (!saved) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PressOutlinedButton(
                        onClick = { vm.toggleIncluded(item.key) },
                        enabled = !vm.busy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (item.included) "제외하기" else "포함하기")
                    }
                    PressButton(
                        onClick = onSaveOne,
                        enabled = item.included && item.saveable && !vm.busy && vm.canSave,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(AppIcons.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("이 항목만 저장")
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    hint: String,
    enabled: Boolean,
    lines: Int = 1,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = { Text(hint) },
        singleLine = lines == 1,
        minLines = lines,
        enabled = enabled,
        shape = FieldShape,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun statusText(item: DraftItem): String {
    if (item.blocked && !item.saved) return "중복 의심"
    return when (val save = item.save) {
        is ItemSave.Saved -> "저장됨"
        is ItemSave.Saving -> "저장 중"
        is ItemSave.Reading -> "다시 분석 중"
        is ItemSave.Failed -> if (item.included) "직접 입력 대기" else "인식 실패"
        ItemSave.Pending -> if (item.included) "저장 전" else "제외됨"
    }
}

@Composable
private fun SaveAllCard(vm: MainViewModel, onSaveAll: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceCard),
        border = BorderStroke(1.dp, AppPalette.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "저장할 ${vm.includedCount}건",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppPalette.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                MoneyText(
                    amount = vm.includedAmount,
                    style = MaterialTheme.typography.titleMedium,
                    color = AppPalette.Mint,
                )
            }
            Text(
                "저장 위치: ${vm.savedPath}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!vm.canSave) {
                Text(
                    "먼저 위에서 내 이름을 넣으세요. 파일 이름에 들어갑니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            vm.progress?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (vm.busy) {
                LinearProgressIndicator(
                    color = AppPalette.Emerald,
                    trackColor = AppPalette.BottomBar,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PressOutlinedButton(
                    onClick = vm::goBack,
                    enabled = !vm.busy,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(AppIcons.Back, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                PressButton(
                    onClick = onSaveAll,
                    enabled = !vm.busy && vm.includedCount > 0 && vm.canSave,
                    modifier = Modifier.weight(2f),
                ) {
                    Icon(AppIcons.Export, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Download 폴더에 저장")
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 저장 결과

@Composable
private fun ResultCard(summary: SaveSummary) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .cardPress(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceSummary),
        border = BorderStroke(1.dp, AppPalette.Emerald.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    if (summary.savedCount > 0) AppIcons.Check else AppIcons.Warning,
                    contentDescription = null,
                    tint = if (summary.savedCount > 0) AppPalette.Mint else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    if (summary.savedCount > 0) "저장을 마쳤습니다" else "저장하지 못했습니다",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppPalette.TextPrimary,
                )
            }
            MoneyText(
                amount = summary.totalAmount,
                style = MaterialTheme.typography.headlineMedium,
                color = AppPalette.Mint,
            )
            Text(
                "누적 금액",
                style = MaterialTheme.typography.labelMedium,
                color = AppPalette.TextSecondary,
            )

            HorizontalDivider(color = AppPalette.CardBorder)

            InfoRow("이번 저장", "${summary.savedCount}건")
            InfoRow("누적 건수", "${summary.totalCount}건")
            summary.writtenDate?.let { InfoRow("작성일", it) }
            summary.period?.let { InfoRow("기간", it) }
            summary.fileName?.let { InfoRow("파일", it, mono = true) }
            summary.filePath?.let { InfoRow("저장 위치", it, mono = true) }

            summary.messages.forEach { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Text(
                "폰의 파일 관리자에서 Download 폴더를 열면 파일이 보입니다.",
                style = MaterialTheme.typography.bodySmall,
                color = AppPalette.TextSecondary,
            )
        }
    }
}

@Composable
private fun ResultActions(onOpen: () -> Unit, onNew: () -> Unit, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PressButton(
            onClick = onOpen,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(AppIcons.Excel, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("엑셀 파일 열기")
        }
        PressOutlinedButton(
            onClick = onNew,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(AppIcons.Receipt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("새 영수증 넣기")
        }
        PressOutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(AppIcons.Back, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("확인 화면 다시 보기")
        }
    }
}

// ---------------------------------------------------------------- 누적 내역

@Composable
private fun SavedEntriesCard(vm: MainViewModel, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = PanelShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceCard),
        border = BorderStroke(1.dp, AppPalette.Emerald.copy(alpha = 0.45f)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(AppPalette.Emerald),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 17.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(AppPalette.Emerald.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            AppIcons.Receipt,
                            contentDescription = null,
                            tint = AppPalette.Mint,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "저장된 내역",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = AppPalette.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Tag(
                        text = "${vm.entries.size}건",
                        container = AppPalette.Emerald.copy(alpha = 0.20f),
                        content = AppPalette.Mint,
                    )
                }
                Text(
                    text = "${"%,d".format(vm.totalAmount)} 원",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 30.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = AppPalette.Mint,
                )
                Spacer(Modifier.height(1.dp))
                HistoryMetaRow("작성일", vm.writtenDate)
                HistoryMetaRow("정산 기간", vm.period)
                HistoryMetaRow("저장 위치", vm.savedPath, mono = true)
            }
        }
    }
}

@Composable
private fun HistoryMetaRow(label: String, value: String, mono: Boolean = false) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            "•",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
            color = AppPalette.TextSecondary,
            modifier = Modifier.width(13.dp),
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
            color = AppPalette.TextSecondary,
            modifier = Modifier.width(64.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            color = AppPalette.TextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun HistoryEntryCard(
    entry: com.zoomtech.receipt.data.Entry,
    number: Int,
    highlight: Boolean = false,
) {
    val highlightColor = if (AppPalette.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val title = entry.vendor.ifBlank { entry.item.ifBlank { "영수증" } }
    val subtitle = listOf(entry.item, entry.description)
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != title }
        .joinToString(" · ")
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val toothH = 5.dp.toPx()
                val toothW = 10.dp.toPx()
                val path = Path()
                path.moveTo(0f, toothH)
                var x = 0f
                while (x < size.width) {
                    val next = minOf(x + toothW, size.width)
                    val mid = (x + next) / 2f
                    path.lineTo(mid, 0f)
                    path.lineTo(next, toothH)
                    x = next
                }
                val bottomY = size.height - toothH
                path.lineTo(size.width, bottomY)
                x = size.width
                while (x > 0f) {
                    val next = maxOf(x - toothW, 0f)
                    val mid = (x + next) / 2f
                    path.lineTo(mid, size.height)
                    path.lineTo(next, bottomY)
                    x = next
                }
                path.close()
                drawPath(path, AppPalette.SurfaceCard)
                drawPath(
                    path,
                    if (highlight) highlightColor else AppPalette.CardBorder,
                    style = Stroke(width = if (highlight) 1.6.dp.toPx() else 1.dp.toPx()),
                )
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ReceiptFormat.normalizeDate(entry.date),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                    color = AppPalette.TextSecondary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "NO.$number",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (highlight) highlightColor else AppPalette.TextSecondary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = AppPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = AppPalette.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(13.dp))
            Canvas(modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)) {
                drawLine(
                    color = AppPalette.CardBorder,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(5.dp.toPx(), 4.dp.toPx()),
                    ),
                )
            }
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "금액",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
                    color = AppPalette.TextSecondary,
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Text(
                    "${"%,d".format(entry.amount)}원",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 21.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = AppPalette.TextPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 공용 조각

@Composable
private fun MoneyText(amount: Int, style: TextStyle, color: Color) {
    Text(
        text = "${"%,d".format(amount)} 원",
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
        textAlign = TextAlign.End,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Tag(text: String, container: Color, content: Color) {
    Surface(shape = RoundedCornerShape(999.dp), color = container) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 14.sp),
            color = content,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String, mono: Boolean = false) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 16.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun InfoBlock(label: String, value: String, mono: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = AppPalette.TextSecondary,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            color = AppPalette.TextPrimary,
            fontWeight = if (mono) FontWeight.Medium else FontWeight.Normal,
        )
    }
}
