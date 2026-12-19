package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

class SkyObservationTest {

    private val kst = TimeZone.getTimeZone("Asia/Seoul")
    private val seoulLat = 37.58
    private val seoulLon = 126.92

    private fun msKst(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0): Long {
        val cal = Calendar.getInstance(kst)
        cal.clear()
        cal.set(y, mo - 1, d, h, mi, s)
        return cal.timeInMillis
    }

    private fun assertClose(expected: Double, actual: Double, tolerance: Double, msg: String = "") {
        assertTrue("$msg expected=$expected actual=$actual tol=$tolerance", abs(expected - actual) <= tolerance)
    }

    @Test fun seoulSunriseSunsetOnWinterSolstice2026() {
        // JPL Horizons(서울 126.92E, 37.58N) 태양 고도 -0.833° 통과 선형보간: 일출 07:43:14, 일몰 17:17:10 KST (2026-12-21)
        val dayStart = msKst(2026, 12, 21, 0, 0)
        val dayLen = 24 * 3600 * 1000L
        val t = SkyObservation.sunTimes(dayStart, dayLen, seoulLat, seoulLon)
        assertNotNull(t.sunriseMs)
        assertNotNull(t.sunsetMs)
        assertClose(msKst(2026, 12, 21, 7, 43, 14).toDouble(), t.sunriseMs!!.toDouble(), 180_000.0, "sunrise")
        assertClose(msKst(2026, 12, 21, 17, 17, 10).toDouble(), t.sunsetMs!!.toDouble(), 180_000.0, "sunset")
    }

    @Test fun twilightOrderingInSummerSeoul() {
        val dayStart = msKst(2026, 6, 21, 0, 0)
        val dayLen = 24 * 3600 * 1000L
        val t = SkyObservation.sunTimes(dayStart, dayLen, seoulLat, seoulLon)
        assertNotNull(t.astroDawnMs)
        assertNotNull(t.nauticalDawnMs)
        assertNotNull(t.civilDawnMs)
        assertNotNull(t.sunriseMs)
        assertNotNull(t.sunsetMs)
        assertNotNull(t.civilDuskMs)
        assertNotNull(t.nauticalDuskMs)
        assertNotNull(t.astroDuskMs)
        assertTrue(t.astroDawnMs!! < t.nauticalDawnMs!!)
        assertTrue(t.nauticalDawnMs!! < t.civilDawnMs!!)
        assertTrue(t.civilDawnMs!! < t.sunriseMs!!)
        assertTrue(t.sunriseMs!! < t.sunsetMs!!)
        assertTrue(t.sunsetMs!! < t.civilDuskMs!!)
        assertTrue(t.civilDuskMs!! < t.nauticalDuskMs!!)
        assertTrue(t.nauticalDuskMs!! < t.astroDuskMs!!)
    }

    @Test fun summerDaysAreLongerThanWinterInSeoul() {
        val dayLen = 24 * 3600 * 1000L
        val winter = SkyObservation.sunTimes(msKst(2026, 12, 21, 0, 0), dayLen, seoulLat, seoulLon)
        val summer = SkyObservation.sunTimes(msKst(2026, 6, 21, 0, 0), dayLen, seoulLat, seoulLon)
        val winterLen = winter.sunsetMs!! - winter.sunriseMs!!
        val summerLen = summer.sunsetMs!! - summer.sunriseMs!!
        assertTrue("winter $winterLen summer $summerLen", summerLen > winterLen + 3 * 3600_000L)
        assertTrue(winterLen in 9 * 3600_000L..10 * 3600_000L)
        assertTrue(summerLen in 14 * 3600_000L..15 * 3600_000L)
    }

    @Test fun polarNightHasNoSunrise() {
        val dayLen = 24 * 3600 * 1000L
        val jan = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear(); set(2026, Calendar.DECEMBER, 21, 0, 0, 0)
        }.timeInMillis
        val t = SkyObservation.sunTimes(jan, dayLen, 80.0, 0.0)
        assertNull(t.sunriseMs)
        assertNull(t.sunsetMs)
    }

    @Test fun polarDayHasNoSunset() {
        val dayLen = 24 * 3600 * 1000L
        val jun = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear(); set(2026, Calendar.JUNE, 21, 0, 0, 0)
        }.timeInMillis
        val t = SkyObservation.sunTimes(jun, dayLen, 80.0, 0.0)
        assertNull(t.sunsetMs)
    }

    @Test fun sunAltitudeNoonHigherThanMidnight() {
        val noon = SkyObservation.sunAltitudeDeg(msKst(2026, 12, 21, 12, 30), seoulLat, seoulLon)
        val midnight = SkyObservation.sunAltitudeDeg(msKst(2026, 12, 21, 0, 30), seoulLat, seoulLon)
        assertTrue("noon $noon", noon > 20.0)
        assertTrue("midnight $midnight", midnight < -60.0)
    }

    @Test fun findAltitudeCrossingsForEquatorEquinox() {
        val start = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear(); set(2026, Calendar.MARCH, 20, 0, 0, 0)
        }.timeInMillis
        val crossings = SkyObservation.findAltitudeCrossings(start, start + 86400000L, 0.0, 0.0, 0.0)
        assertTrue("crossings ${crossings.size}", crossings.size >= 2)
    }

    @Test fun findAltitudeCrossingsHandlesEmptyRange() {
        assertTrue(SkyObservation.findAltitudeCrossings(1000L, 500L, 37.58, 126.92, 0.0).isEmpty())
    }

    @Test fun skyStatusDuringDay() {
        val s = SkyObservation.skyStatus(true, 30.0, 0.1, -20.0, true)
        assertTrue(s.headline.contains("낮"))
        assertTrue(s.tip.isNotBlank())
    }

    @Test fun skyStatusDuringTwilight() {
        assertTrue(SkyObservation.skyStatus(true, -2.0, 0.1, -20.0, true).headline.contains("황혼"))
        assertTrue(SkyObservation.skyStatus(true, -8.0, 0.1, -20.0, true).headline.contains("시민박명"))
        assertTrue(SkyObservation.skyStatus(true, -14.0, 0.1, -20.0, true).headline.contains("항해박명"))
    }

    @Test fun skyStatusBestNightWithDarkMoon() {
        val s = SkyObservation.skyStatus(true, -40.0, 0.1, -20.0, false)
        assertTrue(s.headline.contains("관측 최적"))
    }

    @Test fun skyStatusWarnsWhenMoonIsBright() {
        val s = SkyObservation.skyStatus(true, -40.0, 0.92, 35.0, true)
        assertTrue(s.headline.contains("달빛"))
        assertTrue(s.tip.contains("달"))
    }

    @Test fun skyStatusWithoutLocation() {
        val s = SkyObservation.skyStatus(false, -40.0, 0.1, 10.0, true)
        assertTrue(s.headline.contains("위치"))
    }

    @Test fun moonPhaseEmojis() {
        assertEquals("🌑", SkyObservation.moonPhaseEmoji(0.02, true))
        assertEquals("🌕", SkyObservation.moonPhaseEmoji(0.98, false))
        assertEquals("🌒", SkyObservation.moonPhaseEmoji(0.25, true))
        assertEquals("🌘", SkyObservation.moonPhaseEmoji(0.25, false))
        assertEquals("🌓", SkyObservation.moonPhaseEmoji(0.5, true))
        assertEquals("🌗", SkyObservation.moonPhaseEmoji(0.5, false))
        assertEquals("🌔", SkyObservation.moonPhaseEmoji(0.8, true))
        assertEquals("🌖", SkyObservation.moonPhaseEmoji(0.8, false))
    }

    @Test fun formatClockUsesTimeZone() {
        val t = 1797778800000L // 2026-12-20 15:00 UTC = 2026-12-21 00:00 KST
        assertEquals("00:00", SkyObservation.formatClock(t, kst))
        assertEquals("15:00", SkyObservation.formatClock(t, TimeZone.getTimeZone("UTC")))
        assertEquals("--:--", SkyObservation.formatClock(null, kst))
    }

    @Test fun formatDateTimeKorean() {
        // 2026-12-21 00:00 KST = 월요일
        assertEquals("12월 21일 (월) 00:00", SkyObservation.formatDateTime(1797778800000L, kst))
    }

    @Test fun formatRaAndDec() {
        assertEquals("5h 34m", SkyObservation.formatRa(83.625))
        assertEquals("18h 36m", SkyObservation.formatRa(279.0))
        assertEquals("+41° 16′", SkyObservation.formatDec(41.2667))
        assertEquals("-16° 42′", SkyObservation.formatDec(-16.7161))
    }

    @Test fun presetNightUsesTodayIfBeforeNine() {
        val now = msKst(2026, 12, 20, 14, 0)
        val t = SkyObservation.presetTime(SkyObservation.Preset.NIGHT, now, kst)
        assertEquals(msKst(2026, 12, 20, 21, 0), t)
    }

    @Test fun presetNightMovesToTomorrowIfAfterNine() {
        val now = msKst(2026, 12, 20, 22, 30)
        val t = SkyObservation.presetTime(SkyObservation.Preset.NIGHT, now, kst)
        assertEquals(msKst(2026, 12, 21, 21, 0), t)
    }

    @Test fun presetMidnightAndDawnAreNextDay() {
        val now = msKst(2026, 12, 20, 14, 0)
        assertEquals(msKst(2026, 12, 21, 0, 0), SkyObservation.presetTime(SkyObservation.Preset.MIDNIGHT, now, kst))
        assertEquals(msKst(2026, 12, 21, 4, 0), SkyObservation.presetTime(SkyObservation.Preset.DAWN, now, kst))
    }

    @Test fun presetTomorrowAndNextWeek() {
        val now = msKst(2026, 12, 20, 14, 0)
        assertEquals(msKst(2026, 12, 21, 21, 0), SkyObservation.presetTime(SkyObservation.Preset.TOMORROW_NIGHT, now, kst))
        assertEquals(msKst(2026, 12, 27, 21, 0), SkyObservation.presetTime(SkyObservation.Preset.NEXT_WEEK, now, kst))
        assertEquals(now, SkyObservation.presetTime(SkyObservation.Preset.NOW, now, kst))
    }

    @Test fun moonAltitudeCalculation() {
        val alt = SkyObservation.moonAltitudeDeg(1797778800000L, seoulLat, seoulLon)
        assertTrue(alt in -90.0..90.0)
    }
}
