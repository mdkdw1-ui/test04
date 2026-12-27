package com.dsa.test04

/**
 * v1.14: 설정 화면 버전 표기 규칙(순수 로직).
 * 레이아웃에 버전을 적어 두면 다음 업데이트 때 실제 버전과 어긋나므로,
 * 설치된 APK의 versionName을 매번 읽어 표기를 만듭니다.
 */
object AppInfo {

    const val APP_NAME = "별자리 카메라"
    const val SUBTITLE = "내장 오프라인 카탈로그"

    /**
     * 설정 화면 상단 한 줄: "별자리 카메라 v1.14 · 내장 오프라인 카탈로그".
     * versionName이 없거나 비어 있으면 버전 부분만 빼고 이름을 보여 줍니다.
     */
    fun versionLabel(versionName: String?): String {
        val v = versionName?.trim().orEmpty()
        if (v.isEmpty()) return "$APP_NAME · $SUBTITLE"
        val prefixed = if (v.startsWith("v", ignoreCase = true)) "v" + v.substring(1) else "v$v"
        return "$APP_NAME $prefixed · $SUBTITLE"
    }
}
