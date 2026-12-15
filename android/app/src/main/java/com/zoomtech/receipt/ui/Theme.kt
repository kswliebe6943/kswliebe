package com.zoomtech.receipt.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 앱 팔레트. 다크와 화이트 색을 함께 갖고, 지금 모드에 맞는 값을 내준다.
 *
 * 배경은 딥 네이비/옅은 회백, 카드는 한 단계 다른 서피스, 포인트는 에메랄드/민트다.
 * 화면 코드가 직접 색을 고를 때 쓴다.
 */
object AppPalette {
    /** 지금 다크 모드인지. 바꾸면 이 값을 읽는 화면이 다시 그려진다. */
    var isDark by mutableStateOf(true)
        private set

    fun apply(dark: Boolean) {
        isDark = dark
    }

    /** 화면 바탕 */
    val Background: Color get() = if (isDark) Color(0xFF090D16) else Color(0xFFF4F7FB)

    /** 기본 카드 서피스 */
    val SurfaceCard: Color get() = if (isDark) Color(0xFF151E30) else Color(0xFFFFFFFF)

    /** 상단 정산 요약 카드 서피스 */
    val SurfaceSummary: Color get() = if (isDark) Color(0xFF19263D) else Color(0xFFECFDF5)

    /** 카드 1dp 테두리 */
    val CardBorder: Color get() = if (isDark) Color(0xFF27364F) else Color(0xFFD5DEEA)

    /** 하단 고정 액션 바 바탕 */
    val BottomBar: Color get() = if (isDark) Color(0xFF0F172A) else Color(0xFFFFFFFF)

    /** 스캔 모션 패널 바탕 */
    val ScanPanel: Color get() = if (isDark) Color(0xFF070C15) else Color(0xFFE7F3EE)

    /** 스캔 라인 가운데 밝은 부분 */
    val ScanLineCore: Color get() = if (isDark) Color.White else Color(0xFF047857)

    /** 선명한 에메랄드 (주요 CTA) */
    val Emerald: Color get() = if (isDark) Color(0xFF10B981) else Color(0xFF059669)

    /** 민트 포인트 (금액, 강조 글자) */
    val Mint: Color get() = if (isDark) Color(0xFF34D399) else Color(0xFF047857)

    /** 에메랄드 위 글자색 */
    val OnEmerald: Color get() = if (isDark) Color(0xFF04231A) else Color(0xFFFFFFFF)

    /** 공유 버튼 포인트 색 */
    val Share: Color get() = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)

    /** 공유 버튼 위 글자색 */
    val OnShare: Color get() = if (isDark) Color(0xFF2A1B00) else Color(0xFFFFFFFF)

    /** 기본 글자색 */
    val TextPrimary: Color get() = if (isDark) Color(0xFFE6EDF7) else Color(0xFF0F172A)

    /** 보조 글자색 */
    val TextSecondary: Color get() = if (isDark) Color(0xFF9FB0C7) else Color(0xFF475569)
}

/** 차분한 청록·에메랄드 계열의 고정 다크 스킴. */
private val DarkColors = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF04231A),
    primaryContainer = Color(0xFF19263D),
    onPrimaryContainer = Color(0xFFE6EDF7),
    secondary = Color(0xFF5EEAD4),
    onSecondary = Color(0xFF04231A),
    secondaryContainer = Color(0xFF123A33),
    onSecondaryContainer = Color(0xFFB8F5E0),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF2A1B00),
    tertiaryContainer = Color(0xFF3A2C0C),
    onTertiaryContainer = Color(0xFFFDE68A),
    background = Color(0xFF090D16),
    onBackground = Color(0xFFE6EDF7),
    surface = Color(0xFF151E30),
    onSurface = Color(0xFFE6EDF7),
    surfaceVariant = Color(0xFF1E2B42),
    onSurfaceVariant = Color(0xFF9FB0C7),
    surfaceContainerLowest = Color(0xFF0B111D),
    surfaceContainerLow = Color(0xFF101827),
    surfaceContainer = Color(0xFF151E30),
    surfaceContainerHigh = Color(0xFF1B2740),
    surfaceContainerHighest = Color(0xFF223150),
    outline = Color(0xFF52657F),
    outlineVariant = Color(0xFF27364F),
    error = Color(0xFFF87171),
    onError = Color(0xFF2A0606),
    errorContainer = Color(0xFF3F1515),
    onErrorContainer = Color(0xFFFECACA),
)

/** 밝은 바탕에 맞춘 화이트 스킴. */
private val LightColors = lightColorScheme(
    primary = Color(0xFF047857),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFF0D9488),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = Color(0xFFB45309),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    background = Color(0xFFF4F7FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEEF2F8),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F5F9),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFFD5DEEA),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

/** 금액은 숫자 간격이 일정해야 읽기 쉽다. */
private val AppTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** 기본은 다크, 사용자가 바꾸면 화이트 스킴을 쓴다. */
@Composable
fun ReceiptTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
