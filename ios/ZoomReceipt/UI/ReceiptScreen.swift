import SwiftUI
import UIKit

struct ReceiptScreen: View {
    @ObservedObject var vm: MainViewModel

    @State private var showCamera = false

    /// 화면을 그리는 시점의 다크/화이트 색.
    private var p: Palette { Palette(dark: vm.darkTheme) }

    private var inputEnabled: Bool {
        !vm.busy && vm.analyzing == nil
    }

    var body: some View {
        ZStack {
            p.background.ignoresSafeArea()

            VStack(spacing: 0) {
                topBar

                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        content
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 8)
                    .padding(.bottom, 28)
                }
                .scrollDismissesKeyboard(.interactively)

                bottomBar
            }

            if let message = vm.message {
                VStack {
                    Spacer()
                    Text(message)
                        .font(.system(size: 13, weight: .medium))
                        .foregroundColor(p.textPrimary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 12)
                        .background(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .fill(p.surfaceCard)
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .stroke(p.cardBorder, lineWidth: 1)
                        )
                        .padding(.horizontal, 16)
                        .padding(.bottom, 104)
                        .onTapGesture { vm.clearMessage() }
                }
                .transition(.opacity)
            }
        }
        .environment(\.palette, Palette(dark: vm.darkTheme))
        .animation(.easeInOut(duration: 0.2), value: vm.message)
        .fullScreenCover(isPresented: $showCamera) {
            CameraPicker { image in
                if let data = image.jpegData(compressionQuality: 0.9) {
                    vm.submitImage(PickedImage(data: data, fileName: "카메라 사진.jpg"))
                } else {
                    vm.showMessage("사진을 저장하지 못했습니다.")
                }
            }
            .ignoresSafeArea()
        }
    }

    // ---------------------------------------------------------------- 상단 바

    private var topBar: some View {
        HStack(spacing: 4) {
            IconButton(
                systemName: "chevron.left",
                tint: vm.canGoBack ? p.textPrimary : p.outline,
                enabled: vm.canGoBack,
                label: "뒤로 가기"
            ) {
                vm.goBack()
            }

            VStack(alignment: .leading, spacing: 1) {
                Text("지출 정산")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundColor(p.textPrimary)
                Text(screenLabel)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(p.mint)
            }

            Spacer()

            IconButton(
                systemName: vm.darkTheme ? "sun.max" : "moon",
                tint: p.mint,
                label: vm.darkTheme ? "화이트 모드로 바꾸기" : "다크 모드로 바꾸기"
            ) {
                vm.toggleTheme()
            }

            IconButton(
                systemName: "chevron.right",
                tint: vm.canGoForward ? p.textPrimary : p.outline,
                enabled: vm.canGoForward,
                label: "앞으로 가기"
            ) {
                vm.goForward()
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 6)
        .background(p.background)
    }

    private var screenLabel: String {
        switch vm.tab {
        case .scan:
            switch vm.page {
            case .home: return "스캔 · 영수증 넣기"
            case .review: return "확인 · 값 고치기"
            case .result: return "저장 완료"
            }
        case .history:
            return "내역조회 · 저장된 내역"
        case .final:
            return "최종내역 · 누적 요약"
        }
    }

    // ---------------------------------------------------------------- 내용

    @ViewBuilder
    private var content: some View {
        switch vm.tab {
        case .scan:
            scanContent
        case .history:
            historyContent
        case .final:
            finalContent
        }
    }

    @ViewBuilder
    private var scanContent: some View {
        switch vm.page {
        case .home:
            if !vm.apiReady {
                ApiKeyWarningCard()
            }
            if let failure = vm.failure {
                NoticeCard(message: failure)
            }
            if let notice = vm.notice {
                PhotoNoticeCard(message: notice, onDismiss: vm.dismissNotice)
            }
            PhotoCard(vm: vm, enabled: inputEnabled) {
                if UIImagePickerController.isSourceTypeAvailable(.camera) {
                    showCamera = true
                } else {
                    vm.cameraUnavailable()
                }
            }
            if let state = vm.analyzing {
                AnalyzingCard(state: state)
            }
            if vm.draftCount > 0 && vm.analyzing == nil {
                DraftCard(count: vm.draftCount, onOpen: vm.openReview)
            }
            SettlementStatusCard(vm: vm)

        case .review:
            if let notice = vm.notice {
                PhotoNoticeCard(message: notice, onDismiss: vm.dismissNotice)
            }
            ReviewHeaderCard(vm: vm)
            ForEach(vm.items) { item in
                ItemCard(vm: vm, item: item) {
                    vm.saveOne(item.key)
                }
            }
            SaveAllCard(vm: vm) {
                vm.saveAll()
            }

        case .result:
            if let summary = vm.summary {
                ResultCard(summary: summary)
                ResultActions(
                    onOpen: vm.openOutput,
                    onNew: vm.startOver,
                    onBack: vm.goBack
                )
            }
        }
    }

    @ViewBuilder
    private var historyContent: some View {
        EmployeeNameCard(vm: vm)
        if let notice = vm.notice {
            PhotoNoticeCard(message: notice, onDismiss: vm.dismissNotice)
        }
        if vm.duplicateCount > 0 {
            DuplicateDraftCard(count: vm.duplicateCount, onOpen: vm.openReviewFromHistory)
        }
        let duplicateGroups = Dictionary(
            grouping: vm.entries.filter { $0.contentKey() != nil },
            by: { $0.contentKey() ?? "" }
        ).values.filter { $0.count > 1 }
        if !duplicateGroups.isEmpty {
            SavedDuplicateCard(groups: Array(duplicateGroups))
        }
        if vm.entries.isEmpty {
            EmptyHistoryCard {
                vm.selectTab(.scan)
            }
        } else {
            SavedEntriesCard(vm: vm)
            Text("상세 내역 (\(vm.entries.count)건)")
                .font(.system(size: 15, weight: .semibold))
                .foregroundColor(p.textPrimary)
                .padding(.leading, 2)
                .padding(.top, 2)
            let reversed = Array(vm.entries.reversed())
            ForEach(reversed.indices, id: \.self) { index in
                HistoryEntryCard(
                    entry: reversed[index],
                    number: vm.entries.count - index,
                    highlight: index == 0
                )
            }
            PrimaryButton(
                title: "영수증 추가",
                systemImage: "viewfinder",
                verticalPadding: 14
            ) {
                vm.selectTab(.scan)
            }
            .padding(.top, 4)
        }
    }

    @ViewBuilder
    private var finalContent: some View {
        FinalSummaryCard(vm: vm)
        FinalStatusCard(vm: vm)
        VStack(alignment: .leading, spacing: 10) {
            if let result = vm.lastExcelExport {
                ExcelExportBanner(result: result)
            }
            PrimaryButton(
                title: "엑셀 파일 만들기 · 갱신",
                systemImage: "square.and.arrow.down",
                enabled: !vm.busy && !vm.isCreatingExcel && !vm.entries.isEmpty && vm.canSave,
                verticalPadding: 18,
                isLoading: vm.isCreatingExcel,
                loadingTitle: "엑셀 만드는 중..."
            ) {
                vm.exportAll()
            }
            PrimaryButton(
                title: "엑셀 파일 공유",
                systemImage: "square.and.arrow.up",
                container: p.share,
                contentColor: p.onShare,
                enabled: !vm.busy && !vm.entries.isEmpty && vm.canSave,
                verticalPadding: 18
            ) {
                vm.shareOutput()
            }
            OutlinedButton(
                title: "저장한 엑셀 열기",
                systemImage: "arrow.up.forward.app",
                accent: p.textSecondary,
                enabled: !vm.busy,
                verticalPadding: 18
            ) {
                vm.openOutput()
            }
            OutlinedButton(
                title: "엑셀 양식으로 출력",
                systemImage: "printer",
                enabled: !vm.busy && !vm.entries.isEmpty && vm.canSave,
                verticalPadding: 14
            ) {
                vm.printOutput()
            }
            Text("공유를 누르면 최신 엑셀을 다시 만든 뒤 카카오톡·문자·메일 등으로 공유합니다.")
                .font(.system(size: 11))
                .foregroundColor(p.textSecondary)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity, alignment: .center)
        }
    }

    // ---------------------------------------------------------------- 하단 바

    private var bottomBar: some View {
        VStack(spacing: 0) {
            Rectangle()
                .fill(p.cardBorder)
                .frame(height: 1)

            if vm.tab == .scan {
                switch vm.page {
                case .home:
                    EmptyView()
                case .review:
                    PrimaryButton(
                        title: "Documents 폴더에 저장 (\(vm.includedCount)건)",
                        systemImage: "square.and.arrow.down",
                        enabled: !vm.busy && vm.includedCount > 0 && vm.canSave
                    ) {
                        vm.saveAll()
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                case .result:
                    PrimaryButton(
                        title: "엑셀 파일 열기",
                        systemImage: "tablecells",
                        enabled: !vm.busy
                    ) {
                        vm.openOutput()
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                }
            }

            HStack(spacing: 4) {
                tabItem(.scan, "스캔", "viewfinder")
                tabItem(.history, "내역조회", "doc.text")
                tabItem(.final, "최종내역", "tablecells")
            }
            .padding(.horizontal, 8)
            .padding(.vertical, 6)
        }
        .background(p.bottomBar.ignoresSafeArea(edges: .bottom))
    }

    private func tabItem(_ tab: Tab, _ label: String, _ icon: String) -> some View {
        let selected = vm.tab == tab
        return Button {
            vm.selectTab(tab)
        } label: {
            VStack(spacing: 3) {
                Image(systemName: icon)
                    .font(.system(size: 20, weight: .semibold))
                Text(label)
                    .font(.system(size: 12, weight: selected ? .semibold : .regular))
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 8)
            .foregroundColor(selected ? p.mint : p.textSecondary)
            .background(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(selected ? p.emerald.opacity(0.18) : Color.clear)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(PressButtonStyle())
        .accessibilityLabel(Text(label))
    }
}
