package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.tan

class StarMatchTest {

    private fun frameWithStars(w: Int, h: Int, bg: Int, stars: List<Pair<Int, Int>>): IntArray {
        val lum = IntArray(w * h) { bg }
        for ((x, y) in stars) {
            lum[y * w + x] = 240
            lum[y * w + x - 1] = 150
            lum[y * w + x + 1] = 150
            lum[(y - 1) * w + x] = 150
            lum[(y + 1) * w + x] = 150
        }
        return lum
    }

    @Test fun detectsPointStarsOnDarkSky() {
        val lum = frameWithStars(360, 640, 25, listOf(60 to 100, 180 to 300, 300 to 500))
        val found = StarMatch.detectBrightPoints(lum, 360, 640)
        assertEquals(3, found.size)
    }

    @Test fun brightSceneYieldsNothing() {
        val lum = frameWithStars(360, 640, 160, listOf(60 to 100, 180 to 300, 300 to 500))
        assertTrue(StarMatch.detectBrightPoints(lum, 360, 640).isEmpty())
    }

    @Test fun wideLightBlobIsRejected() {
        val w = 360; val h = 640
        val lum = IntArray(w * h) { 25 }
        for (y in 290..310) for (x in 170..190) lum[y * w + x] = 240
        assertTrue(StarMatch.detectBrightPoints(lum, w, h).isEmpty())
    }

    @Test fun residualRecoversCommonOffset() {
        val predicted = listOf(
            StarMatch.PredictedPoint("a", 0.25, 0.30, 0.5),
            StarMatch.PredictedPoint("b", 0.55, 0.45, 1.0),
            StarMatch.PredictedPoint("c", 0.75, 0.70, 1.5),
            StarMatch.PredictedPoint("d", 0.40, 0.80, 2.0)
        )
        // 화면 오차: 오른쪽 2도(화각 50도), 아래 1도(수직 화각 100도)를
        // 직선투영 좌표로 변환해 검출점을 만든다
        val tanH = tan(Math.toRadians(25.0))
        val tanV = tan(Math.toRadians(50.0))
        fun shiftX(x: Double, deg: Double): Double {
            val ang = kotlin.math.atan((2.0 * x - 1.0) * tanH) + Math.toRadians(deg)
            return 0.5 + tan(ang) / (2.0 * tanH)
        }
        fun shiftY(y: Double, deg: Double): Double {
            val ang = kotlin.math.atan((2.0 * y - 1.0) * tanV) + Math.toRadians(deg)
            return 0.5 + tan(ang) / (2.0 * tanV)
        }
        val detected = predicted.map {
            StarMatch.DetectedPoint(shiftX(it.x, 2.0), shiftY(it.y, 1.0), 230)
        }
        val r = StarMatch.estimateResidual(detected, predicted, 50.0, 100.0)
        assertNotNull(r)
        assertTrue(abs(r!!.dxDeg - 2.0) < 0.01)
        assertTrue(abs(r.dyDeg - 1.0) < 0.01)
        assertEquals(4, r.matches)
        val corr = StarMatch.correctionFor(r, 0.0)
        assertTrue(abs(corr[0] + 2.0) < 0.01) // 오른쪽에 보이면 방위 보정은 음수
        assertTrue(abs(corr[1] - 1.0) < 0.01) // 아래에 보이면 고도 보정은 양수
    }

    @Test fun scatteredDetectionsYieldNull() {
        val predicted = listOf(
            StarMatch.PredictedPoint("a", 0.25, 0.30, 0.5),
            StarMatch.PredictedPoint("b", 0.55, 0.45, 1.0),
            StarMatch.PredictedPoint("c", 0.75, 0.70, 1.5)
        )
        val detected = listOf(
            StarMatch.DetectedPoint(0.10, 0.10, 230),
            StarMatch.DetectedPoint(0.90, 0.20, 230),
            StarMatch.DetectedPoint(0.50, 0.90, 230)
        )
        assertNull(StarMatch.estimateResidual(detected, predicted, 50.0, 100.0))
    }

    @Test fun tooFewMatchesYieldNull() {
        val predicted = listOf(
            StarMatch.PredictedPoint("a", 0.25, 0.30, 0.5),
            StarMatch.PredictedPoint("b", 0.55, 0.45, 1.0),
            StarMatch.PredictedPoint("c", 0.75, 0.70, 1.5)
        )
        val detected = listOf(
            StarMatch.DetectedPoint(0.25, 0.30, 230),
            StarMatch.DetectedPoint(0.55, 0.45, 230)
        )
        assertNull(StarMatch.estimateResidual(detected, predicted, 50.0, 100.0))
    }

    @Test fun cameraFovMatchesPhonePortrait() {
        // Galaxy S24+ 세로 화면(종횡비 약 0.49): 수평 약 40도, 수직 약 72도
        val aspect = 1440.0 / 2920.0
        assertTrue(abs(StarMatch.cameraHFovDeg(aspect) - 39.8) < 0.6)
        assertTrue(abs(StarMatch.cameraVFovDeg(aspect) - 72.5) < 0.6)
        // 가로 화면에서는 수평이 긴 축 화각이 된다
        assertTrue(abs(StarMatch.cameraHFovDeg(2920.0 / 1440.0) - 72.5) < 0.6)
    }

    @Test fun rectilinearPredictionRecoversSensorError() {
        // 화면 전체에 흩어진 별 + 방위 2도/고도 1도 센서 오차.
        // 선형 투영 예측이면 잔차가 흩어져 null이 되던 조건이다.
        val aspect = 1440.0 / 2920.0
        val camAz = 180.0
        val camAlt = 40.0
        val offsets = listOf(
            -12.0 to 18.0, 10.0 to 22.0, -8.0 to -5.0, 12.0 to -10.0,
            0.0 to 5.0, -15.0 to -18.0, 6.0 to -20.0, 14.0 to 8.0
        )
        val predicted = ArrayList<StarMatch.PredictedPoint>()
        val detected = ArrayList<StarMatch.DetectedPoint>()
        for ((i, o) in offsets.withIndex()) {
            val starAz = camAz + o.first
            val starAlt = camAlt + o.second
            // 예측: 센서가 방위 +2도, 고도 +1도 틀어졌다고 가정
            val pp = StarMatch.projectRectilinear(starAz, starAlt, camAz + 2.0, camAlt + 1.0, 0.0, aspect)!!
            val dd = StarMatch.projectRectilinear(starAz, starAlt, camAz, camAlt, 0.0, aspect)!!
            predicted.add(StarMatch.PredictedPoint("s$i", pp[0], pp[1], 0.5 + i * 0.3))
            detected.add(StarMatch.DetectedPoint(dd[0], dd[1], 230))
        }
        val r = StarMatch.estimateResidual(
            detected, predicted,
            StarMatch.cameraHFovDeg(aspect), StarMatch.cameraVFovDeg(aspect)
        )
        assertNotNull(r)
        // 방위를 +2도 틀리면 별이 예측보다 오른쪽(dx>0), 고도를 +1도 틀리면
        // 별이 예측보다 위쪽(dy<0)에 보인다
        assertTrue(r!!.dxDeg > 1.2 && r.dxDeg < 2.6)
        assertTrue(r.dyDeg < -0.4 && r.dyDeg > -1.8)
        assertTrue(r.matches >= 6)
    }

    @Test fun trueAzimuthAppliesDeclination() {
        // 서울 편각 약 -9도: 자북 방위 189도는 진북 180도
        assertTrue(abs(StarMatch.trueAzimuthDeg(189.0, -9.0) - 180.0) < 0.001)
        assertTrue(abs(StarMatch.trueAzimuthDeg(5.0, -9.0) - 356.0) < 0.001)
    }

    @Test fun maxPoolPreservesStarPeak() {
        val w = 720; val h = 720
        val lum = IntArray(w * h) { 60 }
        lum[300 * w + 300] = 190
        val pooled = StarMatch.maxPool(lum, w, h, block = 2)
        assertEquals(360, pooled.width)
        assertEquals(190, pooled.lum.max())
    }

    @Test fun rectilinearOverlayPositionMatchesCameraAngle() {
        // 오버레이가 매칭 예측과 같은 직선투영을 쓰는지: 중심에서 위로
        // 30도 떨어진 별은 화면 좌표에서 역변환해도 정확히 30도여야 한다.
        // (선형 투영이면 약 2.4도 중심 쪽으로 그려졌다)
        val aspect = 1440.0 / 2920.0
        val pt = StarMatch.projectRectilinear(180.0, 70.0, 180.0, 40.0, 0.0, aspect)!!
        val tanV = StarMatch.cameraTanHalf(aspect)[1]
        val impliedDeg = Math.toDegrees(kotlin.math.atan((0.5 - pt[1]) * 2.0 * tanV))
        assertTrue(abs(impliedDeg - 30.0) < 0.01)
        assertTrue(abs(pt[0] - 0.5) < 0.001)
        // 핀치 줌아웃(zoomFactor=2)이면 중심에서의 거리가 절반이 된다
        val zoomed = StarMatch.projectRectilinear(180.0, 70.0, 180.0, 40.0, 0.0, aspect, 2.0)!!
        assertTrue(abs((0.5 - zoomed[1]) - (0.5 - pt[1]) / 2.0) < 0.001)
    }

    @Test fun fourInliersOutOfTenStillMatch() {
        // 도심: 예측 10개 중 4개만 같은 오차로 모이고 나머지는 잡음과
        // 짝지어져도, 인라이어 4개면 매치를 수용해야 한다(절반 규칙 완화)
        val hFov = 60.0; val vFov = 60.0
        val tanH = tan(Math.toRadians(hFov / 2.0))
        val tanV = tan(Math.toRadians(vFov / 2.0))
        fun shiftX(x: Double, deg: Double): Double {
            val ang = kotlin.math.atan((2.0 * x - 1.0) * tanH) + Math.toRadians(deg)
            return 0.5 + tan(ang) / (2.0 * tanH)
        }
        fun shiftY(y: Double, deg: Double): Double {
            val ang = kotlin.math.atan((2.0 * y - 1.0) * tanV) + Math.toRadians(deg)
            return 0.5 + tan(ang) / (2.0 * tanV)
        }
        val positions = listOf(
            0.20 to 0.15, 0.50 to 0.15, 0.80 to 0.15,
            0.20 to 0.40, 0.50 to 0.40, 0.80 to 0.40,
            0.20 to 0.65, 0.50 to 0.65, 0.80 to 0.65,
            0.50 to 0.90
        )
        val shifts = listOf(
            2.0 to 1.0, 2.0 to 1.0, 2.0 to 1.0, 2.0 to 1.0,
            -3.5 to 2.5, -3.5 to 2.5, -3.5 to 2.5,
            4.0 to -3.0, 4.0 to -3.0, 4.0 to -3.0
        )
        val predicted = positions.mapIndexed { i, p ->
            StarMatch.PredictedPoint("s$i", p.first, p.second, 0.5 + i * 0.2)
        }
        val detected = positions.mapIndexed { i, p ->
            StarMatch.DetectedPoint(shiftX(p.first, shifts[i].first), shiftY(p.second, shifts[i].second), 230)
        }
        val r = StarMatch.estimateResidual(detected, predicted, hFov, vFov)
        assertNotNull(r)
        assertEquals(4, r!!.matches)
        assertTrue(abs(r.dxDeg - 2.0) < 0.01)
        assertTrue(abs(r.dyDeg - 1.0) < 0.01)
    }

    @Test fun maxPoolBlock4PreservesStarPeak() {
        // 원본 프레임에서 block=4로 바로 줄여도 별 피크가 그대로 남아야 한다
        val w = 1440; val h = 2920
        val lum = IntArray(w * h) { 40 }
        lum[1000 * w + 700] = 235
        val pooled = StarMatch.maxPool(lum, w, h, block = 4)
        assertEquals(360, pooled.width)
        assertEquals(730, pooled.height)
        assertEquals(235, pooled.lum.max())
    }

    @Test fun citySkyWithBrightGroundStillDetects() {
        // 아래쪽 1/3이 밝은 건물/가로등(평균은 높음)이어도 중앙값이 어두우면 검출한다
        val w = 360; val h = 640
        val lum = IntArray(w * h) { idx -> if (idx / w > h * 2 / 3) 200 else 45 }
        for ((x, y) in listOf(60 to 80, 180 to 160, 300 to 240)) {
            lum[y * w + x] = 230
            lum[y * w + x - 1] = 140
            lum[y * w + x + 1] = 140
            lum[(y - 1) * w + x] = 140
            lum[(y + 1) * w + x] = 140
        }
        val found = StarMatch.detectBrightPoints(lum, w, h)
        assertEquals(3, found.size)
    }
}
