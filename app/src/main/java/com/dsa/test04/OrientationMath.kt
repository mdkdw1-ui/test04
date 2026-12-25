package com.dsa.test04

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

/** 카메라(기기 뒤쪽 -Z축)가 향하는 방향과 화면 기울기. */
data class CameraOrientation(
    val azimuthDeg: Float,
    val altitudeDeg: Float,
    val rollDeg: Float,
    val nearVertical: Boolean = false
)

/**
 * 자이로/자기 센서 회전행렬 계산 유틸. Android 클래스에 의존하지 않아 JVM 테스트가 가능하다.
 *
 * 관례:
 *  - 회전행렬 R(3x3, 행 우선)은 기기 좌표 -> 세계 좌표(동, 북, 위) 변환.
 *  - 후면 카메라는 기기의 -Z 방향을 바라본다. 화면 위쪽은 +Y, 화면 오른쪽은 +X.
 *  - 방위각(az)은 북=0, 동=90. 고도(alt)는 지평선=0, 천정=+90.
 *  - roll은 기기가 시계방향(오른쪽이 아래로) 기울면 음수, 반시계방향이면 양수.
 */
object OrientationMath {

    const val AXIS_X = 1
    const val AXIS_Y = 2
    const val AXIS_Z = 3
    const val AXIS_MINUS_X = AXIS_X or 0x80
    const val AXIS_MINUS_Y = AXIS_Y or 0x80
    const val AXIS_MINUS_Z = AXIS_Z or 0x80

    // Surface.ROTATION_* 값과 동일
    const val ROTATION_0 = 0
    const val ROTATION_90 = 1
    const val ROTATION_180 = 2
    const val ROTATION_270 = 3

    fun lerpAngle(a: Float, b: Float, t: Float): Float {
        var diff = b - a
        while (diff > 180f) diff -= 360f
        while (diff < -180f) diff += 360f
        return wrap360(a + t * diff)
    }

    fun wrap360(v: Float): Float {
        var r = v % 360f
        if (r < 0f) r += 360f
        return r
    }

    fun wrap180(v: Float): Float {
        var r = v % 360f
        if (r > 180f) r -= 360f
        if (r < -180f) r += 360f
        return r
    }

    /** 빠르게 움직일 때는 민감하게, 정지 시에는 부드럽게 보정하는 적응형 저역통과 계수. */
    fun adaptiveAlpha(angularSpeedDeg: Float, baseAlpha: Float = 0.14f): Float {
        val a = baseAlpha + abs(angularSpeedDeg) * 0.035f
        return a.coerceIn(baseAlpha, 0.85f)
    }

    /**
     * AOSP SensorManager.remapCoordinateSystem과 동일한 축 재매핑.
     * axisX/axisY는 새 좌표계의 X/Y축이 원래 좌표계의 어느 축과 일치하는지를 지정.
     */
    fun remapCoordinateSystem(inR: FloatArray, axisX: Int, axisY: Int): FloatArray {
        require(inR.size >= 9) { "3x3 행렬이 필요합니다" }
        val out = FloatArray(9)
        val x = (axisX and 0x3) - 1
        val y = (axisY and 0x3) - 1
        val zRaw = axisX xor axisY
        val z = (zRaw and 0x3) - 1
        if (x < 0 || y < 0 || z < 0 || x == y) return inR.copyOf(9)

        var zAxis = zRaw
        val axisYCalc = (z + 1) % 3
        val axisZCalc = (z + 2) % 3
        if (((x xor axisYCalc) or (y xor axisZCalc)) != 0) {
            zAxis = zAxis xor 0x80
        }
        val sx = axisX >= 0x80
        val sy = axisY >= 0x80
        val sz = zAxis >= 0x80
        for (row in 0 until 3) {
            val off = row * 3
            out[off + x] = if (sx) -inR[off + 0] else inR[off + 0]
            out[off + y] = if (sy) -inR[off + 1] else inR[off + 1]
            out[off + z] = if (sz) -inR[off + 2] else inR[off + 2]
        }
        return out
    }

    /** 화면 회전에 맞춰 센서 좌표계를 재매핑한다. */
    fun remapForDisplayRotation(inR: FloatArray, displayRotation: Int): FloatArray = when (displayRotation) {
        ROTATION_90 -> remapCoordinateSystem(inR, AXIS_Y, AXIS_MINUS_X)
        ROTATION_180 -> remapCoordinateSystem(inR, AXIS_MINUS_X, AXIS_MINUS_Y)
        ROTATION_270 -> remapCoordinateSystem(inR, AXIS_MINUS_Y, AXIS_X)
        else -> inR.copyOf(9)
    }

    /** 회전행렬로부터 후면 카메라의 방위각·고도·롤 계산. */
    fun cameraOrientationFromMatrix(r: FloatArray): CameraOrientation {
        // 카메라 방향 = 기기 -Z축의 세계 좌표 (동, 북, 위)
        val e = -r[2]
        val n = -r[5]
        val u = -r[8]
        val altRad = asin(u.coerceIn(-1f, 1f))
        var az = Math.toDegrees(atan2(e, n).toDouble()).toFloat()
        if (az < 0f) az += 360f
        val alt = Math.toDegrees(altRad.toDouble()).toFloat()
        val nearVertical = abs(alt) > 88f

        // 화면 위쪽(+Y) 벡터 (세계 좌표)
        val ux = r[1]
        val uy = r[4]
        val uz = r[7]
        // 카메라 기준 수평 오른쪽 = camDir x worldUp = (n, -e, 0)
        val rl = sqrt(e * e + n * n)
        var roll = 0f
        if (rl > 1e-4f) {
            val rx = n / rl
            val ry = -e / rl
            // 세계 위쪽을 카메라 평면에 투영: worldUp - u*camDir
            var px = -u * e
            var py = -u * n
            var pz = 1f - u * u
            val pl = sqrt(px * px + py * py + pz * pz)
            if (pl > 1e-4f) {
                px /= pl; py /= pl; pz /= pl
                val dotRight = ux * rx + uy * ry
                val dotUp = ux * px + uy * py + uz * pz
                roll = Math.toDegrees(atan2(-dotRight.toDouble(), dotUp.toDouble()).toDouble()).toFloat()
            }
        }
        return CameraOrientation(az, alt, roll, nearVertical)
    }

    /** 센서 로우패스 평균(가속도·자기장용). */
    fun lowPass(prev: FloatArray, raw: FloatArray, alpha: Float): FloatArray {
        for (i in 0 until 3) prev[i] += alpha * (raw[i] - prev[i])
        return prev
    }

    /** 4원소 회전벡터로부터 3x3 회전행렬 (AOSP 공식과 동일). */
    fun rotationMatrixFromVector(v: FloatArray): FloatArray {
        val q1 = v[0]
        val q2 = v[1]
        val q3 = v[2]
        val q0 = if (v.size >= 4) v[3] else {
            val t = 1f - q1 * q1 - q2 * q2 - q3 * q3
            if (t > 0f) sqrt(t) else 0f
        }
        val sqQ1 = 2 * q1 * q1
        val sqQ2 = 2 * q2 * q2
        val sqQ3 = 2 * q3 * q3
        val q1q2 = 2 * q1 * q2
        val q3q0 = 2 * q3 * q0
        val q1q3 = 2 * q1 * q3
        val q2q0 = 2 * q2 * q0
        val q2q3 = 2 * q2 * q3
        val q1q0 = 2 * q1 * q0
        return floatArrayOf(
            1 - sqQ2 - sqQ3, q1q2 - q3q0, q1q3 + q2q0,
            q1q2 + q3q0, 1 - sqQ1 - sqQ3, q2q3 - q1q0,
            q1q3 - q2q0, q2q3 + q1q0, 1 - sqQ1 - sqQ2
        )
    }
}

/**
 * 적응형 저역통과 필터. 짐벌락(수직 응시) 근처에서는 방위각·롤을 이전 값으로 고정해
 * 화면이 갑자기 튀는 현상을 막는다.
 *
 * v1.12: 손떨림으로 생기는 아주 작은 흔들림(기본 0.06도 미만)은 무시하는 deadband를
 * 두어, 폰을 세워 두었을 때 별 오버레이가 미세하게 떨리지 않게 한다. 짐벌락
 * 근처에서는 방위·롤의 큰 흔들림이 고도 필터 계수를 키우지 않도록 고도 변화만으로
 * 계수를 계산한다.
 */
class OrientationFilter(
    private val baseAlpha: Float = 0.14f,
    private val jitterDeadbandDeg: Float = 0.06f
) {
    var azimuthDeg: Float = Float.NaN
        private set
    var altitudeDeg: Float = Float.NaN
        private set
    var rollDeg: Float = Float.NaN
        private set
    var initialized: Boolean = false
        private set

    fun reset() {
        azimuthDeg = Float.NaN
        altitudeDeg = Float.NaN
        rollDeg = Float.NaN
        initialized = false
    }

    fun update(raw: CameraOrientation): CameraOrientation {
        if (!initialized || azimuthDeg.isNaN()) {
            azimuthDeg = OrientationMath.wrap360(raw.azimuthDeg)
            altitudeDeg = raw.altitudeDeg
            rollDeg = OrientationMath.wrap180(raw.rollDeg)
            initialized = true
            return current(raw.nearVertical)
        }
        val dAz = OrientationMath.wrap180(raw.azimuthDeg - azimuthDeg)
        val dAlt = raw.altitudeDeg - altitudeDeg
        val dRoll = OrientationMath.wrap180(raw.rollDeg - rollDeg)

        if (raw.nearVertical) {
            // 짐벌락: 방위각·롤은 유지하고 고도만 갱신
            if (abs(dAlt) < jitterDeadbandDeg) return current(true)
            val a = OrientationMath.adaptiveAlpha(abs(dAlt), baseAlpha)
            altitudeDeg += a * dAlt
            return current(true)
        }

        val speed = sqrt(dAz * dAz + dAlt * dAlt + dRoll * dRoll)
        if (speed < jitterDeadbandDeg) return current(false)
        val a = OrientationMath.adaptiveAlpha(speed, baseAlpha)
        azimuthDeg = OrientationMath.lerpAngle(azimuthDeg, raw.azimuthDeg, a)
        altitudeDeg += a * dAlt
        rollDeg = OrientationMath.lerpAngle(rollDeg + 180f, raw.rollDeg + 180f, a) - 180f
        return current(false)
    }

    private fun current(nearVertical: Boolean) = CameraOrientation(
        azimuthDeg = azimuthDeg,
        altitudeDeg = altitudeDeg,
        rollDeg = rollDeg,
        nearVertical = nearVertical
    )
}
