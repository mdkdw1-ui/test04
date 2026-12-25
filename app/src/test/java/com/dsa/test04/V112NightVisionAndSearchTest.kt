package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.abs

/**
 * v1.12: 야간 시야·야간 촬영(노출 보정)·권한/위치 안내·초성/HIP 검색·
 * 자동 별 인식 보정 안정화·필터 deadband 검증.
 */
class V112NightVisionAndSearchTest {

    private fun assertClose(expected: Double, actual: Double, tol: Double, msg: String = "") {
        assertTrue("$msg expected=$expected actual=$actual tol=$tol", abs(expected - actual) <= tol)
    }

    @Before
    fun setUp() {
        val vega = CatalogStar(91262, 279.2347, 38.7837, 0.03, "베가", "Vega", "Lyr")
        val polaris = CatalogStar(11767, 37.9545, 89.2641, 1.97, "폴라리스", "Polaris", "UMi")
        val unnamed = CatalogStar(30000, 84.0, 1.0, 5.2, "", "", "Ori")
        val ori = CatalogConstellation(
            "Ori", "오리온자리", "Orion", "Orion", "사냥꾼 오리온",
            83.0, 0.0, listOf(listOf(Pair(78.6, -8.2), Pair(88.8, 7.4)))
        )
        val lyr = CatalogConstellation(
            "Lyr", "거문고자리", "Lyra", "Lyre", "오르페우스의 거문고",
            282.0, 36.5, listOf(listOf(Pair(279.2, 38.8), Pair(281.2, 37.6)))
        )
        val m31 = CatalogMessier("M31", 10.6751, 41.2667, 3.4, "s", "안드로메다은하", "Andromeda", "NGC 224", "190x60")
        val m42 = CatalogMessier("M42", 83.85, -5.45, 4.0, "sfr", "오리온 대성운", "Orion Nebula", "NGC 1976", "66x60")
        CelestialData.setForTest(listOf(vega, polaris, unnamed), listOf(ori, lyr), listOf(m31, m42))
    }

    // ---------- 노출 보정(EV) ----------

    @Test fun exposureSupportedNeedsRangeAndStep() {
        assertTrue(ExposureComp.isSupported(-12, 12, 0.1))
        assertFalse(ExposureComp.isSupported(0, 0, 0.0))
        assertFalse(ExposureComp.isSupported(5, 5, 0.1))
        assertFalse(ExposureComp.isSupported(-2, 2, 0.0))
        assertFalse(ExposureComp.isSupported(0, -1, 0.1))
    }

    @Test fun evForIndexMultipliesStep() {
        assertClose(0.875, ExposureComp.evForIndex(7, 0.125), 1e-9)
        assertClose(-1.2, ExposureComp.evForIndex(-12, 0.1), 1e-9)
        assertClose(0.0, ExposureComp.evForIndex(0, 0.1), 1e-9)
    }

    @Test fun indexForEvRoundsAndClamps() {
        assertEquals(7, ExposureComp.indexForEv(0.74, 0.1, -12, 12))
        assertEquals(8, ExposureComp.indexForEv(0.75, 0.1, -12, 12))
        assertEquals(12, ExposureComp.indexForEv(99.0, 0.1, -12, 12))
        assertEquals(-12, ExposureComp.indexForEv(-99.0, 0.1, -12, 12))
        assertEquals(4, ExposureComp.indexForEv(0.4, 0.1, -12, 12))
        assertEquals(0, ExposureComp.indexForEv(0.04, 0.1, -12, 12))
    }

    @Test fun indexForEvUnsupportedDeviceReturnsZero() {
        assertEquals(0, ExposureComp.indexForEv(1.0, 0.0, -2, 2))
        assertEquals(0, ExposureComp.indexForEv(1.0, 0.1, 4, 2))
    }

    @Test fun clampEvToDeviceRangeAndUnsupportedGivesZero() {
        assertClose(1.2, ExposureComp.clampEv(20.0, 0.1, -12, 12), 1e-9)
        assertClose(-1.2, ExposureComp.clampEv(-20.0, 0.1, -12, 12), 1e-9)
        assertClose(0.35, ExposureComp.clampEv(0.35, 0.1, -12, 12), 1e-9)
        assertClose(0.0, ExposureComp.clampEv(2.0, 0.0, 0, 0), 1e-9)
    }

    @Test fun formatEvUsesSignAndOneDecimal() {
        assertEquals("0.0 EV", ExposureComp.formatEv(0.0))
        assertEquals("0.0 EV", ExposureComp.formatEv(-0.04))
        assertEquals("+0.7 EV", ExposureComp.formatEv(0.7000001))
        assertEquals("-1.0 EV", ExposureComp.formatEv(-1.0))
        assertEquals("+1.3 EV", ExposureComp.formatEv(1.25))
        assertEquals("+2.0 EV", ExposureComp.formatEv(2.0))
    }

    @Test fun progressAndIndexRoundTrip() {
        assertEquals(0, ExposureComp.progressForIndex(-12, -12, 12))
        assertEquals(12, ExposureComp.progressForIndex(0, -12, 12))
        assertEquals(24, ExposureComp.progressForIndex(12, -12, 12))
        assertEquals(24, ExposureComp.progressForIndex(99, -12, 12))
        assertEquals(-12, ExposureComp.indexForProgress(0, -12, 12))
        assertEquals(12, ExposureComp.indexForProgress(24, -12, 12))
        assertEquals(12, ExposureComp.indexForProgress(999, -12, 12))
        assertEquals(-12, ExposureComp.indexForProgress(-5, -12, 12))
    }

    @Test fun progressUnsupportedRangeIsZero() {
        assertEquals(0, ExposureComp.progressForIndex(1, 2, 1))
        assertEquals(0, ExposureComp.indexForProgress(3, 2, 1))
    }

    // ---------- 촬영 워터마크 ----------

    @Test fun watermarkIncludesDirectionAndAltitude() {
        val s = CaptureWatermark.build("12월 26일 (토) 02:50", "북서", 35.2, false)
        assertEquals("✦ 별자리 카메라 · 12월 26일 (토) 02:50 · 북서쪽 고도 +35°", s)
    }

    @Test fun watermarkOmitsDirectionWhenNoHud() {
        assertEquals("✦ 별자리 카메라 · 12월 26일 (토) 02:50",
            CaptureWatermark.build("12월 26일 (토) 02:50", null, null, false))
        assertEquals("✦ 별자리 카메라 · 12월 26일 (토) 02:50",
            CaptureWatermark.build("12월 26일 (토) 02:50", "  ", 35.0, false))
    }

    @Test fun watermarkMarksTimeMachine() {
        val s = CaptureWatermark.build("12월 26일 (토) 21:00", "동", 12.0, true)
        assertTrue(s.endsWith(" (타임머신)"))
        assertTrue(s.contains("동쪽 고도 +12°"))
    }

    // ---------- 나침반 정확도 안내 ----------

    @Test fun compassTipOnlyForLowAccuracy() {
        assertNull(CompassGuidance.tip(CompassGuidance.MEDIUM))
        assertNull(CompassGuidance.tip(CompassGuidance.HIGH))
        assertNull(CompassGuidance.tip(-1))
        val low = CompassGuidance.tip(CompassGuidance.LOW)
        val unrel = CompassGuidance.tip(CompassGuidance.UNRELIABLE)
        assertNotNull(low)
        assertNotNull(unrel)
        assertTrue(low!!.contains("8자"))
        assertTrue(unrel!!.contains("8자"))
        assertNotEquals(low, unrel)
    }

    @Test fun compassIsLowOnlyBelowMedium() {
        assertTrue(CompassGuidance.isLow(0))
        assertTrue(CompassGuidance.isLow(1))
        assertFalse(CompassGuidance.isLow(2))
        assertFalse(CompassGuidance.isLow(3))
        assertFalse(CompassGuidance.isLow(-1))
    }

    @Test fun compassLabelDistinguishesStates() {
        assertTrue(CompassGuidance.label(-1).contains("확인 중"))
        assertTrue(CompassGuidance.label(CompassGuidance.HIGH).contains("높음"))
        assertTrue(CompassGuidance.label(CompassGuidance.MEDIUM).contains("보통"))
        assertNotEquals(CompassGuidance.label(CompassGuidance.LOW), CompassGuidance.label(CompassGuidance.HIGH))
    }

    // ---------- 위치 안내 ----------

    @Test fun locationStateOkWhenFixExists() {
        assertEquals(LocationGuidance.State.OK, LocationGuidance.state(true, false, 0L))
        assertEquals("", LocationGuidance.tip(LocationGuidance.State.OK))
    }

    @Test fun locationStateProviderOffWhenNoProvider() {
        assertEquals(LocationGuidance.State.PROVIDER_OFF, LocationGuidance.state(false, false, 0L))
        assertTrue(LocationGuidance.tip(LocationGuidance.State.PROVIDER_OFF).contains("위치 서비스"))
    }

    @Test fun locationStateSearchingBeforeHintThreshold() {
        assertEquals(LocationGuidance.State.SEARCHING,
            LocationGuidance.state(false, true, LocationGuidance.SLOW_HINT_AFTER_MS - 1))
        val tip = LocationGuidance.tip(LocationGuidance.State.SEARCHING)
        assertTrue(tip.isNotBlank())
        assertNotEquals(tip, LocationGuidance.tip(LocationGuidance.State.SLOW))
    }

    @Test fun locationStateSlowAtThreshold() {
        assertEquals(LocationGuidance.State.SLOW,
            LocationGuidance.state(false, true, LocationGuidance.SLOW_HINT_AFTER_MS))
        assertTrue(LocationGuidance.tip(LocationGuidance.State.SLOW).contains("창가"))
    }

    // ---------- 권한 안내 ----------

    @Test fun bothMissingPromptHasNoSettingsButton() {
        val p = PermissionGuidance.bothMissing()
        assertFalse(p.showSettings)
        assertEquals("권한 허용", p.buttonLabel)
        assertTrue(p.message.contains("기기 안에서만"))
    }

    @Test fun cameraDeniedPromptDiffersWhenPermanent() {
        val soft = PermissionGuidance.cameraDenied(false)
        val hard = PermissionGuidance.cameraDenied(true)
        assertTrue(soft.showSettings)
        assertTrue(hard.showSettings)
        assertEquals("카메라 권한 허용", soft.buttonLabel)
        assertNotEquals(soft.buttonLabel, hard.buttonLabel)
        assertNotEquals(soft.message, hard.message)
        assertTrue(hard.message.contains("앱 설정"))
    }

    @Test fun locationDeniedPromptDiffersWhenPermanent() {
        val soft = PermissionGuidance.locationDenied(false)
        val hard = PermissionGuidance.locationDenied(true)
        assertTrue(soft.showSettings)
        assertTrue(soft.message.contains("기기 밖으로 보내지 않습니다"))
        assertNotEquals(soft.message, hard.message)
        assertTrue(hard.message.contains("앱 설정"))
        assertNotEquals(soft.buttonLabel, hard.buttonLabel)
    }

    @Test fun cameraStartFailedPromptShowsDetailAndRetry() {
        val p = PermissionGuidance.cameraStartFailed("Camera in use")
        assertEquals("다시 시도", p.buttonLabel)
        assertTrue(p.showSettings)
        assertTrue(p.message.contains("Camera in use"))
        val noDetail = PermissionGuidance.cameraStartFailed(null)
        assertFalse(noDetail.message.contains("null"))
        assertTrue(noDetail.message.contains("카메라를 시작하지 못했습니다"))
    }

    // ---------- 초성 검색 ----------

    @Test fun initialConsonantsOfKoreanNames() {
        assertEquals("ㅇㄹㅇㅈㄹ", HangulSearch.initialConsonants("오리온자리"))
        assertEquals("ㅂㄱ", HangulSearch.initialConsonants("베가"))
        assertEquals("ㅂㄱㅅ", HangulSearch.initialConsonants("북극성"))
        assertEquals("ㄲㅊ", HangulSearch.initialConsonants("까치")) // 까=ㄲ, 치=ㅊ
    }

    @Test fun initialConsonantsSkipSpacesAndLowercaseLatin() {
        assertEquals("ㅇㄹㅇ", HangulSearch.initialConsonants("오 리 온"))
        assertEquals("m31ㅇㄷㄹㅁㄷ", HangulSearch.initialConsonants("M31 안드로메다"))
        assertEquals("hip11767", HangulSearch.initialConsonants("HIP 11767"))
    }

    @Test fun choseongQueryDetection() {
        assertTrue(HangulSearch.isChoseongQuery("ㅇㄹㅇ"))
        assertTrue(HangulSearch.isChoseongQuery("ㄱ ㅂ"))
        assertFalse(HangulSearch.isChoseongQuery("오리"))
        assertFalse(HangulSearch.isChoseongQuery(""))
        assertFalse(HangulSearch.isChoseongQuery("   "))
        assertFalse(HangulSearch.isChoseongQuery("ㅇㄹa"))
    }

    @Test fun matchesInitialsFindsSubsequence() {
        assertTrue(HangulSearch.matchesInitials("ㅇㄹㅇ", "오리온자리"))
        assertTrue(HangulSearch.matchesInitials("ㄹㅇ", "오리온자리"))
        assertTrue(HangulSearch.matchesInitials("ㅂㄱ", "베가"))
        assertTrue(HangulSearch.matchesInitials("ㅂㄱ", "북극성"))
        assertFalse(HangulSearch.matchesInitials("ㅈㅅ", "베가"))
        assertFalse(HangulSearch.matchesInitials("", "베가"))
    }

    // ---------- 카탈로그 검색 확장 ----------

    @Test fun choseongSearchFindsConstellationAndMessier() {
        val results = CatalogSearch.search("ㅇㄹㅇ")
        assertTrue(results.any { it.obj.kind == SkyKind.CONSTELLATION && it.obj.id == "Ori" })
        assertTrue(results.any { it.obj.kind == SkyKind.MESSIER && it.obj.id == "M42" })
    }

    @Test fun choseongSearchFindsStarsAndPolaris() {
        val results = CatalogSearch.search("ㅂㄱ")
        assertTrue(results.any { it.obj.kind == SkyKind.STAR && it.obj.id == "91262" }) // 베가
        assertTrue(results.any { it.obj.id == "11767" }) // 북극성(고정 항목)
    }

    @Test fun choseongPrefixRanksBeforeContains() {
        val results = CatalogSearch.search("ㅇㄹㅇ")
        assertEquals("Ori", results.first().obj.id)
        val m42Index = results.indexOfFirst { it.obj.id == "M42" }
        assertTrue("M42 index=$m42Index", m42Index > 0)
    }

    @Test fun choseongNoMatchReturnsEmpty() {
        assertTrue(CatalogSearch.search("ㅉㅉㅉㅉ").isEmpty())
    }

    @Test fun hipNumberFindsUnnamedStar() {
        for (q in listOf("30000", "HIP 30000", "hip30000", "#30000")) {
            val r = CatalogSearch.search(q).firstOrNull { it.obj.kind == SkyKind.STAR && it.obj.id == "30000" }
            assertNotNull("query=$q", r)
            assertTrue(r!!.label.contains("HIP 30000"))
            assertTrue(r.label.contains("오리온자리"))
            assertTrue(r.obj.primaryName == "HIP 30000")
        }
    }

    @Test fun hipNumberSearchDeduplicatesTextMatch() {
        val results = CatalogSearch.search("91262")
        assertEquals(1, results.count { it.obj.kind == SkyKind.STAR && it.obj.id == "91262" })
        assertTrue(results.first().label.contains("HIP 91262"))
    }

    @Test fun parseHipQueryRules() {
        assertEquals("30000", CatalogSearch.parseHipQuery("30000"))
        assertEquals("30000", CatalogSearch.parseHipQuery("HIP 30000"))
        assertEquals("30000", CatalogSearch.parseHipQuery("hip30000"))
        assertEquals("30000", CatalogSearch.parseHipQuery("#30000"))
        assertNull(CatalogSearch.parseHipQuery("31"))
        assertNull(CatalogSearch.parseHipQuery("m31"))
        assertNull(CatalogSearch.parseHipQuery("hip"))
        assertNull(CatalogSearch.parseHipQuery("hipx"))
        assertNull(CatalogSearch.parseHipQuery("오리온"))
    }

    @Test fun hipSearchWithHipPrefixFindsPolarisOnce() {
        val results = CatalogSearch.search("HIP 11767")
        assertEquals(1, results.count { it.obj.id == "11767" })
    }

    @Test fun spacedKoreanQueryStillFindsConstellation() {
        val results = CatalogSearch.search("오 리")
        assertTrue(results.any { it.obj.kind == SkyKind.CONSTELLATION && it.obj.id == "Ori" })
    }

    @Test fun searchCacheRefreshesWhenCatalogChanges() {
        assertTrue(CatalogSearch.search("ㅇㄹㅇ").any { it.obj.id == "Ori" })
        val cas = CatalogConstellation(
            "Cas", "카시오페이아자리", "Cassiopeia", "Cassiopeia", "W자",
            10.0, 60.0, listOf(listOf(Pair(9.0, 59.0), Pair(10.0, 61.0)))
        )
        CelestialData.setForTest(
            listOf(CatalogStar(1, 10.0, 60.0, 2.2, "감마별", "Gamma", "Cas")),
            listOf(cas),
            emptyList()
        )
        val after = CatalogSearch.search("ㅇㄹㅇ")
        assertFalse(after.any { it.obj.id == "Ori" })
        assertTrue(CatalogSearch.search("ㅋㅅㅇㅍㅇ").any { it.obj.id == "Cas" })
    }

    @Test fun defaultSearchStillStartsWithPolaris() {
        val results = CatalogSearch.search("")
        assertTrue(results.isNotEmpty())
        assertEquals("11767", results.first().obj.id)
    }

    // ---------- 자동 별 인식 보정 안정화 ----------

    private fun residual(dx: Double, dy: Double, matches: Int, rms: Double = 0.15) =
        StarMatch.Residual(dx, dy, matches, rms)

    @Test fun autoMatchNullResidualIsDiscarded() {
        assertEquals(AutoMatchPolicy.Decision.DISCARD,
            AutoMatchPolicy.decide(null, locked = false, pendingDx = null, pendingDy = null, pendingAgeMs = null, driftValid = true))
    }

    @Test fun autoMatchStaleFrameIsDiscarded() {
        val r = residual(1.0, 0.5, 8, 0.1)
        assertEquals(AutoMatchPolicy.Decision.DISCARD,
            AutoMatchPolicy.decide(r, locked = false, pendingDx = null, pendingDy = null, pendingAgeMs = null, driftValid = false))
        assertEquals(AutoMatchPolicy.Decision.DISCARD,
            AutoMatchPolicy.decide(r, locked = true, pendingDx = null, pendingDy = null, pendingAgeMs = null, driftValid = false))
    }

    @Test fun autoMatchLockedAppliesImmediately() {
        val r = residual(3.0, -2.0, 3, 0.5)
        assertEquals(AutoMatchPolicy.Decision.APPLY,
            AutoMatchPolicy.decide(r, locked = true, pendingDx = null, pendingDy = null, pendingAgeMs = null, driftValid = true))
    }

    @Test fun autoMatchStrongMatchAppliesWithoutPending() {
        val strong = residual(1.0, 0.4, 6, 0.2)
        assertTrue(AutoMatchPolicy.isHighConfidence(strong))
        assertEquals(AutoMatchPolicy.Decision.APPLY,
            AutoMatchPolicy.decide(strong, locked = false, pendingDx = null, pendingDy = null, pendingAgeMs = null, driftValid = true))

        val tooFew = residual(1.0, 0.4, 5, 0.1)
        val tooLoose = residual(1.0, 0.4, 8, 0.2001)
        val tooFar = residual(7.0, 0.4, 8, 0.1)
        assertFalse(AutoMatchPolicy.isHighConfidence(tooFew))
        assertFalse(AutoMatchPolicy.isHighConfidence(tooLoose))
        assertFalse(AutoMatchPolicy.isHighConfidence(tooFar))
        for (r in listOf(tooFew, tooLoose, tooFar)) {
            assertEquals(AutoMatchPolicy.Decision.PENDING,
                AutoMatchPolicy.decide(r, locked = false, pendingDx = null, pendingDy = null, pendingAgeMs = null, driftValid = true))
        }
    }

    @Test fun autoMatchPendingWithinToleranceAndWindowApplies() {
        val first = residual(1.0, 0.5, 4, 0.2)
        val second = residual(1.5, 0.8, 4, 0.2) // 거리 0.58 <= 0.9
        assertEquals(AutoMatchPolicy.Decision.APPLY,
            AutoMatchPolicy.decide(second, locked = false, pendingDx = first.dxDeg, pendingDy = first.dyDeg,
                pendingAgeMs = 2_000L, driftValid = true))
        assertEquals(AutoMatchPolicy.Decision.APPLY,
            AutoMatchPolicy.decide(second, locked = false, pendingDx = first.dxDeg, pendingDy = first.dyDeg,
                pendingAgeMs = AutoMatchPolicy.CONFIRM_WINDOW_MS, driftValid = true))
    }

    @Test fun autoMatchPendingOutsideToleranceStartsOver() {
        val first = residual(1.0, 0.5, 4, 0.2)
        val far = residual(2.2, 0.5, 4, 0.2) // 거리 1.2 > 0.9
        assertEquals(AutoMatchPolicy.Decision.PENDING,
            AutoMatchPolicy.decide(far, locked = false, pendingDx = first.dxDeg, pendingDy = first.dyDeg,
                pendingAgeMs = 1_000L, driftValid = true))
    }

    @Test fun autoMatchExpiredPendingStartsOver() {
        val first = residual(1.0, 0.5, 4, 0.2)
        val second = residual(1.0, 0.5, 4, 0.2)
        assertEquals(AutoMatchPolicy.Decision.PENDING,
            AutoMatchPolicy.decide(second, locked = false, pendingDx = first.dxDeg, pendingDy = first.dyDeg,
                pendingAgeMs = AutoMatchPolicy.CONFIRM_WINDOW_MS + 1, driftValid = true))
        assertEquals(AutoMatchPolicy.Decision.PENDING,
            AutoMatchPolicy.decide(second, locked = false, pendingDx = first.dxDeg, pendingDy = first.dyDeg,
                pendingAgeMs = -10L, driftValid = true))
        // 후보 좌표가 없으면 같은 시간이어도 대기
        assertEquals(AutoMatchPolicy.Decision.PENDING,
            AutoMatchPolicy.decide(second, locked = false, pendingDx = null, pendingDy = null,
                pendingAgeMs = 100L, driftValid = true))
    }

    @Test fun frameStillValidUsesAngularDrift() {
        assertTrue(AutoMatchPolicy.isFrameStillValid(180.0, 40.0, 181.5, 40.5))
        assertTrue(AutoMatchPolicy.isFrameStillValid(180.0, 40.0, 180.0, 40.0))
        assertFalse(AutoMatchPolicy.isFrameStillValid(180.0, 40.0, 185.0, 40.0))
        assertFalse(AutoMatchPolicy.isFrameStillValid(180.0, 40.0, 180.0, 43.0))
        // 방위 360도 경계를 넘는 경우
        assertTrue(AutoMatchPolicy.isFrameStillValid(359.0, 40.0, 1.0, 40.0))
        // 고도가 높을수록 같은 방위 차이의 실제 각거리는 작다
        assertTrue(AutoMatchPolicy.isFrameStillValid(180.0, 85.0, 190.0, 85.0))
    }

    // ---------- 방향 필터 deadband ----------

    @Test fun filterIgnoresTinyJitterBelowDeadband() {
        val f = OrientationFilter()
        f.update(CameraOrientation(100f, 20f, 0f))
        val out = f.update(CameraOrientation(100.03f, 20.02f, 0.01f))
        assertEquals(100f, out.azimuthDeg, 0f)
        assertEquals(20f, out.altitudeDeg, 0f)
        assertEquals(0f, out.rollDeg, 0f)
    }

    @Test fun filterStillFollowsMotionAboveDeadband() {
        val f = OrientationFilter()
        f.update(CameraOrientation(100f, 20f, 0f))
        val out = f.update(CameraOrientation(101f, 20f, 0f))
        // alpha = 0.14 + 1.0*0.035 = 0.175 -> 100 + 0.175 = 100.175
        assertClose(100.175, out.azimuthDeg.toDouble(), 0.01)
    }

    @Test fun gimbalLockIgnoresLargeAzimuthJumpWhenAltitudeIsWithinDeadband() {
        val f = OrientationFilter()
        f.update(CameraOrientation(120f, 80f, 0f))
        // 천정 근처에서 방위·롤이 크게 요동쳐도 고도 변화가 deadband 안이면 아무것도 움직이지 않는다
        val out = f.update(CameraOrientation(300f, 80.02f, -50f, nearVertical = true))
        assertEquals(120f, out.azimuthDeg, 0f)
        assertEquals(80f, out.altitudeDeg, 0f)
        assertEquals(0f, out.rollDeg, 0f)
        assertTrue(out.nearVertical)
    }

    @Test fun gimbalLockAltitudeMovesWithAltitudeOnlySpeed() {
        val f = OrientationFilter()
        f.update(CameraOrientation(120f, 40f, 3f))
        val out = f.update(CameraOrientation(200f, 60f, -30f, nearVertical = true))
        assertEquals(120f, out.azimuthDeg, 0f)
        assertEquals(3f, out.rollDeg, 0f)
        // 속도는 고도 변화(20도)만 -> alpha = 0.14 + 20*0.035 = 0.84, 40 + 0.84*20 = 56.8
        assertClose(56.8, out.altitudeDeg.toDouble(), 0.05)
    }
}
