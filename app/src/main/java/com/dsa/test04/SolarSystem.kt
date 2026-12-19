package com.dsa.test04

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class MoonInfo(
    val raDeg: Double,
    val decDeg: Double,
    val distanceKm: Double,
    val illumination: Double,
    val phaseAngleDeg: Double,
    val ageDays: Double,
    val waxing: Boolean,
    val phaseName: String,
    val eclipticLonDeg: Double
)

data class PlanetInfo(
    val id: String,
    val koName: String,
    val enName: String,
    val symbol: String,
    val raDeg: Double,
    val decDeg: Double,
    val distanceAu: Double,
    val heliocentricAu: Double,
    val magnitude: Double,
    val phaseAngleDeg: Double
)

/**
 * 태양·달·행성의 위치 계산 (순수 Kotlin, JVM 테스트 가능).
 * 행성: JPL "Approximate Positions of the Planets" (1800–2050) 궤도요소.
 * 달: Paul Schlyter / Meeus 저정밀도 섭동 보정식.
 */
object SolarSystem {

    private class OrbitalElements(
        val id: String,
        val koName: String,
        val enName: String,
        val symbol: String,
        val hMag: Double,
        val a0: Double, val e0: Double, val i0: Double,
        val l0: Double, val w0: Double, val n0: Double,
        val da: Double, val de: Double, val di: Double,
        val dl: Double, val dw: Double, val dn: Double
    )

    private val ELEMENTS = listOf(
        OrbitalElements("mer", "수성", "Mercury", "☿", -0.665,
            0.38709927, 0.20563593, 7.00497902, 252.2503235, 77.45779628, 48.33076593,
            3.7e-07, 1.906e-05, -0.00594749, 149472.67411175, 0.16047689, -0.12534081),
        OrbitalElements("ven", "금성", "Venus", "♀", -4.33,
            0.72333566, 0.00677672, 3.39467605, 181.9790995, 131.60246718, 76.67984255,
            3.9e-06, -4.107e-05, -0.0007889, 58517.81538729, 0.00268329, -0.27769418),
        OrbitalElements("mar", "화성", "Mars", "♂", -1.59,
            1.52371034, 0.0933941, 1.84969142, -4.55343205, -23.94362959, 49.55953891,
            1.847e-05, 7.882e-05, -0.00813131, 19140.30268499, 0.44441088, -0.29257343),
        OrbitalElements("jup", "목성", "Jupiter", "♃", -9.42,
            5.202887, 0.04838624, 1.30439695, 34.39644051, 14.72847983, 100.47390909,
            -0.00011607, -0.00013253, -0.00183714, 3034.74612775, 0.21252668, 0.20469106),
        OrbitalElements("sat", "토성", "Saturn", "♄", -8.94,
            9.53667594, 0.05386179, 2.48599187, 49.95424423, 92.59887831, 113.66242448,
            -0.0012506, -0.00050991, 0.00193609, 1222.49362201, -0.41897216, -0.28867794),
        OrbitalElements("ura", "천왕성", "Uranus", "♅", -7.16,
            19.18916464, 0.04725744, 0.77263783, 313.23810451, 170.9542763, 74.01692503,
            -0.00196176, -4.397e-05, -0.00242939, 428.48202785, 0.40805281, 0.04240589),
        OrbitalElements("nep", "해왕성", "Neptune", "♆", -6.86,
            30.06992276, 0.00859048, 1.77004347, -55.12002969, 44.96476227, 131.78422574,
            0.00026291, 5.105e-05, 0.00035372, 218.45945325, -0.32241464, -0.00508664),
        OrbitalElements("plu", "명왕성", "Pluto", "♇", -0.614,
            39.48211675, 0.2488273, 17.14001206, 238.92903833, 224.06891629, 110.30393684,
            -0.00031596, 5.17e-05, 4.818e-05, 145.20780515, -0.04062942, -0.01183482)
    )

    private val EARTH = OrbitalElements("ter", "지구", "Earth", "♁", -3.79,
        1.00000261, 0.01671123, -1.531e-05, 100.46457166, 102.93768193, 0.0,
        5.62e-06, -4.392e-05, -0.01294668, 35999.37244981, 0.32327364, 0.0)

    val PLANET_IDS = ELEMENTS.map { it.id }

    val PLANET_DESCRIPTIONS: Map<String, String> = mapOf(
        "mer" to "태양에서 가장 가까운 작은 행성. 해 질 녘과 새벽의 지평선 근처에서만 잠깐 보입니다.",
        "ven" to "샛별·개밥바라기로 불리는 가장 밝은 행성. 해 뜨기 전 동쪽이나 해 진 뒤 서쪽에서 눈에 띕니다.",
        "mar" to "붉은 흙먼지 때문에 주황빛으로 빛나는 행성. 충의 시기에는 매우 밝아집니다.",
        "jup" to "태양계에서 가장 큰 가스 행성. 쌍안경으로도 갈릴레이 위성 네 개를 볼 수 있습니다.",
        "sat" to "고리가 아름다운 행성. 작은 망원경으로 고리의 모습을 볼 수 있습니다.",
        "ura" to "청록빛 얼음 거성. 아주 느리게 움직이며 맨눈으로는 흐릿합니다.",
        "nep" to "태양계에서 가장 먼 행성. 망원경과 성도가 필요합니다.",
        "plu" to "2006년 왜소행성으로 재분류된 작은 얼음 천체. 아주 어두워 망원경이 필요합니다."
    )

    private fun keplerE(meanAnomalyRad: Double, e: Double): Double {
        var m = meanAnomalyRad % (2 * Math.PI)
        if (m < 0) m += 2 * Math.PI
        var E = m + e * sin(m)
        var iter = 0
        while (iter < 30) {
            val dE = (E - e * sin(E) - m) / (1.0 - e * cos(E))
            E -= dE
            if (abs(dE) < 1e-11) break
            iter++
        }
        return E
    }

    /** 태양 중심 황도 직교좌표(AU). */
    private fun heliocentricEcliptic(el: OrbitalElements, tCenturies: Double): DoubleArray {
        val a = el.a0 + el.da * tCenturies
        val e = el.e0 + el.de * tCenturies
        val inc = (el.i0 + el.di * tCenturies) * Astronomy.DEG
        val l = el.l0 + el.dl * tCenturies
        val wBar = el.w0 + el.dw * tCenturies
        val node = (el.n0 + el.dn * tCenturies) * Astronomy.DEG
        val m = (l - wBar) * Astronomy.DEG
        val argPeri = wBar * Astronomy.DEG - node

        val E = keplerE(m, e)
        val xv = a * (cos(E) - e)
        val yv = a * sqrt(1.0 - e * e) * sin(E)
        val v = atan2(yv, xv)
        val r = hypot(xv, yv)
        val vw = v + argPeri
        val x = r * (cos(node) * cos(vw) - sin(node) * sin(vw) * cos(inc))
        val y = r * (sin(node) * cos(vw) + cos(node) * sin(vw) * cos(inc))
        val z = r * (sin(vw) * sin(inc))
        return doubleArrayOf(x, y, z)
    }

    private fun eclipticXyzToEquatorial(x: Double, y: Double, z: Double, oblDeg: Double): Equatorial {
        val ce = cos(oblDeg * Astronomy.DEG)
        val se = sin(oblDeg * Astronomy.DEG)
        val ye = y * ce - z * se
        val ze = y * se + z * ce
        val r = sqrt(x * x + ye * ye + ze * ze)
        val ra = Astronomy.normalizeDeg(atan2(ye, x) * Astronomy.RAD)
        val dec = asin((ze / r).coerceIn(-1.0, 1.0)) * Astronomy.RAD
        return Equatorial(ra, dec)
    }

    /**
     * 행성 궤도요소(JPL 근사표)는 J2000 춘분점 기준이다. 실제 밤하늘(그 날의 춘분점)에
     * 맞추기 위해 세차 운동에 의한 황경 증가량(약 50.29″/년)을 더한다.
     */
    private fun precessionLonDeg(millis: Long): Double {
        val t = Astronomy.daysSinceJ2000(millis) / 36525.0
        return 1.39697128 * t
    }

    private fun eclipticToEquatorialOfDate(lonJ2000Deg: Double, latDeg: Double, millis: Long): Equatorial {
        val lonOfDate = Astronomy.normalizeDeg(lonJ2000Deg + precessionLonDeg(millis))
        return Astronomy.eclipticToEquatorial(lonOfDate, latDeg, Astronomy.obliquityDeg(millis))
    }

    private fun earthHeliocentric(millis: Long): DoubleArray {
        val t = Astronomy.daysSinceJ2000(millis) / 36525.0
        return heliocentricEcliptic(EARTH, t)
    }

    /** 태양의 적도 좌표 (지심, 그 날의 춘분점 기준). */
    fun sunEquatorial(millis: Long): Equatorial {
        val e = earthHeliocentric(millis)
        val lonJ2000 = Astronomy.normalizeDeg(atan2(-e[1], -e[0]) * Astronomy.RAD)
        val lat = atan2(-e[2], hypot(-e[0], -e[1])) * Astronomy.RAD
        return eclipticToEquatorialOfDate(lonJ2000, lat, millis)
    }

    /** 태양 황도 경도(도, 그 날의 춘분점 기준). 달 위상 계산용. */
    fun sunEclipticLonDeg(millis: Long): Double {
        val e = earthHeliocentric(millis)
        return Astronomy.normalizeDeg(atan2(-e[1], -e[0]) * Astronomy.RAD + precessionLonDeg(millis))
    }

    private fun moonEcliptic(millis: Long): DoubleArray {
        // Schlyter: d = JD - 2451543.5 (2000 Jan 0.0)
        val d = Astronomy.julianDate(millis) - 2451543.5
        val n = 125.1228 - 0.0529538083 * d
        val inc = 5.1454
        val w = 318.0634 + 0.1643573223 * d
        val a = 60.2666
        val e = 0.054900
        val m = 115.3654 + 13.0649929509 * d

        val E = keplerE(m * Astronomy.DEG, e)
        val xv = a * (cos(E) - e)
        val yv = a * sqrt(1.0 - e * e) * sin(E)
        val v = atan2(yv, xv)
        val r0 = hypot(xv, yv)
        val nd = n * Astronomy.DEG
        val id = inc * Astronomy.DEG
        val wd = w * Astronomy.DEG
        val vw = v + wd

        val xe = r0 * (cos(nd) * cos(vw) - sin(nd) * sin(vw) * cos(id))
        val ye = r0 * (sin(nd) * cos(vw) + cos(nd) * sin(vw) * cos(id))
        val ze = r0 * (sin(vw) * sin(id))

        var lon = Astronomy.normalizeDeg(atan2(ye, xe) * Astronomy.RAD)
        var lat = atan2(ze, hypot(xe, ye)) * Astronomy.RAD
        var r = r0

        // Sun mean elements for perturbations
        val ws = 282.9404 + 4.70935e-5 * d
        val ms = 356.0470 + 0.9856002585 * d
        val ls = Astronomy.normalizeDeg(ms + ws)
        val lm = Astronomy.normalizeDeg(n + w + m)
        val dm = Astronomy.normalizeDeg(lm - ls)
        val f = Astronomy.normalizeDeg(lm - n)
        val mm = m
        val dRad = Astronomy.DEG

        fun s(deg: Double) = sin(deg * dRad)
        lon += -1.274 * s(mm - 2 * dm)
        lon += 0.658 * s(2 * dm)
        lon += -0.186 * s(ms)
        lon += -0.059 * s(2 * mm - 2 * dm)
        lon += -0.057 * s(mm - 2 * dm + ms)
        lon += 0.053 * s(mm + 2 * dm)
        lon += 0.046 * s(2 * dm - ms)
        lon += 0.041 * s(mm - ms)
        lon += -0.035 * s(dm)
        lon += -0.031 * s(mm + ms)
        lon += -0.015 * s(2 * f - 2 * dm)
        lon += 0.011 * s(mm - 4 * dm)

        lat += -0.173 * s(f - 2 * dm)
        lat += -0.055 * s(mm - f - 2 * dm)
        lat += -0.046 * s(mm + f - 2 * dm)
        lat += 0.033 * s(f + 2 * dm)
        lat += 0.017 * s(2 * mm + f)

        r += -0.58 * cos((mm - 2 * dm) * dRad) // 지구 반지름 단위 거리 보정

        return doubleArrayOf(Astronomy.normalizeDeg(lon), lat, r)
    }

    fun moonInfo(millis: Long): MoonInfo {
        val e = moonEcliptic(millis)
        val obl = Astronomy.obliquityDeg(millis)
        val eq = Astronomy.eclipticToEquatorial(e[0], e[1], obl)
        val sunLon = sunEclipticLonDeg(millis)
        val elongSigned = Astronomy.normalizeDeg(e[0] - sunLon)
        val sunEq = sunEquatorial(millis)
        val elongGeom = Astronomy.angularSeparationRaDec(eq.raDeg, eq.decDeg, sunEq.raDeg, sunEq.decDeg)
        val illum = ((1.0 - cos(elongGeom * Astronomy.DEG)) / 2.0).coerceIn(0.0, 1.0)
        val age = elongSigned / 360.0 * 29.530588853
        val waxing = elongSigned < 180.0
        val phaseName = when {
            illum < 0.02 -> "삭(신월)"
            illum > 0.98 -> "보름달(망)"
            elongSigned < 45.0 -> "삭 무렵"
            elongSigned < 90.0 -> "초승달"
            elongSigned < 135.0 -> "상현달 무렵"
            elongSigned < 180.0 -> "보름 전 볼록달"
            elongSigned < 225.0 -> "보름 후 볼록달"
            elongSigned < 270.0 -> "하현달 무렵"
            elongSigned < 315.0 -> "그믐달"
            else -> "삭 무렵"
        }
        return MoonInfo(
            raDeg = eq.raDeg,
            decDeg = eq.decDeg,
            distanceKm = e[2] * 6371.0,
            illumination = illum,
            phaseAngleDeg = elongGeom,
            ageDays = age,
            waxing = waxing,
            phaseName = phaseName,
            eclipticLonDeg = e[0]
        )
    }

    fun planet(id: String, millis: Long): PlanetInfo? {
        val el = ELEMENTS.firstOrNull { it.id == id } ?: return null
        val t = Astronomy.daysSinceJ2000(millis) / 36525.0
        val earth = earthHeliocentric(millis)
        val p = heliocentricEcliptic(el, t)
        val gx = p[0] - earth[0]
        val gy = p[1] - earth[1]
        val gz = p[2] - earth[2]
        val delta = sqrt(gx * gx + gy * gy + gz * gz)
        val rHelio = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2])
        val rEarth = sqrt(earth[0] * earth[0] + earth[1] * earth[1] + earth[2] * earth[2])

        val cosPhase = ((rHelio * rHelio + delta * delta - rEarth * rEarth) / (2.0 * rHelio * delta)).coerceIn(-1.0, 1.0)
        val phaseDeg = acos(cosPhase) * Astronomy.RAD
        val mag = el.hMag + 5.0 * log10(rHelio * delta) + 0.026 * phaseDeg + 4e-9 * phaseDeg.pow(4)
        val lonJ2000 = Astronomy.normalizeDeg(atan2(gy, gx) * Astronomy.RAD)
        val lat = atan2(gz, hypot(gx, gy)) * Astronomy.RAD
        val eq = eclipticToEquatorialOfDate(lonJ2000, lat, millis)
        return PlanetInfo(
            id = el.id, koName = el.koName, enName = el.enName, symbol = el.symbol,
            raDeg = eq.raDeg, decDeg = eq.decDeg,
            distanceAu = delta, heliocentricAu = rHelio,
            magnitude = mag, phaseAngleDeg = phaseDeg
        )
    }

    fun planets(millis: Long): List<PlanetInfo> = ELEMENTS.mapNotNull { planet(it.id, millis) }

    fun planetDescription(id: String): String = PLANET_DESCRIPTIONS[id] ?: ""
}
