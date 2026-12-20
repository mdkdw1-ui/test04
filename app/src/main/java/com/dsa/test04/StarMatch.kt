package com.dsa.test04

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * 카메라 화면에서 밝은 별을 검출해 센서 계산 위치와의 오차를 추정하는 순수 로직.
 *
 * 도심 빛공해에서는 옅은 별이 묻히므로, 어두운 배경 위에서 점처럼 밝은
 * 피크만 골라낸다. 가로등·간판처럼 넓게 퍼진 밝은 덩어리는 주변 링과의
 * 밝기 차이 검사에서 걸러진다. 매치가 부족하거나 흩어지면 null을 돌려
 * 호출 쪽이 센서 방식 그대로 유지하게 한다.
 */
object StarMatch {

    /** 정규화 좌표(0..1)의 검출점. peak는 0..255 밝기. */
    data class DetectedPoint(val x: Double, val y: Double, val peak: Int)

    /** 정규화 좌표(0..1)의 카탈로그 예측 위치. */
    data class PredictedPoint(val name: String, val x: Double, val y: Double, val mag: Double)

    /**
     * 검출점이 예측 위치보다 화면에서 얼마나 벗어났는지(도 단위).
     * dxDeg > 0: 실제 별이 예측보다 오른쪽, dyDeg > 0: 실제 별이 예측보다 아래쪽.
     */
    data class Residual(val dxDeg: Double, val dyDeg: Double, val matches: Int, val rmsDeg: Double)

    /**
     * 휘도 배열(w*h, 0..255)에서 점처럼 밝은 피크를 검출한다.
     * 화면 전체가 밝으면(낮·실내) 빈 목록을 돌려 보정을 시도하지 않는다.
     */
    fun detectBrightPoints(lum: IntArray, w: Int, h: Int, maxPoints: Int = 40): List<DetectedPoint> {
        if (w < 32 || h < 32 || lum.size < w * h) return emptyList()
        var sum = 0L
        for (i in 0 until w * h) sum += lum[i]
        val mean = sum.toDouble() / (w * h)
        if (mean > 95.0) return emptyList() // 너무 밝은 장면: 별 검출 불가

        val threshold = max(105.0, mean + 55.0)
        val candidates = ArrayList<DetectedPoint>()
        val border = 6
        for (y in border until h - border) {
            val row = y * w
            for (x in border until w - border) {
                val v = lum[row + x]
                if (v < threshold) continue
                // 5x5 안에서 가장 밝은 점만(동률은 왼쪽·위쪽 우선으로 중복 방지)
                var isMax = true
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        if (dx == 0 && dy == 0) continue
                        val nv = lum[(y + dy) * w + (x + dx)]
                        if (nv > v || (nv == v && (dy < 0 || (dy == 0 && dx < 0)))) {
                            isMax = false
                            break
                        }
                    }
                    if (!isMax) break
                }
                if (!isMax) continue
                // 반경 4 링 평균과 비교: 점 광원만 통과, 넓은 빛 덩어리는 탈락
                var ringSum = 0
                var ringCount = 0
                var ringMax = 0
                for (k in 0 until 8) {
                    val rx = x + RING_DX[k]
                    val ry = y + RING_DY[k]
                    if (rx in 0 until w && ry in 0 until h) {
                        ringSum += lum[ry * w + rx]
                        if (lum[ry * w + rx] > ringMax) ringMax = lum[ry * w + rx]
                        ringCount++
                    }
                }
                if (ringCount == 0) continue
                val ring = ringSum.toDouble() / ringCount
                if (v - ring < 38.0) continue
                if (ring > v * 0.78) continue
                // 링 어느 방향이든 밝으면 넓은 빛 덩어리의 가장자리로 보고 탈락
                if (ringMax > v * 0.75) continue
                candidates.add(DetectedPoint(x.toDouble() / w, y.toDouble() / h, v))
            }
        }
        // 밝은 순으로, 너무 가까운 중복은 하나로 합친다
        candidates.sortByDescending { it.peak }
        val kept = ArrayList<DetectedPoint>()
        val minDist = 7.0 / max(w, h)
        for (c in candidates) {
            var dup = false
            for (k in kept) {
                if (hypot(c.x - k.x, c.y - k.y) < minDist) {
                    dup = true
                    break
                }
            }
            if (!dup) {
                kept.add(c)
                if (kept.size >= maxPoints) break
            }
        }
        return kept
    }

    private val RING_DX = intArrayOf(4, 3, 0, -3, -4, -3, 0, 3)
    private val RING_DY = intArrayOf(0, 3, 4, 3, 0, -3, -4, -3)

    /**
     * 예측 위치들과 검출점을 짝지어 공통 오차(중앙값)를 추정한다.
     * 짝이 3개 미만이거나 오차가 서로 흩어지면 null(센서 방식 유지).
     */
    fun estimateResidual(
        detected: List<DetectedPoint>,
        predicted: List<PredictedPoint>,
        hFovDeg: Double,
        vFovDeg: Double,
        maxResidualDeg: Double = 6.0
    ): Residual? {
        if (detected.size < 3 || predicted.size < 3) return null
        if (hFovDeg <= 0 || vFovDeg <= 0) return null

        // 밝은 예측 별부터 가장 가까운 검출점과 짝짓는다(검출점 재사용 금지)
        val used = BooleanArray(detected.size)
        val offsets = ArrayList<DoubleArray>() // [dxDeg, dyDeg]
        for (p in predicted.sortedBy { it.mag }) {
            var bestIdx = -1
            var bestDist = Double.MAX_VALUE
            var bestDx = 0.0
            var bestDy = 0.0
            for (i in detected.indices) {
                if (used[i]) continue
                val dx = (detected[i].x - p.x) * hFovDeg
                val dy = (detected[i].y - p.y) * vFovDeg
                val d = hypot(dx, dy)
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = i
                    bestDx = dx
                    bestDy = dy
                }
            }
            if (bestIdx >= 0 && bestDist <= maxResidualDeg) {
                used[bestIdx] = true
                offsets.add(doubleArrayOf(bestDx, bestDy))
            }
        }
        if (offsets.size < 3) return null

        val medDx = median(offsets.map { it[0] })
        val medDy = median(offsets.map { it[1] })
        val inliers = offsets.filter { hypot(it[0] - medDx, it[1] - medDy) <= 1.0 }
        if (inliers.size < 3) return null
        if (inliers.size * 2 < offsets.size) return null // 절반 이상이 한 오차로 모여야 신뢰

        val dx = median(inliers.map { it[0] })
        val dy = median(inliers.map { it[1] })
        var sq = 0.0
        for (o in inliers) sq += (o[0] - dx) * (o[0] - dx) + (o[1] - dy) * (o[1] - dy)
        val rms = kotlin.math.sqrt(sq / inliers.size)
        if (rms > 0.9) return null
        return Residual(dx, dy, inliers.size, rms)
    }

    /**
     * 화면 오차를 방위각·고도 보정량으로 바꾼다.
     * 별이 예측보다 오른쪽에 보이면 실제 카메라 방위는 센서값보다 작고,
     * 아래쪽에 보이면 실제 카메라 고도는 센서값보다 크다.
     */
    fun correctionFor(residual: Residual, camAltDeg: Double): DoubleArray {
        val cosAlt = kotlin.math.cos(Math.toRadians(camAltDeg)).coerceAtLeast(0.35)
        val azCorr = (-residual.dxDeg / cosAlt).coerceIn(-3.0, 3.0)
        val altCorr = residual.dyDeg.coerceIn(-3.0, 3.0)
        return doubleArrayOf(azCorr, altCorr)
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val n = sorted.size
        return if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
    }
}
