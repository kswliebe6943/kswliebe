import SwiftUI
import PhotosUI

// ---------------------------------------------------------------- 사진 넣기

struct PhotoCard: View {
    @ObservedObject var vm: MainViewModel
    let enabled: Bool
    let onCamera: () -> Void

    @Environment(\.palette) private var p
    @State private var picks: [PhotosPickerItem] = []
    @State private var showPicker = false
    @State private var loading = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 8) {
                Image(systemName: "camera")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(p.mint)
                Text("영수증 사진 넣기")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(p.textPrimary)
            }
            Text("인쇄된 글자와 볼펜 메모가 같이 보이게 찍어 주세요.\n사진은 한 장씩 차례로 읽으며, 고르기는 한 번에 \(maxPick)장까지입니다.")
                .font(.system(size: 12))
                .foregroundColor(p.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.top, 5)
                .padding(.bottom, 10)

            PhotoScanFrame(
                palette: p,
                enabled: enabled,
                onCamera: onCamera,
                onPick: { if !loading { showPicker = true } }
            )
            .frame(height: 220)

            HStack(spacing: 10) {
                PrimaryButton(
                    title: "영수증 스캔",
                    systemImage: "camera",
                    enabled: enabled,
                    verticalPadding: 16
                ) {
                    onCamera()
                }
                OutlinedButton(
                    title: "영수증 고르기",
                    systemImage: "photo.on.rectangle",
                    accent: p.cardBorder,
                    contentColor: p.textPrimary,
                    enabled: enabled && !loading,
                    verticalPadding: 16
                ) {
                    showPicker = true
                }
            }
            .padding(.top, 10)
        }
        .panelStyle(background: p.surfaceCard, border: p.cardBorder)
        .photosPicker(
            isPresented: $showPicker,
            selection: $picks,
            maxSelectionCount: maxPick,
            matching: .images
        )
        .onChange(of: picks) { selected in
            guard !selected.isEmpty else { return }
            let itemsToLoad = selected
            picks = []
            loading = true
            Task {
                var loaded: [PickedImage] = []
                for (index, item) in itemsToLoad.enumerated() {
                    if let data = try? await item.loadTransferable(type: Data.self) {
                        loaded.append(PickedImage(data: data, fileName: "사진 \(index + 1)"))
                    }
                }
                loading = false
                if loaded.isEmpty {
                    vm.showMessage("사진을 불러오지 못했습니다. 다시 골라 주세요.")
                } else {
                    vm.submitImages(loaded)
                }
            }
        }
    }
}

/// 영수증을 맞추는 스캔 프레임. 모서리 괄호와 움직이는 스캔 라인, 가운데 영수증 아이콘.
struct PhotoScanFrame: View {
    let palette: Palette
    let enabled: Bool
    let onCamera: () -> Void
    let onPick: () -> Void
    @State private var travel: CGFloat = 0.1

    var body: some View {
        ZStack {
            Canvas { context, size in
                let w = size.width
                let h = size.height
                let inset: CGFloat = 14
                let arm: CGFloat = 26
                let sw: CGFloat = 2.5
                let color = palette.mint

                var corners = Path()
                corners.move(to: CGPoint(x: inset, y: inset + arm))
                corners.addLine(to: CGPoint(x: inset, y: inset))
                corners.addLine(to: CGPoint(x: inset + arm, y: inset))
                corners.move(to: CGPoint(x: w - inset - arm, y: inset))
                corners.addLine(to: CGPoint(x: w - inset, y: inset))
                corners.addLine(to: CGPoint(x: w - inset, y: inset + arm))
                corners.move(to: CGPoint(x: inset, y: h - inset - arm))
                corners.addLine(to: CGPoint(x: inset, y: h - inset))
                corners.addLine(to: CGPoint(x: inset + arm, y: h - inset))
                corners.move(to: CGPoint(x: w - inset - arm, y: h - inset))
                corners.addLine(to: CGPoint(x: w - inset, y: h - inset))
                corners.addLine(to: CGPoint(x: w - inset, y: h - inset - arm))
                context.stroke(
                    corners,
                    with: .color(color),
                    style: StrokeStyle(lineWidth: sw, lineCap: .round, lineJoin: .round)
                )

                let lineY = h * travel
                let x0 = inset + 4
                let x1 = w - inset - 4
                if x1 > x0 {
                    var line = Path()
                    line.move(to: CGPoint(x: x0, y: lineY))
                    line.addLine(to: CGPoint(x: x1, y: lineY))
                    context.stroke(
                        line,
                        with: .linearGradient(
                            Gradient(colors: [
                                color.opacity(0),
                                color.opacity(0.85),
                                palette.scanLineCore,
                                color.opacity(0.85),
                                color.opacity(0),
                            ]),
                            startPoint: CGPoint(x: x0, y: lineY),
                            endPoint: CGPoint(x: x1, y: lineY)
                        ),
                        style: StrokeStyle(lineWidth: sw, lineCap: .round)
                    )
                }
            }

            Button(action: onCamera) {
                Color.clear
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .disabled(!enabled)

            VStack(spacing: 0) {
                ZStack {
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .fill(palette.surfaceCard.opacity(0.92))
                        .frame(width: 68, height: 68)
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .stroke(palette.mint.opacity(0.45), lineWidth: 1)
                        .frame(width: 68, height: 68)
                    Image(systemName: "doc.text")
                        .font(.system(size: 28, weight: .semibold))
                        .foregroundColor(palette.mint)
                }
                Text("여기에 영수증을 맞춰 촬영해 주세요")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(palette.textPrimary)
                    .multilineTextAlignment(.center)
                    .padding(.top, 12)
                Button(action: onPick) {
                    Text("+ 영수증 가져오기")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundColor(palette.mint)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 5)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .disabled(!enabled)
                .padding(.top, 2)
            }
            .padding(.horizontal, 20)
        }
        .background(palette.scanPanel)
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .stroke(palette.cardBorder, lineWidth: 1)
        )
        .onAppear {
            travel = 0.1
            withAnimation(.linear(duration: 1.7).repeatForever(autoreverses: true)) {
                travel = 0.9
            }
        }
    }
}

/// 실시간 정산 현황 카드
struct SettlementStatusCard: View {
    @ObservedObject var vm: MainViewModel
    @Environment(\.palette) private var p

    private var authorText: String {
        let name = vm.employeeName.trimmingCharacters(in: .whitespaces)
        return name.isEmpty ? "미입력" : name
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 7) {
            HStack(spacing: 8) {
                ZStack {
                    Circle()
                        .fill(p.emerald.opacity(0.20))
                        .frame(width: 24, height: 24)
                    Image(systemName: "checkmark")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(p.mint)
                }
                Text("실시간 정산 현황")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(p.textPrimary)
            }
            HStack(spacing: 10) {
                Text("작성자: \(authorText)")
                    .font(.system(size: 12))
                    .foregroundColor(p.textSecondary)
                    .lineLimit(1)
                Spacer(minLength: 0)
                Text("대상: \(vm.nextFileName)")
                    .font(.system(size: 12))
                    .foregroundColor(p.mint)
                    .lineLimit(1)
                    .truncationMode(.middle)
            }
            HStack(spacing: 0) {
                Text("현재 저장 내역: ")
                    .font(.system(size: 12))
                    .foregroundColor(p.textSecondary)
                Text("\(vm.entries.count)건 · 총 \(ReceiptFormat.formattedNumber(vm.totalAmount)) 원")
                    .font(.system(size: 12, weight: .semibold).monospacedDigit())
                    .foregroundColor(p.textPrimary)
                    .lineLimit(1)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            if vm.entries.isEmpty {
                Text("아직 저장된 내역이 없습니다.")
                    .font(.system(size: 12))
                    .foregroundColor(p.textSecondary)
            } else {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(Array(vm.entries.suffix(4))) { entry in
                            HStack(spacing: 5) {
                                Text("\(entry.date) \(entry.item.isEmpty ? entry.vendor : entry.item) \(ReceiptFormat.formattedNumber(entry.amount))원")
                                    .font(.system(size: 11, weight: .medium).monospacedDigit())
                                    .foregroundColor(p.textPrimary)
                                    .lineLimit(1)
                                Image(systemName: "checkmark")
                                    .font(.system(size: 9, weight: .bold))
                                    .foregroundColor(p.mint)
                            }
                            .padding(.horizontal, 8)
                            .padding(.vertical, 5)
                            .background(
                                RoundedRectangle(cornerRadius: 8, style: .continuous)
                                    .fill(p.surfaceSummary)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 8, style: .continuous)
                                    .stroke(p.cardBorder, lineWidth: 1)
                            )
                        }
                    }
                }
            }
            HStack(alignment: .top, spacing: 0) {
                Text("촬영 팁: ")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundColor(p.mint)
                Text("영수증을 평평하게 펴고 위에서 수직으로 찍으면 인식률이 높아집니다.")
                    .font(.system(size: 11))
                    .foregroundColor(p.textSecondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .panelStyle(background: p.surfaceCard, border: p.cardBorder)
    }
}

// ---------------------------------------------------------------- 읽는 중

struct AnalyzingCard: View {
    let state: Analyzing
    @Environment(\.palette) private var p

    private var fraction: Double {
        if state.total == 0 { return 0 }
        return min(max(Double(state.done) / Double(state.total), 0), 1)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 10) {
                Image(systemName: "viewfinder")
                    .font(.system(size: 19, weight: .semibold))
                    .foregroundColor(p.mint)
                VStack(alignment: .leading, spacing: 2) {
                    Text("영수증을 읽는 중")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor(p.textPrimary)
                    Text(state.label)
                        .font(.system(size: 12))
                        .foregroundColor(p.textSecondary)
                        .lineLimit(1)
                }
                Spacer()
                TagView(
                    text: "\(state.done) / \(state.total)",
                    container: p.emerald.opacity(0.18),
                    content: p.mint
                )
            }

            ScanMotionFrame(palette: p)
                .frame(height: 132)

            ProgressView(value: fraction)
                .tint(p.emerald)
        }
        .cardStyle(background: p.surfaceCard, border: p.cardBorder)
    }
}

/// 위에서 아래로 내려오는 스캔 모션 프레임.
/// 라인은 위 끝(0)에서 아래 끝(1)까지 반복 이동하고, 라인 위쪽에 빔이 지나간 잔광을 그린다.
struct ScanMotionFrame: View {
    let palette: Palette
    @State private var travel: CGFloat = 0

    private let sweepSeconds: Double = 1.7

    var body: some View {
        Canvas { context, size in
            let w = size.width
            let h = size.height
            // 0 이면 위 맨 끝, 1 이면 아래 맨 끝
            let lineY = h * travel

            if lineY > 1 {
                let minEdge = lineY - 0.5

                // 1) 라인 위로 길게 번지는 은은한 잔광 (빔이 지나간 자국)
                let trailStart = min(max(lineY - h * 0.55, 0), minEdge)
                let trailRect = CGRect(x: 0, y: trailStart, width: w, height: lineY - trailStart)
                context.fill(
                    Path(trailRect),
                    with: .linearGradient(
                        Gradient(colors: [
                            palette.mint.opacity(0),
                            palette.mint.opacity(0.14),
                            palette.mint.opacity(0.30),
                        ]),
                        startPoint: CGPoint(x: 0, y: trailStart),
                        endPoint: CGPoint(x: 0, y: lineY)
                    )
                )

                // 2) 라인 바로 위 짧고 진한 잔광 띠
                let nearStart = min(max(lineY - 20, 0), minEdge)
                let nearRect = CGRect(x: 0, y: nearStart, width: w, height: lineY - nearStart)
                context.fill(
                    Path(nearRect),
                    with: .linearGradient(
                        Gradient(colors: [
                            palette.mint.opacity(0),
                            palette.mint.opacity(0.55),
                        ]),
                        startPoint: CGPoint(x: 0, y: nearStart),
                        endPoint: CGPoint(x: 0, y: lineY)
                    )
                )
            }

            // 3) 스캔 라인. 가운데가 밝고 양끝은 투명하게 사라진다.
            let lineHeight: CGFloat = 3
            let lineTop = min(max(lineY - lineHeight / 2, 0), max(h - lineHeight, 0))
            let lineRect = CGRect(x: 0, y: lineTop, width: w, height: lineHeight)
            context.fill(
                Path(lineRect),
                with: .linearGradient(
                    Gradient(colors: [
                        palette.mint.opacity(0),
                        palette.mint.opacity(0.85),
                        palette.scanLineCore,
                        palette.mint.opacity(0.85),
                        palette.mint.opacity(0),
                    ]),
                    startPoint: CGPoint(x: 0, y: 0),
                    endPoint: CGPoint(x: w, y: 0)
                )
            )
        }
        .background(palette.scanPanel)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        .onAppear {
            travel = 0
            withAnimation(.linear(duration: sweepSeconds).repeatForever(autoreverses: false)) {
                travel = 1
            }
        }
    }
}

struct DraftCard: View {
    let count: Int
    let onOpen: () -> Void
    @Environment(\.palette) private var p

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 3) {
                Text("확인하지 않은 내역 \(count)건")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(p.textPrimary)
                Text("인식 결과를 고치고 저장하세요.")
                    .font(.system(size: 12))
                    .foregroundColor(p.textSecondary)
            }
            Spacer()
            PrimaryButton(title: "확인하기", action: onOpen)
                .fixedSize()
        }
        .cardStyle(background: p.surfaceCard, border: p.cardBorder)
    }
}

// ---------------------------------------------------------------- 확인

struct ReviewHeaderCard: View {
    @ObservedObject var vm: MainViewModel
    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("인식 결과 \(vm.items.count)건")
                .font(.system(size: 16, weight: .semibold))
                .foregroundColor(p.textPrimary)
            Text("손글씨는 틀릴 수 있습니다. 값을 고치고, 필요 없는 항목은 제외한 뒤 저장하세요.")
                .font(.system(size: 12))
                .foregroundColor(p.textSecondary)
            if vm.duplicateCount > 0 {
                HStack(alignment: .top, spacing: 8) {
                    Image(systemName: "exclamationmark.triangle")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(p.error)
                    Text("중복 의심 \(vm.duplicateCount)건입니다. 같은 내용입니다. 다시 확인하세요.")
                        .font(.system(size: 12))
                        .foregroundColor(p.error)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            Rectangle()
                .fill(p.cardBorder)
                .frame(height: 1)
            HStack {
                Text("저장할 \(vm.includedCount)건")
                    .font(.system(size: 14))
                    .foregroundColor(p.textPrimary)
                Spacer()
                MoneyText(amount: vm.includedAmount, size: 16)
            }
        }
        .cardStyle(background: p.surfaceCard, border: p.cardBorder)
    }
}

struct ItemCard: View {
    @ObservedObject var vm: MainViewModel
    let item: DraftItem
    let onSaveOne: () -> Void

    @Environment(\.palette) private var p

    private var editable: Bool {
        item.included && !item.saved && !vm.busy
    }

    private var cardBackground: Color {
        if item.saved { return p.secondaryContainer }
        if item.readError != nil { return p.errorContainer }
        if item.blocked { return p.errorContainer.opacity(0.6) }
        if item.included { return p.surfaceCard }
        return p.surfaceHigh
    }

    private var cardBorder: Color {
        if item.saved { return p.emerald.opacity(0.5) }
        if item.readError != nil || item.blocked { return p.error.opacity(0.5) }
        return p.cardBorder
    }

    private func binding(
        _ keyPath: WritableKeyPath<Draft, String>,
        digitsOnly: Bool = false
    ) -> Binding<String> {
        Binding(
            get: {
                vm.items.first(where: { $0.key == item.key })?.draft[keyPath: keyPath]
                    ?? item.draft[keyPath: keyPath]
            },
            set: { newValue in
                guard let current = vm.items.first(where: { $0.key == item.key }) else { return }
                var draft = current.draft
                draft[keyPath: keyPath] = digitsOnly
                    ? String(newValue.filter { $0.isNumber })
                    : newValue
                vm.updateDraft(item.key, draft)
            }
        )
    }

    var body: some View {
        let draft = item.draft
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("#\(item.index + 1)")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(p.onSurfaceVariant)
                    Text(item.fileName)
                        .font(.system(size: 12))
                        .foregroundColor(p.textPrimary)
                        .lineLimit(1)
                }
                Spacer()
                TagView(text: statusText(item), container: p.emerald.opacity(0.18), content: p.mint)
                IconButton(
                    systemName: "trash",
                    tint: p.onSurfaceVariant,
                    enabled: !item.saved,
                    label: "목록에서 빼기"
                ) {
                    vm.removeItem(item.key)
                }
            }

            if let error = item.readError {
                Text(error)
                    .font(.system(size: 12))
                    .foregroundColor(p.onErrorContainer)
                    .frame(maxWidth: .infinity, alignment: .leading)
                HStack(spacing: 8) {
                    PrimaryButton(
                        title: "다시 분석",
                        systemImage: "arrow.clockwise",
                        enabled: !vm.busy
                    ) {
                        vm.retryItem(item.key)
                    }
                    OutlinedButton(
                        title: "직접 입력",
                        systemImage: "square.and.pencil",
                        enabled: !vm.busy
                    ) {
                        vm.enableManual(item.key)
                    }
                }
            } else {
                if let preview = item.preview {
                    Image(uiImage: preview)
                        .resizable()
                        .scaledToFit()
                        .frame(maxWidth: .infinity)
                        .frame(height: 150)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                }

                HStack(spacing: 12) {
                    InputField(
                        label: "날짜",
                        placeholder: "12/7",
                        text: binding(\.date),
                        enabled: editable
                    )
                    InputField(
                        label: "금액",
                        placeholder: "0",
                        text: binding(\.amountText, digitsOnly: true),
                        enabled: editable,
                        keyboard: .numberPad
                    )
                }
                InputField(
                    label: "품목",
                    placeholder: "예: 중식",
                    text: binding(\.item),
                    enabled: editable
                )
                InputField(
                    label: "적요",
                    placeholder: "예: (이재현,김경태) - 키오스크 납품 및 설치",
                    text: binding(\.description),
                    enabled: editable,
                    lines: 2
                )
                InputField(
                    label: "지출처명",
                    placeholder: "예: 보배반점 충주호암점",
                    text: binding(\.vendor),
                    enabled: editable
                )

                if let amount = draft.amount {
                    Text("\(ReceiptFormat.formattedNumber(amount)) 원")
                        .font(.system(size: 12))
                        .foregroundColor(p.onSurfaceVariant)
                } else {
                    Text("금액을 숫자로 넣으세요.")
                        .font(.system(size: 12))
                        .foregroundColor(p.onSurfaceVariant)
                }

                if !item.saved && item.included && !item.saving && !item.reading && !draft.toFields().valid {
                    Text("날짜, 지출처명, 금액은 반드시 있어야 합니다.")
                        .font(.system(size: 12))
                        .foregroundColor(p.error)
                }

                if item.blocked {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack(alignment: .top, spacing: 8) {
                            Image(systemName: "exclamationmark.triangle")
                                .font(.system(size: 16, weight: .semibold))
                                .foregroundColor(p.onErrorContainer)
                            Text(item.duplicate ?? "같은 내용입니다. 다시 확인하세요.")
                                .font(.system(size: 12))
                                .foregroundColor(p.onErrorContainer)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        HStack(spacing: 8) {
                            OutlinedButton(
                                title: "빼기",
                                systemImage: "trash",
                                accent: p.error,
                                contentColor: p.onErrorContainer,
                                enabled: !vm.busy
                            ) {
                                vm.removeItem(item.key)
                            }
                            PrimaryButton(
                                title: "그래도 저장",
                                systemImage: "checkmark",
                                enabled: !vm.busy
                            ) {
                                vm.allowDuplicate(item.key)
                            }
                        }
                    }
                    .padding(14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(p.errorContainer)
                    )
                }
            }

            if item.saving || item.reading {
                ProgressView()
                    .tint(p.emerald)
                    .frame(maxWidth: .infinity)
            }

            if !item.saved {
                HStack(spacing: 8) {
                    OutlinedButton(
                        title: item.included ? "제외하기" : "포함하기",
                        enabled: !vm.busy
                    ) {
                        vm.toggleIncluded(item.key)
                    }
                    PrimaryButton(
                        title: "이 항목만 저장",
                        systemImage: "square.and.arrow.down",
                        enabled: item.included && item.saveable && !vm.busy && vm.canSave
                    ) {
                        onSaveOne()
                    }
                }
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .fill(cardBackground)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(cardBorder, lineWidth: 1)
        )
    }

    private func statusText(_ item: DraftItem) -> String {
        if item.blocked && !item.saved { return "중복 의심" }
        switch item.save {
        case .saved: return "저장됨"
        case .saving: return "저장 중"
        case .reading: return "다시 분석 중"
        case .failed: return item.included ? "직접 입력 대기" : "인식 실패"
        case .pending: return item.included ? "저장 전" : "제외됨"
        }
    }
}

struct SaveAllCard: View {
    @ObservedObject var vm: MainViewModel
    let onSaveAll: () -> Void
    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("저장할 \(vm.includedCount)건")
                    .font(.system(size: 14))
                    .foregroundColor(p.textPrimary)
                Spacer()
                MoneyText(amount: vm.includedAmount, size: 16)
            }
            Text("저장 위치: \(vm.savedPath)")
                .font(.system(size: 12, design: .monospaced))
                .foregroundColor(p.onSurfaceVariant)
                .frame(maxWidth: .infinity, alignment: .leading)
            if !vm.canSave {
                Text("먼저 위에서 내 이름을 넣으세요. 파일 이름에 들어갑니다.")
                    .font(.system(size: 12))
                    .foregroundColor(p.error)
            }
            if let progress = vm.progress {
                Text(progress)
                    .font(.system(size: 12))
                    .foregroundColor(p.onSurfaceVariant)
            }
            if vm.busy {
                ProgressView()
                    .tint(p.emerald)
            }
            HStack(spacing: 12) {
                OutlinedButton(
                    title: "뒤로",
                    systemImage: "chevron.left",
                    enabled: !vm.busy,
                    verticalPadding: 14
                ) {
                    vm.goBack()
                }
                .frame(width: 96)
                PrimaryButton(
                    title: "Documents 폴더에 저장",
                    systemImage: "square.and.arrow.down",
                    enabled: !vm.busy && vm.includedCount > 0 && vm.canSave
                ) {
                    onSaveAll()
                }
            }
        }
        .cardStyle(background: p.surfaceCard, border: p.cardBorder)
    }
}

// ---------------------------------------------------------------- 저장 결과

struct ResultCard: View {
    let summary: SaveSummary
    @Environment(\.palette) private var p

    private var appName: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleName") as? String ?? "ZoomReceipt"
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 10) {
                Image(systemName: summary.savedCount > 0 ? "checkmark.circle" : "exclamationmark.triangle")
                    .font(.system(size: 22, weight: .semibold))
                    .foregroundColor(summary.savedCount > 0 ? p.mint : p.error)
                Text(summary.savedCount > 0 ? "저장을 마쳤습니다" : "저장하지 못했습니다")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundColor(p.textPrimary)
            }
            MoneyText(amount: summary.totalAmount, size: 30, weight: .bold)
            Text("누적 금액")
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(p.textSecondary)

            Rectangle()
                .fill(p.cardBorder)
                .frame(height: 1)

            InfoRow(label: "이번 저장", value: "\(summary.savedCount)건")
            InfoRow(label: "누적 건수", value: "\(summary.totalCount)건")
            if let writtenDate = summary.writtenDate {
                InfoRow(label: "작성일", value: writtenDate)
            }
            if let period = summary.period {
                InfoRow(label: "기간", value: period)
            }
            if let fileName = summary.fileName {
                InfoRow(label: "파일", value: fileName, mono: true)
            }
            if let filePath = summary.filePath {
                InfoRow(label: "저장 위치", value: filePath, mono: true)
            }

            ForEach(summary.messages.indices, id: \.self) { index in
                Text(summary.messages[index])
                    .font(.system(size: 12))
                    .foregroundColor(p.error)
            }

            Text("파일 앱에서 '내 iPhone > \(appName)' 폴더를 열면 파일이 보입니다.")
                .font(.system(size: 12))
                .foregroundColor(p.textSecondary)
        }
        .cardStyle(background: p.surfaceSummary, border: p.emerald.opacity(0.55))
    }
}

struct ResultActions: View {
    let onOpen: () -> Void
    let onNew: () -> Void
    let onBack: () -> Void

    var body: some View {
        VStack(spacing: 12) {
            PrimaryButton(title: "엑셀 파일 열기", systemImage: "tablecells", action: onOpen)
            OutlinedButton(title: "새 영수증 넣기", systemImage: "doc.text", action: onNew)
            OutlinedButton(title: "확인 화면 다시 보기", systemImage: "chevron.left", action: onBack)
        }
    }
}
