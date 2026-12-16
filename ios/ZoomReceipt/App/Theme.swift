import SwiftUI

extension Color {
    init(hex: UInt32) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: 1.0)
    }
}

/// 앱 팔레트. 다크와 화이트 색을 함께 갖고, 지금 모드에 맞는 값을 내준다.
/// 배경은 딥 네이비/옅은 회백, 카드는 한 단계 다른 서피스, 포인트는 에메랄드/민트다.
struct Palette {
    let dark: Bool

    private func pick(_ darkHex: UInt32, _ lightHex: UInt32) -> Color {
        Color(hex: dark ? darkHex : lightHex)
    }

    /// 화면 바탕
    var background: Color { pick(0x090D16, 0xF4F7FB) }
    /// 기본 카드 서피스
    var surfaceCard: Color { pick(0x151E30, 0xFFFFFF) }
    /// 상단 정산 요약 카드 서피스
    var surfaceSummary: Color { pick(0x19263D, 0xECFDF5) }
    /// 카드 1pt 테두리
    var cardBorder: Color { pick(0x27364F, 0xD5DEEA) }
    /// 하단 고정 액션 바 바탕
    var bottomBar: Color { pick(0x0F172A, 0xFFFFFF) }
    /// 스캔 모션 패널 바탕
    var scanPanel: Color { pick(0x070C15, 0xE7F3EE) }
    /// 스캔 라인 가운데 밝은 부분
    var scanLineCore: Color { dark ? .white : Color(hex: 0x047857) }
    /// 선명한 에메랄드 (주요 CTA)
    var emerald: Color { pick(0x10B981, 0x059669) }
    /// 민트 포인트 (금액, 강조 글자)
    var mint: Color { pick(0x34D399, 0x047857) }
    /// 에메랄드 위 글자색
    var onEmerald: Color { pick(0x04231A, 0xFFFFFF) }
    /// 공유 버튼 포인트 색
    var share: Color { pick(0xFBBF24, 0xD97706) }
    /// 공유 버튼 위 글자색
    var onShare: Color { pick(0x2A1B00, 0xFFFFFF) }
    /// 기본 글자색
    var textPrimary: Color { pick(0xE6EDF7, 0x0F172A) }
    /// 보조 글자색
    var textSecondary: Color { pick(0x9FB0C7, 0x475569) }
    /// 비활성 아이콘·윤곽
    var outline: Color { pick(0x52657F, 0x64748B) }
    /// 오류
    var error: Color { pick(0xF87171, 0xDC2626) }
    /// 오류 칸 바탕
    var errorContainer: Color { pick(0x3F1515, 0xFEE2E2) }
    /// 오류 칸 글자
    var onErrorContainer: Color { pick(0xFECACA, 0x7F1D1D) }
    /// 경고 칸 바탕
    var tertiaryContainer: Color { pick(0x3A2C0C, 0xFEF3C7) }
    /// 경고 칸 글자
    var onTertiaryContainer: Color { pick(0xFDE68A, 0x78350F) }
    /// 저장 완료 칸 바탕
    var secondaryContainer: Color { pick(0x123A33, 0xCCFBF1) }
    /// 저장 완료 칸 글자
    var onSecondaryContainer: Color { pick(0xB8F5E0, 0x134E4A) }
    /// 제외된 카드처럼 한 단계 낮은 서피스
    var surfaceHigh: Color { pick(0x1B2740, 0xF1F5F9) }
    /// 보조 글자 (시스템 느낌)
    var onSurfaceVariant: Color { pick(0x9FB0C7, 0x475569) }
    /// 영수증 카드 최신 항목 강조 테두리
    var receiptHighlight: Color { pick(0x60A5FA, 0x2563EB) }
}

private struct PaletteKey: EnvironmentKey {
    static let defaultValue = Palette(dark: true)
}

extension EnvironmentValues {
    var palette: Palette {
        get { self[PaletteKey.self] }
        set { self[PaletteKey.self] = newValue }
    }
}
