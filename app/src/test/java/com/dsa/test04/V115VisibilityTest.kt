package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.TimeZone
import kotlin.math.abs

/**
 * v1.15: 상세 시트의 앞으로 24시간 가시성 요약(뜨는 시각·남중·지는 시각·최고 고도).
 */
class V115VisibilityTest {

    private val lat = 37.58
    private val lon = 126.92
    private val start = 1797778800000L // 2026-12-20 15:00 UTC

    @Before
    fun setUp() {
        val betelgeuse = CatalogStar(27989, 88.7929, 7.4071, 0.5, "베텔게우스", "Betelgeuse", "Ori")
        val polaris = CatalogStar(CelestialData.POLARIS_HIP, 37.9546, 89.2641, 1.98, "북극성", "Polaris", "UMi")
        val southern = CatalogStar(90001, 100.0, -80.0, 2.0, "남쪽별", "SouthStar", "Oct")
        val ori = CatalogConstellation(
            "Ori", "오리온자리", "Orion", "Orion", "사냥꾼 오리온",
            83.0, 0.0,
            listOf(listOf(Pair(78.63, -8.2), Pair(88.79, 7.41)))
        )
        CelestialData.setForTest(listOf(betelgeuse, polaris, southern), listOf(ori), emptyList())
    }

    private fun altOf(obj: SkyObject, t: Long): Double =
        obj.altAz(t, lat, lon)?.altitudeDeg ?: Double.NaN

    @Test
    fun risingAndSettingCrossHorizonNearMinusHalfDegree() {
        val star = SkyObject(SkyKind.STAR, "27989", "베텔게우스")
        // 지평선 아래에서 시작하는 시각을 찾아 "뜨는 시각 → 지는 시각" 순서를 확인합니다.
        var belowStart = start
        while (altOf(star, belowStart) >= -2.0 && belowStart < start + ObjectVisibility.WINDOW_MS) belowStart += 600_000L
        val info = ObjectVisibility.compute(star, belowStart, lat, lon)
        assertNotNull("어느 쪽이든 교차는 있어야 합니다", info.risingMs ?: info.settingMs)
        assertTrue("베텔게우스는 서울에서 뜹니다", !info.neverRises)
        assertFalse(info.aboveNow)

        val rise = info.risingMs
        val set = info.settingMs
        assertNotNull(rise)
        assertNotNull(set)
        assertTrue(rise!! > belowStart)
        assertTrue(set!! > rise)
        assertTrue("뜨는 시각 고도가 지평선 기준과 가까워야 합니다", abs(altOf(star, rise) - ObjectVisibility.HORIZON_ALT) < 0.2)
        assertTrue("지는 시각 고도가 지평선 기준과 가까워야 합니다", abs(altOf(star, set) - ObjectVisibility.HORIZON_ALT) < 0.2)
        // 24시간 창 안의 교차여야 합니다.
        assertTrue(set <= belowStart + ObjectVisibility.WINDOW_MS)
    }

    @Test
    fun aboveNowGivesNextSettingThenRising() {
        val star = SkyObject(SkyKind.STAR, "27989", "베텔게우스")
        // 지금 지평선 위인 기준 시각을 찾아 그때의 요약을 확인합니다.
        var t = start
        while (altOf(star, t) < 5.0 && t < start + ObjectVisibility.WINDOW_MS) t += 600_000L
        val info = ObjectVisibility.compute(star, t, lat, lon)
        assertTrue(info.aboveNow)
        assertNotNull(info.settingMs)
        assertTrue(info.settingMs!! > t)
        // 지는 시각 이후에 뜨는 시각이 옵니다.
        if (info.risingMs != null) assertTrue(info.risingMs!! > info.settingMs!!)
        assertTrue(ObjectVisibility.compute(star, t, lat, lon).maxAltitudeDeg!! > 30.0)
    }

    @Test
    fun transitIsHighestAltitudeInWindow() {
        val star = SkyObject(SkyKind.STAR, "27989", "베텔게우스")
        val info = ObjectVisibility.compute(star, start, lat, lon)
        val transit = info.transitMs
        assertNotNull(transit)
        val transitAlt = altOf(star, transit!!)
        assertTrue("남중 고도가 최고 고도와 같아야 합니다", abs(transitAlt - info.maxAltitudeDeg!!) < 0.05)
        assertTrue("남중 시각이 최고점이어야 합니다", transitAlt >= altOf(star, transit - 300_000L))
        assertTrue("남중 시각이 최고점이어야 합니다", transitAlt >= altOf(star, transit + 300_000L))
        assertTrue(transit in start..(start + ObjectVisibility.WINDOW_MS))
    }

    @Test
    fun circumpolarStarNeverSets() {
        val polaris = SkyObject(SkyKind.STAR, CelestialData.POLARIS_HIP.toString(), "북극성")
        val info = ObjectVisibility.compute(polaris, start, lat, lon)
        assertTrue(info.aboveNow)
        assertFalse(info.neverRises)
        assertNull("북극성은 서울에서 지지 않습니다", info.settingMs)
        assertNull("24시간 내내 위에 있습니다", info.risingMs)
        assertEquals(lat, info.maxAltitudeDeg!!, 1.0)
        val line = VisibilityFormat.line(info, TimeZone.getTimeZone("Asia/Seoul"))
        assertTrue(line.contains("24시간 내내 지평선 위"))
        assertTrue(line.contains("남중"))
    }

    @Test
    fun southernStarNeverRises() {
        val star = SkyObject(SkyKind.STAR, "90001", "남쪽별")
        val info = ObjectVisibility.compute(star, start, lat, lon)
        assertTrue(info.neverRises)
        assertNull(info.risingMs)
        assertNull(info.transitMs)
        assertTrue(info.maxAltitudeDeg!! < -10.0)
        val line = VisibilityFormat.line(info, TimeZone.getTimeZone("Asia/Seoul"))
        assertTrue(line.contains("뜨지 않음"))
        assertTrue(line.contains("최고 고도"))
    }

    @Test
    fun lineFormatContainsClockTimes() {
        val star = SkyObject(SkyKind.STAR, "27989", "베텔게우스")
        val tz = TimeZone.getTimeZone("Asia/Seoul")
        val info = ObjectVisibility.compute(star, start, lat, lon)
        val line = VisibilityFormat.line(info, tz)
        assertTrue(line.contains("남중 "))
        assertTrue(line.contains(SkyObservation.formatClock(info.transitMs, tz)))
        assertTrue(line.contains("뜨는 시각 ") || line.contains("다음 뜨는 시각 "))
        assertTrue(line.contains("지는 시각 "))
    }

    @Test
    fun timeUntilLabelFormatsHoursAndMinutes() {
        assertEquals("", VisibilityFormat.timeUntilLabel(null, 1000L))
        assertEquals("", VisibilityFormat.timeUntilLabel(1000L + 59_000L, 1000L))
        assertEquals("1분 뒤", VisibilityFormat.timeUntilLabel(1000L + 60_000L, 1000L))
        assertEquals("2시간 뒤", VisibilityFormat.timeUntilLabel(1000L + 120 * 60_000L, 1000L))
        assertEquals("3시간 20분 뒤", VisibilityFormat.timeUntilLabel(1000L + 200 * 60_000L, 1000L))
        assertEquals("", VisibilityFormat.timeUntilLabel(0L, 1000L))
    }

    @Test
    fun detailBuilderAppendsVisibilityLineForStarWithLocation() {
        val d = DetailBuilder.build(
            SkyObject(SkyKind.STAR, "27989", "베텔게우스"), start, lat, lon, true,
            TimeZone.getTimeZone("Asia/Seoul")
        )
        assertTrue(d.meta.contains("지평선"))
        assertTrue(d.meta.contains("남중"))
        assertTrue(d.meta.contains("뜨는 시각") || d.meta.contains("지는 시각"))
        assertEquals(3, d.meta.lines().size)
    }

    @Test
    fun detailBuilderWithoutLocationSkipsVisibility() {
        val d = DetailBuilder.build(SkyObject(SkyKind.STAR, "27989", "베텔게우스"), start, lat, lon, false)
        assertTrue(d.meta.contains("위치 확인 중"))
        assertFalse(d.meta.contains("남중"))
    }

    @Test
    fun sunDetailDoesNotDuplicateSunsetInfo() {
        val d = DetailBuilder.build(
            SkyObject(SkyKind.SUN, "sun", "태양"), start, lat, lon, true,
            TimeZone.getTimeZone("Asia/Seoul")
        )
        assertFalse(d.meta.contains("남중"))
    }

    @Test
    fun versionIs115AndWiredInDetailBuilder() {
        val gradle = source("build.gradle.kts")
        // v1.16에서 버전이 올라 "115 이상 + build.gradle 의 versionCode/versionName 일치"로 완화합니다.
        val code = Regex("versionCode\\s*=\\s*(\\d+)").find(gradle)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val name = Regex("versionName\\s*=\\s*\"([^\"]+)\"").find(gradle)?.groupValues?.get(1) ?: ""
        assertTrue("versionCode 는 115 이상이어야 합니다", code >= 115)
        assertEquals("versionCode 와 versionName 이 일치해야 합니다", "1." + (code - 100), name)
        val sky = source("src/main/java/com/dsa/test04/SkyObject.kt")
        assertTrue(sky.contains("ObjectVisibility.compute(obj, timeMs, latDeg, lonDeg)"))
        assertTrue(sky.contains("VisibilityFormat.line(info, tz)"))
    }

    private fun source(relative: String): String {
        val dir = moduleDir() ?: return ""
        val file = File(dir, relative)
        return if (file.exists()) file.readText() else ""
    }

    private fun moduleDir(): File? {
        var current: File? = File(".").absoluteFile
        var guard = 0
        while (current != null && guard < 8) {
            if (File(current, "src/main/AndroidManifest.xml").exists()) return current
            val nested = File(current, "app/src/main/AndroidManifest.xml")
            if (nested.exists()) return File(current, "app")
            current = current.parentFile
            guard++
        }
        return null
    }
}
