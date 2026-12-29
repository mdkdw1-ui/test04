package com.dsa.test04

import java.util.Locale
import java.util.TimeZone

/**
 * 천체 하나의 앞으로 24시간 가시성 요약.
 * - risingMs: 지금 이후 처음 지평선 위로 올라오는 시각 (24시간 내 없거나 이미 지평선 위에서 24시간 내내 머물면 null)
 * - transitMs: 앞으로 24시간 중 고도가 가장 높아지는(남중) 시각
 * - settingMs: 지평선 아래로 내려가는 시각 (24시간 내 내려가지 않으면 null)
 * - maxAltitudeDeg: 24시간 중 최고 고도
 * - aboveNow: 지금(계산 기준 시각) 지평선 위인지
 * - neverRises: 24시간 내내 지평선 아래/위 경계를 넘지 않고 처음도 아래면 true
 */
data class VisibilityInfo(
    val risingMs: Long?,
    val transitMs: Long?,
    val settingMs: Long?,
    val maxAltitudeDeg: Double?,
    val aboveNow: Boolean,
    val neverRises: Boolean
)

/** 순수 Kotlin 가시성 계산(테스트 가능). */
object ObjectVisibility {

    /** 지평선 판정 고도(도). Astronomy.isAboveHorizon 과 같은 기준. */
    const val HORIZON_ALT = -0.5
    const val WINDOW_MS = 24L * 60L * 60L * 1000L
    const val DEFAULT_STEP_MS = 300_000L // 5분

    fun altitudeAt(obj: SkyObject, timeMs: Long, latDeg: Double, lonDeg: Double): Double? =
        obj.altAz(timeMs, latDeg, lonDeg)?.altitudeDeg

    /**
     * [startMs, startMs + WINDOW_MS] 구간을 stepMs 간격으로 훑어 뜨는 시각·남중 시각·지는 시각을 구합니다.
     * 경계 교차는 이분법으로, 남중은 최고 표본 주변 삼분 탐색으로 다듬습니다.
     */
    fun compute(
        obj: SkyObject,
        startMs: Long,
        latDeg: Double,
        lonDeg: Double,
        stepMs: Long = DEFAULT_STEP_MS,
        windowMs: Long = WINDOW_MS
    ): VisibilityInfo {
        val step = stepMs.coerceIn(10_000L, windowMs)
        val endMs = startMs + windowMs

        fun alt(t: Long): Double? = altitudeAt(obj, t, latDeg, lonDeg)

        val firstAlt = alt(startMs) ?: return VisibilityInfo(null, null, null, null, false, false)
        val aboveNow = firstAlt > HORIZON_ALT

        var prevT = startMs
        var prevAlt = firstAlt
        var bestT = startMs
        var bestAlt = firstAlt
        val crossings = ArrayList<Triple<Long, Boolean, Double>>() // 시각, 상승 여부(지평선 위로 올라오는지)

        var t = startMs + step
        while (t <= endMs) {
            val curAlt = alt(t) ?: break
            if (curAlt > bestAlt) {
                bestAlt = curAlt
                bestT = t
            }
            val prevDiff = prevAlt - HORIZON_ALT
            val curDiff = curAlt - HORIZON_ALT
            if (prevDiff == 0.0) {
                if (curDiff > 0.0) crossings.add(Triple(prevT, false, prevAlt))
            } else if ((prevDiff < 0.0 && curDiff > 0.0) || (prevDiff > 0.0 && curDiff < 0.0)) {
                var lo = prevT
                var hi = t
                val loAbove = prevDiff > 0.0
                for (i in 0 until 20) {
                    val mid = (lo + hi) / 2
                    val midAlt = alt(mid) ?: break
                    if ((midAlt > HORIZON_ALT) == loAbove) lo = mid else hi = mid
                }
                crossings.add(Triple((lo + hi) / 2, prevDiff < 0.0, prevAlt))
            }
            prevT = t
            prevAlt = curAlt
            t += step
        }

        // 남중: 최고 표본 주변 ±step 범위를 삼분 탐색으로 다듬습니다.
        var transitT = bestT
        var transitAlt = bestAlt
        if (bestT > startMs || bestT < endMs) {
            var lo = maxOf(startMs, bestT - step)
            var hi = minOf(endMs, bestT + step)
            for (i in 0 until 24) {
                val m1 = lo + (hi - lo) / 3
                val m2 = hi - (hi - lo) / 3
                val a1 = alt(m1) ?: break
                val a2 = alt(m2) ?: break
                if (a1 < a2) lo = m1 else hi = m2
            }
            val mid = (lo + hi) / 2
            val midAlt = alt(mid)
            if (midAlt != null && midAlt >= transitAlt) {
                transitT = mid
                transitAlt = midAlt
            }
        }

        // 지금부터의 "다음 뜨는 시각 / 다음 지는 시각".
        var rising: Long? = null
        var setting: Long? = null
        if (aboveNow) {
            // 지금 위에 있으면 먼저 지는 시각, 그 뒤에 뜨는 시각.
            val setIdx = crossings.indexOfFirst { !it.second }
            if (setIdx >= 0) {
                setting = crossings[setIdx].first
                val riseAfter = crossings.drop(setIdx + 1).firstOrNull { it.second }
                rising = riseAfter?.first
            }
        } else {
            val riseIdx = crossings.indexOfFirst { it.second }
            if (riseIdx >= 0) {
                rising = crossings[riseIdx].first
                val setAfter = crossings.drop(riseIdx + 1).firstOrNull { !it.second }
                setting = setAfter?.first
            }
        }

        val everAbove = aboveNow || crossings.any { it.second } || bestAlt > HORIZON_ALT
        val neverRises = !everAbove

        return VisibilityInfo(
            risingMs = rising,
            transitMs = if (everAbove) transitT else null,
            settingMs = setting,
            maxAltitudeDeg = if (everAbove) transitAlt else bestAlt,
            aboveNow = aboveNow,
            neverRises = neverRises
        )
    }
}

/** 상세 시트에 넣는 한 줄 요약 문구. */
object VisibilityFormat {

    fun line(info: VisibilityInfo, tz: TimeZone): String {
        val maxAlt = info.maxAltitudeDeg ?: return ""
        if (info.neverRises) {
            return "앞으로 24시간 뜨지 않음 · 최고 고도 " + Astronomy.formatAltitude(maxAlt)
        }
        val parts = ArrayList<String>(4)
        parts.add(if (info.aboveNow) "지금 지평선 위" else "지금 지평선 아래")
        if (info.risingMs != null) {
            parts.add((if (info.aboveNow) "다음 뜨는 시각 " else "뜨는 시각 ") + SkyObservation.formatClock(info.risingMs, tz))
        }
        if (info.transitMs != null) {
            parts.add(
                "남중 " + SkyObservation.formatClock(info.transitMs, tz) +
                    " (최고 " + Astronomy.formatAltitude(maxAlt) + ")"
            )
        }
        if (info.settingMs != null) {
            parts.add("지는 시각 " + SkyObservation.formatClock(info.settingMs, tz))
        } else if (info.aboveNow) {
            parts.add("24시간 내내 지평선 위")
        }
        return parts.joinToString(" · ")
    }

    /** 남중까지 남은 시간 라벨: "3시간 20분 뒤" (이미 지났거나 1분 미만이면 빈 문자열). */
    fun timeUntilLabel(targetMs: Long?, fromMs: Long): String {
        if (targetMs == null) return ""
        val diff = targetMs - fromMs
        if (diff < 60_000L) return ""
        val totalMin = diff / 60_000L
        val h = totalMin / 60
        val m = totalMin % 60
        val sb = StringBuilder()
        if (h > 0) sb.append(h).append("시간 ")
        if (m > 0 || h == 0L) sb.append(m).append("분")
        return sb.toString().trim() + " 뒤"
    }
}
