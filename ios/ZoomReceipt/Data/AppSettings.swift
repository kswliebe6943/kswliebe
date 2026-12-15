import Foundation

/// 앱 설정. 직원명, 마지막 파일 경로, 다크 모드 여부를 폰에 저장한다.
final class AppSettings {

    private let defaults = UserDefaults.standard

    /// 지출결의서 파일 이름에 쓰는 본인 이름
    var employeeName: String {
        get { defaults.string(forKey: "employee_name") ?? "" }
        set { defaults.set(newValue, forKey: "employee_name") }
    }

    /// 마지막으로 만든 xlsx 파일 경로
    var lastFilePath: String? {
        get { defaults.string(forKey: "last_file_path") }
        set { defaults.set(newValue, forKey: "last_file_path") }
    }

    /// 다크 모드 여부. 기본은 다크다.
    var darkMode: Bool {
        get {
            if defaults.object(forKey: "dark_mode") == nil { return true }
            return defaults.bool(forKey: "dark_mode")
        }
        set { defaults.set(newValue, forKey: "dark_mode") }
    }
}
