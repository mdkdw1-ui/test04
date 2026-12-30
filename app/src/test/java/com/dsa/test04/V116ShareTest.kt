package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.TimeZone

/**
 * v1.16: 천체 상세 시트 공유(ObjectShare) + 상세 시트 공유 버튼 배선 + 버전.
 */
class V116ShareTest {

    private val kst = TimeZone.getTimeZone("Asia/Seoul")
    private val time = 1797778800000L // 2026-12-21 00:00 KST (월)

    @Before
    fun setUp() {
        val betelgeuse = CatalogStar(27989, 88.7929, 7.4071, 0.5, "베텔게우스", "Betelgeuse", "Ori")
        val ori = CatalogConstellation(
            "Ori", "오리온자리", "Orion", "Orion", "사냥꾼 오리온",
            83.0, 0.0,
            listOf(listOf(Pair(78.63, -8.2), Pair(88.79, 7.41)))
        )
        CelestialData.setForTest(listOf(betelgeuse), listOf(ori), emptyList())
    }

    @Test
    fun formatKeepsTitleMetaBodyAndAddsFooter() {
        val detail = ObjectDetail(
            title = "★ 베텔게우스",
            meta = "항성 · 0.5등급 · 오리온자리\n위치 확인 중",
            body = "오리온의 어깨에 있는 적색초거성입니다."
        )
        val text = ObjectShare.format(detail, time, kst)
        assertEquals(
            "★ 베텔게우스\n" +
                "항성 · 0.5등급 · 오리온자리\n" +
                "위치 확인 중\n\n" +
                "오리온의 어깨에 있는 적색초거성입니다.\n\n" +
                "— 12월 21일 (월) 00:00 · 별자리 카메라",
            text
        )
    }

    @Test
    fun formatTrimsWhitespaceAndSkipsEmptySections() {
        val onlyTitle = ObjectShare.format(ObjectDetail("  ☀ 태양  ", "  ", "\n"), time, kst)
        assertEquals("☀ 태양\n\n— 12월 21일 (월) 00:00 · 별자리 카메라", onlyTitle)

        val noBody = ObjectShare.format(ObjectDetail("달", "보름달 · 밝기 100%", "  "), time, kst)
        assertEquals("달\n보름달 · 밝기 100%\n\n— 12월 21일 (월) 00:00 · 별자리 카메라", noBody)
    }

    @Test
    fun footerFollowsGivenTimezone() {
        val utc = ObjectShare.format(ObjectDetail("별", "", ""), time, TimeZone.getTimeZone("UTC"))
        assertTrue(utc.endsWith("— 12월 20일 (일) 15:00 · 별자리 카메라"))
    }

    @Test
    fun detailBuilderOutputIsShareableForStarAndConstellation() {
        val star = SkyObject(SkyKind.STAR, "27989", "베텔게우스")
        val d = DetailBuilder.build(star, time, 37.58, 126.92, hasLocation = false, tz = kst)
        val shared = ObjectShare.format(d, time, kst)
        assertTrue(shared.startsWith("★ 베텔게우스"))
        assertTrue(shared.contains("항성 · 0.5등급 · 오리온자리"))
        assertTrue(shared.contains("위치 확인 중"))
        assertTrue(shared.contains("별자리 카메라"))

        val con = SkyObject(SkyKind.CONSTELLATION, "Ori", "오리온자리")
        val dc = DetailBuilder.build(con, time, 37.58, 126.92, hasLocation = false, tz = kst)
        val sharedCon = ObjectShare.format(dc, time, kst)
        assertTrue(sharedCon.startsWith("✦ 오리온자리"))
        assertTrue(sharedCon.contains("별자리 · Orion"))
    }

    @Test
    fun versionIs116AndShareButtonWired() {
        val gradle = source("build.gradle.kts")
        assertTrue("app/build.gradle.kts 를 찾지 못했습니다", gradle.isNotEmpty())
        assertTrue(gradle.contains("versionCode = 116"))
        assertTrue(gradle.contains("versionName = \"1.16\""))

        val layout = source("src/main/res/layout/activity_main.xml")
        assertTrue(layout.contains("android:id=\"@+id/detailShareBtn\""))
        assertTrue(layout.contains("android:text=\"📤 공유\""))

        val activity = source("src/main/java/com/dsa/test04/MainActivity.kt")
        for (token in listOf(
            "R.id.detailShareBtn",
            "shareDetail()",
            "detailData = d",
            "ObjectShare.format(d, overlay.simTimeMs)",
            "Intent.ACTION_SEND",
            "Intent.EXTRA_TEXT",
            "R.id.detailShareBtn, R.id.detailClearBtn"
        )) {
            assertTrue("MainActivity.kt 에 '$token' 배선이 필요합니다", activity.contains(token))
        }
    }

    private fun source(relative: String): String {
        val dir = moduleDir() ?: return ""
        val file = File(dir, relative)
        return if (file.exists()) file.readText() else ""
    }

    private fun moduleDir(): File? {
        var current: File? = File(".").absoluteFile
        var guard = 0
        while (current != null && guard < 8) {
            if (File(current, "src/main/AndroidManifest.xml").exists()) return current
            val nested = File(current, "app/src/main/AndroidManifest.xml")
            if (nested.exists()) return File(current, "app")
            current = current.parentFile
            guard++
        }
        return null
    }
}
