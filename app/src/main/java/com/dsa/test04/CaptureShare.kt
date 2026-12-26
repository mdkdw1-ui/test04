package com.dsa.test04

/**
 * v1.13: AR 촬영 사진의 저장 결과와 공유 문구를 다루는 순수 로직입니다.
 * 색인에 들어 있는 방향·고도 워터마크를 공유 설명에 함께 싣습니다.
 */
object CaptureShare {

    const val DIALOG_TITLE = "AR 화면 저장됨"
    const val SHARE_CHOOSER_TITLE = "별자리 사진 공유"
    const val SHARE_SUBJECT = "별자리 카메라로 찍은 밤하늘"
    const val SHARE_MIME = "image/png"

    /** 저장 결과: 화면에 보여 줄 경로, 공유에 쓸 content 주소(없으면 공유 메뉴를 숨김), 파일 이름. */
    data class Saved(
        val displayPath: String,
        val uriString: String?,
        val fileName: String
    ) {
        fun canShare(): Boolean = !uriString.isNullOrBlank()
    }

    fun savedMessage(saved: Saved): String =
        "저장 위치: ${saved.displayPath}\n\n" +
            "공유를 누르면 이 사진을 다른 앱으로 보낼 수 있습니다."

    fun shareText(watermark: String): String = "별자리 카메라로 찍은 밤하늘\n$watermark"

    /** 저장 파일 이름: ConstellationCam_yyyyMMdd_HHmmss.png 의 꼴인지 확인합니다. */
    fun isCaptureFileName(name: String): Boolean =
        Regex("^ConstellationCam_\\d{8}_\\d{6}\\.png$").matches(name)
}
