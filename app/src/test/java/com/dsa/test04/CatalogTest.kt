package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CatalogTest {

    private fun readAsset(name: String): List<String> {
        val stream = javaClass.classLoader!!.getResourceAsStream(name)
            ?: throw IllegalStateException("테스트 리소스 없음: $name")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readLines() }
    }

    private val stars: List<CatalogStar> by lazy { CatalogParser.parseStars(readAsset("catalog/stars.tsv")) }
    private val constellations: List<CatalogConstellation> by lazy { CatalogParser.parseConstellations(readAsset("catalog/constellations.tsv")) }
    private val messier: List<CatalogMessier> by lazy { CatalogParser.parseMessier(readAsset("catalog/messier.tsv")) }

    @Test fun bundledStarsAreLoaded() {
        assertTrue("stars=${stars.size}", stars.size >= 2500)
        assertTrue(stars.size <= 4000)
    }

    @Test fun allStarsHaveValidCoordinatesAndMagnitude() {
        for (s in stars) {
            assertTrue("ra ${s.hip}", s.raDeg >= 0.0 && s.raDeg < 360.0)
            assertTrue("dec ${s.hip}", s.decDeg >= -90.0 && s.decDeg <= 90.0)
            assertTrue("mag ${s.hip}", s.mag > -2.0 && s.mag <= 6.0)
            assertFalse("nan ${s.hip}", s.raDeg.isNaN() || s.decDeg.isNaN() || s.mag.isNaN())
        }
    }

    @Test fun hipNumbersAreUnique() {
        assertEquals(stars.size, stars.map { it.hip }.toSet().size)
    }

    @Test fun knownBrightStarsPresentWithKoreanNames() {
        val sirius = stars.firstOrNull { it.enName.equals("Sirius", ignoreCase = true) }
        assertNotNull(sirius)
        assertEquals("시리우스", sirius!!.koName)
        assertTrue(sirius.mag < -1.0)
        assertEquals("CMa", sirius.constellationId)
        assertTrue(abs(sirius.raDeg - 101.287) < 0.05)
        assertTrue(abs(sirius.decDeg - (-16.716)) < 0.05)

        val betelgeuse = stars.firstOrNull { it.enName.equals("Betelgeuse", ignoreCase = true) }
        assertNotNull(betelgeuse)
        assertEquals("Ori", betelgeuse!!.constellationId)
        assertEquals("베텔게우스", betelgeuse.koName)

        val vegas = stars.firstOrNull { it.enName.equals("Vega", ignoreCase = true) }
        assertNotNull(vegas)
        assertEquals("베가", vegas!!.koName)
        assertEquals("Lyr", vegas.constellationId)

        val polaris = stars.firstOrNull { it.enName.equals("Polaris", ignoreCase = true) }
        assertNotNull(polaris)
        assertEquals("UMi", polaris!!.constellationId)
        assertTrue(polaris.decDeg > 89.0)
    }

    @Test fun starDisplayNameFallsBackToEnglish() {
        val s = CatalogStar(1, 0.0, 0.0, 3.0, "", "TestStar", "")
        assertEquals("TestStar", s.displayName)
        assertTrue(s.hasName)
        assertFalse(CatalogStar(2, 0.0, 0.0, 3.5, "", "", "").hasName)
    }

    @Test fun bundledConstellationsCoverAll88() {
        assertEquals(88, constellations.size)
        assertEquals(88, constellations.map { it.id }.toSet().size)
        assertTrue(constellations.any { it.id == "Ori" && it.koreanName == "오리온자리" })
        assertTrue(constellations.any { it.id == "And" && it.koreanName == "안드로메다자리" })
        assertTrue(constellations.any { it.id == "Cas" && it.koreanName == "카시오페이아자리" })
        assertTrue(constellations.any { it.id == "Sco" && it.koreanName == "전갈자리" })
        assertTrue(constellations.any { it.id == "UMa" && it.koreanName == "큰곰자리" })
        assertTrue(constellations.any { it.id == "Ser" && it.koreanName == "뱀자리" })
    }

    @Test fun everyConstellationHasLinesAndKoreanMeaning() {
        for (c in constellations) {
            assertTrue("lines ${c.id}", c.polylines.isNotEmpty())
            assertTrue("segments ${c.id}", c.lineCount >= 1)
            assertTrue("ko ${c.id}", c.koreanName.isNotBlank() && c.koreanName.endsWith("자리"))
            assertTrue("meaning ${c.id}", c.meaning.isNotBlank())
            assertTrue("centerRa ${c.id}", c.centerRaDeg >= 0.0 && c.centerRaDeg < 360.0)
            assertTrue("centerDec ${c.id}", c.centerDecDeg in -90.0..90.0)
            var vertices = 0
            for (poly in c.polylines) {
                assertTrue("poly size ${c.id}", poly.size >= 2)
                for ((ra, dec) in poly) {
                    assertTrue("vertex ra ${c.id}", ra >= 0.0 && ra < 360.0)
                    assertTrue("vertex dec ${c.id}", dec in -90.0..90.0)
                    vertices++
                }
            }
            assertEquals(vertices, c.vertexCount)
        }
    }

    @Test fun constellationVertexCountIsSubstantial() {
        val total = constellations.sumOf { it.vertexCount }
        assertTrue("total vertices $total", total > 600)
    }

    @Test fun messierCatalogHas110Objects() {
        assertEquals(110, messier.size)
        assertEquals(110, messier.map { it.id }.toSet().size)
        for (i in 1..110) {
            assertNotNull("M$i", messier.firstOrNull { it.id == "M$i" })
        }
    }

    @Test fun messierObjectsHaveValidData() {
        for (m in messier) {
            assertTrue("ra ${m.id}", m.raDeg >= 0.0 && m.raDeg < 360.0)
            assertTrue("dec ${m.id}", m.decDeg in -90.0..90.0)
            assertTrue("mag ${m.id}", m.mag > -2.0 && m.mag <= 15.0)
            assertTrue("ko ${m.id}", m.koreanName.isNotBlank())
            assertTrue("type ${m.id}", m.typeKorean.isNotBlank() && m.typeKorean != "천체" || m.typeCode.isBlank())
        }
    }

    @Test fun famousMessierObjectsAreCorrect() {
        val m1 = messier.first { it.id == "M1" }
        assertEquals("snr", m1.typeCode)
        assertEquals("초신성 잔해", m1.typeKorean)
        assertEquals("게성운", m1.koreanName)
        val m31 = messier.first { it.id == "M31" }
        assertEquals("안드로메다은하", m31.koreanName)
        assertEquals("나선은하", m31.typeKorean)
        assertTrue(abs(m31.mag - 3.4) < 0.01)
        assertTrue(abs(m31.raDeg - 10.675) < 0.01)
        assertTrue(abs(m31.decDeg - 41.267) < 0.01)
        val m42 = messier.first { it.id == "M42" }
        assertEquals("오리온 대성운", m42.koreanName)
        assertEquals("발광성운", m42.typeKorean)
        val m45 = messier.first { it.id == "M45" }
        assertEquals("플레이아데스성단", m45.koreanName)
    }

    @Test fun messierTypeKoreanMapping() {
        assertEquals("구상성단", messierTypeKorean("gc"))
        assertEquals("산개성단", messierTypeKorean("oc"))
        assertEquals("행성상성운", messierTypeKorean("pn"))
        assertEquals("초신성 잔해", messierTypeKorean("snr"))
        assertEquals("나선은하", messierTypeKorean("s"))
        assertEquals("타원은하", messierTypeKorean("e"))
        assertEquals("불규칙은하", messierTypeKorean("i"))
        assertEquals("반사성운", messierTypeKorean("rn"))
        assertEquals("이중성", messierTypeKorean("pos"))
    }

    @Test fun noReplacementCharactersInCatalogNames() {
        for (c in constellations) {
            assertFalse(c.koreanName.contains('\uFFFD'))
            assertFalse(c.meaning.contains('\uFFFD'))
        }
        for (s in stars) assertFalse(s.koName.contains('\uFFFD'))
        for (m in messier) assertFalse(m.koreanName.contains('\uFFFD'))
    }

    @Test fun parserSkipsMalformedLines() {
        val parsed = CatalogParser.parseStars(
            listOf(
                "# comment",
                "",
                "too\tshort",
                "abc\t1\t2\t3\t\t\t",
                "1\t10.5\t20.5\t3.2\t별\tStar\tOri",
                "2\tNaN\t0\t1\t\t\t",
                "3\t370\t100\t9\t\t\t"
            )
        )
        assertEquals(2, parsed.size)
        assertEquals(1, parsed[0].hip)
        assertEquals(370.0, parsed[1].raDeg, 1e-6)
    }

    @Test fun parseConstellationsSkipsBadGeometry() {
        val parsed = CatalogParser.parseConstellations(
            listOf(
                "And\t안드로메다자리\tAndromeda\tAndromeda\t공주\t10.0\t40.0\t10.0,40.0;11.0,41.0|bad",
                "bad\tline"
            )
        )
        assertEquals(1, parsed.size)
        assertEquals(1, parsed[0].polylines.size)
        assertEquals(2, parsed[0].polylines[0].size)
    }

    @Test fun parseMessierDefaultsBadMagnitude() {
        val parsed = CatalogParser.parseMessier(
            listOf("M1\t10.0\t20.0\tbad\tsnr\t게성운\tCrab\tNGC 1\t6x4")
        )
        assertEquals(1, parsed.size)
        assertEquals(99.0, parsed[0].mag, 1e-6)
    }
}
