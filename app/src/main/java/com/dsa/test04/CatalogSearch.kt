package com.dsa.test04

data class SearchResult(val obj: SkyObject, val label: String)

/** 한글 초성(자음) 검색 지원. 순수 함수. */
object HangulSearch {
    /** 19개 초성 (한글 음절 유니코드의 초성 순서와 같다). */
    private const val CHOSEONG = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
    private const val SYL_FIRST = 0xAC00
    private const val SYL_LAST = 0xD7A3
    private const val SYL_BLOCK = 588 // 21 중성 x 28 종성

    /** 문자열에서 한글 음절의 초성만 뽑고, 나머지 문자(영문·숫자)는 소문자로 남긴다. */
    fun initialConsonants(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (ch in '\uAC00'..'\uD7A3') {
                val idx = (ch.code - SYL_FIRST) / SYL_BLOCK
                if (idx in CHOSEONG.indices) sb.append(CHOSEONG[idx])
            } else if (!ch.isWhitespace()) {
                sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }

    /** 검색어 전체가 초성 자음(ㄱ~ㅎ)으로만 이뤄졌는지. */
    fun isChoseongQuery(query: String): Boolean {
        val q = query.filterNot { it.isWhitespace() }
        if (q.isEmpty()) return false
        return q.all { it in CHOSEONG }
    }

    /** 대상 이름의 초성이 검색어를 포함하는지. */
    fun matchesInitials(query: String, target: String): Boolean {
        val q = query.filterNot { it.isWhitespace() }
        if (q.isEmpty()) return false
        return initialConsonants(target).contains(q)
    }
}

/** 카탈로그 검색(순수 함수, 단위 테스트 대상). */
object CatalogSearch {

    /** 검색 인덱스 캐시. 카탈로그 목록이 바뀌면(테스트 주입 포함) 자동으로 다시 만든다. */
    private class Entry(val result: SearchResult, val hay: String, val initials: String)

    private var cachedEntries: List<Entry>? = null
    private var cachedStars: List<CatalogStar>? = null
    private var cachedConstellations: List<CatalogConstellation>? = null
    private var cachedMessier: List<CatalogMessier>? = null

    private fun norm(s: String): String = s.lowercase().replace(" ", "")

    private fun entries(): List<Entry> {
        val stars = CelestialData.stars
        val cons = CelestialData.constellations
        val mes = CelestialData.messier
        val cached = cachedEntries
        if (cached != null && cachedStars === stars && cachedConstellations === cons && cachedMessier === mes) {
            return cached
        }
        val built = buildIndex().map { r ->
            val hay = norm(
                r.obj.primaryName + " " + r.obj.secondaryName + " " + r.obj.id + " " + aliasFor(r.obj)
            )
            Entry(r, hay, HangulSearch.initialConsonants(hay))
        }
        cachedStars = stars
        cachedConstellations = cons
        cachedMessier = mes
        cachedEntries = built
        return built
    }

    /** "91262", "hip 91262", "HIP91262" 같은 HIP 번호 검색어에서 숫자만 뽑는다. */
    fun parseHipQuery(query: String): String? {
        val q = norm(query).removePrefix("#")
        if (q.isEmpty()) return null
        val digits = if (q.startsWith("hip")) q.removePrefix("hip") else q
        if (digits.isEmpty() || digits.any { !it.isDigit() }) return null
        // 맨 숫자는 3자리 이상일 때만 HIP 번호로 본다("31"은 M31 검색과 헷갈리지 않게).
        if (!q.startsWith("hip") && digits.length < 3) return null
        return digits
    }

    fun search(query: String, limit: Int = 40): List<SearchResult> {
        val idx = entries()
        val q = norm(query)
        if (q.isEmpty()) return idx.take(limit).map { it.result }

        val out = ArrayList<SearchResult>()

        // 1) HIP 번호 검색(이름 없는 별도 찾을 수 있다)
        val hipDigits = parseHipQuery(query)
        if (hipDigits != null) {
            val star = CelestialData.starById(hipDigits)
            if (star != null) {
                val name = star.displayName.ifBlank { "HIP ${star.hip}" }
                val con = CelestialData.constellation(star.constellationId)?.koreanName ?: ""
                val label = buildString {
                    append("★ ").append(name)
                    if (star.enName.isNotBlank() && star.enName != name) append(" (").append(star.enName).append(")")
                    append(" — 항성 ").append(star.mag).append("등급")
                    if (con.isNotBlank()) append(" · ").append(con)
                    append(" · HIP ").append(star.hip)
                }
                out.add(
                    SearchResult(
                        SkyObject(SkyKind.STAR, star.hip.toString(), name, star.enName),
                        label
                    )
                )
            }
        }

        // 2) 초성 검색: "ㅇㄹㅇ" -> 오리온자리, 오리온 대성운 ...
        if (HangulSearch.isChoseongQuery(q)) {
            val prefix = ArrayList<SearchResult>()
            val contains = ArrayList<SearchResult>()
            for (e in idx) {
                when {
                    e.initials.startsWith(q) -> prefix.add(e.result)
                    e.initials.contains(q) -> contains.add(e.result)
                }
            }
            out.addAll(prefix)
            out.addAll(contains)
            return dedupe(out, limit)
        }

        // 3) 이름·영문·약어·별칭 부분 일치(앞부분 일치를 먼저)
        val prefix = ArrayList<SearchResult>()
        val contains = ArrayList<SearchResult>()
        for (e in idx) {
            when {
                e.hay.startsWith(q) -> prefix.add(e.result)
                e.hay.contains(q) -> contains.add(e.result)
            }
        }
        out.addAll(prefix)
        out.addAll(contains)
        return dedupe(out, limit)
    }

    private fun dedupe(all: List<SearchResult>, limit: Int): List<SearchResult> {
        val seen = HashSet<String>()
        val out = ArrayList<SearchResult>(minOf(limit, all.size))
        for (r in all) {
            val key = r.obj.kind.name + ":" + r.obj.id
            if (seen.add(key)) {
                out.add(r)
                if (out.size >= limit) break
            }
        }
        return out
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
