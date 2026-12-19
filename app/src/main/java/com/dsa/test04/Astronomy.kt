package com.dsa.test04

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class AltAz(val altitudeDeg: Double, val azimuthDeg: Double)
data class Equatorial(val raDeg: Double, val decDeg: Double)

/**
 * 순수 Kotlin 천문 좌표 변환 유틸.
 * Android API에 의존하지 않으므로 JVM 단위 테스트로 정확도를 검증한다.
 */
object Astronomy {
    const val DEG = PI / 180.0
    const val RAD = 180.0 / PI

    private val COMPASS_8 = arrayOf("북", "북동", "동", "남동", "남", "남서", "서", "북서")
    private val COMPASS_16 = arrayOf(
        "북", "북북동", "북동", "동북동", "동", "동남동", "남동", "남남동",
        "남", "남남서", "남서", "서남서", "서", "서북서", "북서", "북북서"
    )

    fun julianDate(millis: Long): Double = millis / 86400000.0 + 2440587.5

    fun daysSinceJ2000(millis: Long): Double = julianDate(millis) - 2451545.0

    /** 그리니치 평균 항성시 + 경도 = 지방 항성시(도). */
    fun localSiderealDeg(millis: Long, lonDeg: Double): Double {
        val d = daysSinceJ2000(millis)
        var gmst = 280.46061837 + 360.98564736629 * d
        gmst %= 360.0
        if (gmst < 0) gmst += 360.0
        return normalizeDeg(gmst + lonDeg)
    }

    fun normalizeDeg(v: Double): Double {
        var r = v % 360.0
        if (r < 0) r += 360.0
        return r
    }

    /** -180..180 범위로 정규화. */
    fun wrap180(v: Double): Double {
        var r = v % 360.0
        if (r > 180.0) r -= 360.0
        if (r < -180.0) r += 360.0
        return r
    }

    fun normalizeRaDeg(v: Double): Double = normalizeDeg(v)

    /** 평균 황적경사각(도). IAU 2006 근사. */
    fun obliquityDeg(millis: Long): Double {
        val t = daysSinceJ2000(millis) / 36525.0
        return 23.4392911 - 0.013004167 * t - 1.64e-7 * t * t + 5.036e-7 * t * t * t
    }

    /** 적경(시)·적위(도) -> 지평 좌표(고도, 방위각). 방위각은 북=0, 동=90도 방향. */
    fun computeAltAz(
        raHours: Double,
        decDeg: Double,
        latDeg: Double,
        lonDeg: Double,
        millis: Long
    ): Pair<Double, Double> {
        val aa = altAzOf(raHours * 15.0, decDeg, latDeg, lonDeg, millis)
        return Pair(aa.altitudeDeg, aa.azimuthDeg)
    }

    fun altAzOf(
        raDeg: Double,
        decDeg: Double,
        latDeg: Double,
        lonDeg: Double,
        millis: Long
    ): AltAz {
        val lst = localSiderealDeg(millis, lonDeg)
        val hourAngle = normalizeDeg(lst - raDeg) // 0..360
        val h = hourAngle * DEG
        val dec = decDeg * DEG
        val lat = latDeg * DEG

        val sinAlt = sin(dec) * sin(lat) + cos(dec) * cos(lat) * cos(h)
        val alt = asin(sinAlt.coerceIn(-1.0, 1.0))
        val cosAlt = cos(alt)

        var az = 0.0
        if (cosAlt > 1e-6) {
            val sinA = -cos(dec) * sin(h) / cosAlt
            val cosA = (sin(dec) - sin(lat) * sinAlt) / (cos(lat) * cosAlt)
            az = atan2(sinA, cosA) * RAD
            if (az < 0) az += 360.0
        }
        return AltAz(alt * RAD, az)
    }

    /**
     * 적도 좌표 단위벡터를 지평 좌표(동, 북, 위)로 회전하는 3x3 행렬.
     * 행 순서: [E: -sinLST, cosLST, 0], [N: -sinLat*cosLST, -sinLat*sinLST, cosLat],
     * [U: cosLat*cosLST, cosLat*sinLST, sinLat].
     * 수천 개 별을 매 프레임 삼각함수 없이 변환하기 위한 최적화 경로.
     */
    fun equatorialToHorizontalMatrix(millis: Long, latDeg: Double, lonDeg: Double): DoubleArray {
        val lst = localSiderealDeg(millis, lonDeg) * DEG
        val lat = latDeg * DEG
        val sl = sin(lst)
        val cl = cos(lst)
        val sp = sin(lat)
        val cp = cos(lat)
        return doubleArrayOf(
            -sl, cl, 0.0,
            -sp * cl, -sp * sl, cp,
            cp * cl, cp * sl, sp
        )
    }

    /** 적경(도)·적위(도)의 단위벡터 (x=cosδcosα, y=cosδsinα, z=sinδ). */
    fun unitVector(raDeg: Double, decDeg: Double): DoubleArray {
        val ra = raDeg * DEG
        val dec = decDeg * DEG
        val cd = cos(dec)
        return doubleArrayOf(cd * cos(ra), cd * sin(ra), sin(dec))
    }

    /** 행렬과 단위벡터로부터 고도·방위각 계산. */
    fun altAzFromMatrix(m: DoubleArray, v: DoubleArray): AltAz {
        val east = m[0] * v[0] + m[1] * v[1] + m[2] * v[2]
        val north = m[3] * v[0] + m[4] * v[1] + m[5] * v[2]
        val up = m[6] * v[0] + m[7] * v[1] + m[8] * v[2]
        val alt = asin(up.coerceIn(-1.0, 1.0)) * RAD
        var az = atan2(east, north) * RAD
        if (az < 0) az += 360.0
        return AltAz(alt, az)
    }

    /** 지평 좌표 두 점 사이의 각거리(도). */
    fun angularSeparationDeg(alt1: Double, az1: Double, alt2: Double, az2: Double): Double {
        val a1 = alt1 * DEG
        val a2 = alt2 * DEG
        val dAz = (az1 - az2) * DEG
        val cosDist = sin(a1) * sin(a2) + cos(a1) * cos(a2) * cos(dAz)
        return kotlin.math.acos(cosDist.coerceIn(-1.0, 1.0)) * RAD
    }

    /** 적경·적위 두 점 사이의 각거리(도). */
    fun angularSeparationRaDec(ra1: Double, dec1: Double, ra2: Double, dec2: Double): Double {
        val u = unitVector(ra1, dec1)
        val v = unitVector(ra2, dec2)
        val dot = (u[0] * v[0] + u[1] * v[1] + u[2] * v[2]).coerceIn(-1.0, 1.0)
        return kotlin.math.acos(dot) * RAD
    }

    /** 지평 좌표 -> 적도 좌표 (검색한 천체의 적경/적위 역산·테스트용). */
    fun altAzToEquatorial(altDeg: Double, azDeg: Double, latDeg: Double, lonDeg: Double, millis: Long): Equatorial {
        val alt = altDeg * DEG
        val az = azDeg * DEG
        val lat = latDeg * DEG
        val lst = localSiderealDeg(millis, lonDeg)
        val sinDec = sin(alt) * sin(lat) + cos(alt) * cos(lat) * cos(az)
        val dec = asin(sinDec.coerceIn(-1.0, 1.0)) * RAD
        val y = -sin(az) * cos(alt)
        val x = (sin(alt) - sin(lat) * sinDec) / maxOf(1e-9, cos(lat))
        var hourAngle = atan2(y, x) * RAD
        val ra = normalizeDeg(lst - hourAngle)
        return Equatorial(ra, dec)
    }

    /** 황도 좌표(도) -> 적도 좌표(도). */
    fun eclipticToEquatorial(lonDeg: Double, latDeg: Double, obliquityDeg: Double): Equatorial {
        val l = lonDeg * DEG
        val b = latDeg * DEG
        val e = obliquityDeg * DEG
        val x = cos(b) * cos(l)
        val y = cos(b) * sin(l) * cos(e) - sin(b) * sin(e)
        val z = cos(b) * sin(l) * sin(e) + sin(b) * cos(e)
        val ra = normalizeDeg(atan2(y, x) * RAD)
        val dec = asin(z.coerceIn(-1.0, 1.0)) * RAD
        return Equatorial(ra, dec)
    }

    /** 8방위 이름 (북/북동/...). */
    fun compassName(azDeg: Double): String {
        val idx = (((azDeg % 360.0 + 360.0) % 360.0 + 22.5) % 360.0 / 45.0).toInt() % 8
        return COMPASS_8[idx]
    }

    /** 16방위 이름. */
    fun compass16Name(azDeg: Double): String {
        val idx = (((azDeg % 360.0 + 360.0) % 360.0 + 11.25) % 360.0 / 22.5).toInt() % 16
        return COMPASS_16[idx]
    }

    /** 고도를 "+12°·-5°" 형태로 표기. */
    fun formatAltitude(altDeg: Double): String =
        (if (altDeg >= 0) "+" else "-") + kotlin.math.round(kotlin.math.abs(altDeg)).toInt() + "°"

    /** 지평선 기준 가시 여부(대기 굴절 포함 약 -0.5도까지). */
    fun isAboveHorizon(altDeg: Double): Boolean = altDeg > -0.5

    /** 별의 대략적인 밝기 등급으로부터 화면 반지름 계산(테스트 가능한 순수 함수). */
    fun starRadius(mag: Double): Double {
        val base = (6.0 - mag).coerceIn(0.8, 7.0)
        return base * 1.1
    }

    /** 두 벡터의 각도(라디안). */
    fun dot(a: DoubleArray, b: DoubleArray): Double = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

    fun norm(a: DoubleArray): Double = sqrt(dot(a, a))
}
