import SwiftUI
import UIKit

/// 버튼이 눌렸을 때 줄어드는 크기
let pressScale: CGFloat = 0.96

/// 한 번에 고를 수 있는 사진 수
let maxPick = 15

/// 누르면 스프링으로 줄어들고 진동이 울리는 버튼 효과.
struct PressButtonStyle: ButtonStyle {
    var pressedScale: CGFloat = pressScale

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? pressedScale : 1.0)
            .opacity(configuration.isPressed ? 0.86 : 1.0)
            .animation(.spring(response: 0.28, dampingFraction: 0.55), value: configuration.isPressed)
            .onChange(of: configuration.isPressed) { pressed in
                if pressed {
                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                }
            }
    }
}

/// 주요 CTA 버튼. 바탕색이 에메랄드(또는 지정한 색)다.
struct PrimaryButton: View {
    let title: String
    var systemImage: String? = nil
    var container: Color? = nil
    var contentColor: Color? = nil
    var enabled: Bool = true
    var verticalPadding: CGFloat = 14
    var isLoading: Bool = false
    var loadingTitle: String? = nil
    let action: () -> Void

    @Environment(\.palette) private var p

    var body: some View {
        let base = container ?? p.emerald
        let fg = contentColor ?? p.onEmerald
        Button(action: action) {
            HStack(spacing: 8) {
                if isLoading {
                    ProgressView()
                        .progressViewStyle(.circular)
                        .tint(fg)
                    Text(loadingTitle ?? title)
                        .font(.system(size: 15, weight: .semibold))
                        .lineLimit(2)
                        .multilineTextAlignment(.center)
                } else {
                    if let systemImage {
                        Image(systemName: systemImage)
                            .font(.system(size: 16, weight: .semibold))
                    }
                    Text(title)
                        .font(.system(size: 15, weight: .semibold))
                        .lineLimit(2)
                        .multilineTextAlignment(.center)
                }
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, verticalPadding)
            .padding(.horizontal, 16)
            .background(base.opacity(enabled ? 1.0 : 0.28))
            .foregroundColor(fg.opacity(enabled ? 1.0 : 0.55))
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        }
        .buttonStyle(PressButtonStyle())
        .disabled(!enabled || isLoading)
    }
}

/// 테두리만 두르는 보조 버튼. 누르면 민트빛이 살짝 깔리고 같은 스프링 손맛을 준다.
struct OutlinedButton: View {
    let title: String
    var systemImage: String? = nil
    var accent: Color? = nil
    var contentColor: Color? = nil
    var enabled: Bool = true
    var verticalPadding: CGFloat = 14
    let action: () -> Void

    @Environment(\.palette) private var p

    var body: some View {
        let accentColor = accent ?? p.mint
        let fg = contentColor ?? p.textPrimary
        Button(action: action) {
            HStack(spacing: 8) {
                if let systemImage {
                    Image(systemName: systemImage)
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor((enabled ? accentColor : accentColor.opacity(0.4)))
                }
                Text(title)
                    .font(.system(size: 15, weight: .semibold))
                    .lineLimit(2)
                    .multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, verticalPadding)
            .padding(.horizontal, 16)
            .foregroundColor(fg.opacity(enabled ? 1.0 : 0.45))
            .background(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(accentColor.opacity(0.0001))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .stroke(accentColor.opacity(enabled ? 0.6 : 0.22), lineWidth: 1)
            )
        }
        .buttonStyle(PressButtonStyle())
        .disabled(!enabled)
    }
}

/// 아이콘 버튼에도 눌림 스프링과 진동을 준다.
struct IconButton: View {
    let systemName: String
    var tint: Color
    var enabled: Bool = true
    var label: String = ""
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: systemName)
                .font(.system(size: 19, weight: .semibold))
                .foregroundColor(tint)
                .frame(width: 40, height: 40)
                .contentShape(Rectangle())
        }
        .buttonStyle(PressButtonStyle(pressedScale: 0.88))
        .disabled(!enabled)
        .accessibilityLabel(Text(label))
    }
}

extension View {
    /// 둥근 카드 모양. 모서리 20, 1pt 테두리.
    func cardStyle(background: Color, border: Color) -> some View {
        self
            .padding(20)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .fill(background)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .stroke(border, lineWidth: 1)
            )
    }

    /// 목업 카드 모양. 모서리 14, 안쪽 여백 14, 1pt 테두리.
    func panelStyle(background: Color, border: Color) -> some View {
        self
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .fill(background)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(border, lineWidth: 1)
            )
    }
}

struct MoneyText: View {
    let amount: Int
    var size: CGFloat = 16
    var weight: Font.Weight = .semibold
    var color: Color? = nil

    @Environment(\.palette) private var p

    var body: some View {
        Text("\(ReceiptFormat.formattedNumber(amount)) 원")
            .font(.system(size: size, weight: weight).monospacedDigit())
            .foregroundColor(color ?? p.mint)
    }
}

struct TagView: View {
    let text: String
    let container: Color
    let content: Color

    var body: some View {
        Text(text)
            .font(.system(size: 12, weight: .medium))
            .foregroundColor(content)
            .padding(.horizontal, 10)
            .padding(.vertical, 4)
            .background(Capsule().fill(container))
    }
}

struct InfoRow: View {
    let label: String
    let value: String
    var mono: Bool = false

    @Environment(\.palette) private var p

    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            Text(label)
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(p.textSecondary)
                .frame(width: 72, alignment: .leading)
            Text(value)
                .font(mono ? .system(size: 12, design: .monospaced) : .system(size: 12))
                .foregroundColor(p.textPrimary)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

struct InfoBlock: View {
    let label: String
    let value: String
    var mono: Bool = false

    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(p.textSecondary)
            Text(value)
                .font(mono ? .system(size: 12, weight: .medium, design: .monospaced) : .system(size: 12))
                .foregroundColor(p.textPrimary)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

/// 이름표가 위에 있는 입력 칸.
struct InputField: View {
    let label: String
    var placeholder: String = ""
    var supporting: String? = nil
    @Binding var text: String
    var enabled: Bool = true
    var keyboard: UIKeyboardType = .default
    var lines: Int = 1

    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label)
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(p.textSecondary)
            Group {
                if lines > 1 {
                    TextField(
                        "",
                        text: $text,
                        prompt: Text(placeholder).foregroundColor(p.textSecondary.opacity(0.7)),
                        axis: .vertical
                    )
                    .lineLimit(lines...(lines + 2))
                } else {
                    TextField(
                        "",
                        text: $text,
                        prompt: Text(placeholder).foregroundColor(p.textSecondary.opacity(0.7))
                    )
                }
            }
            .keyboardType(keyboard)
            .disabled(!enabled)
            .font(.system(size: 14))
            .foregroundColor(p.textPrimary)
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(p.surfaceCard)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .stroke(p.cardBorder, lineWidth: 1)
            )
            .opacity(enabled ? 1 : 0.65)
            if let supporting {
                Text(supporting)
                    .font(.system(size: 11))
                    .foregroundColor(p.textSecondary)
            }
        }
    }
}

/// API 키가 없을 때 보여주는 경고 카드.
struct ApiKeyWarningCard: View {
    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Gemini API 키가 없습니다")
                .font(.system(size: 14, weight: .semibold))
                .foregroundColor(p.onErrorContainer)
            Text("iOS 프로젝트 빌드 설정(GEMINI_API_KEY)에 키를 넣고 앱을 다시 빌드하세요.")
                .font(.system(size: 12))
                .foregroundColor(p.onErrorContainer)
        }
        .cardStyle(background: p.errorContainer, border: p.error.opacity(0.5))
    }
}

struct NoticeCard: View {
    let message: String
    @Environment(\.palette) private var p

    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: "exclamationmark.triangle")
                .font(.system(size: 17, weight: .semibold))
                .foregroundColor(p.onErrorContainer)
            Text(message)
                .font(.system(size: 14))
                .foregroundColor(p.onErrorContainer)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .cardStyle(background: p.errorContainer, border: p.error.opacity(0.5))
    }
}

/// 같은 사진을 건너뛴다는 잠깐 안내
struct PhotoNoticeCard: View {
    let message: String
    let onDismiss: () -> Void
    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                Image(systemName: "exclamationmark.triangle")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundColor(p.onTertiaryContainer)
                Text("사진 확인")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(p.onTertiaryContainer)
                Spacer()
                Button("닫기", action: onDismiss)
                    .font(.system(size: 13, weight: .medium))
                    .foregroundColor(p.onTertiaryContainer)
            }
            Text(message)
                .font(.system(size: 12))
                .foregroundColor(p.onTertiaryContainer)
        }
        .cardStyle(background: p.tertiaryContainer, border: p.tertiaryContainer.opacity(0.9))
    }
}
