import SwiftUI

@main
struct ZoomReceiptApp: App {

    @StateObject private var viewModel = MainViewModel()

    var body: some Scene {
        WindowGroup {
            ReceiptScreen(vm: viewModel)
                // 기본은 다크 모드. 사용자가 바꾸면 화이트 모드로 표시한다.
                .preferredColorScheme(viewModel.darkTheme ? .dark : .light)
        }
    }
}
