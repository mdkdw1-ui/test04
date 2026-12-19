package com.dsa.test04

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

data class SunTimes(
    val sunriseMs: Long?,
    val sunsetMs: Long?,
    val civilDawnMs: Long?,
    val civilDuskMs: Long?,
    val nauticalDawnMs: Long?,
    val nauticalDuskMs: Long?,
    val astroDawnMs: Long?,
    val astroDuskMs: Long?
)

data class SkyStatus(val headline: String, val tip: String)

/**
 * 일출·일몰·황혼 시각, 관측 여건(보틀/달빛) 판정. 순수 Kotlin.
 */
object SkyObservation {

    const val SUNRISE_ALT = -0.833
    const val CIVIL_ALT = -6.0
    const val NAUTICAL_ALT = -12.0
    const val ASTRO_ALT = -18.0

    fun sunAltitudeDeg(millis: Long, latDeg: Double, lonDeg: Double): Double {
        val sun = SolarSystem.sunEquatorial(millis)
        return Astronomy.altAzOf(sun.raDeg, sun.decDeg, latDeg, lonDeg, millis).altitudeDeg
    }

    fun moonAltitudeDeg(millis: Long, latDeg: Double, lonDeg: Double): Double {
        val m = SolarSystem.moonInfo(millis)
        return Astronomy.altAzOf(m.raDeg, m.decDeg, latDeg, lonDeg, millis).altitudeDeg
    }

    /**
     * [startMs, endMs] 구간에서 태양 고도가 targetAlt를 지나는 시각을 오름차순으로 반환.
     * 10분 간격 샘플링 후 이분법으로 수렴시킨다.
     */
    fun findAltitudeCrossings(
        startMs: Long,
        endMs: Long,
        latDeg: Double,
        lonDeg: Double,
        targetAltDeg: Double,
        stepMs: Long = 600_000L
    ): List<Long> {
        val result = ArrayList<Long>()
        if (endMs <= startMs) return result
        var prevT = startMs
        var prevDiff = sunAltitudeDeg(startMs, latDeg, lonDeg) - targetAltDeg
        var t = startMs + stepMs
        while (t <= endMs) {
            val diff = sunAltitudeDeg(t, latDeg, lonDeg) - targetAltDeg
            if (prevDiff == 0.0) {
                result.add(prevT)
            } else if (prevDiff < 0.0 && diff > 0.0 || prevDiff > 0.0 && diff < 0.0) {
                var lo = prevT
                var hi = t
                var dlo = prevDiff
                for (i in 0 until 28) {
                    val mid = (lo + hi) / 2
                    val dmid = sunAltitudeDeg(mid, latDeg, lonDeg) - targetAltDeg
                    if ((dlo < 0.0 && dmid < 0.0) || (dlo > 0.0 && dmid > 0.0)) {
                        lo = mid
                        dlo = dmid
                    } else {
                        hi = mid
                    }
                }
                result.add((lo + hi) / 2)
            }
            prevT = t
            prevDiff = diff
            t += stepMs
        }
        return result
    }

    private fun risingFalling(times: List<Long>, lat: Double, lon: Double, alt: Double): Pair<Long?, Long?> {
        var rising: Long? = null
        var falling: Long? = null
        for (time in times) {
            val before = sunAltitudeDeg(time - 300_000L, lat, lon) - alt
            val after = sunAltitudeDeg(time + 300_000L, lat, lon) - alt
            if (before < after) {
                if (rising == null) rising = time
            } else {
                if (falling == null) falling = time
            }
        }
        return Pair(rising, falling)
    }

    private fun pairFor(startMs: Long, endMs: Long, lat: Double, lon: Double, alt: Double): Pair<Long?, Long?> {
        val list = findAltitudeCrossings(startMs, endMs, lat, lon, alt)
        if (list.isEmpty()) return Pair(null, null)
        return risingFalling(list, lat, lon, alt)
    }

    /** 지역 자정(dayStartMs)부터 24시간 창 안의 일출·일몰·박명 시각. */
    fun sunTimes(dayStartMs: Long, dayLengthMs: Long, latDeg: Double, lonDeg: Double): SunTimes {
        val end = dayStartMs + dayLengthMs
        val sun = pairFor(dayStartMs, end, latDeg, lonDeg, SUNRISE_ALT)
        val civil = pairFor(dayStartMs, end, latDeg, lonDeg, CIVIL_ALT)
        val nautical = pairFor(dayStartMs, end, latDeg, lonDeg, NAUTICAL_ALT)
        val astro = pairFor(dayStartMs, end, latDeg, lonDeg, ASTRO_ALT)
        return SunTimes(
            sunriseMs = sun.first, sunsetMs = sun.second,
            civilDawnMs = civil.first, civilDuskMs = civil.second,
            nauticalDawnMs = nautical.first, nauticalDuskMs = nautical.second,
            astroDawnMs = astro.first, astroDuskMs = astro.second
        )
    }

    /** 관측 시각의 종합 여건(헤드라인 + 팁). */
    fun skyStatus(
        hasLocation: Boolean,
        sunAltDeg: Double,
        moonIllum: Double,
        moonAltDeg: Double,
        moonWaxing: Boolean
    ): SkyStatus {
        if (!hasLocation) {
            return SkyStatus("위치 확인 중", "위치 권한을 허용하면 일출·일몰과 관측 팁을 보여드립니다.")
        }
        return when {
            sunAltDeg > SUNRISE_ALT -> SkyStatus(
                "☀ 낮 · 태양이 하늘 위 (고도 ${Astronomy.formatAltitude(sunAltDeg)})",
                "별은 해 진 뒤 보입니다. 지금은 태양 필터 없이 카메라를 태양으로 향하지 마세요."
            )
            sunAltDeg > CIVIL_ALT -> SkyStatus(
                "🌆 황혼 · 밝은 행성만 보이는 시각",
                "지평선이 아직 밝습니다. 30분 뒤 별이 하나둘 나타납니다."
            )
            sunAltDeg > NAUTICAL_ALT -> SkyStatus(
                "🌌 시민박명 · 밝은 별부터 보임",
                "밝은 별과 행성이 보이기 시작합니다. 렌즈를 닦고 하늘을 올려다보세요."
            )
            sunAltDeg > ASTRO_ALT -> SkyStatus(
                "✨ 항해박명 · 곧 천문 야간",
                "어두워지는 중입니다. 20~30분 뒤가 관측 적기입니다."
            )
            else -> {
                val moonBright = moonAltDeg > 5.0 && moonIllum > 0.55
                val moonStrong = moonAltDeg > 5.0 && moonIllum > 0.85
                when {
                    moonStrong -> SkyStatus(
                        "🌕 천문 야간 · 달빛이 아주 밝음 (${moonPhaseEmoji(moonIllum, moonWaxing)} ${(moonIllum * 100).toInt()}%)",
                        "딥스카이 관측엔 불리합니다. 달 반대쪽 하늘에서 밝은 별과 행성을 찾아보세요."
                    )
                    moonBright -> SkyStatus(
                        "🌗 천문 야간 · 달빛 있음 (${(moonIllum * 100).toInt()}%)",
                        "은하·성운은 어렵지만 별자리와 밝은 별은 잘 보입니다."
                    )
                    else -> SkyStatus(
                        "🌠 천문 야간 · 관측 최적!",
                        "3분 암적응 후 밝은 별부터 찾아보세요. 도심(보틀 7~8)에서는 3~4등급 별까지 보입니다."
                    )
                }
            }
        }
    }

    fun moonPhaseEmoji(illum: Double, waxing: Boolean): String = when {
        illum < 0.08 -> "🌑"
        illum > 0.92 -> "🌕"
        illum < 0.42 -> if (waxing) "🌒" else "🌘"
        illum < 0.58 -> if (waxing) "🌓" else "🌗"
        else -> if (waxing) "🌔" else "🌖"
    }

    fun formatClock(millis: Long?, tz: TimeZone): String {
        if (millis == null) return "--:--"
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = millis
        return String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }

    fun formatDateTime(millis: Long, tz: TimeZone): String {
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = millis
        return String.format(Locale.US, 
            "%d월 %d일 (%s) %02d:%02d",
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            weekdayKo(cal.get(Calendar.DAY_OF_WEEK)),
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE)
        )
    }

    fun weekdayKo(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.SUNDAY -> "일"
        Calendar.MONDAY -> "월"
        Calendar.TUESDAY -> "화"
        Calendar.WEDNESDAY -> "수"
        Calendar.THURSDAY -> "목"
        Calendar.FRIDAY -> "금"
        else -> "토"
    }

    /** 황도/적도 좌표의 RA를 "5h 55m" 형식으로. */
    fun formatRa(raDeg: Double): String {
        val h = Astronomy.normalizeDeg(raDeg) / 15.0
        val hh = h.toInt()
        val mm = ((h - hh) * 60.0).toInt()
        return String.format(Locale.US, "%dh %02dm", hh, mm)
    }

    fun formatDec(decDeg: Double): String {
        val sign = if (decDeg >= 0) "+" else "-"
        val a = abs(decDeg)
        val d = a.toInt()
        val m = ((a - d) * 60.0).toInt()
        return String.format(Locale.US, "%s%d° %02d′", sign, d, m)
    }

    /** 타임머신 프리셋. */
    enum class Preset(val label: String) { NOW("지금"), NIGHT("오늘 21시"), MIDNIGHT("자정"), DAWN("새벽 4시"), TOMORROW_NIGHT("내일 21시"), NEXT_WEEK("+7일") }

    /**
     * 타임머신 프리셋 시각 계산. 달력 연산을 위해 Calendar를 쓰되 순수하게 계산만 한다.
     */
    fun presetTime(preset: Preset, nowMs: Long, tz: TimeZone): Long {
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = nowMs
        when (preset) {
            Preset.NOW -> return nowMs
            Preset.NIGHT -> {
                cal.set(Calendar.HOUR_OF_DAY, 21); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
                if (cal.timeInMillis < nowMs) cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            Preset.MIDNIGHT -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            }
            Preset.DAWN -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, 4); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            }
            Preset.TOMORROW_NIGHT -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, 21); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            }
            Preset.NEXT_WEEK -> {
                cal.add(Calendar.DAY_OF_YEAR, 7)
                cal.set(Calendar.HOUR_OF_DAY, 21); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            }
        }
        return cal.timeInMillis
    }
}
