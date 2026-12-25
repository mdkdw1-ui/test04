package com.dsa.test04

import android.content.Context
import java.util.Locale
import kotlin.math.roundToInt

data class CatalogStar(
    val hip: Int,
    val raDeg: Double,
    val decDeg: Double,
    val mag: Double,
    val koName: String,
    val enName: String,
    val constellationId: String
) {
    val displayName: String get() = koName.ifBlank { enName }
    val hasName: Boolean get() = koName.isNotBlank() || enName.isNotBlank()
}

data class CatalogConstellation(
    val id: String,
    val koreanName: String,
    val latinName: String,
    val englishName: String,
    val meaning: String,
    val centerRaDeg: Double,
    val centerDecDeg: Double,
    val polylines: List<List<Pair<Double, Double>>>
) {
    val lineCount: Int get() = polylines.sumOf { (it.size - 1).coerceAtLeast(0) }
    val vertexCount: Int get() = polylines.sumOf { it.size }
}

data class CatalogMessier(
    val id: String,
    val raDeg: Double,
    val decDeg: Double,
    val mag: Double,
    val typeCode: String,
    val koreanName: String,
    val englishName: String,
    val designation: String,
    val sizeArcmin: String
) {
    val typeKorean: String get() = messierTypeKorean(typeCode)
}

fun messierTypeKorean(code: String): String = when (code) {
    "snr" -> "초신성 잔해"
    "gc" -> "구상성단"
    "oc" -> "산개성단"
    "sfr" -> "발광성운"
    "pos" -> "이중성"
    "pn" -> "행성상성운"
    "s" -> "나선은하"
    "e" -> "타원은하"
    "i" -> "불규칙은하"
    "rn" -> "반사성운"
    "a" -> "별무리"
    else -> "천체"
}

/** TSV 카탈로그 파서(순수 함수, 단위 테스트 대상). */
object CatalogParser {

    fun parseStars(lines: List<String>): List<CatalogStar> {
        val out = ArrayList<CatalogStar>(lines.size)
        for (line in lines) {
            if (line.isBlank() || line.startsWith("#")) continue
            val p = line.split('\t')
            if (p.size < 7) continue
            val hip = p[0].toIntOrNull() ?: continue
            val ra = p[1].toDoubleOrNull() ?: continue
            val dec = p[2].toDoubleOrNull() ?: continue
            val mag = p[3].toDoubleOrNull() ?: continue
            if (ra.isNaN() || dec.isNaN() || mag.isNaN()) continue
            out.add(CatalogStar(hip, ra, dec, mag, p[4], p[5], p[6]))
        }
        return out
    }

    fun parseConstellations(lines: List<String>): List<CatalogConstellation> {
        val out = ArrayList<CatalogConstellation>(lines.size)
        for (line in lines) {
            if (line.isBlank() || line.startsWith("#")) continue
            val p = line.split('\t')
            if (p.size < 8) continue
            val cr = p[5].toDoubleOrNull() ?: continue
            val cd = p[6].toDoubleOrNull() ?: continue
            val polys = ArrayList<List<Pair<Double, Double>>>()
            for (polyEnc in p[7].split('|')) {
                if (polyEnc.isBlank()) continue
                val pts = ArrayList<Pair<Double, Double>>()
                for (ptEnc in polyEnc.split(';')) {
                    val xy = ptEnc.split(',')
                    if (xy.size != 2) continue
                    val ra = xy[0].toDoubleOrNull() ?: continue
                    val dec = xy[1].toDoubleOrNull() ?: continue
                    pts.add(Pair(ra, dec))
                }
                if (pts.size >= 2) polys.add(pts)
            }
            out.add(CatalogConstellation(p[0], p[1], p[2], p[3], p[4], cr, cd, polys))
        }
        return out
    }

    fun parseMessier(lines: List<String>): List<CatalogMessier> {
        val out = ArrayList<CatalogMessier>(lines.size)
        for (line in lines) {
            if (line.isBlank() || line.startsWith("#")) continue
            val p = line.split('\t')
            if (p.size < 9) continue
            val ra = p[1].toDoubleOrNull() ?: continue
            val dec = p[2].toDoubleOrNull() ?: continue
            val mag = p[3].toDoubleOrNull() ?: 99.0
            out.add(CatalogMessier(p[0], ra, dec, mag, p[4], p[5], p[6], p[7], p[8]))
        }
        return out
    }
}

/** 앱 내장 천체 카탈로그(자산 catalog 폴더의 TSV). 처음 사용할 때 한 번만 로드한다. */
object CelestialData {

    /** 북극성(폴라리스) HIP 번호. 찾아가기 전용 진입점이 이 별을 목표로 삼는다. */
    const val POLARIS_HIP = 11767

    private const val DIR = "catalog"

    @Volatile private var loaded = false

    /** 마지막 로드 실패 사유. 성공하면 null. 오버레이·설정 화면의 오류 안내에 쓴다. */
    @Volatile var loadError: String? = null
        private set

    var stars: List<CatalogStar> = emptyList()
        private set
    var constellations: List<CatalogConstellation> = emptyList()
        private set
    var messier: List<CatalogMessier> = emptyList()
        private set

    private var starByName: Map<String, CatalogStar> = emptyMap()
    private var starByHip: Map<Int, CatalogStar> = emptyMap()
    private var constellationById: Map<String, CatalogConstellation> = emptyMap()

    fun load(context: Context): Boolean {
        if (loaded) return true
        synchronized(this) {
            if (loaded) return true
            return try {
                val assets = context.applicationContext.assets
                val starLines = assets.open("$DIR/stars.tsv").bufferedReader().use { it.readLines() }
                val conLines = assets.open("$DIR/constellations.tsv").bufferedReader().use { it.readLines() }
                val messierLines = assets.open("$DIR/messier.tsv").bufferedReader().use { it.readLines() }
                stars = CatalogParser.parseStars(starLines)
                constellations = CatalogParser.parseConstellations(conLines)
                messier = CatalogParser.parseMessier(messierLines)
                starByHip = stars.associateBy { it.hip }
                val names = HashMap<String, CatalogStar>()
                for (s in stars) {
                    if (s.koName.isNotBlank()) names[s.koName.lowercase()] = s
                    if (s.enName.isNotBlank()) names[s.enName.lowercase()] = s
                }
                starByHip[POLARIS_HIP]?.let { names["북극성"] = it }
                starByName = names
                constellationById = constellations.associateBy { it.id }
                loaded = stars.isNotEmpty() && constellations.isNotEmpty()
                loadError = if (loaded) null else "내장 카탈로그가 비어 있습니다"
                loaded
            } catch (e: Exception) {
                loaded = false
                loadError = e.message?.takeIf { it.isNotBlank() } ?: (e.javaClass.simpleName ?: "알 수 없는 오류")
                false
            }
        }
    }

    /** 실패한 카탈로그 로드를 다시 시도한다(설정 화면의 '카탈로그 다시 불러오기'). */
    fun reload(context: Context): Boolean {
        synchronized(this) {
            loaded = false
            loadError = null
        }
        return load(context)
    }

    fun isLoaded(): Boolean = loaded

    fun constellation(id: String): CatalogConstellation? = constellationById[id]

    fun constellationByName(name: String): CatalogConstellation? =
        constellations.firstOrNull { it.id == name || it.koreanName == name || it.englishName == name || it.latinName == name }

    fun star(name: String): CatalogStar? = starByName[name.lowercase()]

    fun starById(hip: String): CatalogStar? = hip.toIntOrNull()?.let { starByHip[it] }

    fun polaris(): CatalogStar? = starByHip[POLARIS_HIP]

    /** 북극성 찾아가기 목표 객체. 카탈로그 로드 전에도 좌표 조회는 starById를 거치므로 로드 후에만 유효하다. */
    fun polarisObject(): SkyObject = SkyObject(SkyKind.STAR, POLARIS_HIP.toString(), "북극성", "Polaris")

    fun starsOf(constellationId: String): List<CatalogStar> = stars.filter { it.constellationId == constellationId }

    fun messierById(id: String): CatalogMessier? = messier.firstOrNull { it.id.equals(id, ignoreCase = true) }

    /** 테스트용 직접 주입. */
    fun setForTest(
        starsIn: List<CatalogStar>,
        conIn: List<CatalogConstellation>,
        messierIn: List<CatalogMessier>
    ) {
        stars = starsIn
        constellations = conIn
        messier = messierIn
        starByHip = starsIn.associateBy { it.hip }
        starByName = buildMap {
            for (s in starsIn) {
                if (s.koName.isNotBlank()) put(s.koName.lowercase(), s)
                if (s.enName.isNotBlank()) put(s.enName.lowercase(), s)
            }
            starByHip[POLARIS_HIP]?.let { put("북극성", it) }
        }
        constellationById = conIn.associateBy { it.id }
        loaded = true
    }

    // ---------- 풍부한 신화/설명 ----------
    private val MYTHS: Map<String, String> = mapOf(
        "Ori" to "오리온은 그리스 신화의 거인 사냥꾼이다. 그는 사냥의 여신 아르테미스와 함께 사냥을 즐겼으나, 아르테미스가 보낸 전갈에게 물려 죽었다고 전해진다. 제우스는 오리온과 전갈을 함께 밤하늘에 올려 별자리로 만들었다. 오리온자리는 겨울철 밤하늘에서 가장 눈에 띄는 별자리 중 하나다.",
        "UMa" to "큰곰자리는 제우스가 사랑한 님프 칼리스토가 헤라의 질투로 곰으로 변한 뒤 하늘로 올라간 모습이라는 이야기가 있다. 칼리스토의 아들 아르카스가 사냥 중에 어머니를 죽이려 하자 제우스가 둘을 별자리로 만들었다는 전설도 있다. 국자 모양의 일곱 별은 북두칠성으로 불린다.",
        "UMi" to "작은곰자리는 칼리스토의 아들 아르카스가 변한 모습이라고도 하고, 크레타의 왕녀 이다가 제우스를 숨겨 키운 보답으로 하늘에 올라갔다는 이야기도 있다. 꼬리 끝의 북극성은 오랫동안 항해자들의 길잡이 역할을 했다.",
        "Cas" to "카시오페이아는 에티오피아의 왕 케페우스의 아내이자 안드로메다의 어머니였다. 그녀는 자신과 딸이 바다의 님프들보다 아름답다고 자랑했고, 이에 분노한 포세이돈이 괴물을 보내 왕국을 위협했다. 카시오페이아는 하늘에 올려져 북쪽 밤하늘에서 'W'자 모양으로 보인다.",
        "Cyg" to "백조자리는 여러 신화와 연결된다. 제우스가 백조로 변신해 레다에게 접근했다는 이야기, 혹은 음악가 오르페우스가 죽어 백조가 되어 하늘에 올라갔다는 이야기가 전해진다. 여름철 은하수 사이에서 십자가 모양으로 빛난다.",
        "Lyr" to "거문고자리는 천재 음악가 오르페우스의 악기에서 유래했다. 오르페우스는 아내 에우리디케를 잃고 슬퍼하며 지하 세계까지 내려갔으나, 뒤돌아보지 말라는 조건을 어겨 아내를 다시 잃었다. 제우스는 그의 거문고를 하늘에 올려 별자리로 삼았다. 직녀성으로 알려진 베가는 여름철 대삼각형의 한 꼭짓점이다.",
        "Aql" to "독수리자리는 제우스의 상징인 독수리에서 비롯되었다. 이 독수리는 제우스의 번개를 옮기거나, 프로메테우스의 간을 쪼아 먹는 역할을 했다는 이야기가 있다. 견우성으로 불리는 알타이르는 여름철 밤하늘에서 밝게 빛난다.",
        "Sco" to "전갈자리는 사냥꾼 오리온을 물어 죽인 전갈이다. 제우스는 오리온과 전갈을 각각 하늘 반대편에 두어 둘이 다시 만나지 못하게 했다. 심장 부근의 안타레스는 붉은빛으로 유명하다.",
        "Leo" to "사자자리는 헤라클레스가 열두 번째 과업으로 퇴치한 네메아의 사자에서 유래했다. 이 사자는 화살도 칼도 통하지 않는 단단한 가죽을 지녔다고 한다. 레굴루스는 '작은 왕'이라는 뜻으로, 사자자리의 심장에 해당한다.",
        "Vir" to "처녀자리는 정의와 순결의 여신 아스트라이아, 또는 농업의 여신 데메테르와 연관된다. 아스트라이아는 인간의 타락에 실망해 하늘로 올라가 처녀자리가 되었다고 한다. 밝은 별 스피카는 '이삭'이라는 뜻이다.",
        "Gem" to "쌍둥이자리는 제우스와 레다 사이에서 태어난 카스토르와 폴룩스 형제를 나타낸다. 한쪽이 죽자 다른 쪽도 함께 죽기를 바랐고, 제우스는 둘을 하늘에 올려 번갈아 불멸을 누리게 했다. 카스토르와 폴룩스는 항해자들의 수호신으로 여겨졌다.",
        "Tau" to "황소자리는 제우스가 페니키아 공주 에우로파를 납치하기 위해 황소로 변신했다는 이야기와 연결된다. 또는 크레타의 괴물 미노타우로스의 아버지가 된 황소이기도 하다. 알데바란은 황소의 붉은 눈으로 불린다.",
        "Per" to "페르세우스는 메두사를 퇴치한 영웅이다. 그는 하늘의 신들의 도움으로 메두사의 목을 베었고, 이때 흘린 피에서 페가수스가 태어났다. 페르세우스자리의 알골은 '악마의 별'이라는 별칭이 있다.",
        "And" to "안드로메다는 카시오페이아의 딸로, 어머니의 자만 때문에 바다 괴물에게 제물로 바쳐질 위기에 처했다. 페르세우스가 그녀를 구출하고 아내로 삼았다. 안드로메다자리는 페가수스자리와 이어져 있다.",
        "Peg" to "페가수스는 페르세우스가 메두사를 베었을 때 태어난 날개 달린 말이다. 벨레로폰이 페가수스를 타고 키마이라를 물리쳤다는 이야기가 있다. 페가수스자리의 사각형은 가을철 밤하늘의 뚜렷한 표지다."
    )

    private val MESSIER_NOTES: Map<String, String> = mapOf(
        "M1" to "1054년 초신성 폭발의 잔해. 황소자리의 게성운으로, 작은 망원경으로 타원형 빛무리가 보입니다.",
        "M13" to "허큘리스자리의 구상성단. 어두운 하늘에서 쌍안경으로 흐릿한 공처럼 보입니다.",
        "M31" to "안드로메다은하. 약 250만 광년 떨어진 우리은하의 이웃 은하로, 맑은 밤 맨눈으로도 흐릿한 빛점이 보입니다.",
        "M33" to "삼각형자리은하. 안드로메다은하의 위성급 은하로, 어두워 맑은 하늘과 쌍안경이 필요합니다.",
        "M42" to "오리온 대성운. 오리온자리 세 별 아래에 보이는 밝은 발광성운으로, 맨눈으로도 뿌옇게 보입니다.",
        "M44" to "게자리의 프레세페성단(벌집성단). 맨눈으로 흐릿한 별무리로 보입니다.",
        "M45" to "플레이아데스성단(좀생이별). 황소자리의 밝은 산개성단으로 맨눈으로 6~7개의 별이 보입니다.",
        "M51" to "사냥개자리의 소용돌이은하. 작은 망원경으로 나선팔의 흔적을 볼 수 있습니다.",
        "M57" to "거문고자리의 고리성운. 작은 망원경으로 도넛 모양의 행성상성운이 보입니다.",
        "M81" to "큰곰자리의 보데은하. M82와 함께 쌍으로 관측되는 밝은 나선은하입니다.",
        "M82" to "큰곰자리의 시가은하. 옆에서 본 불규칙한 모양의 은하입니다.",
        "M87" to "처녀자리 A 은하. 거대 타원은하로, 인류 최초로 블랙홀 그림자가 촬영된 은하입니다.",
        "M104" to "처녀자리의 솜브레로은하. 옆에서 본 나선은하로 어두운 먼지띠가 특징입니다."
    )

    fun constellationDescription(c: CatalogConstellation): String {
        val myth = MYTHS[c.id]
        if (myth != null) return myth
        val meaning = c.meaning.ifBlank { "오래된 별자리" }
        return "${c.koreanName}은(는) ${meaning}. 라틴어 이름은 ${c.latinName}, 영어로는 ${c.englishName}입니다. " +
            "선 ${c.lineCount}개로 이어진 별자리로, 찾아가기 버튼을 누르면 현재 하늘에서의 방향을 안내합니다."
    }

    fun messierDescription(m: CatalogMessier): String {
        val note = MESSIER_NOTES[m.id]
        val base = buildString {
            append(m.id).append(" ").append(m.koreanName)
            if (m.englishName.isNotBlank()) append(" (").append(m.englishName).append(")")
            append(" · ").append(m.typeKorean)
            if (m.mag < 90.0) append(" · ").append(m.mag).append("등급")
            if (m.sizeArcmin.isNotBlank()) append(" · 크기 ").append(m.sizeArcmin).append("′")
            if (m.designation.isNotBlank()) append(" · ").append(m.designation)
        }
        return if (note != null) "$base\n\n$note" else base
    }

    /** 별 상세 설명. */
    fun starDescription(s: CatalogStar): String {
        val con = constellationById[s.constellationId]
        val nameKo = s.koName.ifBlank { s.enName.ifBlank { "HIP ${s.hip}" } }
        val sb = StringBuilder()
        sb.append("별 ").append(nameKo)
        if (s.enName.isNotBlank() && s.enName != s.koName) sb.append(" (").append(s.enName).append(")")
        sb.append(" · ").append(s.mag).append("등급")
        if (con != null) sb.append(" · ").append(con.koreanName)
        sb.append("\n적경 ").append(SkyObservation.formatRa(s.raDeg)).append(" · 적위 ").append(SkyObservation.formatDec(s.decDeg))
        sb.append("\n")
        val note = when {
            s.hip == POLARIS_HIP -> "천구 북극에서 약 0.7° 떨어진 북극성입니다. 북쪽 하늘에서 거의 움직이지 않으며, 고도는 관측지 위도와 거의 같습니다. 작은곰자리 꼬리 끝 별로, 북두칠성 국자 끝 두 별을 이은 선을 약 5배 연장하면 찾을 수 있습니다."
            s.mag < 0.0 -> "밤하늘에서 가장 밝은 별급입니다. 맑은 밤에는 도심에서도 금방 찾을 수 있습니다."
            s.mag < 0.5 -> "1등성에 가까운 아주 밝은 별입니다. 도심에서도 쉽게 눈에 띕니다."
            s.mag < 1.5 -> "1등성. 맑은 밤이면 도심에서도 또렷하게 보입니다."
            s.mag < 2.5 -> "2등성. 맑은 하늘에서 눈으로 찾을 수 있습니다."
            s.mag < 4.0 -> "3등급 별. 달 없는 어두운 밤에 잘 보입니다."
            else -> "4~5등급의 어두운 별. 도심에서는 보기 어려울 수 있습니다."
        }
        sb.append(note)
        return sb.toString()
    }

    fun formatMagnitude(mag: Double): String =
        if (mag < 90.0) String.format(Locale.US, "%.1f등급", mag) else "-"
}
