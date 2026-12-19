package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SolarSystemTest {

    // 기준 시각: 2026-12-20 15:00:00 UTC (한국시간 2026-12-21 00:00)
    private val refTime = 1797778800000L

    private fun assertClose(expected: Double, actual: Double, tolerance: Double, msg: String = "") {
        assertTrue("$msg expected=$expected actual=$actual tol=$tolerance", abs(expected - actual) <= tolerance)
    }

    private fun assertSkyClose(label: String, expRa: Double, expDec: Double, actRa: Double, actDec: Double, tol: Double) {
        val sep = Astronomy.angularSeparationRaDec(expRa, expDec, actRa, actDec)
        assertTrue("$label 각거리 $sep° > $tol° (exp $expRa,$expDec act $actRa,$actDec)", sep <= tol)
    }

    @Test fun sunMatchesJplHorizonsReference() {
        // JPL Horizons 2026-12-20 15:00 UTC apparent RA 268.6207, Dec -23.4314
        val sun = SolarSystem.sunEquatorial(refTime)
        assertSkyClose("Sun", 268.6207, -23.4314, sun.raDeg, sun.decDeg, 0.3)
    }

    @Test fun allPlanetsMatchJplHorizonsReference() {
        val ref = mapOf(
            "mer" to Pair(261.1893, -23.9308),
            "ven" to Pair(221.2011, -12.6691),
            "mar" to Pair(160.6682, 11.2888),
            "jup" to Pair(149.4554, 13.3655),
            "sat" to Pair(8.3499, 0.8781),
            "ura" to Pair(60.6533, 20.5547),
            "nep" to Pair(2.0464, -0.6229),
            "plu" to Pair(307.4438, -23.3774)
        )
        for ((id, exp) in ref) {
            val p = SolarSystem.planet(id, refTime)
            assertNotNull("planet $id", p!!)
            assertSkyClose(id, exp.first, exp.second, p.raDeg, p.decDeg, 0.6)
        }
    }

    @Test fun planetDistancesArePhysicallyPlausible() {
        val planets = SolarSystem.planets(refTime).associateBy { it.id }
        assertEquals(8, planets.size)
        assertTrue(planets["mer"]!!.distanceAu in 0.5..1.6)
        assertTrue(planets["ven"]!!.distanceAu in 0.25..1.8)
        assertTrue(planets["mar"]!!.distanceAu in 0.3..2.7)
        assertTrue(planets["jup"]!!.distanceAu in 3.9..6.5)
        assertTrue(planets["sat"]!!.distanceAu in 7.5..11.5)
        assertTrue(planets["ura"]!!.distanceAu in 17.0..21.5)
        assertTrue(planets["nep"]!!.distanceAu in 28.5..32.0)
        assertTrue(planets["plu"]!!.distanceAu in 28.0..50.0)
    }

    @Test fun planetMagnitudesAreFiniteAndReasonable() {
        for (p in SolarSystem.planets(refTime)) {
            assertTrue("${p.id} mag ${p.magnitude}", p.magnitude.isFinite())
            assertTrue("${p.id} mag ${p.magnitude}", p.magnitude in -5.0..16.0)
        }
    }

    @Test fun venusAndMercuryRemainNearSunOnSky() {
        val sun = SolarSystem.sunEquatorial(refTime)
        val venus = SolarSystem.planet("ven", refTime)!!
        val mercury = SolarSystem.planet("mer", refTime)!!
        val venusElong = Astronomy.angularSeparationRaDec(sun.raDeg, sun.decDeg, venus.raDeg, venus.decDeg)
        val mercuryElong = Astronomy.angularSeparationRaDec(sun.raDeg, sun.decDeg, mercury.raDeg, mercury.decDeg)
        assertTrue("Venus elongation $venusElong", venusElong < 48.0)
        assertTrue("Mercury elongation $mercuryElong", mercuryElong < 29.0)
    }

    @Test fun planetPositionChangesOverOneDay() {
        val day = 86400000L
        val j1 = SolarSystem.planet("jup", refTime)!!
        val j2 = SolarSystem.planet("jup", refTime + day)!!
        val sep = Astronomy.angularSeparationRaDec(j1.raDeg, j1.decDeg, j2.raDeg, j2.decDeg)
        assertTrue("Jupiter daily motion $sep", sep in 0.005..0.3)
        val m1 = SolarSystem.planet("mer", refTime)!!
        val m2 = SolarSystem.planet("mer", refTime + day)!!
        val sepM = Astronomy.angularSeparationRaDec(m1.raDeg, m1.decDeg, m2.raDeg, m2.decDeg)
        assertTrue("Mercury daily motion $sepM", sepM in 0.3..4.0)
    }

    @Test fun unknownPlanetReturnsNull() {
        assertNull(SolarSystem.planet("earth", refTime))
        assertNull(SolarSystem.planet("vulcan", refTime))
    }

    @Test fun planetDescriptionsExistForAll() {
        for (id in SolarSystem.PLANET_IDS) {
            assertTrue("desc $id", SolarSystem.planetDescription(id).isNotBlank())
            assertNotNull(SolarSystem.planet(id, refTime))
        }
    }

    @Test fun moonMatchesJplHorizonsReference() {
        // JPL Horizons 2026-12-20 15:00 UTC: RA 36.7903, Dec 19.8437, 거리 0.00246787 AU (369,190 km), 밝기 83.48%
        val m = SolarSystem.moonInfo(refTime)
        assertSkyClose("Moon", 36.7903, 19.8437, m.raDeg, m.decDeg, 1.2)
        assertClose(369190.0, m.distanceKm, 6000.0, "moon distance")
        assertClose(0.835, m.illumination, 0.04, "moon illumination")
    }

    @Test fun moonPhaseNearFullMoonInDecember2026() {
        // 2026-12-24 15:00 UTC 무렵 보름달 (JPL 밝기 99.4%)
        val fullTime = refTime + 4 * 86400000L
        val m = SolarSystem.moonInfo(fullTime)
        assertTrue("illum ${m.illumination}", m.illumination > 0.96)
        assertEquals("보름달(망)", m.phaseName)
    }

    @Test fun moonPhaseNearNewMoonInDecember2026() {
        // 2026-12-09 01:00 UTC 무렵 삭
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(2026, java.util.Calendar.DECEMBER, 9, 1, 0, 0)
        val m = SolarSystem.moonInfo(cal.timeInMillis)
        assertTrue("illum ${m.illumination}", m.illumination < 0.06)
        assertTrue("phase ${m.phaseName}", m.phaseName.contains("삭"))
    }

    @Test fun moonIsWaxingBeforeFullMoonInDecember2026() {
        val m = SolarSystem.moonInfo(refTime)
        assertTrue(m.waxing)
        assertTrue(m.ageDays in 0.0..29.6)
        assertTrue(m.ageDays > 8.0 && m.ageDays < 16.0)
    }

    @Test fun moonPhaseNameKnownSamples() {
        assertEquals("보름달(망)", SolarSystem.moonInfo(refTime + 4 * 86400000L).phaseName)
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        cal.clear(); cal.set(2026, java.util.Calendar.DECEMBER, 9, 1, 0, 0)
        assertTrue(SolarSystem.moonInfo(cal.timeInMillis).phaseName.contains("삭"))
    }

    @Test fun moonMovesEastwardAgainstStarsEachDay() {
        val a = SolarSystem.moonInfo(refTime)
        val b = SolarSystem.moonInfo(refTime + 86400000L)
        var dLon = b.eclipticLonDeg - a.eclipticLonDeg
        if (dLon < -180) dLon += 360
        if (dLon > 180) dLon -= 360
        assertTrue("daily motion $dLon", dLon in 8.0..17.0)
    }

    @Test fun sunRACrossesFullCircleInAYear() {
        val jan = SolarSystem.sunEquatorial(refTime).raDeg
        val jul = SolarSystem.sunEquatorial(refTime + 182 * 86400000L).raDeg
        val sep = Astronomy.angularSeparationRaDec(jan, SolarSystem.sunEquatorial(refTime).decDeg, jul, SolarSystem.sunEquatorial(refTime + 182 * 86400000L).decDeg)
        assertTrue("Sun half-year separation $sep", sep > 140.0)
    }

    @Test fun sunDeclinationSeasonalExtremes() {
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        cal.clear(); cal.set(2026, java.util.Calendar.JUNE, 21, 12, 0, 0)
        val summer = SolarSystem.sunEquatorial(cal.timeInMillis)
        cal.clear(); cal.set(2026, java.util.Calendar.DECEMBER, 21, 12, 0, 0)
        val winter = SolarSystem.sunEquatorial(cal.timeInMillis)
        assertClose(23.44, summer.decDeg, 0.3, "summer solstice dec")
        assertClose(-23.44, winter.decDeg, 0.3, "winter solstice dec")
    }
}
