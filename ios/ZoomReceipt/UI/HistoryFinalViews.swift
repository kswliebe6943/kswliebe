import SwiftUI

// ---------------------------------------------------------------- 내역조회 탭

struct EmployeeNameCard: View {
    @ObservedObject var vm: MainViewModel
    @Environment(\.palette) private var p

    var body: some View {
        HStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 2) {
                ZStack(alignment: .leading) {
                    if vm.employeeName.isEmpty {
                        Text("이름")
                            .font(.system(size: 18, weight: .bold))
                            .foregroundColor(p.textSecondary.opacity(0.55))
                    }
                    TextField(
                        "",
                        text: Binding(
                            get: { vm.employeeName },
                            set: { vm.updateEmployeeName($0) }
                        )
                    )
                    .font(.system(size: 18, weight: .bold))
                    .foregroundColor(p.textPrimary)
                    .textFieldStyle(.plain)
                }
                Text("직원명")
                    .font(.system(size: 11))
                    .foregroundColor(p.textSecondary)
            }
            .frame(width: 82, alignment: .leading)

            Rectangle()
                .fill(p.cardBorder)
                .frame(width: 1, height: 38)
                .padding(.horizontal, 10)

            Image(systemName: "tablecells")
                .font(.system(size: 14, weight: .semibold))
                .foregroundColor(p.mint)
            Text(vm.nextFileName)
                .font(.system(size: 12))
                .foregroundColor(p.mint)
                .lineLimit(1)
                .truncationMode(.middle)
                .padding(.leading, 6)
                .frame(maxWidth: .infinity, alignment: .leading)
            TagView(
                text: vm.entries.isEmpty ? "준비 중" : "저장 완료",
                container: p.emerald.opacity(0.18),
                content: p.mint
            )
        }
        .panelStyle(background: p.surfaceCard, border: p.cardBorder)
    }
}

/// 확인 화면에 남아 있는 중복 의심 카드 안내
struct DuplicateDraftCard: View {
    let count: Int
    let onOpen: () -> Void
    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top, spacing: 8) {
                Image(systemName: "exclamationmark.triangle")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundColor(p.onErrorContainer)
                Text("저장 전 카드 중 중복 의심 \(count)건이 있습니다. 같은 내용입니다. 다시 확인하세요.")
                    .font(.system(size: 12))
                    .foregroundColor(p.onErrorContainer)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            OutlinedButton(
                title: "확인 화면 열기",
                systemImage: "exclamationmark.triangle",
                accent: p.error,
                contentColor: p.onErrorContainer,
                verticalPadding: 12,
                action: onOpen
            )
        }
        .cardStyle(background: p.errorContainer, border: p.error.opacity(0.5))
    }
}

/// 저장된 내역 중 날짜·지출처명·금액이 같은 건 경고
struct SavedDuplicateCard: View {
    let groups: [[Entry]]
    @Environment(\.palette) private var p

    var body: some View {
        let count = groups.reduce(0) { $0 + $1.count }
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top, spacing: 8) {
                Image(systemName: "exclamationmark.triangle")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundColor(p.onTertiaryContainer)
                Text("저장된 내역 중 같은 내용이 \(groups.count)쌍(\(count)건) 있습니다. 다시 확인하세요.")
                    .font(.system(size: 12))
                    .foregroundColor(p.onTertiaryContainer)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            ForEach(groups.indices, id: \.self) { index in
                let group = groups[index]
                if let first = group.first {
                    Text("\(ReceiptFormat.combinedText(first.toFields())) · \(first.vendor) · \(ReceiptFormat.formattedNumber(first.amount))원 (\(group.count)건)")
                        .font(.system(size: 12))
                        .foregroundColor(p.onTertiaryContainer)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
        }
        .cardStyle(background: p.tertiaryContainer, border: p.tertiaryContainer.opacity(0.9))
    }
}

struct EmptyHistoryCard: View {
    let onAdd: () -> Void
    @Environment(\.palette) private var p

    var body: some View {
        VStack(spacing: 0) {
            VStack(spacing: 0) {
                ZStack {
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .fill(p.emerald.opacity(0.16))
                        .frame(width: 56, height: 56)
                    Image(systemName: "doc.text")
                        .font(.system(size: 24, weight: .semibold))
                        .foregroundColor(p.mint)
                }
                Text("저장된 내역이 없습니다")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(p.textPrimary)
                    .padding(.top, 14)
                Text("스캔 탭에서 영수증 사진을 넣고 저장하면 여기에 쌓입니다.")
                    .font(.system(size: 12))
                    .foregroundColor(p.textSecondary)
                    .multilineTextAlignment(.center)
                    .padding(.top, 6)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 24)

            Rectangle()
                .fill(p.cardBorder)
                .frame(height: 1)

            PrimaryButton(
                title: "영수증 추가",
                systemImage: "viewfinder",
                verticalPadding: 14,
                action: onAdd
            )
            .padding(.top, 10)
        }
        .panelStyle(background: p.surfaceCard, border: p.cardBorder)
    }
}

struct SavedEntriesCard: View {
    @ObservedObject var vm: MainViewModel
    @Environment(\.palette) private var p

    var body: some View {
        HStack(spacing: 0) {
            Rectangle()
                .fill(p.emerald)
                .frame(width: 3)
            VStack(alignment: .leading, spacing: 7) {
                HStack(spacing: 8) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .fill(p.emerald.opacity(0.16))
                            .frame(width: 26, height: 26)
                        Image(systemName: "doc.text")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(p.mint)
                    }
                    Text("저장된 내역")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(p.textPrimary)
                    Spacer()
                    TagView(
                        text: "\(vm.entries.count)건",
                        container: p.emerald.opacity(0.20),
                        content: p.mint
                    )
                }
                Text("\(ReceiptFormat.formattedNumber(vm.totalAmount)) 원")
                    .font(.system(size: 30, weight: .bold).monospacedDigit())
                    .foregroundColor(p.mint)
                HistoryMetaRow(label: "작성일", value: vm.writtenDate)
                HistoryMetaRow(label: "정산 기간", value: vm.period)
                HistoryMetaRow(label: "저장 위치", value: vm.savedPath, mono: true)
            }
            .padding(.leading, 14)
            .padding(.trailing, 14)
            .padding(.vertical, 14)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(p.surfaceCard)
        )
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .stroke(p.emerald.opacity(0.45), lineWidth: 1)
        )
    }
}

struct HistoryMetaRow: View {
    let label: String
    let value: String
    var mono: Bool = false
    @Environment(\.palette) private var p

    var body: some View {
        HStack(alignment: .top, spacing: 0) {
            Text("•")
                .font(.system(size: 12))
                .foregroundColor(p.textSecondary)
                .frame(width: 13, alignment: .leading)
            Text(label)
                .font(.system(size: 12))
                .foregroundColor(p.textSecondary)
                .frame(width: 64, alignment: .leading)
            Text(value)
                .font(mono ? .system(size: 12, weight: .medium, design: .monospaced) : .system(size: 12, weight: .medium))
                .foregroundColor(p.textPrimary)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

/// 영수증 카드의 위·아래 톱니(지그재그) 실루엣.
struct ReceiptEntryShape: Shape {
    var toothH: CGFloat = 5
    var toothW: CGFloat = 10

    func path(in rect: CGRect) -> Path {
        var path = Path()
        let w = rect.width
        let h = rect.height
        let toothH = min(self.toothH, h / 4)
        path.move(to: CGPoint(x: 0, y: toothH))
        var x: CGFloat = 0
        while x < w {
            let next = min(x + toothW, w)
            let mid = (x + next) / 2
            path.addLine(to: CGPoint(x: mid, y: 0))
            path.addLine(to: CGPoint(x: next, y: toothH))
            x = next
        }
        let bottomY = h - toothH
        path.addLine(to: CGPoint(x: w, y: bottomY))
        x = w
        while x > 0 {
            let next = max(x - toothW, 0)
            let mid = (x + next) / 2
            path.addLine(to: CGPoint(x: mid, y: h))
            path.addLine(to: CGPoint(x: next, y: bottomY))
            x = next
        }
        path.closeSubpath()
        return path
    }
}

struct DashedDivider: View {
    let color: Color

    var body: some View {
        GeometryReader { geo in
            Path { path in
                path.move(to: CGPoint(x: 0, y: 0.5))
                path.addLine(to: CGPoint(x: geo.size.width, y: 0.5))
            }
            .stroke(color, style: StrokeStyle(lineWidth: 1, dash: [5, 4]))
        }
        .frame(height: 1)
    }
}

struct HistoryEntryCard: View {
    let entry: Entry
    let number: Int
    let highlight: Bool
    @Environment(\.palette) private var p

    private var title: String {
        let vendor = entry.vendor.trimmingCharacters(in: .whitespaces)
        if !vendor.isEmpty { return vendor }
        let item = entry.item.trimmingCharacters(in: .whitespaces)
        return item.isEmpty ? "영수증" : item
    }

    private var subtitle: String {
        let title = self.title
        return [entry.item, entry.description]
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty && $0 != title }
            .joined(separator: " · ")
    }

    var body: some View {
        let borderColor = highlight ? p.receiptHighlight : p.cardBorder
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text(ReceiptFormat.normalizeDate(entry.date))
                    .font(.system(size: 12, weight: .medium).monospacedDigit())
                    .foregroundColor(p.textSecondary)
                Spacer()
                Text("NO.\(number)")
                    .font(.system(size: 11, weight: .medium).monospacedDigit())
                    .foregroundColor(highlight ? p.receiptHighlight : p.textSecondary)
            }
            Text(title)
                .font(.system(size: 17, weight: .bold))
                .foregroundColor(p.textPrimary)
                .lineLimit(1)
                .padding(.top, 6)
            if !subtitle.isEmpty {
                Text(subtitle)
                    .font(.system(size: 12))
                    .foregroundColor(p.textSecondary)
                    .lineLimit(2)
                    .padding(.top, 4)
            }
            DashedDivider(color: p.cardBorder)
                .padding(.top, 13)
            HStack(alignment: .firstTextBaseline) {
                Text("금액")
                    .font(.system(size: 12))
                    .foregroundColor(p.textSecondary)
                Spacer()
                Text("\(ReceiptFormat.formattedNumber(entry.amount))원")
                    .font(.system(size: 21, weight: .bold).monospacedDigit())
                    .foregroundColor(p.textPrimary)
                    .lineLimit(1)
            }
            .padding(.top, 9)
        }
        .padding(.leading, 18)
        .padding(.trailing, 18)
        .padding(.top, 16)
        .padding(.bottom, 18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(ReceiptEntryShape().fill(p.surfaceCard))
        .overlay(
            ReceiptEntryShape()
                .stroke(borderColor, lineWidth: highlight ? 1.6 : 1)
        )
    }
}

// ---------------------------------------------------------------- 최종내역 탭

struct FinalSummaryCard: View {
    @ObservedObject var vm: MainViewModel
    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 9) {
                ZStack {
                    RoundedRectangle(cornerRadius: 9, style: .continuous)
                        .fill(p.emerald.opacity(0.18))
                        .frame(width: 30, height: 30)
                    Image(systemName: "tablecells")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(p.mint)
                }
                Text("누적 지출 요약")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(p.textPrimary)
                Spacer()
                TagView(
                    text: "\(vm.entries.count)건",
                    container: p.emerald.opacity(0.20),
                    content: p.mint
                )
            }
            Text("\(ReceiptFormat.formattedNumber(vm.totalAmount)) 원")
                .font(.system(size: 30, weight: .bold).monospacedDigit())
                .foregroundColor(p.mint)
            Text("지금까지 저장된 내역 전체")
                .font(.system(size: 12))
                .foregroundColor(p.textSecondary)
            Rectangle()
                .fill(p.cardBorder)
                .frame(height: 1)
                .padding(.vertical, 2)
            VStack(alignment: .leading, spacing: 7) {
                InfoRow(
                    label: "직원명",
                    value: vm.employeeName.trimmingCharacters(in: .whitespaces).isEmpty ? "아직 없음" : vm.employeeName
                )
                InfoRow(label: "작성일", value: vm.writtenDate)
                InfoRow(label: "기간", value: vm.period)
                InfoRow(label: "파일 이름", value: vm.nextFileName, mono: true)
                InfoRow(
                    label: vm.outputFile != nil ? "저장 위치" : "저장할 위치",
                    value: vm.savedPath,
                    mono: true
                )
            }
            if !vm.canSave {
                Text("먼저 내역조회 탭에서 내 이름을 넣어 주세요. 이름으로 파일을 만듭니다.")
                    .font(.system(size: 12))
                    .foregroundColor(p.error)
            }
            if let progress = vm.progress {
                Text(progress)
                    .font(.system(size: 12))
                    .foregroundColor(p.textSecondary)
            }
            if vm.busy {
                ProgressView()
                    .tint(p.emerald)
            }
        }
        .panelStyle(background: p.surfaceSummary, border: p.emerald.opacity(0.45))
    }
}

struct FinalStatusCard: View {
    @ObservedObject var vm: MainViewModel
    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("내역 검증 및 상태")
                .font(.system(size: 15, weight: .semibold))
                .foregroundColor(p.textPrimary)
            HStack(spacing: 8) {
                Image(systemName: "checkmark")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(p.mint)
                Text("영수증 스캔 완료 (\(vm.entries.count)건)")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(p.textPrimary)
                Spacer()
                Text("\(ReceiptFormat.formattedNumber(vm.totalAmount)) 원")
                    .font(.system(size: 13, weight: .semibold).monospacedDigit())
                    .foregroundColor(p.textPrimary)
            }
            if !vm.entries.isEmpty {
                VStack(alignment: .leading, spacing: 3) {
                    ForEach(Array(vm.entries.prefix(3))) { entry in
                        Text("\(entry.date) \(entry.item.isEmpty ? entry.vendor : entry.item) (\(ReceiptFormat.formattedNumber(entry.amount))원)")
                            .font(.system(size: 12))
                            .foregroundColor(p.textSecondary)
                            .lineLimit(1)
                    }
                    if vm.entries.count > 3 {
                        Text("외 \(vm.entries.count - 3)건")
                            .font(.system(size: 12))
                            .foregroundColor(p.textSecondary)
                    }
                }
                .padding(.leading, 24)
            }
            StatusCheckRow(text: "엑셀 서식 데이터 매핑 완료")
            StatusCheckRow(text: "내보내기 준비 완료")
        }
        .panelStyle(background: p.surfaceCard, border: p.cardBorder)
    }
}

struct StatusCheckRow: View {
    let text: String
    @Environment(\.palette) private var p

    var body: some View {
        HStack(spacing: 8) {
            Image(systemName: "checkmark")
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(p.mint)
            Text(text)
                .font(.system(size: 13))
                .foregroundColor(p.textPrimary)
        }
    }
}

struct ExcelExportBanner: View {
    let result: ExcelExportResult
    @Environment(\.palette) private var p

    var body: some View {
        let accent = result.success ? p.emerald : p.error
        HStack(spacing: 9) {
            Image(systemName: result.success ? "checkmark.circle" : "exclamationmark.triangle")
                .font(.system(size: 15, weight: .semibold))
                .foregroundColor(result.success ? p.mint : p.error)
            VStack(alignment: .leading, spacing: 2) {
                Text(result.success ? "방금 생성됨 · \(result.timeLabel)" : "생성 실패 · \(result.timeLabel)")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(result.success ? p.mint : p.error)
                Text(result.path ?? result.message)
                    .font(.system(size: 11))
                    .foregroundColor(p.textSecondary)
                    .lineLimit(2)
                    .truncationMode(.middle)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .padding(.horizontal, 13)
        .padding(.vertical, 11)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(accent.opacity(0.12))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .stroke(accent.opacity(0.45), lineWidth: 1)
        )
    }
}
