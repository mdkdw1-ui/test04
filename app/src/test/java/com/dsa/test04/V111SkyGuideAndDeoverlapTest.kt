package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * v1.11: 황도·은하수 적도 계산(SkyGuideLines)과 라벨 겹침 방지 정책(LabelCollisionPolicy) 검증.
 */
class V111SkyGuideAndDeoverlapTest {

    private fun assertClose(expected: Double, actual: Double, tol: Double, msg: String = "") {
        assertTrue("$msg expected=$expected actual=$actual tol=$tol", abs(expected - actual) <= tol)
    }

    private fun vecRaDec(v: DoubleArray, idx: Int): Equatorial {
        val x = v[idx * 3]
        val y = v[idx * 3 + 1]
        val z = v[idx * 3 + 2]
        var ra = Math.toDegrees(atan2(y, x))
        if (ra < 0) ra += 360.0
        val dec = Math.toDegrees(asin(z.coerceIn(-1.0, 1.0)))
        return Equatorial(ra, dec)
    }

    // ---------- 황도(Ecliptic) ----------

    @Test fun eclipticVernalEquinoxAtOrigin() {
        val eq = SkyGuideLines.eclipticToEquatorial(0.0)
        assertClose(0.0, eq.raDeg, 1e-6)
        assertClose(0.0, eq.decDeg, 1e-6)
    }

    @Test fun eclipticSolsticesAndEquinoxes() {
        val summer = SkyGuideLines.eclipticToEquatorial(90.0)
        assertClose(90.0, summer.raDeg, 1e-6)
        assertClose(SkyGuideLines.ECLIPTIC_OBLIQUITY_DEG, summer.decDeg, 1e-6)

        val autumn = SkyGuideLines.eclipticToEquatorial(180.0)
        assertClose(180.0, autumn.raDeg, 1e-6)
        assertClose(0.0, autumn.decDeg, 1e-6)

        val winter = SkyGuideLines.eclipticToEquatorial(270.0)
        assertClose(270.0, winter.raDeg, 1e-6)
        assertClose(-SkyGuideLines.ECLIPTIC_OBLIQUITY_DEG, winter.decDeg, 1e-6)
        assertClose(23.4393, SkyGuideLines.ECLIPTIC_OBLIQUITY_DEG, 1e-6, "obliquity")
    }

    @Test fun eclipticVectorsAreUnitLengthAndClosed() {
        val v = SkyGuideLines.eclipticUnitVectors()
        assertEquals((360 / 2) + 1, v.size / 3)
        for (i in 0 until v.size / 3) {
            val n = sqrt(v[i * 3] * v[i * 3] + v[i * 3 + 1] * v[i * 3 + 1] + v[i * 3 + 2] * v[i * 3 + 2])
            assertClose(1.0, n, 1e-9, "point $i unit")
        }
        val last = v.size - 3
        assertClose(v[0], v[last], 1e-12)
        assertClose(v[1], v[last + 1], 1e-12)
        assertClose(v[2], v[last + 2], 1e-12)
    }

    @Test fun eclipticSampledPointsFollowObliquity() {
        val eq = SkyGuideLines.eclipticToEquatorial(45.0)
        val expectedDec = Math.toDegrees(asin(kotlin.math.sin(Math.toRadians(45.0)) * kotlin.math.sin(Math.toRadians(SkyGuideLines.ECLIPTIC_OBLIQUITY_DEG))))
        // 적경·적위가 구 위의 단위벡터로 바뀌었다가 같은 방향으로 복원되는지 확인
        val v = Astronomy.unitVector(eq.raDeg, eq.decDeg)
        assertClose(1.0, sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]), 1e-9)
        assertClose(expectedDec, eq.decDeg, 1e-9)

        val samples = SkyGuideLines.eclipticUnitVectors()
        // 황경 90° 지점(index 45)은 은하수가 아니라 여름 지점(적경 90°, 적위 +23.44°)에 있어야 한다
        val p = vecRaDec(samples, 45)
        assertClose(90.0, p.raDeg, 0.05, "summer solstice RA")
        assertClose(SkyGuideLines.ECLIPTIC_OBLIQUITY_DEG, p.decDeg, 0.05, "summer solstice Dec")
    }

    @Test fun eclipticVectorStepsAreSmooth() {
        val v = SkyGuideLines.eclipticUnitVectors()
        val n = v.size / 3
        for (i in 1 until n) {
            val a = doubleArrayOf(v[(i - 1) * 3], v[(i - 1) * 3 + 1], v[(i - 1) * 3 + 2])
            val b = doubleArrayOf(v[i * 3], v[i * 3 + 1], v[i * 3 + 2])
            val sep = Math.toDegrees(kotlin.math.acos(Astronomy.dot(a, b).coerceIn(-1.0, 1.0)))
            assertTrue("step $i sep=$sep", sep <= SkyGuideLines.ECLIPTIC_STEP_DEG + 0.05)
        }
    }

    // ---------- 은하수 중심선(Galactic Equator) ----------

    @Test fun galacticCenterMatchesKnownCoordinates() {
        val gc = SkyGuideLines.galacticToEquatorial(0.0, 0.0)
        assertClose(266.405, gc.raDeg, 0.05, "galactic center RA")
        assertClose(-28.936, gc.decDeg, 0.05, "galactic center Dec")
    }

    @Test fun galacticNorthPoleMatchesKnownCoordinates() {
        val pole = SkyGuideLines.galacticToEquatorial(0.0, 90.0)
        assertClose(SkyGuideLines.GALACTIC_POLE_RA_DEG, pole.raDeg, 0.01)
        assertClose(SkyGuideLines.GALACTIC_POLE_DEC_DEG, pole.decDeg, 0.01)
    }

    @Test fun galacticAnticenterIsOppositeGalacticCenter() {
        val gc = SkyGuideLines.galacticToEquatorial(0.0, 0.0)
        val ac = SkyGuideLines.galacticToEquatorial(180.0, 0.0)
        assertClose(86.405, ac.raDeg, 0.05, "anticenter RA")
        assertClose(28.936, ac.decDeg, 0.05, "anticenter Dec")
        val sep = Astronomy.angularSeparationRaDec(gc.raDeg, gc.decDeg, ac.raDeg, ac.decDeg)
        assertClose(180.0, sep, 0.05, "center-anticenter separation")
    }

    @Test fun galacticPlaneVectorsAreUnitLengthAndClosed() {
        val v = SkyGuideLines.galacticPlaneUnitVectors()
        assertEquals((360 / 3) + 1, v.size / 3)
        for (i in 0 until v.size / 3) {
            val n = sqrt(v[i * 3] * v[i * 3] + v[i * 3 + 1] * v[i * 3 + 1] + v[i * 3 + 2] * v[i * 3 + 2])
            assertClose(1.0, n, 1e-9, "point $i unit")
        }
        val last = v.size - 3
        assertClose(v[0], v[last], 1e-12)
        assertClose(v[1], v[last + 1], 1e-12)
        assertClose(v[2], v[last + 2], 1e-12)
    }

    @Test fun galacticPlaneIsNinetyDegreesFromGalacticPole() {
        val v = SkyGuideLines.galacticPlaneUnitVectors()
        val poleEq = SkyGuideLines.galacticToEquatorial(0.0, 90.0)
        val pole = Astronomy.unitVector(poleEq.raDeg, poleEq.decDeg)
        val n = v.size / 3
        var maxDec = -90.0
        var minDec = 90.0
        for (i in 0 until n) {
            val u = doubleArrayOf(v[i * 3], v[i * 3 + 1], v[i * 3 + 2])
            val dot = Astronomy.dot(u, pole).coerceIn(-1.0, 1.0)
            val sep = Math.toDegrees(kotlin.math.acos(dot))
            assertClose(90.0, sep, 0.05, "point $i from NGP")
            val dec = vecRaDec(v, i).decDeg
            if (dec > maxDec) maxDec = dec
            if (dec < minDec) minDec = dec
        }
        // 은하 적도는 북은극 경사(27.13°)만큼 기울어져 적위 ±(90-27.13)=±62.87° 범위를 돈다
        assertClose(62.87, maxDec, 0.1, "max dec on galactic equator")
        assertClose(-62.87, minDec, 0.1, "min dec on galactic equator")
    }

    @Test fun galacticPlanePassesThroughCygnusAndOrionRegions() {
        // 은경 80° 부근은 백조자리(북반구 은하수), 은경 210° 부근은 외뿔소자리~오리온 경계(남쪽 하늘)
        val cygnus = SkyGuideLines.galacticToEquatorial(80.0, 0.0)
        val monoceros = SkyGuideLines.galacticToEquatorial(210.0, 0.0)
        assertTrue("cygnus dec positive: ${cygnus.decDeg}", cygnus.decDeg > 20.0)
        assertTrue("monoceros dec below cygnus: ${monoceros.decDeg}", monoceros.decDeg < 10.0)
        assertTrue("cygnus RA near 309: ${cygnus.raDeg}", abs(cygnus.raDeg - 308.97) < 0.2)
        assertTrue("monoceros RA near 101.5: ${monoceros.raDeg}", abs(monoceros.raDeg - 101.52) < 0.2)
        // 적경은 0~360 범위로 정규화되어야 한다
        assertTrue(cygnus.raDeg in 0.0..360.0)
        assertTrue(monoceros.raDeg in 0.0..360.0)
    }

    // ---------- 라벨 우선순위 ----------

    @Test fun labelPriorityLevelsMatchSpec() {
        assertTrue(LabelPriority.TARGET < LabelPriority.SOLAR_SYSTEM)
        assertTrue(LabelPriority.SOLAR_SYSTEM < LabelPriority.BRIGHT_FIRST_MAG)
        assertTrue(LabelPriority.BRIGHT_FIRST_MAG < LabelPriority.GENERAL)

        assertEquals(LabelPriority.TARGET, 1)
        assertEquals(LabelPriority.SOLAR_SYSTEM, 2)
        assertEquals(LabelPriority.BRIGHT_FIRST_MAG, 3)
        assertEquals(LabelPriority.GENERAL, 4)

        assertEquals(LabelPriority.BRIGHT_FIRST_MAG, LabelPriority.forStar(0.03)) // 베가(0등성)
        assertEquals(LabelPriority.BRIGHT_FIRST_MAG, LabelPriority.forStar(1.25)) // 1등성
        assertEquals(LabelPriority.GENERAL, LabelPriority.forStar(1.97))          // 폴라리스(일반 별일 때)
        assertEquals(LabelPriority.GENERAL, LabelPriority.forStar(3.5))
        assertEquals(LabelPriority.BRIGHT_FIRST_MAG, LabelPriority.forConstellation())
        assertEquals(LabelPriority.GENERAL, LabelPriority.forMessier())
    }

    @Test fun orderedSortsByPriorityThenOrder() {
        fun cand(text: String, priority: Int, order: Float = 0f) = LabelCandidate(
            text, LabelStyle.PILL, 0f, 0f, LabelBox(0f, 0f, 10f, 10f), priority, order
        )
        val list = listOf(
            cand("m31", LabelPriority.GENERAL, 3.4f),
            cand("star4", LabelPriority.GENERAL, 4.0f),
            cand("const", LabelPriority.BRIGHT_FIRST_MAG, 1.0f),
            cand("sirius", LabelPriority.BRIGHT_FIRST_MAG, -1.46f),
            cand("moon", LabelPriority.SOLAR_SYSTEM),
            cand("target", LabelPriority.TARGET),
            cand("star0", LabelPriority.GENERAL, 0.5f)
        )
        val texts = LabelPriority.ordered(list).map { it.text }
        assertEquals(listOf("target", "moon", "sirius", "const", "star0", "m31", "star4"), texts)
    }

    // ---------- 라벨 충돌 정책 ----------

    @Test fun firstLabelTakesNominalBox() {
        val policy = LabelCollisionPolicy(0f)
        val base = LabelBox(100f, 100f, 200f, 130f)
        assertEquals(base, policy.tryPlace(base))
        assertEquals(1, policy.placedCount)
        assertEquals(base, policy.placedBoxes()[0])
    }

    @Test fun overlappingLabelShiftsUpFirst() {
        val policy = LabelCollisionPolicy(0f)
        val first = LabelBox(100f, 120f, 200f, 150f)
        val second = LabelBox(150f, 110f, 250f, 140f) // first와 겹침
        assertNotNull(policy.tryPlace(first))
        val placed = policy.tryPlace(second)
        assertNotNull(placed)
        assertFalse("placed overlaps first", placed!!.overlaps(first, 0f))
        assertTrue("first fallback is upward: $placed", placed.bottom <= second.top)
        assertEquals(2, policy.placedCount)
    }

    @Test fun blockedUpAndDownFallBackToSides() {
        val candidatesOf = { base: LabelBox -> LabelCollisionPolicy.candidates(base, 0f) }
        val base = LabelBox(100f, 100f, 200f, 130f)
        val cands = candidatesOf(base)
        assertEquals(5, cands.size)
        assertEquals(base, cands[0])
        assertTrue("up is 2nd", cands[1].top < base.top && cands[1].left == base.left)
        assertTrue("down is 3rd", cands[2].top > base.top && cands[2].left == base.left)
        assertTrue("left is 4th", cands[3].left < base.left && cands[3].top == base.top)
        assertTrue("right is 5th", cands[4].left > base.left && cands[4].top == base.top)

        val policy = LabelCollisionPolicy(0f)
        policy.reserve(cands[0])
        policy.reserve(cands[1])
        policy.reserve(cands[2])
        val placed = policy.tryPlace(base)
        assertEquals(cands[3], placed)
    }

    @Test fun allDirectionsBlockedOmitsLabel() {
        val policy = LabelCollisionPolicy(0f)
        val base = LabelBox(100f, 100f, 200f, 130f)
        for (c in LabelCollisionPolicy.candidates(base, 0f)) policy.reserve(c)
        assertNull(policy.tryPlace(base))
        assertEquals(5, policy.placedCount)
    }

    @Test fun gapAccountsForPaddingBetweenLabels() {
        val base = LabelBox(100f, 100f, 200f, 130f)
        val policy = LabelCollisionPolicy(gapPx = 5f)
        policy.reserve(base)
        // 3px 맞닿은 라벨은 gap 5px 안에 들어가 겹침으로 간주 → 다른 자리로 이동 또는 생략
        val near = LabelBox(203f, 100f, 263f, 130f)
        val placed = policy.tryPlace(near)
        assertNotNull(placed)
        assertFalse(placed!!.overlaps(base, 5f))
        // 정확히 gap 경계(205px)에서 시작하면 겹치지 않는다
        val boundary = LabelBox(205f, 100f, 265f, 130f)
        assertTrue(policy.isFree(boundary))
        // 원래 자리가 무너지면 위/아래로 오프셋된다
        assertTrue(placed.bottom <= near.top || placed.top >= near.bottom)
    }

    @Test fun reservedTargetBoxBlocksOverlappingGeneralLabel() {
        val policy = LabelCollisionPolicy(0f)
        val target = LabelBox(300f, 200f, 460f, 230f)
        policy.reserve(target)
        // 타겟 라벨이 넓어 위·아래·좌·우 어느 오프셋도 타겟과 겹치면 라벨을 생략한다
        val general = LabelBox(350f, 205f, 430f, 225f)
        assertNull(policy.tryPlace(general))
        assertTrue(policy.isFree(LabelBox(350f, 250f, 430f, 270f)))
        // 작은 예약 박스라면 겹치지 않는 오프셋 자리로 이동해 배치된다
        val small = LabelBox(300f, 200f, 360f, 230f)
        val policy2 = LabelCollisionPolicy(0f)
        policy2.reserve(small)
        val placed = policy2.tryPlace(LabelBox(310f, 205f, 380f, 225f))
        assertNotNull(placed)
        assertFalse(placed!!.overlaps(small, 0f))
        assertTrue("should shift off the nominal spot", placed.left != 310f || placed.top != 205f)
    }

    @Test fun priorityOrderWithCollisionNeverOverlaps() {
        fun pill(text: String, cx: Float, cy: Float, priority: Int, order: Float = 0f) = LabelCandidate(
            text, LabelStyle.PILL, cx, cy,
            LabelBox(cx - 40f, cy - 12f, cx + 40f, cy + 12f), priority, order
        )
        val candidates = listOf(
            pill("일반별1", 400f, 300f, LabelPriority.GENERAL, 3.2f),
            pill("일반별2", 405f, 302f, LabelPriority.GENERAL, 3.5f),
            pill("별자리", 410f, 298f, LabelPriority.BRIGHT_FIRST_MAG, 1.0f),
            pill("1등성", 402f, 303f, LabelPriority.BRIGHT_FIRST_MAG, 0.1f),
            pill("행성", 408f, 300f, LabelPriority.SOLAR_SYSTEM),
            pill("타겟", 400f, 300f, LabelPriority.TARGET)
        )
        val policy = LabelCollisionPolicy(2f)
        val placedByText = LinkedHashMap<String, LabelBox?>()
        for (c in LabelPriority.ordered(candidates)) {
            placedByText[c.text] = policy.tryPlace(c.nominal)
        }
        // 최우선 타겟은 제자리를 지킨다
        assertEquals(candidates[5].nominal, placedByText["타겟"])
        // 그 다음 우선순위인 행성은 타겟과 겹치면 비켜서거나 생략된다
        val planetBox = placedByText["행성"]
        assertTrue(planetBox == null || !planetBox.overlaps(candidates[5].nominal, 2f))
        // 배치된 라벨끼리 서로 겹치지 않는다
        val boxes = placedByText.values.filterNotNull()
        assertTrue(boxes.size >= 3)
        for (i in boxes.indices) for (j in i + 1 until boxes.size) {
            assertFalse("box $i and $j overlap", boxes[i].overlaps(boxes[j], 2f))
        }
        // 타겟·행성·1등성 별은 모두 살아남고, 일반 별 두 개 중 적어도 하나는 들어간다
        assertNotNull(placedByText["1등성"])
        assertTrue(placedByText["일반별1"] != null || placedByText["일반별2"] != null)
    }

    @Test fun overlapsUsesStrictBoundary() {
        val a = LabelBox(0f, 0f, 10f, 10f)
        assertTrue(a.overlaps(LabelBox(9f, 5f, 20f, 15f), 0f))
        assertFalse(a.overlaps(LabelBox(10f, 0f, 20f, 10f), 0f))
        assertFalse(a.overlaps(LabelBox(0f, 10f, 10f, 20f), 0f))
        assertTrue(a.overlaps(LabelBox(12f, 0f, 22f, 10f), 3f))
        assertFalse(a.overlaps(LabelBox(13f, 0f, 23f, 10f), 3f))
    }

    @Test fun shiftedAndDimensionsAreConsistent() {
        val b = LabelBox(10f, 20f, 50f, 35f)
        assertEquals(40f, b.width, 1e-6f)
        assertEquals(15f, b.height, 1e-6f)
        val s = b.shifted(-5f, 7f)
        assertEquals(LabelBox(5f, 27f, 45f, 42f), s)
    }

    @Test fun eclipticToGalacticRoundTripSeparation() {
        // 좌표계 회전은 두 천체 사이의 각거리를 보존한다: 황도 여름지점과 은하 중심의 각거리
        val summer = SkyGuideLines.eclipticToEquatorial(90.0)
        val gc = SkyGuideLines.galacticToEquatorial(0.0, 0.0)
        val sep = Astronomy.angularSeparationRaDec(summer.raDeg, summer.decDeg, gc.raDeg, gc.decDeg)
        // 2026년 여름 지점(적경 90°, 적위 +23.44°)에서 은하 중심(적경 266.4°, 적위 -28.94°)까지 약 173.6°
        assertClose(173.63, sep, 1.0, "summer solstice to galactic center")
    }
}
