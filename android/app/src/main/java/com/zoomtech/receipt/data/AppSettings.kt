package com.zoomtech.receipt.data

import android.content.Context

/** 앱 설정. 직원명과 마지막 파일 경로를 폰에 저장한다. */
class AppSettings(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** 지출결의서 파일 이름에 쓰는 본인 이름 */
    var employeeName: String
        get() = prefs.getString(KEY_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_NAME, value).apply()

    /** 마지막으로 만든 xlsx 파일 경로 */
    var lastFilePath: String?
        get() = prefs.getString(KEY_FILE, null)
        set(value) = prefs.edit().putString(KEY_FILE, value).apply()

    /** 다크 모드 여부. 기본은 다크다. */
    var darkMode: Boolean
        get() = prefs.getBoolean(KEY_DARK, true)
        set(value) = prefs.edit().putBoolean(KEY_DARK, value).apply()

    private companion object {
        const val KEY_NAME = "employee_name"
        const val KEY_FILE = "last_file_path"
        const val KEY_DARK = "dark_mode"
    }
}
