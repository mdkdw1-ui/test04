package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v1.14 정리·마무리 테스트:
 * 설정 화면 버전 표기(런타임 versionName), 야간 모드 대화상자 마감,
 * 라벨 숨김 시에도 별자리 탭 가능, 저장 실패 정리, 미사용 리소스·권한·캐시 정리.
 */
class V114SettingsPolishTest {

    // ------------------------------------------------------------ 버전 표기

    @Test
    fun versionLabelFormatsInstalledVersion() {
        assertEquals(
            "별자리 카메라 v1.14 · 내장 오프라인 카탈로그",
            AppInfo.versionLabel("1.14")
        )
        assertEquals(
            "별자리 카메라 v1.14 · 내장 오프라인 카탈로그",
            AppInfo.versionLabel("v1.14")
        )
        assertEquals(
            "별자리 카메라 v1.14 · 내장 오프라인 카탈로그",
            AppInfo.versionLabel(" 1.14 ")
        )
        assertEquals(
            "별자리 카메라 v2.0 · 내장 오프라인 카탈로그",
            AppInfo.versionLabel("V2.0")
        )
    }

    @Test
    fun versionLabelFallsBackWithoutVersion() {
        val expected = "별자리 카메라 · 내장 오프라인 카탈로그"
        assertEquals(expected, AppInfo.versionLabel(null))
        assertEquals(expected, AppInfo.versionLabel(""))
        assertEquals(expected, AppInfo.versionLabel("   "))
    }

    @Test
    fun versionIs114() {
        val gradle = source("build.gradle.kts")
        assertTrue("app/build.gradle.kts 를 찾지 못했습니다", gradle.isNotEmpty())
        // v1.15에서 버전이 올라 "114 이상 + build.gradle 의 versionCode/versionName 일치"로 완화합니다.
        val code = Regex("versionCode\\s*=\\s*(\\d+)").find(gradle)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val name = Regex("versionName\\s*=\\s*\"([^\"]+)\"").find(gradle)?.groupValues?.get(1) ?: ""
        assertTrue("versionCode 는 114 이상이어야 합니다", code >= 114)
        assertEquals("versionCode 와 versionName 이 일치해야 합니다", "1." + (code - 100), name)
    }

    // ------------------------------------------------------------ 설정 화면·야간 마감

    @Test
    fun settingsVersionIsReadAtRuntime() {
        val layout = source("src/main/res/layout/dialog_settings.xml")
        assertFalse("레이아웃에 낡은 v1.12 표기가 남아 있으면 안 됩니다", layout.contains("v1.12"))
        assertTrue(layout.contains("@+id/settingsVersion"))
        val activity = source("src/main/java/com/dsa/test04/MainActivity.kt")
        for (token in listOf(
            "AppInfo.versionLabel(packageVersionName())",
            "packageManager.getPackageInfo(packageName, 0).versionName",
            "R.id.settingsVersion"
        )) {
            assertTrue("MainActivity.kt 에 '$token' 배선이 필요합니다", activity.contains(token))
        }
    }

    @Test
    fun nightModeTintsDialogChipsAndCheckbox() {
        val layout = source("src/main/res/layout/dialog_settings.xml")
        val chipCount = Regex("android:tag=\"dialog_chip\"").findAll(layout).count()
        assertEquals("설정 대화상자의 칩 버튼 5곳에 dialog_chip 태그가 필요합니다", 5, chipCount)
        val activity = source("src/main/java/com/dsa/test04/MainActivity.kt")
        for (token in listOf(
            "const val DIALOG_CHIP_TAG = \"dialog_chip\"",
            "view is Button && view.tag == DIALOG_CHIP_TAG",
            "view.setBackgroundResource(R.drawable.bg_chip_night)",
            "view.buttonTintList = ColorStateList.valueOf(",
            "R.id.timeBadge, R.id.settingsChip"
        )) {
            assertTrue("MainActivity.kt 에 '$token' 배선이 필요합니다", activity.contains(token))
        }
    }

    // ------------------------------------------------------------ 오버레이·저장 안정성

    @Test
    fun constellationTapWorksEvenWhenLabelsHidden() {
        val overlay = source("src/main/java/com/dsa/test04/StarOverlayView.kt")
        val cpAnchor = overlay.indexOf("val cp = projectAltAz(cAz, cAlt)")
        assertTrue("별자리 중심 투영 지점을 찾지 못했습니다", cpAnchor >= 0)
        val after = overlay.substring(cpAnchor)
        val hitIdx = after.indexOf("hits.add(Hit(\n                        SkyObject(SkyKind.CONSTELLATION")
        val labelIdx = after.indexOf("if (showConstellationLabels)")
        assertTrue("별자리 hit 등록을 찾지 못했습니다", hitIdx >= 0)
        assertTrue("라벨 조건부를 찾지 못했습니다", labelIdx >= 0)
        assertTrue("별자리 hit 등록은 라벨 표시 조건 밖에 있어야 합니다", hitIdx < labelIdx)
    }

    @Test
    fun captureSaveFailureCleansHalfWrittenEntry() {
        val activity = source("src/main/java/com/dsa/test04/MainActivity.kt")
        for (token in listOf(
            "resolver.delete(uri, null, null)",
            "runCatching { file.delete() }",
            "사진을 PNG로 저장하지 못했습니다"
        )) {
            assertTrue("MainActivity.kt 에 '$token' 정리 배선이 필요합니다", activity.contains(token))
        }
    }

    // ------------------------------------------------------------ 저장소 정리

    @Test
    fun unusedDrawablesRemoved() {
        val dir = moduleDir()
        assertTrue("모듈 경로를 찾지 못했습니다", dir != null)
        for (name in listOf("bg_glass_card.xml", "ic_compass.xml", "ic_target.xml")) {
            assertFalse("미사용 리소스가 남아 있습니다: $name", File(dir, "src/main/res/drawable/$name").exists())
        }
        // 실제로 쓰는 리소스는 남아 있어야 합니다.
        for (name in listOf("bg_chip.xml", "bg_chip_night.xml", "bg_glass_panel_night.xml", "ic_polaris.xml")) {
            assertTrue("필요한 리소스가 사라졌습니다: $name", File(dir, "src/main/res/drawable/$name").exists())
        }
    }

    @Test
    fun internetPermissionRemovedFromManifest() {
        val manifest = source("src/main/AndroidManifest.xml")
        assertFalse("앱은 네트워크를 쓰지 않으므로 INTERNET 권한이 없어야 합니다", manifest.contains("android.permission.INTERNET"))
        assertTrue(manifest.contains("android.permission.CAMERA"))
        assertTrue(manifest.contains("android.permission.ACCESS_FINE_LOCATION"))
    }

    @Test
    fun gitignoreCoversLocalBuildCaches() {
        val root = repoRoot()
        assertTrue("저장소 루트를 찾지 못했습니다", root != null)
        val ignore = File(root, ".gitignore").readText()
        assertTrue(ignore.contains("/app/build"))
        assertTrue(ignore.contains(".kotlin/"))
    }

    // ------------------------------------------------------------ 도우미

    private fun source(relative: String): String {
        val dir = moduleDir() ?: return ""
        val file = File(dir, relative)
        return if (file.exists()) file.readText() else ""
    }

    private fun repoRoot(): File? {
        var current: File? = File(".").absoluteFile
        var guard = 0
        while (current != null && guard < 8) {
            if (File(current, ".gitignore").exists() && File(current, "settings.gradle.kts").exists()) return current
            current = current.parentFile
            guard++
        }
        return null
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
