import UIKit

/// 공유 창, 엑셀 열기, 인쇄 창을 띄운다.
enum SystemActions {

    private static var docController: UIDocumentInteractionController?
    private static var printController: UIPrintInteractionController?

    private static func topViewController() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let window = scenes.flatMap { $0.windows }.first { $0.isKeyWindow } ?? scenes.first?.windows.first
        var controller = window?.rootViewController
        while let presented = controller?.presentedViewController {
            controller = presented
        }
        return controller
    }

    /// UIActivityViewController 로 파일을 공유한다. 카카오톡·문자·메일·드라이브 등이 목록에 뜬다.
    static func share(items: [Any], subject: String?) {
        guard let vc = topViewController() else { return }
        let activity = UIActivityViewController(activityItems: items, applicationActivities: nil)
        if let subject {
            activity.setValue(subject, forKey: "subject")
        }
        if let popover = activity.popoverPresentationController {
            popover.sourceView = vc.view
            popover.sourceRect = CGRect(
                x: vc.view.bounds.midX,
                y: vc.view.bounds.midY,
                width: 0,
                height: 0
            )
            popover.permittedArrowDirections = []
        }
        vc.present(activity, animated: true)
    }

    /// 저장한 xlsx 를 다른 앱(엑셀, Numbers, 파일 앱 등)에서 연다.
    @discardableResult
    static func openDocument(url: URL) -> Bool {
        guard let vc = topViewController() else { return false }
        let controller = UIDocumentInteractionController(url: url)
        controller.uti = XlsxReport.xlsxMime
        controller.name = url.lastPathComponent
        docController = controller
        return controller.presentOptionsMenu(from: vc.view.bounds, in: vc.view, animated: true)
    }

    /// 엑셀 양식 구조로 만든 HTML 인쇄 화면을 연다.
    static func printHtml(_ html: String, jobName: String) {
        guard let vc = topViewController() else { return }
        let info = UIPrintInfo(dictionary: nil)
        info.outputType = .general
        info.jobName = jobName

        let controller = UIPrintInteractionController.shared
        controller.printInfo = info
        controller.printFormatter = UIMarkupTextPrintFormatter(markupText: html)
        printController = controller

        if UIDevice.current.userInterfaceIdiom == .pad {
            let rect = CGRect(
                x: vc.view.bounds.midX,
                y: vc.view.bounds.midY,
                width: 0,
                height: 0
            )
            controller.present(from: rect, in: vc.view, animated: true, completionHandler: nil)
        } else {
            controller.present(animated: true, completionHandler: nil)
        }
    }
}
