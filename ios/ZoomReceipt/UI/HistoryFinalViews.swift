import SwiftUI

// ---------------------------------------------------------------- 내역조회 탭

struct EmployeeNameCard: View {
    @ObservedObject var vm: MainViewModel
    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("내 이름 (직원명)")
                .font(.system(size: 16, weight: .semibold))
                .foregroundColor(p.textPrimary)
            InputField(
                label: "직원명",
                placeholder: "예: 홍길동",
                supporting: "파일 이름에 들어가고 다음 실행에도 남습니다.",
                text: Binding(
                    get: { vm.employeeName },
                    set: { vm.updateEmployeeName($0) }
                )
            )
            InfoBlock(label: "파일 이름", value: vm.nextFileName, mono: true)
        }
        .cardStyle(background: p.surfaceCard, border: p.cardBorder)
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
    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("저장된 내역이 없습니다")
                .font(.system(size: 16, weight: .semibold))
                .foregroundColor(p.textPrimary)
            Text("스캔 탭에서 영수증 사진을 넣고 저장하면 여기에 쌓입니다.")
                .font(.system(size: 12))
                .foregroundColor(p.textSecondary)
        }
        .cardStyle(background: p.surfaceCard, border: p.cardBorder)
    }
}

struct SavedEntriesCard: View {
    @ObservedObject var vm: MainViewModel
    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Image(systemName: "doc.text")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundColor(p.mint)
                Text("저장된 내역")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(p.textPrimary)
                Spacer()
                TagView(
                    text: "\(vm.entries.count)건",
                    container: p.emerald.opacity(0.18),
                    content: p.mint
                )
            }
            MoneyText(amount: vm.totalAmount, size: 24, weight: .semibold)
            InfoRow(label: "작성일", value: vm.writtenDate)
            InfoRow(label: "기간", value: vm.period)
            InfoRow(label: "저장 위치", value: vm.savedPath, mono: true)

            Rectangle()
                .fill(p.cardBorder)
                .frame(height: 1)

            ForEach(vm.entries) { entry in
                HStack(alignment: .top, spacing: 12) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(ReceiptFormat.combinedText(entry.toFields()))
                            .font(.system(size: 12))
                            .foregroundColor(p.textPrimary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        Text(entry.vendor)
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(p.onSurfaceVariant)
                    }
                    MoneyText(
                        amount: entry.amount,
                        size: 14,
                        weight: .semibold,
                        color: p.textPrimary
                    )
                }
                .padding(.vertical, 6)
            }
        }
        .cardStyle(background: p.surfaceCard, border: p.cardBorder)
    }
}

// ---------------------------------------------------------------- 최종내역 탭

struct FinalSummaryCard: View {
    @ObservedObject var vm: MainViewModel
    @Environment(\.palette) private var p

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 10) {
                ZStack {
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .fill(p.emerald.opacity(0.16))
                        .frame(width: 36, height: 36)
                    Image(systemName: "tablecells")
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundColor(p.mint)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text("누적 지출 요약")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(p.textSecondary)
                    Text("지금까지 저장한 내역 전체")
                        .font(.system(size: 12))
                        .foregroundColor(p.textSecondary)
                }
                Spacer()
                TagView(
                    text: "\(vm.entries.count)건",
                    container: p.emerald.opacity(0.18),
                    content: p.mint
                )
            }

            MoneyText(amount: vm.totalAmount, size: 30, weight: .bold)

            Rectangle()
                .fill(p.cardBorder)
                .frame(height: 1)

            InfoBlock(
                label: "직원명",
                value: vm.employeeName.trimmingCharacters(in: .whitespaces).isEmpty ? "아직 없음" : vm.employeeName
            )
            InfoBlock(label: "파일 이름", value: vm.nextFileName, mono: true)
            InfoBlock(
                label: vm.outputFile != nil ? "저장된 위치" : "저장할 위치",
                value: vm.savedPath,
                mono: true
            )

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

            PrimaryButton(
                title: "엑셀 파일 만들기 · 갱신",
                systemImage: "square.and.arrow.down",
                enabled: !vm.busy && !vm.entries.isEmpty && vm.canSave
            ) {
                vm.exportAll()
            }

            PrimaryButton(
                title: "엑셀 파일 공유",
                systemImage: "square.and.arrow.up",
                container: p.share,
                contentColor: p.onShare,
                enabled: !vm.busy && !vm.entries.isEmpty && vm.canSave
            ) {
                vm.shareOutput()
            }

            OutlinedButton(
                title: "엑셀 양식으로 출력",
                systemImage: "printer",
                enabled: !vm.busy && !vm.entries.isEmpty && vm.canSave,
                verticalPadding: 12
            ) {
                vm.printOutput()
            }

            OutlinedButton(
                title: "저장한 엑셀 열기",
                systemImage: "arrow.up.forward.app",
                accent: p.mint,
                verticalPadding: 12
            ) {
                vm.openOutput()
            }

            Text("공유를 누르면 최신 엑셀을 다시 만든 뒤 카카오톡·문자·메일·드라이브 같은 공유 앱 목록을 엽니다.")
                .font(.system(size: 12))
                .foregroundColor(p.textSecondary)
        }
        .cardStyle(background: p.surfaceSummary, border: p.emerald.opacity(0.55))
    }
}
