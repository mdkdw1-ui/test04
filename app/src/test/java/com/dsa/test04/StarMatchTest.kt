package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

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
        // 화면 오차: 오른쪽 2도(화각 50도), 아래 1도(수직 화각 100도)
        val detected = predicted.map {
            StarMatch.DetectedPoint(it.x + 2.0 / 50.0, it.y + 1.0 / 100.0, 230)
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
}
