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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.zoomtech.receipt.data.ReceiptFormat
import kotlinx.coroutines.launch

/** 한 번에 고를 수 있는 사진 수 */
private const val MAX_PICK = 15

/** 둥근 카드 모서리 */
private val CardShape = RoundedCornerShape(20.dp)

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

    // 기기 뒤로가기 버튼과 화면 안 뒤로가기 버튼은 같은 선택지다.
    // 갈 곳이 없을 때만 기기 뒤로가기가 앱을 닫는다.
    BackHandler(enabled = vm.canGoBack) { vm.goBack() }

    val inputEnabled = !vm.busy && vm.analyzing == null

    Scaffold(
        containerColor = AppPalette.Background,
        topBar = { AppTopBar(vm) },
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
                BottomTabBar(current = vm.tab, onSelect = vm::selectTab)
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (vm.tab) {
                Tab.Scan -> when (vm.page) {
                    Page.Home -> {
                        if (!vm.apiReady) item { ApiKeyWarningCard() }
                        vm.failure?.let { message -> item { NoticeCard(message) } }
                        vm.notice?.let { message -> item { PhotoNoticeCard(message, vm::dismissNotice) } }
                        item { PhotoCard(onCamera = takePhoto, onPick = pickMany, enabled = inputEnabled) }
                        vm.analyzing?.let { state -> item { AnalyzingCard(state) } }
                        if (vm.draftCount > 0 && vm.analyzing == null) {
                            item { DraftCard(vm.draftCount, vm::openReview) }
                        }
                    }

                    Page.Review -> {
                        vm.notice?.let { message -> item { PhotoNoticeCard(message, vm::dismissNotice) } }
                        item { ReviewHeaderCard(vm) }
                        items(vm.items, key = { it.key }) { item ->
                            ItemCard(
                                vm = vm,
                                item = item,
                                onSaveOne = { saveWithPermission { vm.saveOne(item.key) } },
                            )
                        }
                        item { SaveAllCard(vm, onSaveAll = { saveWithPermission { vm.saveAll() } }) }
                    }

                    Page.Result -> {
                        vm.summary?.let { summary ->
                            item { ResultCard(summary) }
                            item {
                                ResultActions(
                                    onOpen = vm::openOutput,
                                    onNew = vm::startOver,
                                    onBack = vm::goBack,
                                )
                            }
                        }
                    }
                }

                Tab.History -> {
                    historyItems(vm)
                }

                Tab.Final -> {
                    finalItems(vm)
                }
            }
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
        targetValue = if (pressed && enabled) accent.copy(alpha = 0.16f) else Color.Transparent,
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
        modifier = Modifier.graphicsLayer {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppTopBar(vm: MainViewModel) {
    TopAppBar(
        title = {
            Column {
                Text(
                    "지출 정산",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppPalette.TextPrimary,
                )
                Text(
                    screenLabel(vm),
                    style = MaterialTheme.typography.labelMedium,
                    color = AppPalette.Mint,
                )
            }
        },
        navigationIcon = {
            PressIconButton(onClick = vm::goBack, enabled = vm.canGoBack) {
                Icon(
                    AppIcons.Back,
                    contentDescription = "뒤로 가기",
                    tint = if (vm.canGoBack) AppPalette.TextPrimary
                    else MaterialTheme.colorScheme.outline,
                )
            }
        },
        actions = {
            PressIconButton(onClick = vm::toggleTheme) {
                Icon(
                    if (vm.darkTheme) AppIcons.Sun else AppIcons.Moon,
                    contentDescription = if (vm.darkTheme) "화이트 모드로 바꾸기" else "다크 모드로 바꾸기",
                    tint = AppPalette.Mint,
                )
            }
            PressIconButton(onClick = vm::goForward, enabled = vm.canGoForward) {
                Icon(
                    AppIcons.Forward,
                    contentDescription = "앞으로 가기",
                    tint = if (vm.canGoForward) AppPalette.TextPrimary
                    else MaterialTheme.colorScheme.outline,
                )
            }
            Spacer(Modifier.width(4.dp))
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = AppPalette.Background,
            titleContentColor = AppPalette.TextPrimary,
        ),
    )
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

/** 내역조회 탭 내용: 직원명, 화면 이동, 중복 경고, 저장된 내역 목록 */
private fun LazyListScope.historyItems(vm: MainViewModel) {
    item { EmployeeNameCard(vm) }
    vm.notice?.let { message -> item { PhotoNoticeCard(message, vm::dismissNotice) } }
    if (vm.duplicateCount > 0) {
        item { DuplicateDraftCard(vm.duplicateCount, vm::openReviewFromHistory) }
    }
    val duplicateGroups = vm.entries
        .filter { it.contentKey() != null }
        .groupBy { it.contentKey() ?: "" }
        .values
        .filter { it.size > 1 }
    if (duplicateGroups.isNotEmpty()) {
        item { SavedDuplicateCard(duplicateGroups) }
    }
    if (vm.entries.isEmpty()) {
        item { EmptyHistoryCard() }
    } else {
        item { SavedEntriesCard(vm) }
    }
}

/** 최종내역 탭 내용: 누적 요약, 엑셀 생성·갱신, 엑셀 열기 */
private fun LazyListScope.finalItems(vm: MainViewModel) {
    item { FinalSummaryCard(vm) }
    vm.summary?.let { summary -> item { ResultCard(summary) } }
}

@Composable
private fun EmployeeNameCard(vm: MainViewModel) {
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "내 이름 (직원명)",
                style = MaterialTheme.typography.titleMedium,
                color = AppPalette.TextPrimary,
            )
            OutlinedTextField(
                value = vm.employeeName,
                onValueChange = vm::updateEmployeeName,
                label = { Text("직원명") },
                placeholder = { Text("예: 홍길동") },
                supportingText = { Text("파일 이름에 들어가고 다음 실행에도 남습니다.") },
                singleLine = true,
                shape = FieldShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AppPalette.SurfaceCard,
                    unfocusedContainerColor = AppPalette.SurfaceCard,
                    focusedTextColor = AppPalette.TextPrimary,
                    unfocusedTextColor = AppPalette.TextPrimary,
                    focusedBorderColor = AppPalette.Emerald,
                    unfocusedBorderColor = AppPalette.CardBorder,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            InfoBlock("파일 이름", vm.nextFileName, mono = true)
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
private fun EmptyHistoryCard() {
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
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "저장된 내역이 없습니다",
                style = MaterialTheme.typography.titleMedium,
                color = AppPalette.TextPrimary,
            )
            Text(
                "스캔 탭에서 영수증 사진을 넣고 저장하면 여기에 쌓입니다.",
                style = MaterialTheme.typography.bodySmall,
                color = AppPalette.TextSecondary,
            )
        }
    }
}

// ---------------------------------------------------------------- 최종내역 탭

@Composable
private fun FinalSummaryCard(vm: MainViewModel) {
    val saveWithPermission = rememberStorageGate()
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppPalette.Emerald.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Excel,
                        contentDescription = null,
                        tint = AppPalette.Mint,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "누적 지출 요약",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppPalette.TextSecondary,
                    )
                    Text(
                        "지금까지 저장한 내역 전체",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppPalette.TextSecondary,
                    )
                }
                Tag(
                    text = "${vm.entries.size}건",
                    container = AppPalette.Emerald.copy(alpha = 0.18f),
                    content = AppPalette.Mint,
                )
            }

            MoneyText(
                amount = vm.totalAmount,
                style = MaterialTheme.typography.headlineMedium,
                color = AppPalette.Mint,
            )

            HorizontalDivider(color = AppPalette.CardBorder)

            InfoBlock("직원명", vm.employeeName.ifBlank { "아직 없음" })
            InfoBlock("파일 이름", vm.nextFileName, mono = true)
            InfoBlock(
                label = if (vm.outputFile != null) "저장된 위치" else "저장할 위치",
                value = vm.savedPath,
                mono = true,
            )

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

            PressButton(
                onClick = { saveWithPermission { vm.exportAll() } },
                enabled = !vm.busy && vm.entries.isNotEmpty() && vm.canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(AppIcons.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("엑셀 파일 만들기 · 갱신")
            }

            PressButton(
                onClick = vm::shareOutput,
                enabled = !vm.busy && vm.entries.isNotEmpty() && vm.canSave,
                container = AppPalette.Share,
                contentColor = AppPalette.OnShare,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("엑셀 파일 공유")
            }

            PressOutlinedButton(
                onClick = vm::openOutput,
                contentColor = AppPalette.TextPrimary,
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    AppIcons.Open,
                    contentDescription = null,
                    tint = AppPalette.Mint,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("저장한 엑셀 열기")
            }

            Text(
                "공유를 누르면 최신 엑셀을 다시 만든 뒤 카카오톡·문자·메일·드라이브 같은 공유 앱 목록을 엽니다.",
                style = MaterialTheme.typography.bodySmall,
                color = AppPalette.TextSecondary,
            )
        }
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
) {
    // 화면 높이에 맞춰 버튼을 크게 키운다.
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val buttonHeight = (screenHeight * 0.11f).coerceIn(76.dp, 120.dp)
    val iconSize = (screenHeight.value * 0.032f).dp.coerceIn(24.dp, 34.dp)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = AppPalette.SurfaceCard),
        border = BorderStroke(1.dp, AppPalette.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "영수증 사진 넣기",
                style = MaterialTheme.typography.titleMedium,
                color = AppPalette.TextPrimary,
            )
            Text(
                "인쇄된 글자와 볼펜 메모가 같이 보이게 찍어 주세요. 사진은 한 장씩 차례로 읽습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = AppPalette.TextSecondary,
            )
            PressButton(
                onClick = onCamera,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(buttonHeight),
                contentPadding = PaddingValues(horizontal = 20.dp),
            ) {
                Icon(
                    AppIcons.Camera,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "영수증 스캔",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            PressOutlinedButton(
                onClick = onPick,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(buttonHeight),
                contentPadding = PaddingValues(horizontal = 20.dp),
            ) {
                Icon(
                    AppIcons.Gallery,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "영수증 고르기",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                "영수증 고르기는 한 번에 ${MAX_PICK}장까지 고를 수 있습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = AppPalette.TextSecondary,
            )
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
 * 위에서 아래로 내려오는 스캔 모션 프레임
 *
 * `rememberInfiniteTransition` 으로 스캔 라인을 위 끝(0f)에서 아래 끝(1f)까지 반복 이동시킨다.
 * 라인 바로 위쪽에 빔이 지나간 자국 같은 잔광을 옅게 그린다.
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
            repeatMode = RepeatMode.Restart,
        ),
        label = "scanSweepProgress",
    )
    val travel = progress.value

    Box(
        modifier = modifier
            .clip(FieldShape)
            .background(AppPalette.ScanPanel),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // 0f 이면 위 맨 끝, 1f 이면 아래 맨 끝
            val lineY = h * travel

            if (lineY > 1f) {
                val minEdge = lineY - 0.5f

                // 1) 라인 위로 길게 번지는 은은한 잔광 (빔이 지나간 자국)
                val trailStart = (lineY - h * 0.55f).coerceIn(0f, minEdge)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0f),
                            accent.copy(alpha = 0.14f),
                            accent.copy(alpha = 0.30f),
                        ),
                        startY = trailStart,
                        endY = lineY,
                    ),
                    topLeft = Offset(0f, trailStart),
                    size = Size(w, lineY - trailStart),
                )

                // 2) 라인 바로 위 짧고 진한 잔광 띠
                val nearStart = (lineY - 20.dp.toPx()).coerceIn(0f, minEdge)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0f),
                            accent.copy(alpha = 0.55f),
                        ),
                        startY = nearStart,
                        endY = lineY,
                    ),
                    topLeft = Offset(0f, nearStart),
                    size = Size(w, lineY - nearStart),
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
private fun SavedEntriesCard(vm: MainViewModel) {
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
                Icon(
                    AppIcons.Receipt,
                    contentDescription = null,
                    tint = AppPalette.Mint,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "저장된 내역",
                    style = MaterialTheme.typography.titleMedium,
                    color = AppPalette.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Tag(
                    text = "${vm.entries.size}건",
                    container = AppPalette.Emerald.copy(alpha = 0.18f),
                    content = AppPalette.Mint,
                )
            }
            MoneyText(
                amount = vm.totalAmount,
                style = MaterialTheme.typography.headlineSmall,
                color = AppPalette.Mint,
            )
            InfoRow("작성일", vm.writtenDate)
            InfoRow("기간", vm.period)
            InfoRow("저장 위치", vm.savedPath, mono = true)

            HorizontalDivider(color = AppPalette.CardBorder)

            vm.entries.forEach { entry ->
                Row(
                    modifier = Modifier.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            ReceiptFormat.combinedText(entry.toFields()),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            entry.vendor,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    MoneyText(
                        amount = entry.amount,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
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
    )
}

@Composable
private fun Tag(text: String, container: Color, content: Color) {
    Surface(shape = RoundedCornerShape(999.dp), color = container) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String, mono: Boolean = false) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(72.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun InfoBlock(label: String, value: String, mono: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = AppPalette.TextSecondary,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            color = AppPalette.TextPrimary,
            fontWeight = if (mono) FontWeight.Medium else FontWeight.Normal,
        )
    }
}
