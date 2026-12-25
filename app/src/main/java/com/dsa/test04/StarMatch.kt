package com.dsa.test04

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tan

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
        // 평균은 화면 아래쪽 가로등·건물 불빛에 끌려가므로 중앙값으로 하늘 밝기를 본다.
        // (1.07은 평균 95 초과면 무조건 포기해, 지평선이 걸친 도심 프레임에서 검출이 막혔다)
        val median = medianLuminance(lum, w * h)
        if (median > 115.0) return emptyList() // 너무 밝은 장면: 별 검출 불가

        val threshold = max(100.0, median + 48.0)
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
                if (v - ring < 32.0) continue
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

    /** 휘도 히스토그램 중앙값(0..255). */
    fun medianLuminance(lum: IntArray, count: Int = lum.size): Double {
        val n = count.coerceIn(0, lum.size)
        if (n == 0) return 0.0
        val hist = IntArray(256)
        for (i in 0 until n) hist[lum[i].coerceIn(0, 255)]++
        var acc = 0
        val half = n / 2
        for (v in 0..255) {
            acc += hist[v]
            if (acc > half) return v.toDouble()
        }
        return 255.0
    }

    data class PooledFrame(val lum: IntArray, val width: Int, val height: Int)

    /**
     * 블록 최대값 축소. 평균 축소(createScaledBitmap)는 점광원인 별의 피크를
     * 블록 면적만큼 희석해 검출 임계값 아래로 떨어뜨리므로, 블록 안 최대값을
     * 남겨 피크를 보존한다.
     */
    fun maxPool(lum: IntArray, w: Int, h: Int, block: Int = 2): PooledFrame {
        if (block <= 1 || w < block || h < block || lum.size < w * h) {
            return PooledFrame(lum.copyOf(w * h), w, h)
        }
        val ow = w / block
        val oh = h / block
        val out = IntArray(ow * oh)
        for (oy in 0 until oh) {
            for (ox in 0 until ow) {
                var m = 0
                val baseX = ox * block
                val baseY = oy * block
                for (dy in 0 until block) {
                    val row = (baseY + dy) * w + baseX
                    for (dx in 0 until block) {
                        val v = lum[row + dx]
                        if (v > m) m = v
                    }
                }
                out[oy * ow + ox] = m
            }
        }
        return PooledFrame(out, ow, oh)
    }

    /**
     * 후면 메인 카메라(대각 화각 약 85도, 4:3 센서)의 긴 축 절반 tan 값.
     * tan(85/2) * 0.8 = 0.733. 화면 종횡비로 잘린(FILL_CENTER) 뒤에도
     * 긴 축 방향 화각은 이 값으로 유지된다고 본다.
     */
    const val TAN_HALF_LONG_AXIS = 0.733

    /** 화면 종횡비(w/h)에 대한 카메라 수평·수직 절반 화각의 tan 값 쌍. */
    fun cameraTanHalf(aspect: Double): DoubleArray {
        val a = if (aspect > 0.05 && aspect < 20.0) aspect else 0.5
        val tanH = TAN_HALF_LONG_AXIS * minOf(1.0, a)
        val tanV = TAN_HALF_LONG_AXIS * minOf(1.0, 1.0 / a)
        return doubleArrayOf(tanH, tanV)
    }

    /** 실제 카메라 수평 화각(도). 오버레이 선형 화각이 아니라 카메라 화각이다. */
    fun cameraHFovDeg(aspect: Double): Double =
        Math.toDegrees(2.0 * atan(cameraTanHalf(aspect)[0]))

    /** 실제 카메라 수직 화각(도). */
    fun cameraVFovDeg(aspect: Double): Double =
        Math.toDegrees(2.0 * atan(cameraTanHalf(aspect)[1]))

    /**
     * 별의 방위·고도를 카메라 직선투영(rectilinear) 정규화 좌표로 바꾼다.
     * 선형 투영(각도 비례)은 화면 가장자리에서 실제 카메라 위치와 수 도씩
     * 어긋나므로, 매칭용 예측과 오버레이 표시가 모두 이 투영을 쓴다.
     * zoomFactor는 오버레이 핀치 줌 전용 배율로, 1보다 크면 화각이 넓어져
     * 별이 중심 쪽으로 모인다(매칭 예측은 기본값 1). 화면 밖이거나
     * 카메라 뒤쪽이면 null.
     */
    fun projectRectilinear(
        starAzDeg: Double, starAltDeg: Double,
        camAzDeg: Double, camAltDeg: Double,
        rollDeg: Double, aspect: Double,
        zoomFactor: Double = 1.0
    ): DoubleArray? {
        val az = Math.toRadians(starAzDeg)
        val alt = Math.toRadians(starAltDeg)
        val sx = cos(alt) * sin(az)
        val sy = cos(alt) * cos(az)
        val sz = sin(alt)
        val caz = Math.toRadians(camAzDeg)
        val calt = Math.toRadians(camAltDeg)
        val fx = cos(calt) * sin(caz)
        val fy = cos(calt) * cos(caz)
        val fz = sin(calt)
        val forward = sx * fx + sy * fy + sz * fz
        val zoom = if (zoomFactor > 0.05) zoomFactor else 1.0
        // 줌아웃(zoom>1)에서는 화면 모서리가 중심에서 57도보다 멀어지므로
        // 절단 기준도 그만큼 늦춘다. zoom=1(매칭)에서는 기존 0.55 그대로다.
        if (forward < 0.55 / max(1.0, zoom)) return null // 중심에서 약 57도 이상 벗어남
        // 롤 0일 때 화면 오른쪽/위쪽 단위벡터 (동, 북, 위 좌표)
        val r0x = cos(caz); val r0y = -sin(caz); val r0z = 0.0
        // up0 = right0 x forward
        val u0x = r0y * fz - r0z * fy
        val u0y = r0z * fx - r0x * fz
        val u0z = r0x * fy - r0y * fx
        val roll = Math.toRadians(rollDeg)
        val cr = cos(roll); val sr = sin(roll)
        val right = (sx * r0x + sy * r0y + sz * r0z) * cr + (sx * u0x + sy * u0y + sz * u0z) * sr
        val up = -(sx * r0x + sy * r0y + sz * r0z) * sr + (sx * u0x + sy * u0y + sz * u0z) * cr
        val tanHalf = cameraTanHalf(aspect)
        val nx = 0.5 + (right / forward) / (2.0 * tanHalf[0] * zoom)
        val ny = 0.5 - (up / forward) / (2.0 * tanHalf[1] * zoom)
        return doubleArrayOf(nx, ny)
    }

    /** 자북 기준 방위각에 편각을 더해 진북 기준 방위각으로 바꾼다. */
    fun trueAzimuthDeg(magneticAzDeg: Double, declinationDeg: Double): Double {
        var v = (magneticAzDeg + declinationDeg) % 360.0
        if (v < 0) v += 360.0
        return v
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
        val tanHalfH = tan(Math.toRadians(hFovDeg / 2.0))
        val tanHalfV = tan(Math.toRadians(vFovDeg / 2.0))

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
                // 정규화 좌표 차이를 직선투영 역변환으로 각도 차이로 바꾼다.
                // (선형 곱셈은 가장자리에서 잔차를 부풀린다)
                val dx = Math.toDegrees(
                    atan((2.0 * detected[i].x - 1.0) * tanHalfH) -
                        atan((2.0 * p.x - 1.0) * tanHalfH)
                )
                val dy = Math.toDegrees(
                    atan((2.0 * detected[i].y - 1.0) * tanHalfV) -
                        atan((2.0 * p.y - 1.0) * tanHalfV)
                )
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
        // 도심에서는 옅은 예측 별이 빛공해에 묻혀 잡음 검출점과 짝지어지므로,
        // 절반 규칙만으로는 인라이어 4개짜리 정상 매치까지 기각됐다.
        // 인라이어가 4개 이상이면 절반에 못 미쳐도 수용한다(오매치는 호출 쪽
        // 연속 2회 확인이 막는다).
        if (inliers.size < 4 && inliers.size * 2 < offsets.size) return null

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

/**
 * 카메라 별 인식 자동 보정의 적용 판정(v1.12).
 *
 * - 카메라 프레임은 비동기로 처리되므로, 예측 시점과 비교 시점의 카메라 방향이
 *   달라진 프레임은 버린다(움직이는 중에 엉뚱한 보정이 누적되는 것을 막는다).
 * - 별 6개 이상이 RMS 0.2도 안으로 모인 강한 매치는 한 번 더 확인하지 않고 바로 적용한다.
 * - 그 밖에는 5초 안에 같은 오차(0.9도 이내)가 두 번 연속 들어오면 적용한다.
 */
object AutoMatchPolicy {
    const val CONFIRM_TOLERANCE_DEG = 0.9
    const val CONFIRM_WINDOW_MS = 5_000L
    const val MAX_ORIENTATION_DRIFT_DEG = 2.5
    const val HIGH_CONFIDENCE_MATCHES = 6
    const val HIGH_CONFIDENCE_RMS_DEG = 0.2
    const val MAX_RESIDUAL_DEG = 6.0

    enum class Decision { APPLY, PENDING, DISCARD }

    /** 강한 매치: 별 6개 이상, RMS 0.2도 이하, 오차가 탐색 범위(6도) 안. */
    fun isHighConfidence(res: StarMatch.Residual): Boolean =
        res.matches >= HIGH_CONFIDENCE_MATCHES &&
            res.rmsDeg <= HIGH_CONFIDENCE_RMS_DEG &&
            abs(res.dxDeg) <= MAX_RESIDUAL_DEG &&
            abs(res.dyDeg) <= MAX_RESIDUAL_DEG

    /** 예측 시점의 카메라 방향과 지금 방향의 각거리가 허용 드리프트 안인지. */
    fun isFrameStillValid(
        captureAzDeg: Double,
        captureAltDeg: Double,
        nowAzDeg: Double,
        nowAltDeg: Double,
        maxDriftDeg: Double = MAX_ORIENTATION_DRIFT_DEG
    ): Boolean =
        Astronomy.angularSeparationDeg(captureAltDeg, captureAzDeg, nowAltDeg, nowAzDeg) <= maxDriftDeg

    /**
     * 잔차 판정.
     * @param pendingAgeMs 이전 후보를 기록한 뒤 지난 시간(ms). 후보가 없으면 null.
     * @param driftValid 프레임을 잡은 뒤 카메라가 거의 움직이지 않았으면 true.
     */
    fun decide(
        res: StarMatch.Residual?,
        locked: Boolean,
        pendingDx: Double?,
        pendingDy: Double?,
        pendingAgeMs: Long?,
        driftValid: Boolean
    ): Decision {
        if (res == null) return Decision.DISCARD
        if (!driftValid) return Decision.DISCARD
        if (locked) return Decision.APPLY
        if (isHighConfidence(res)) return Decision.APPLY
        if (pendingDx != null && pendingDy != null && pendingAgeMs != null &&
            pendingAgeMs >= 0L && pendingAgeMs <= CONFIRM_WINDOW_MS &&
            hypot(res.dxDeg - pendingDx, res.dyDeg - pendingDy) <= CONFIRM_TOLERANCE_DEG
        ) return Decision.APPLY
        return Decision.PENDING
    }
}
