package com.dsa.test04

data class SearchResult(val obj: SkyObject, val label: String)

/** 카탈로그 검색(순수 함수, 단위 테스트 대상). */
object CatalogSearch {

    fun search(query: String, limit: Int = 40): List<SearchResult> {
        val all = buildIndex()
        val q = query.trim().lowercase().replace(" ", "")
        if (q.isEmpty()) return all.take(limit)
        val prefix = ArrayList<SearchResult>()
        val contains = ArrayList<SearchResult>()
        for (r in all) {
            val hay = (r.obj.primaryName + " " + r.obj.secondaryName + " " + r.obj.id).lowercase().replace(" ", "")
            val alias = aliasFor(r.obj)
            val hayAll = hay + alias
            when {
                hayAll.startsWith(q) -> prefix.add(r)
                hayAll.contains(q) -> contains.add(r)
            }
        }
        return (prefix + contains).take(limit)
    }

    private fun aliasFor(obj: SkyObject): String = when (obj.kind) {
        SkyKind.CONSTELLATION -> CelestialData.constellation(obj.id)?.let {
            (it.koreanName + it.latinName + it.englishName + it.id).lowercase().replace(" ", "")
        } ?: ""
        SkyKind.MESSIER -> CelestialData.messierById(obj.id)?.let {
            (it.id + it.koreanName + it.englishName + it.designation).lowercase().replace(" ", "")
        } ?: ""
        SkyKind.PLANET -> obj.id + obj.primaryName + obj.secondaryName
        SkyKind.STAR -> obj.primaryName + obj.secondaryName +
            if (obj.id == CelestialData.POLARIS_HIP.toString()) "북극성polaris폴라리스" else ""
        else -> obj.primaryName + obj.secondaryName
    }

    private fun buildIndex(): List<SearchResult> {
        val out = ArrayList<SearchResult>(700)
        // 북극성 찾아가기 고정 항목: 검색 첫 화면과 '북극성' 검색 모두에서 바로 안내를 시작할 수 있다.
        out.add(SearchResult(
            CelestialData.polarisObject(),
            "🧭 북극성 찾아가기 — 북쪽 하늘 · 안내 화살표로 방향 안내"
        ))
        out.add(SearchResult(SkyObject(SkyKind.MOON, "moon", "달 (Moon)"), "🌙 달 — 위상 · 오늘 밤 달이 보이는 방향"))
        out.add(SearchResult(SkyObject(SkyKind.SUN, "sun", "태양"), "☀ 태양 — 일출·일몰 방향"))
        for (id in SolarSystem.PLANET_IDS) {
            val p = SolarSystem.planet(id, System.currentTimeMillis()) ?: continue
            out.add(SearchResult(
                SkyObject(SkyKind.PLANET, p.id, p.koName, p.enName),
                "${p.symbol} ${p.koName} (${p.enName}) — 행성"
            ))
        }
        for (c in CelestialData.constellations) {
            out.add(SearchResult(
                SkyObject(SkyKind.CONSTELLATION, c.id, c.koreanName, c.latinName),
                "✦ ${c.koreanName} — 별자리 · ${c.latinName} (${c.id})"
            ))
        }
        for (s in CelestialData.stars) {
            if (!s.hasName) continue
            if (s.hip == CelestialData.POLARIS_HIP) continue // 위 고정 항목과 중복 방지
            val con = CelestialData.constellation(s.constellationId)?.koreanName ?: ""
            val label = buildString {
                append("★ ").append(s.displayName)
                if (s.enName.isNotBlank() && s.enName != s.koName) append(" (").append(s.enName).append(")")
                append(" — 항성 ").append(s.mag).append("등급")
                if (con.isNotBlank()) append(" · ").append(con)
            }
            out.add(SearchResult(SkyObject(SkyKind.STAR, s.hip.toString(), s.displayName, s.enName), label))
        }
        for (m in CelestialData.messier) {
            out.add(SearchResult(
                SkyObject(SkyKind.MESSIER, m.id, "${m.id} ${m.koreanName}", m.englishName),
                "◈ ${m.id} ${m.koreanName} — ${m.typeKorean} · ${CatalogFormatter.messierMag(m.mag)}"
            ))
        }
        return out
    }
}

object CatalogFormatter {
    fun messierMag(mag: Double): String = if (mag < 90.0) "${mag}등급" else "등급 미상"
}
