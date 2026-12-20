package com.dsa.test04

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 밤하늘 안내선(황도·은하수 적도) 순수 계산.
 *
 * Android API에 의존하지 않으므로 JVM 단위 테스트로 좌표 정확도를 검증한다.
 * - 황도(Ecliptic): 황경 0°~360°, 황위 0°, 황도경사각 ε ≈ 23.4393° → 적도 좌표
 * - 은하수 중심선(Galactic Equator): 은경 l 0°~360°, 은위 b = 0° → 적도 좌표(J2000)
 */
object SkyGuideLines {

    /** 황도경사각(도). IAU 근사값(2026년 기준 약 23.436°와 0.003° 이내). */
    const val ECLIPTIC_OBLIQUITY_DEG = 23.4393

    /** 은하 좌표계 기준점(J2000): 북은극 적경·적위, 북천극의 은경. */
    const val GALACTIC_POLE_RA_DEG = 192.85948
    const val GALACTIC_POLE_DEC_DEG = 27.12825
    const val GALACTIC_NCP_LON_DEG = 122.93192

    const val ECLIPTIC_STEP_DEG = 2.0
    const val GALACTIC_STEP_DEG = 3.0

    private const val DEG = PI / 180.0
    private const val RAD = 180.0 / PI

    /** 황도 좌표(황경, 황위) → 적도 좌표(적경·적위, 도). */
    fun eclipticToEquatorial(
        lonDeg: Double,
        latDeg: Double = 0.0,
        obliquityDeg: Double = ECLIPTIC_OBLIQUITY_DEG
    ): Equatorial = Astronomy.eclipticToEquatorial(lonDeg, latDeg, obliquityDeg)

    /** 은하 좌표(은경 l, 은위 b, 도) → 적도 좌표(적경·적위, 도, J2000). */
    fun galacticToEquatorial(lDeg: Double, bDeg: Double): Equatorial {
        val l = lDeg * DEG
        val b = bDeg * DEG
        val lNcp = GALACTIC_NCP_LON_DEG * DEG
        val raG = GALACTIC_POLE_RA_DEG * DEG
        val decG = GALACTIC_POLE_DEC_DEG * DEG

        val sinDec = sin(b) * sin(decG) + cos(b) * cos(decG) * cos(lNcp - l)
        val dec = asin(sinDec.coerceIn(-1.0, 1.0)) * RAD
        val y = cos(b) * sin(lNcp - l)
        val x = cos(decG) * sin(b) - sin(decG) * cos(b) * cos(lNcp - l)
        val ra = Astronomy.normalizeDeg(raG * RAD + atan2(y, x) * RAD)
        return Equatorial(ra, dec)
    }

    /**
     * 황도 360° 전 구간의 적도 단위벡터 배열(평탄화, xyz 반복).
     * 첫 점과 끝 점(황경 0°와 360°)이 같아 경로가 자연스럽게 닫힌다.
     */
    fun eclipticUnitVectors(
        obliquityDeg: Double = ECLIPTIC_OBLIQUITY_DEG,
        stepDeg: Double = ECLIPTIC_STEP_DEG
    ): DoubleArray = greatCircleVectors(stepDeg) { lon ->
        eclipticToEquatorial(lon, 0.0, obliquityDeg)
    }

    /** 은하 적도(b = 0°) 360° 전 구간의 적도 단위벡터 배열(평탄화, xyz 반복). */
    fun galacticPlaneUnitVectors(stepDeg: Double = GALACTIC_STEP_DEG): DoubleArray =
        greatCircleVectors(stepDeg) { lon -> galacticToEquatorial(lon, 0.0) }

    private inline fun greatCircleVectors(stepDeg: Double, pointAt: (Double) -> Equatorial): DoubleArray {
        val step = if (stepDeg > 0.1) stepDeg else 2.0
        val count = (360.0 / step).toInt() + 1
        val out = DoubleArray(count * 3)
        for (i in 0 until count) {
            val lon = (i * step) % 360.0
            val eq = pointAt(lon)
            val v = Astronomy.unitVector(eq.raDeg, eq.decDeg)
            out[i * 3] = v[0]
            out[i * 3 + 1] = v[1]
            out[i * 3 + 2] = v[2]
        }
        // 닫힘 보장: 마지막 점은 첫 점과 정확히 같은 방향
        val n = (count - 1) * 3
        out[n] = out[0]
        out[n + 1] = out[1]
        out[n + 2] = out[2]
        return out
    }
}
