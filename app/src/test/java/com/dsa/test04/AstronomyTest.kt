package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class AstronomyTest {

    private val j2000Noon = 946728000000L // 2000-01-01 12:00:00 UTC
    private val sample = 1797778800000L   // 2026-12-20 15:00:00 UTC

    private fun assertClose(expected: Double, actual: Double, tolerance: Double, msg: String = "") {
        assertTrue("$msg expected=$expected actual=$actual tol=$tolerance", abs(expected - actual) <= tolerance)
    }

    @Test fun julianDateEpochAndJ2000() {
        assertClose(2440587.5, Astronomy.julianDate(0L), 1e-9)
        assertClose(2451545.0, Astronomy.julianDate(j2000Noon), 1e-9)
    }

    @Test fun julianDateAdvancesByOnePerDay() {
        val day = 86400000L
        assertClose(1.0, Astronomy.julianDate(day * 100) - Astronomy.julianDate(day * 99), 1e-9)
    }

    @Test fun gmstAtJ2000Noon() {
        // J2000.0 그리니치 평균 항성시 = 280.4606도
        assertClose(280.4606, Astronomy.localSiderealDeg(j2000Noon, 0.0), 0.01)
    }

    @Test fun siderealTimeShiftsWithLongitude() {
        val g = Astronomy.localSiderealDeg(sample, 0.0)
        val seoul = Astronomy.localSiderealDeg(sample, 126.92)
        assertClose((g + 126.92) % 360.0, seoul, 1e-6)
        val west = Astronomy.localSiderealDeg(sample, -73.9)
        assertClose((g - 73.9 + 360.0) % 360.0, west, 1e-6)
    }

    @Test fun siderealTimeAdvancesAboutFourMinutesPerDay() {
        val day = 86400000L
        val a = Astronomy.localSiderealDeg(sample, 0.0)
        val b = Astronomy.localSiderealDeg(sample + day, 0.0)
        var diff = b - a
        if (diff < 0) diff += 360
        assertClose(0.985647, diff, 0.001)
    }

    @Test fun northCelestialPoleAltitudeEqualsLatitude() {
        val lat = 37.58
        val aa = Astronomy.altAzOf(0.0, 90.0, lat, 126.92, sample)
        assertClose(lat, aa.altitudeDeg, 1e-6)
    }

    @Test fun polarisAltitudeNearLatitude() {
        val lat = 37.58
        val aa = Astronomy.altAzOf(2.530 * 15.0, 89.264, lat, 126.92, sample)
        assertClose(lat, aa.altitudeDeg, 0.8)
    }

    @Test fun starOnMeridianDueSouth() {
        val lat = 37.58
        val lon = 0.0
        val lst = Astronomy.localSiderealDeg(sample, lon)
        val aa = Astronomy.altAzOf(lst, 0.0, lat, lon, sample)
        assertClose(90.0 - lat, aa.altitudeDeg, 1e-6)
        assertClose(180.0, aa.azimuthDeg, 1e-6)
    }

    @Test fun starRisingInEast() {
        val lat = 37.58
        val lon = 0.0
        val lst = Astronomy.localSiderealDeg(sample, lon)
        // H = -90도 (동쪽 지평선)
        val aa = Astronomy.altAzOf(Astronomy.normalizeDeg(lst + 90.0), 0.0, lat, lon, sample)
        assertClose(0.0, aa.altitudeDeg, 1e-6)
        assertClose(90.0, aa.azimuthDeg, 1e-6)
    }

    @Test fun starSettingInWest() {
        val lat = 37.58
        val lon = 0.0
        val lst = Astronomy.localSiderealDeg(sample, lon)
        val aa = Astronomy.altAzOf(Astronomy.normalizeDeg(lst - 90.0), 0.0, lat, lon, sample)
        assertClose(0.0, aa.altitudeDeg, 1e-6)
        assertClose(270.0, aa.azimuthDeg, 1e-6)
    }

    @Test fun southernStarBelowHorizonAtSeoul() {
        // 남십자자리 아크룩스(적위 -63도)는 서울에서 지평선 아래
        val aa = Astronomy.altAzOf(186.65, -63.1, 37.58, 126.92, sample)
        assertTrue(aa.altitudeDeg < 0.0)
    }

    @Test fun computeAltAzHoursOverloadMatchesDegrees() {
        val a = Astronomy.computeAltAz(5.919, 7.407, 37.58, 126.92, sample)
        val b = Astronomy.altAzOf(5.919 * 15.0, 7.407, 37.58, 126.92, sample)
        assertClose(b.altitudeDeg, a.first, 1e-12)
        assertClose(b.azimuthDeg, a.second, 1e-12)
    }

    @Test fun rotationMatrixMatchesDirectFormulaForManyStars() {
        val lat = 37.58
        val lon = 126.92
        val m = Astronomy.equatorialToHorizontalMatrix(sample, lat, lon)
        val testPoints = listOf(
            0.0 to 0.0, 83.625 to 22.0, 279.2347 to 38.7837, 101.2872 to -16.7161,
            213.9153 to 19.1824, 45.0 to 60.0, 300.0 to -45.0, 180.0 to 89.0, 10.0 to -80.0
        )
        for ((ra, dec) in testPoints) {
            val direct = Astronomy.altAzOf(ra, dec, lat, lon, sample)
            val viaMatrix = Astronomy.altAzFromMatrix(m, Astronomy.unitVector(ra, dec))
            assertClose(direct.altitudeDeg, viaMatrix.altitudeDeg, 1e-7, "alt ra=$ra dec=$dec")
            var dAz = direct.azimuthDeg - viaMatrix.azimuthDeg
            if (dAz > 180) dAz -= 360
            if (dAz < -180) dAz += 360
            assertClose(0.0, dAz, 1e-7, "az ra=$ra dec=$dec")
        }
    }

    @Test fun rotationMatrixIsOrthonormal() {
        val m = Astronomy.equatorialToHorizontalMatrix(sample, 37.58, 126.92)
        for (r in 0 until 3) {
            val len = m[r * 3] * m[r * 3] + m[r * 3 + 1] * m[r * 3 + 1] + m[r * 3 + 2] * m[r * 3 + 2]
            assertClose(1.0, len, 1e-12)
        }
        // 서로 다른 행의 내적은 0
        val dot01 = m[0] * m[3] + m[1] * m[4] + m[2] * m[5]
        val dot12 = m[3] * m[6] + m[4] * m[7] + m[5] * m[8]
        assertClose(0.0, dot01, 1e-12)
        assertClose(0.0, dot12, 1e-12)
    }

    @Test fun angularSeparationBasics() {
        assertClose(0.0, Astronomy.angularSeparationDeg(10.0, 45.0, 10.0, 45.0), 1e-5)
        assertClose(90.0, Astronomy.angularSeparationDeg(0.0, 0.0, 0.0, 90.0), 1e-5)
        assertClose(180.0, Astronomy.angularSeparationDeg(30.0, 10.0, -30.0, 190.0), 1e-6)
        assertClose(60.0, Astronomy.angularSeparationDeg(0.0, 0.0, 0.0, 60.0), 1e-5)
    }

    @Test fun angularSeparationRaDecMatchesAltAzSeparation() {
        val lat = 37.58
        val lon = 126.92
        val a = Astronomy.altAzOf(101.2872, -16.7161, lat, lon, sample)
        val b = Astronomy.altAzOf(279.2347, 38.7837, lat, lon, sample)
        val sep1 = Astronomy.angularSeparationDeg(a.altitudeDeg, a.azimuthDeg, b.altitudeDeg, b.azimuthDeg)
        val sep2 = Astronomy.angularSeparationRaDec(101.2872, -16.7161, 279.2347, 38.7837)
        assertClose(sep2, sep1, 1e-6)
    }

    @Test fun altAzToEquatorialRoundTrip() {
        val lat = 37.58
        val lon = 126.92
        val eq = Astronomy.altAzToEquatorial(35.0, 120.0, lat, lon, sample)
        val aa = Astronomy.altAzOf(eq.raDeg, eq.decDeg, lat, lon, sample)
        assertClose(35.0, aa.altitudeDeg, 1e-6)
        assertClose(120.0, aa.azimuthDeg, 1e-6)
    }

    @Test fun eclipticToEquatorialVernalEquinoxAndSolstice() {
        val obl = 23.4393
        val v = Astronomy.eclipticToEquatorial(0.0, 0.0, obl)
        assertClose(0.0, v.raDeg, 1e-9)
        assertClose(0.0, v.decDeg, 1e-9)
        val s = Astronomy.eclipticToEquatorial(90.0, 0.0, obl)
        assertClose(90.0, s.raDeg, 1e-9)
        assertClose(obl, s.decDeg, 1e-9)
        val a = Astronomy.eclipticToEquatorial(180.0, 0.0, obl)
        assertClose(180.0, a.raDeg, 1e-9)
    }

    @Test fun obliquityNearTwentyThreePointFourDegrees() {
        assertClose(23.4393, Astronomy.obliquityDeg(j2000Noon), 0.001)
        assertClose(23.436, Astronomy.obliquityDeg(sample), 0.01)
    }

    @Test fun compassNames() {
        assertEquals("북", Astronomy.compassName(0.0))
        assertEquals("북", Astronomy.compassName(359.0))
        assertEquals("북", Astronomy.compassName(22.0))
        assertEquals("북동", Astronomy.compassName(23.0))
        assertEquals("동", Astronomy.compassName(90.0))
        assertEquals("남", Astronomy.compassName(180.0))
        assertEquals("서", Astronomy.compassName(270.0))
        assertEquals("북서", Astronomy.compassName(315.0))
        assertEquals("북서", Astronomy.compassName(337.0))
        assertEquals("북", Astronomy.compassName(338.0))
        assertEquals("북", Astronomy.compassName(-1.0))
    }

    @Test fun compass16Names() {
        assertEquals("북", Astronomy.compass16Name(0.0))
        assertEquals("북북동", Astronomy.compass16Name(22.5))
        assertEquals("북동", Astronomy.compass16Name(45.0))
        assertEquals("동", Astronomy.compass16Name(90.0))
        assertEquals("남", Astronomy.compass16Name(180.0))
        assertEquals("서", Astronomy.compass16Name(270.0))
        assertEquals("북북서", Astronomy.compass16Name(337.5))
    }

    @Test fun normalizeAndWrap() {
        assertClose(10.0, Astronomy.normalizeDeg(-350.0), 1e-9)
        assertClose(350.0, Astronomy.normalizeDeg(710.0), 1e-9)
        assertClose(0.0, Astronomy.normalizeDeg(360.0), 1e-9)
        assertClose(-170.0, Astronomy.wrap180(190.0), 1e-9)
        assertClose(170.0, Astronomy.wrap180(-190.0), 1e-9)
        assertClose(0.0, Astronomy.wrap180(360.0), 1e-9)
    }

    @Test fun formatAltitudeSigns() {
        assertEquals("+12°", Astronomy.formatAltitude(12.4))
        assertEquals("-5°", Astronomy.formatAltitude(-5.2))
        assertEquals("+0°", Astronomy.formatAltitude(0.2))
    }

    @Test fun horizonVisibility() {
        assertTrue(Astronomy.isAboveHorizon(0.0))
        assertTrue(Astronomy.isAboveHorizon(-0.4))
        assertTrue(!Astronomy.isAboveHorizon(-1.0))
    }

    @Test fun starRadiusDecreasesWithMagnitude() {
        assertTrue(Astronomy.starRadius(-1.4) > Astronomy.starRadius(0.0))
        assertTrue(Astronomy.starRadius(0.0) > Astronomy.starRadius(2.0))
        assertTrue(Astronomy.starRadius(2.0) > Astronomy.starRadius(5.0))
        assertTrue(Astronomy.starRadius(5.0) >= 0.8)
        assertTrue(Astronomy.starRadius(-5.0) <= 7.71)
    }

    @Test fun unitVectorAndDot() {
        val v = Astronomy.unitVector(90.0, 0.0)
        assertClose(0.0, v[0], 1e-12)
        assertClose(1.0, v[1], 1e-12)
        assertClose(0.0, v[2], 1e-12)
        assertClose(1.0, Astronomy.norm(v), 1e-12)
        val w = Astronomy.unitVector(0.0, 90.0)
        assertClose(0.0, Astronomy.dot(v, w), 1e-12)
        // 고전 각도 공식과 일치하는지: cos(sep) = sin d1 sin d2 + cos d1 cos d2 cos(dra)
        val ra1 = 1.2
        val dec1 = 0.4
        val ra2 = 2.4
        val dec2 = -0.3
        val dot = Astronomy.dot(Astronomy.unitVector(Math.toDegrees(ra1), Math.toDegrees(dec1)), Astronomy.unitVector(Math.toDegrees(ra2), Math.toDegrees(dec2)))
        val expected = sin(dec1) * sin(dec2) + cos(dec1) * cos(dec2) * cos(ra1 - ra2)
        assertClose(expected, dot, 1e-12)
    }
}
