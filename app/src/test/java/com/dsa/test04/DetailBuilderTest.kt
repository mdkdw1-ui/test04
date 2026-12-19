package com.dsa.test04

import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DetailBuilderTest {

    private val refTime = 1797778800000L // 2026-12-20 15:00 UTC
    private val lat = 37.58
    private val lon = 126.92

    @Before
    fun setUp() {
        val star = CatalogStar(27989, 88.7929, 7.4071, 0.5, "베텔게우스", "Betelgeuse", "Ori")
        val con = CatalogConstellation(
            "Ori", "오리온자리", "Orion", "Orion", "그리스 신화의 거인 사냥꾼 오리온",
            83.0, 0.0,
            listOf(listOf(Pair(78.63, -8.2), Pair(88.79, 7.41)), listOf(Pair(88.79, 7.41), Pair(81.28, 6.35)))
        )
        val m31 = CatalogMessier("M31", 10.6751, 41.2667, 3.4, "s", "안드로메다은하", "Andromeda", "NGC 224", "190x60")
        CelestialData.setForTest(listOf(star), listOf(con), listOf(m31))
    }

    @Test fun constellationDetailHasTitleMetaBody() {
        val d = DetailBuilder.build(SkyObject(SkyKind.CONSTELLATION, "Ori", "오리온자리", "Orion"), refTime, lat, lon, true)
        assertTrue(d.title.contains("오리온자리"))
        assertTrue(d.meta.contains("별자리"))
        assertTrue(d.meta.contains("선"))
        assertTrue(d.meta.contains("지평선"))
        assertTrue(d.body.contains("오리온"))
        assertTrue(d.body.isNotBlank())
    }

    @Test fun unknownConstellationDetailDoesNotCrash() {
        val d = DetailBuilder.build(SkyObject(SkyKind.CONSTELLATION, "Nope", "없는별자리"), refTime, lat, lon, true)
        assertTrue(d.title.contains("없는별자리"))
    }

    @Test fun starDetailIncludesMagnitudeAndCoordinates() {
        val d = DetailBuilder.build(SkyObject(SkyKind.STAR, "27989", "베텔게우스"), refTime, lat, lon, true)
        assertTrue(d.title.contains("베텔게우스"))
        assertTrue(d.meta.contains("항성"))
        assertTrue(d.meta.contains("0.5"))
        assertTrue(d.meta.contains("오리온자리"))
        assertTrue(d.body.contains("적경"))
        assertTrue(d.body.contains("적위"))
    }

    @Test fun messierDetailIncludesTypeAndNote() {
        val d = DetailBuilder.build(SkyObject(SkyKind.MESSIER, "M31", "M31 안드로메다은하"), refTime, lat, lon, true)
        assertTrue(d.title.contains("M31"))
        assertTrue(d.title.contains("안드로메다은하"))
        assertTrue(d.meta.contains("나선은하"))
        assertTrue(d.meta.contains("3.4"))
        assertTrue(d.body.contains("안드로메다은하"))
        assertTrue(d.body.contains("250만 광년"))
    }

    @Test fun planetDetailIncludesDistanceAndDescription() {
        val d = DetailBuilder.build(SkyObject(SkyKind.PLANET, "jup", "목성", "Jupiter"), refTime, lat, lon, true)
        assertTrue(d.title.contains("목성"))
        assertTrue(d.meta.contains("행성"))
        assertTrue(d.meta.contains("AU"))
        assertTrue(d.body.contains("가장 큰"))
    }

    @Test fun moonDetailIncludesPhaseAndDistance() {
        val d = DetailBuilder.build(SkyObject(SkyKind.MOON, "moon", "달 (Moon)"), refTime, lat, lon, true)
        assertTrue(d.title.contains("달"))
        assertTrue(d.meta.contains("%"))
        assertTrue(d.meta.contains("km"))
        assertTrue(d.body.contains("달"))
    }

    @Test fun sunDetailWarnsAboutCamera() {
        val d = DetailBuilder.build(SkyObject(SkyKind.SUN, "sun", "태양"), refTime, lat, lon, true)
        assertTrue(d.title.contains("태양"))
        assertTrue(d.body.contains("주의"))
    }

    @Test fun withoutLocationShowsWaitingMessage() {
        val d = DetailBuilder.build(SkyObject(SkyKind.CONSTELLATION, "Ori", "오리온자리"), refTime, lat, lon, false)
        assertTrue(d.meta.contains("위치 확인 중"))
    }

    @Test fun starDescriptionForVariousBrightness() {
        val bright = CatalogStar(1, 101.287, -16.716, -1.44, "시리우스", "Sirius", "CMa")
        assertTrue(CelestialData.starDescription(bright).contains("가장 밝은"))
        val faint = CatalogStar(2, 10.0, 10.0, 5.2, "", "FaintStar", "")
        val desc = CelestialData.starDescription(faint)
        assertTrue(desc.contains("FaintStar"))
        assertTrue(desc.contains("어두운 별"))
    }

    @Test fun messierDescriptionFallsBackToFields() {
        val m = CatalogMessier("M99", 188.0, 14.4, 9.9, "s", "메시에 99", "", "NGC 4254", "5")
        val desc = CelestialData.messierDescription(m)
        assertTrue(desc.contains("M99"))
        assertTrue(desc.contains("나선은하"))
        assertTrue(desc.contains("NGC 4254"))
    }

    @Test fun constellationDescriptionFallsBackToMeaning() {
        val c = CatalogConstellation("Ant", "공기펌프자리", "Antlia", "Air Pump", "18세기 라카유가 만든 공기펌프", 156.0, -36.0,
            listOf(listOf(Pair(150.0, -35.0), Pair(160.0, -37.0))))
        val desc = CelestialData.constellationDescription(c)
        assertTrue(desc.contains("공기펌프자리"))
        assertTrue(desc.contains("라카유"))
    }

    @Test fun skyObjectAltAzResolvesForStar() {
        val starObj = SkyObject(SkyKind.STAR, "27989", "베텔게우스")
        val aa = starObj.altAz(refTime, lat, lon)
        assertTrue(aa != null)
        assertTrue(aa!!.altitudeDeg in -90.0..90.0)
        assertTrue(aa.azimuthDeg in 0.0..360.0)
    }
}
