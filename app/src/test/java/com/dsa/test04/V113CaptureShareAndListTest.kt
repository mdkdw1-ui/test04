package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v1.13: 별자리 목록 개선(고도 정렬·'지금 보이는 별자리만' 필터·요약)과
 * AR 촬영 사진 공유(저장 결과·FileProvider·공유 문구) 테스트.
 */
class V113CaptureShareAndListTest {

    private fun constellation(id: String, korean: String, ra: Double, dec: Double) =
        CatalogConstellation(id, korean, id, id, "뜻", ra, dec, emptyList())

    private fun item(korean: String, alt: Double?, az: Double? = null) =
        ConstellationListPolicy.Item(constellation(korean, korean, 0.0, 0.0), alt, az)

    // ------------------------------------------------------------ 별자리 목록 정책

    @Test
    fun buildItemsWithoutLocationIsNameOrderedAndUnknown() {
        val list = listOf(
            constellation("Ori", "오리온자리", 83.0, 0.0),
            constellation("Lyr", "거문고자리", 282.0, 36.5),
            constellation("And", "안드로메다자리", 10.7, 41.3)
        )
        val items = ConstellationListPolicy.buildItems(list, 1_700_000_000_000L, 37.5, 127.0, hasLocation = false)
        assertEquals(3, items.size)
        assertTrue(items.all { it.isUnknown() })
        assertEquals(items.map { it.constellation.koreanName }.sorted(), items.map { it.constellation.koreanName })
        assertEquals(0, ConstellationListPolicy.visibleCount(items))
    }

    @Test
    fun buildItemsPutsVisibleFirstByAltitudeThenBelowHorizon() {
        val list = listOf(
            constellation("Ori", "오리온자리", 83.0, 0.0),
            constellation("Lyr", "거문고자리", 282.0, 36.5),
            constellation("And", "안드로메다자리", 10.7, 41.3),
            constellation("Cru", "남십자자리", 187.5, -60.0)
        )
        val now = 1_700_000_000_000L
        val lat = 37.5
        val lon = 127.0
        val items = ConstellationListPolicy.buildItems(list, now, lat, lon, hasLocation = true)
        assertEquals(4, items.size)
        // 모든 항목의 고도가 실제 계산값과 같아야 합니다.
        for (it in items) {
            val aa = Astronomy.altAzOf(it.constellation.centerRaDeg, it.constellation.centerDecDeg, lat, lon, now)
            assertEquals(aa.altitudeDeg, it.altitudeDeg!!, 1e-9)
        }
        // 보이는 것 먼저, 그 다음 아래(고도 내림차순: 0°에 가까운 것이 먼저).
        val visible = items.takeWhile { it.isVisible() }
        val below = items.drop(visible.size)
        assertTrue(visible.all { it.isVisible() })
        assertTrue(below.all { it.isBelowHorizon() })
        assertTrue(visible.zipWithNext().all { (a, b) -> a.altitudeDeg!! >= b.altitudeDeg!! })
        assertTrue(below.zipWithNext().all { (a, b) -> a.altitudeDeg!! >= b.altitudeDeg!! })
        assertEquals(visible.size, ConstellationListPolicy.visibleCount(items))
    }

    @Test
    fun filterKeepsOnlyVisibleWhenAskedAndLocationKnown() {
        val items = listOf(
            item("위", 40.0, 180.0),
            item("아래", -20.0, 90.0),
            item("모름", null)
        )
        assertEquals(3, ConstellationListPolicy.filter(items, visibleOnly = false, hasLocation = true).size)
        val only = ConstellationListPolicy.filter(items, visibleOnly = true, hasLocation = true)
        assertEquals(listOf("위"), only.map { it.constellation.koreanName })
        // 위치를 모르면 필터를 켜도 원래 목록 그대로입니다.
        assertEquals(3, ConstellationListPolicy.filter(items, visibleOnly = true, hasLocation = false).size)
        assertEquals(1, ConstellationListPolicy.visibleCount(items))
        assertTrue(ConstellationListPolicy.visibleFilterEnabled(true))
        assertFalse(ConstellationListPolicy.visibleFilterEnabled(false))
    }

    @Test
    fun labelShowsVisibleBelowHorizonAndUnknownStates() {
        val visible = ConstellationListPolicy.label(item("오리온자리", 34.4, 180.0), hasLocation = true)
        assertTrue(visible.startsWith("오리온자리  —  지금 보임 · 고도 34° · "))
        assertTrue(visible.endsWith("쪽"))
        val below = ConstellationListPolicy.label(item("거문고자리", -12.6, 0.0), hasLocation = true)
        assertTrue(below.startsWith("거문고자리  —  지평선 아래 · 고도 -13° · "))
        val unknown = ConstellationListPolicy.label(item("오리온자리", null), hasLocation = true)
        assertEquals("오리온자리  —  위치 확인 중", unknown)
        val noLocation = ConstellationListPolicy.label(item("오리온자리", 30.0, 90.0), hasLocation = false)
        assertEquals("오리온자리  —  위치 확인 중", noLocation)
    }

    @Test
    fun summaryAndDialogTexts() {
        assertEquals(
            "지금 보이는 별자리 42개 / 전체 88개",
            ConstellationListPolicy.summary(42, 88, hasLocation = true)
        )
        val noLoc = ConstellationListPolicy.summary(0, 88, hasLocation = false)
        assertTrue(noLoc.contains("전체 88개"))
        assertTrue(noLoc.contains("위치"))
        assertEquals("✦ 별자리 목록", ConstellationListPolicy.TITLE)
        assertEquals("지금 보이는 별자리만", ConstellationListPolicy.ONLY_VISIBLE)
        assertTrue(ConstellationListPolicy.EMPTY_VISIBLE.contains("지평선 위"))
    }

    // ------------------------------------------------------------ 촬영 사진 공유

    @Test
    fun savedStateDecidesWhetherShareIsOffered() {
        val ok = CaptureShare.Saved("Pictures/ConstellationCamera/a.png", "content://media/external/images/media/1", "a.png")
        assertTrue(ok.canShare())
        val preQ = CaptureShare.Saved("/storage/emulated/0/Android/data/x/files/Pictures/ConstellationCamera/a.png", "content://com.dsa.test04.fileprovider/capture_pictures/a.png", "a.png")
        assertTrue(preQ.canShare())
        assertFalse(CaptureShare.Saved("path", null, "a.png").canShare())
        assertFalse(CaptureShare.Saved("path", "  ", "a.png").canShare())
    }

    @Test
    fun shareAndSavedTextsCarryWatermarkAndPath() {
        val watermark = "2026-12-27 01:30 · 북동쪽 · 고도 32°"
        assertTrue(CaptureShare.shareText(watermark).contains(watermark))
        assertTrue(CaptureShare.shareText(watermark).contains("별자리 카메라"))
        val saved = CaptureShare.Saved("Pictures/ConstellationCamera/x.png", "content://x/1", "x.png")
        val msg = CaptureShare.savedMessage(saved)
        assertTrue(msg.contains("Pictures/ConstellationCamera/x.png"))
        assertTrue(msg.contains("공유"))
        assertEquals("image/png", CaptureShare.SHARE_MIME)
        assertEquals("AR 화면 저장됨", CaptureShare.DIALOG_TITLE)
        assertTrue(CaptureShare.SHARE_CHOOSER_TITLE.contains("공유"))
    }

    @Test
    fun captureFileNameRule() {
        assertTrue(CaptureShare.isCaptureFileName("ConstellationCam_20261227_013045.png"))
        assertFalse(CaptureShare.isCaptureFileName("ConstellationCam_20261227_013045.jpg"))
        assertFalse(CaptureShare.isCaptureFileName("ConstellationCam_2026127_013045.png"))
        assertFalse(CaptureShare.isCaptureFileName("photo.png"))
    }

    // ------------------------------------------------------------ 버전·배선

    @Test
    fun versionIs113() {
        val gradle = source("build.gradle.kts")
        assertTrue("app/build.gradle.kts 를 찾지 못했습니다", gradle.isNotEmpty())
        assertTrue(gradle.contains("versionCode = 113"))
        assertTrue(gradle.contains("versionName = \"1.13\""))
    }

    @Test
    fun mainActivityWiresListDialogAndShare() {
        val activity = source("src/main/java/com/dsa/test04/MainActivity.kt")
        for (token in listOf(
            "ConstellationListPolicy.buildItems(",
            "ConstellationListPolicy.filter(",
            "ConstellationListPolicy.summary(",
            "ConstellationListPolicy.label(",
            "ConstellationListPolicy.EMPTY_VISIBLE",
            "dialog_constellation_list",
            "CaptureShare.DIALOG_TITLE",
            "CaptureShare.savedMessage(",
            "CaptureShare.shareText(",
            "CaptureShare.SHARE_MIME",
            "showCaptureSavedDialog(",
            "shareCapture(",
            "ClipData.newUri(",
            "Intent.EXTRA_STREAM",
            "Intent.createChooser(",
            "FileProvider.getUriForFile("
        )) {
            assertTrue("MainActivity.kt 에 '$token' 배선이 필요합니다", activity.contains(token))
        }
        val layout = source("src/main/res/layout/dialog_constellation_list.xml")
        for (id in listOf("listSummary", "listVisibleOnly", "listList", "listEmpty")) {
            assertTrue("dialog_constellation_list.xml 에 @+id/$id 가 필요합니다", layout.contains("@+id/$id"))
        }
    }

    @Test
    fun manifestDeclaresFileProviderForSharing() {
        val manifest = source("src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("androidx.core.content.FileProvider"))
        assertTrue(manifest.contains("${'$'}{applicationId}.fileprovider"))
        assertTrue(manifest.contains("android.support.FILE_PROVIDER_PATHS"))
        assertTrue(manifest.contains("@xml/file_paths"))
        assertTrue(manifest.contains("android:grantUriPermissions=\"true\""))
        val paths = source("src/main/res/xml/file_paths.xml")
        assertTrue(paths.contains("external-files-path"))
        assertTrue(paths.contains("path=\"Pictures/\""))
    }

    // ------------------------------------------------------------ 도우미

    private fun source(relative: String): String {
        val dir = moduleDir() ?: return ""
        val file = File(dir, relative)
        return if (file.exists()) file.readText() else ""
    }

    private fun moduleDir(): File? {
        var current: File? = File(".").absoluteFile
        var guard = 0
        while (current != null && guard < 8) {
            if (File(current, "src/main/res/values/themes.xml").exists() ||
                File(current, "src/main/AndroidManifest.xml").exists()
            ) return current
            val nested = File(current, "app/src/main/AndroidManifest.xml")
            if (nested.exists()) return File(current, "app")
            current = current.parentFile
            guard++
        }
        return null
    }
}
