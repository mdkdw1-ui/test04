package com.dsa.test04

import java.util.TimeZone

/**
 * v1.16: 천체 상세 시트의 내용을 텍스트로 공유합니다.
 *
 * 상세 시트에 보이는 제목·메타(위치·24시간 가시성 요약)·설명을 그대로 옮기고,
 * 맨 아래에 기준 시각(타임머신으로 돌린 시각 포함)과 앱 이름을 붙입니다.
 * Android 클래스에 기대지 않는 순수 Kotlin 이라 JVM 단위 테스트로 검증합니다.
 */
object ObjectShare {

    const val FOOTER_APP = "별자리 카메라"

    fun format(detail: ObjectDetail, timeMs: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val sb = StringBuilder()
        sb.append(detail.title.trim())
        val meta = detail.meta.trim()
        if (meta.isNotEmpty()) sb.append('\n').append(meta)
        val body = detail.body.trim()
        if (body.isNotEmpty()) sb.append("\n\n").append(body)
        sb.append("\n\n— ")
            .append(SkyObservation.formatDateTime(timeMs, tz))
            .append(" · ")
            .append(FOOTER_APP)
        return sb.toString()
    }
}
