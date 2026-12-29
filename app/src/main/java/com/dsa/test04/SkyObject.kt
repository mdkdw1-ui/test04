package com.dsa.test04
import java.util.Locale

enum class SkyKind { CONSTELLATION, STAR, PLANET, MESSIER, MOON, SUN }

data class SkyObject(
    val kind: SkyKind,
    val id: String,
    val primaryName: String,
    val secondaryName: String = ""
) {
    fun raDec(timeMs: Long): Equatorial? = when (kind) {
        SkyKind.CONSTELLATION -> CelestialData.constellation(id)?.let { Equatorial(it.centerRaDeg, it.centerDecDeg) }
        SkyKind.STAR -> CelestialData.starById(id)?.let { Equatorial(it.raDeg, it.decDeg) }
        SkyKind.PLANET -> SolarSystem.planet(id, timeMs)?.let { Equatorial(it.raDeg, it.decDeg) }
        SkyKind.MESSIER -> CelestialData.messierById(id)?.let { Equatorial(it.raDeg, it.decDeg) }
        SkyKind.MOON -> SolarSystem.moonInfo(timeMs).let { Equatorial(it.raDeg, it.decDeg) }
        SkyKind.SUN -> SolarSystem.sunEquatorial(timeMs)
    }

    fun altAz(timeMs: Long, latDeg: Double, lonDeg: Double): AltAz? {
        val eq = raDec(timeMs) ?: return null
        return Astronomy.altAzOf(eq.raDeg, eq.decDeg, latDeg, lonDeg, timeMs)
    }
}

/** 상세 정보 텍스트(제목/메타/본문). */
data class ObjectDetail(
    val title: String,
    val meta: String,
    val body: String
)

object DetailBuilder {
    fun build(
        obj: SkyObject,
        timeMs: Long,
        latDeg: Double,
        lonDeg: Double,
        hasLocation: Boolean,
        tz: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): ObjectDetail {
        val aa = if (hasLocation) obj.altAz(timeMs, latDeg, lonDeg) else null
        val posText = if (aa != null) {
            if (aa.altitudeDeg > -0.5) "지평선 위 · ${Astronomy.compassName(aa.azimuthDeg)}쪽 고도 ${Astronomy.formatAltitude(aa.altitudeDeg)} (방위 ${String.format(Locale.US, "%.0f°", aa.azimuthDeg)})"
            else "지평선 아래 (고도 ${Astronomy.formatAltitude(aa.altitudeDeg)}) · 지금은 보이지 않음"
        } else "위치 확인 중"
        // v1.15: 위치를 알면 앞으로 24시간의 뜨는 시각·남중·지는 시각을 한 줄 덧붙입니다(태양은 HUD의 일출·일몰로 충분).
        val visLine = if (hasLocation && aa != null && obj.kind != SkyKind.SUN) {
            val info = ObjectVisibility.compute(obj, timeMs, latDeg, lonDeg)
            VisibilityFormat.line(info, tz)
        } else ""
        val posLine = if (visLine.isNotBlank()) posText + "\n" + visLine else posText
        return when (obj.kind) {
            SkyKind.CONSTELLATION -> {
                val c = CelestialData.constellation(obj.id)
                if (c == null) ObjectDetail(obj.primaryName, "", "")
                else {
                    val members = CelestialData.starsOf(c.id)
                    val brightest = members.minByOrNull { it.mag }
                    val meta = buildString {
                        append("별자리 · ").append(c.latinName)
                        append(" · 선 ").append(c.lineCount).append("개")
                        if (brightest != null) append(" · 가장 밝은 별 ").append(brightest.displayName).append(" ").append(brightest.mag).append("등급")
                        append("\n").append(posLine)
                    }
                    ObjectDetail("✦ ${c.koreanName}", meta, CelestialData.constellationDescription(c))
                }
            }
            SkyKind.STAR -> {
                val s = CelestialData.starById(obj.id)
                if (s == null) ObjectDetail(obj.primaryName, posLine, "")
                else {
                    val con = CelestialData.constellation(s.constellationId)
                    val meta = buildString {
                        append("항성 · ").append(s.mag).append("등급")
                        if (con != null) append(" · ").append(con.koreanName)
                        append("\n").append(posLine)
                    }
                    val title = if (s.hip == CelestialData.POLARIS_HIP) "★ 북극성 (Polaris)"
                        else "★ ${s.displayName.ifBlank { "HIP ${s.hip}" }}"
                    ObjectDetail(title, meta, CelestialData.starDescription(s))
                }
            }
            SkyKind.PLANET -> {
                val p = SolarSystem.planet(obj.id, timeMs)
                if (p == null) ObjectDetail(obj.primaryName, posLine, "")
                else {
                    val meta = buildString {
                        append("행성 · 약 ").append(String.format(Locale.US, "%.1f", p.magnitude)).append("등급")
                        append(" · 거리 ").append(String.format(Locale.US, "%.2f", p.distanceAu)).append(" AU")
                        append("\n").append(posLine)
                    }
                    ObjectDetail("${p.symbol} ${p.koName} (${p.enName})", meta, SolarSystem.planetDescription(p.id))
                }
            }
            SkyKind.MESSIER -> {
                val m = CelestialData.messierById(obj.id)
                if (m == null) ObjectDetail(obj.primaryName, posLine, "")
                else {
                    val meta = buildString {
                        append(m.typeKorean)
                        if (m.mag < 90.0) append(" · ").append(m.mag).append("등급")
                        if (m.sizeArcmin.isNotBlank()) append(" · 크기 ").append(m.sizeArcmin).append("′")
                        append("\n").append(posLine)
                    }
                    ObjectDetail("◈ ${m.id} ${m.koreanName}", meta, CelestialData.messierDescription(m))
                }
            }
            SkyKind.MOON -> {
                val mi = SolarSystem.moonInfo(timeMs)
                val meta = buildString {
                    append(mi.phaseName).append(" · 밝기 ").append((mi.illumination * 100).toInt()).append("%")
                    append(" · 나이 ").append(String.format(Locale.US, "%.1f", mi.ageDays)).append("일")
                    append(" · 거리 ").append(String.format(Locale.US, "%,.0f", mi.distanceKm)).append(" km")
                    append("\n").append(posLine)
                }
                val body = if (mi.waxing) "지금은 차오르는 달입니다. 달빛이 밝으면 딥스카이 관측에는 불리하니 밝은 별과 행성을 중심으로 관측하세요."
                else "지금은 기우는 달입니다. 새벽 하늘에서 잘 보입니다."
                ObjectDetail("${SkyObservation.moonPhaseEmoji(mi.illumination, mi.waxing)} 달 (Moon)", meta, body)
            }
            SkyKind.SUN -> {
                val meta = "항성 · 태양\n$posLine"
                ObjectDetail("☀ 태양", meta, "태양은 낮에만 볼 수 있습니다. 카메라를 태양으로 직접 향하면 센서가 손상될 수 있으니 주의하세요.")
            }
        }
    }
}
