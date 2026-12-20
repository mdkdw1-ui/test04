package com.dsa.test04

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CatalogSearchTest {

    @Before
    fun setUp() {
        val star = CatalogStar(91262, 279.2347, 38.7837, 0.03, "베가", "Vega", "Lyr")
        val con1 = CatalogConstellation(
            "Ori", "오리온자리", "Orion", "Orion", "사냥꾼 오리온",
            83.0, 0.0, listOf(listOf(Pair(78.6, -8.2), Pair(88.8, 7.4)))
        )
        val con2 = CatalogConstellation(
            "Lyr", "거문고자리", "Lyra", "Lyre", "오르페우스의 거문고",
            282.0, 36.5, listOf(listOf(Pair(279.2, 38.8), Pair(281.2, 37.6)))
        )
        val m31 = CatalogMessier("M31", 10.6751, 41.2667, 3.4, "s", "안드로메다은하", "Andromeda", "NGC 224", "190x60")
        val m42 = CatalogMessier("M42", 83.85, -5.45, 4.0, "sfr", "오리온 대성운", "Orion Nebula", "NGC 1976", "66x60")
        val polaris = CatalogStar(11767, 37.9545, 89.2641, 1.97, "폴라리스", "Polaris", "UMi")
        CelestialData.setForTest(listOf(star, polaris), listOf(con1, con2), listOf(m31, m42))
    }

    @Test fun searchKoreanConstellation() {
        val results = CatalogSearch.search("오리")
        assertTrue(results.isNotEmpty())
        assertTrue(results.any { it.obj.kind == SkyKind.CONSTELLATION && it.obj.id == "Ori" })
        assertTrue(results.any { it.obj.kind == SkyKind.MESSIER && it.obj.id == "M42" })
    }

    @Test fun searchStarByKoreanName() {
        val results = CatalogSearch.search("베가")
        assertNotNull(results.firstOrNull { it.obj.kind == SkyKind.STAR && it.obj.id == "91262" })
    }

    @Test fun searchStarByEnglishName() {
        val results = CatalogSearch.search("vega")
        assertNotNull(results.firstOrNull { it.obj.kind == SkyKind.STAR && it.obj.id == "91262" })
    }

    @Test fun searchMessierWithSpaceIsNormalized() {
        val results = CatalogSearch.search("m 31")
        assertNotNull(results.firstOrNull { it.obj.kind == SkyKind.MESSIER && it.obj.id == "M31" })
    }

    @Test fun searchPlanetKoreanAndEnglish() {
        assertNotNull(CatalogSearch.search("목성").firstOrNull { it.obj.kind == SkyKind.PLANET && it.obj.id == "jup" })
        assertNotNull(CatalogSearch.search("jupiter").firstOrNull { it.obj.kind == SkyKind.PLANET && it.obj.id == "jup" })
    }

    @Test fun searchMoonAndSun() {
        assertNotNull(CatalogSearch.search("달").firstOrNull { it.obj.kind == SkyKind.MOON })
        assertNotNull(CatalogSearch.search("태양").firstOrNull { it.obj.kind == SkyKind.SUN })
    }

    @Test fun searchConstellationByAbbreviation() {
        val results = CatalogSearch.search("lyr")
        assertNotNull(results.firstOrNull { it.obj.kind == SkyKind.CONSTELLATION && it.obj.id == "Lyr" })
    }

    @Test fun searchNoMatchReturnsEmpty() {
        assertTrue(CatalogSearch.search("존재하지않는천체xyz").isEmpty())
    }

    @Test fun searchBlankReturnsDefaultList() {
        val results = CatalogSearch.search("")
        assertTrue(results.isNotEmpty())
        assertTrue(results.size <= 40)
    }

    @Test fun searchRespectsLimit() {
        val results = CatalogSearch.search("", 3)
        assertTrue(results.size <= 3)
        assertNotNull(results.firstOrNull { it.obj.kind == SkyKind.MOON })
    }

    @Test fun labelsContainDisplayNames() {
        val results = CatalogSearch.search("안드로메다")
        val m31 = results.firstOrNull { it.obj.id == "M31" }
        assertNotNull(m31)
        assertTrue(m31!!.label.contains("M31"))
        assertTrue(m31.label.contains("안드로메다은하"))
    }

    @Test fun searchPolarisByKoreanAlias() {
        val results = CatalogSearch.search("북극성")
        val hit = results.firstOrNull { it.obj.kind == SkyKind.STAR && it.obj.id == "11767" }
        assertNotNull(hit)
        assertTrue(hit!!.obj.primaryName == "북극성")
        // 고정 항목과 일반 항성 항목이 중복되지 않는다
        assertTrue(results.count { it.obj.id == "11767" } == 1)
    }

    @Test fun polarisPinnedInDefaultListAndAliasLookup() {
        assertTrue(CatalogSearch.search("").first().obj.id == "11767")
        assertNotNull(CelestialData.star("북극성"))
        assertNotNull(CelestialData.polaris())
    }
}
