package com.dsa.test04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class OrientationMathTest {

    private fun assertClose(expected: Double, actual: Double, tolerance: Double, msg: String = "") {
        assertTrue("$msg expected=$expected actual=$actual tol=$tolerance", abs(expected - actual) <= tolerance)
    }

    /** 기기 축 3개(세계 좌표계 동/북/위 성분)로 3x3 회전행렬 생성. */
    private fun matrixFromAxes(x: DoubleArray, y: DoubleArray, z: DoubleArray): FloatArray = floatArrayOf(
        x[0].toFloat(), y[0].toFloat(), z[0].toFloat(),
        x[1].toFloat(), y[1].toFloat(), z[1].toFloat(),
        x[2].toFloat(), y[2].toFloat(), z[2].toFloat()
    )

    private fun degrees(d: Double) = Math.toRadians(d)

    @Test fun flatPhoneLooksStraightDown() {
        // 화면을 위로 향해 눕힌 상태: X=동, Y=북, Z=위 -> 후면 카메라는 아래를 본다
        val r = matrixFromAxes(
            doubleArrayOf(1.0, 0.0, 0.0),
            doubleArrayOf(0.0, 1.0, 0.0),
            doubleArrayOf(0.0, 0.0, 1.0)
        )
        val o = OrientationMath.cameraOrientationFromMatrix(r)
        assertClose(-90.0, o.altitudeDeg.toDouble(), 0.01)
        assertTrue(o.nearVertical)
    }

    @Test fun uprightFacingNorth() {
        val r = matrixFromAxes(
            doubleArrayOf(1.0, 0.0, 0.0),   // X=동
            doubleArrayOf(0.0, 0.0, 1.0),   // Y=위
            doubleArrayOf(0.0, -1.0, 0.0)   // Z=남 -> 카메라는 북
        )
        val o = OrientationMath.cameraOrientationFromMatrix(r)
        assertClose(0.0, o.azimuthDeg.toDouble(), 0.01)
        assertClose(0.0, o.altitudeDeg.toDouble(), 0.01)
        assertClose(0.0, o.rollDeg.toDouble(), 0.01)
        assertFalse(o.nearVertical)
    }

    @Test fun uprightFacingEastNorthSouthWest() {
        val up = doubleArrayOf(0.0, 0.0, 1.0)
        data class Case(val x: DoubleArray, val z: DoubleArray, val az: Double)
        val cases = listOf(
            Case(doubleArrayOf(0.0, -1.0, 0.0), doubleArrayOf(-1.0, 0.0, 0.0), 90.0),  // 동
            Case(doubleArrayOf(-1.0, 0.0, 0.0), doubleArrayOf(0.0, 1.0, 0.0), 180.0),  // 남
            Case(doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(1.0, 0.0, 0.0), 270.0)    // 서
        )
        for (c in cases) {
            val o = OrientationMath.cameraOrientationFromMatrix(matrixFromAxes(c.x, up, c.z))
            assertClose(c.az, o.azimuthDeg.toDouble(), 0.01, "az ${c.az}")
            assertClose(0.0, o.altitudeDeg.toDouble(), 0.01)
            assertClose(0.0, o.rollDeg.toDouble(), 0.01)
        }
    }

    @Test fun tiltedUpThirtyDegreesFacingNorth() {
        val t = degrees(30.0)
        val r = matrixFromAxes(
            doubleArrayOf(1.0, 0.0, 0.0),
            doubleArrayOf(0.0, -sin(t), cos(t)),
            doubleArrayOf(0.0, -cos(t), -sin(t))
        )
        val o = OrientationMath.cameraOrientationFromMatrix(r)
        assertClose(0.0, o.azimuthDeg.toDouble(), 0.01)
        assertClose(30.0, o.altitudeDeg.toDouble(), 0.01)
        assertClose(0.0, o.rollDeg.toDouble(), 0.01)
    }

    @Test fun tiltedDownTwentyDegreesFacingNorth() {
        val t = degrees(20.0)
        val r = matrixFromAxes(
            doubleArrayOf(1.0, 0.0, 0.0),
            doubleArrayOf(0.0, sin(t), cos(t)),
            doubleArrayOf(0.0, -cos(t), sin(t))
        )
        val o = OrientationMath.cameraOrientationFromMatrix(r)
        assertClose(0.0, o.azimuthDeg.toDouble(), 0.01)
        assertClose(-20.0, o.altitudeDeg.toDouble(), 0.01)
        assertClose(0.0, o.rollDeg.toDouble(), 0.01)
    }

    @Test fun rollClockwiseIsNegative() {
        val t = degrees(20.0)
        val r = matrixFromAxes(
            doubleArrayOf(cos(t), 0.0, -sin(t)),
            doubleArrayOf(sin(t), 0.0, cos(t)),
            doubleArrayOf(0.0, -1.0, 0.0)
        )
        val o = OrientationMath.cameraOrientationFromMatrix(r)
        assertClose(0.0, o.azimuthDeg.toDouble(), 0.01)
        assertClose(0.0, o.altitudeDeg.toDouble(), 0.01)
        assertClose(-20.0, o.rollDeg.toDouble(), 0.01)
    }

    @Test fun rollCounterClockwiseIsPositive() {
        val t = degrees(15.0)
        val r = matrixFromAxes(
            doubleArrayOf(cos(t), 0.0, sin(t)),
            doubleArrayOf(-sin(t), 0.0, cos(t)),
            doubleArrayOf(0.0, -1.0, 0.0)
        )
        val o = OrientationMath.cameraOrientationFromMatrix(r)
        assertClose(0.0, o.azimuthDeg.toDouble(), 0.01)
        assertClose(0.0, o.altitudeDeg.toDouble(), 0.01)
        assertClose(15.0, o.rollDeg.toDouble(), 0.01)
    }

    @Test fun combinedYaw45AndTiltUp25() {
        val azR = degrees(45.0)
        val altR = degrees(25.0)
        val camDir = doubleArrayOf(sin(azR) * cos(altR), cos(azR) * cos(altR), sin(altR))
        val z = doubleArrayOf(-camDir[0], -camDir[1], -camDir[2])
        val x = doubleArrayOf(cos(azR), -sin(azR), 0.0)
        // Y = Z x X
        val y = doubleArrayOf(
            z[1] * x[2] - z[2] * x[1],
            z[2] * x[0] - z[0] * x[2],
            z[0] * x[1] - z[1] * x[0]
        )
        val o = OrientationMath.cameraOrientationFromMatrix(matrixFromAxes(x, y, z))
        assertClose(45.0, o.azimuthDeg.toDouble(), 0.02)
        assertClose(25.0, o.altitudeDeg.toDouble(), 0.02)
        assertClose(0.0, o.rollDeg.toDouble(), 0.02)
    }

    @Test fun nearVerticalDetectedAboveEightyEightDegrees() {
        val t = degrees(89.0)
        val r = matrixFromAxes(
            doubleArrayOf(1.0, 0.0, 0.0),
            doubleArrayOf(0.0, -sin(t), cos(t)),
            doubleArrayOf(0.0, -cos(t), -sin(t))
        )
        val o = OrientationMath.cameraOrientationFromMatrix(r)
        assertTrue(o.nearVertical)
        assertClose(89.0, o.altitudeDeg.toDouble(), 0.01)
    }

    @Test fun lerpAngleWrapsAroundZero() {
        assertClose(0.0, OrientationMath.lerpAngle(350f, 10f, 0.5f).toDouble(), 0.01)
        assertClose(0.0, OrientationMath.lerpAngle(10f, 350f, 0.5f).toDouble(), 0.01)
        assertClose(355.0, OrientationMath.lerpAngle(350f, 10f, 0.25f).toDouble(), 0.01)
        assertClose(5.0, OrientationMath.lerpAngle(350f, 10f, 0.75f).toDouble(), 0.01)
        assertClose(90.0, OrientationMath.lerpAngle(0f, 180f, 0.5f).toDouble(), 0.01)
    }

    @Test fun wrapFunctions() {
        assertClose(0.0, OrientationMath.wrap360(360f).toDouble(), 1e-4)
        assertClose(350.0, OrientationMath.wrap360(-10f).toDouble(), 1e-4)
        assertClose(10.0, OrientationMath.wrap360(370f).toDouble(), 1e-4)
        assertClose(-170.0, OrientationMath.wrap180(190f).toDouble(), 1e-4)
        assertClose(170.0, OrientationMath.wrap180(-190f).toDouble(), 1e-4)
    }

    @Test fun adaptiveAlphaGrowsWithSpeedAndIsClamped() {
        assertClose(0.14, OrientationMath.adaptiveAlpha(0f, 0.14f).toDouble(), 1e-5)
        assertTrue(OrientationMath.adaptiveAlpha(10f, 0.14f) > OrientationMath.adaptiveAlpha(1f, 0.14f))
        assertClose(0.85, OrientationMath.adaptiveAlpha(500f, 0.14f).toDouble(), 1e-5)
        assertTrue(OrientationMath.adaptiveAlpha(-5f, 0.14f) >= 0.14f)
    }

    @Test fun lowPassMovesTowardRaw() {
        val prev = floatArrayOf(0f, 0f, 0f)
        OrientationMath.lowPass(prev, floatArrayOf(10f, 20f, 30f), 0.25f)
        assertClose(2.5, prev[0].toDouble(), 1e-4)
        assertClose(5.0, prev[1].toDouble(), 1e-4)
        assertClose(7.5, prev[2].toDouble(), 1e-4)
    }

    @Test fun rotationMatrixFromIdentityQuaternion() {
        val m = OrientationMath.rotationMatrixFromVector(floatArrayOf(0f, 0f, 0f, 1f))
        val expected = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        for (i in 0 until 9) assertClose(expected[i].toDouble(), m[i].toDouble(), 1e-5, "idx $i")
    }

    @Test fun rotationMatrixFrom3ElementVectorNormalizes() {
        // 3원소 회전벡터: q0 = sqrt(1 - q1^2 - q2^2 - q3^2)
        val half = Math.sqrt(0.5).toFloat()
        val m = OrientationMath.rotationMatrixFromVector(floatArrayOf(0f, 0f, half))
        // Z축 45도 회전
        assertClose(0.0, m[0].toDouble(), 1e-4)
        assertClose(-1.0, m[1].toDouble(), 1e-4)
        assertClose(1.0, m[3].toDouble(), 1e-4)
        assertClose(0.0, m[4].toDouble(), 1e-4)
        assertClose(1.0, m[8].toDouble(), 1e-4)
    }

    @Test fun remapRotationZeroIsIdentity() {
        val r = floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f, 0.7f, 0.8f, 0.9f)
        val out = OrientationMath.remapForDisplayRotation(r, OrientationMath.ROTATION_0)
        for (i in 0 until 9) assertClose(r[i].toDouble(), out[i].toDouble(), 1e-6, "idx $i")
        assertTrue(out !== r)
    }

    @Test fun remapMatchesAospAxisPermutations() {
        val id = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        val r90 = OrientationMath.remapForDisplayRotation(id, OrientationMath.ROTATION_90)
        // col0 = -old col1, col1 = old col0 -> rows [[0,1,0],[-1,0,0],[0,0,1]]
        val exp90 = floatArrayOf(0f, 1f, 0f, -1f, 0f, 0f, 0f, 0f, 1f)
        for (i in 0 until 9) assertClose(exp90[i].toDouble(), r90[i].toDouble(), 1e-6, "90 idx $i")

        val r180 = OrientationMath.remapForDisplayRotation(id, OrientationMath.ROTATION_180)
        val exp180 = floatArrayOf(-1f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 1f)
        for (i in 0 until 9) assertClose(exp180[i].toDouble(), r180[i].toDouble(), 1e-6, "180 idx $i")

        val r270 = OrientationMath.remapForDisplayRotation(id, OrientationMath.ROTATION_270)
        val exp270 = floatArrayOf(0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
        for (i in 0 until 9) assertClose(exp270[i].toDouble(), r270[i].toDouble(), 1e-6, "270 idx $i")
    }

    @Test fun landscapeRotationKeepsCameraLevel() {
        // 세로 정면(북) 상태에서 기기를 반시계 90도 돌린 가로 자세:
        // 자연 좌표계 X(오른쪽)=위, Y(위쪽)=서, Z(화면 밖)=남. ROTATION_90으로 재매핑하면 정면(고도 0, 롤 0)이어야 한다.
        val r = matrixFromAxes(
            doubleArrayOf(0.0, 0.0, 1.0),
            doubleArrayOf(-1.0, 0.0, 0.0),
            doubleArrayOf(0.0, -1.0, 0.0)
        )
        val remapped = OrientationMath.remapForDisplayRotation(r, OrientationMath.ROTATION_90)
        val o = OrientationMath.cameraOrientationFromMatrix(remapped)
        assertClose(0.0, o.altitudeDeg.toDouble(), 0.02)
        assertClose(0.0, o.rollDeg.toDouble(), 0.02)
        // 카메라는 여전히 북쪽을 향한다
        assertClose(0.0, o.azimuthDeg.toDouble(), 0.02)
    }

    @Test fun remapWithInvalidAxesReturnsCopy() {
        val r = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        val out = OrientationMath.remapCoordinateSystem(r, OrientationMath.AXIS_X, OrientationMath.AXIS_X)
        for (i in 0 until 9) assertClose(r[i].toDouble(), out[i].toDouble(), 1e-6, "idx $i")
        assertTrue(out !== r)
    }

    @Test fun filterInitializesToFirstReading() {
        val f = OrientationFilter()
        assertFalse(f.initialized)
        val out = f.update(CameraOrientation(123f, 24f, -5f))
        assertTrue(f.initialized)
        assertClose(123.0, out.azimuthDeg.toDouble(), 1e-4)
        assertClose(24.0, out.altitudeDeg.toDouble(), 1e-4)
        assertClose(-5.0, out.rollDeg.toDouble(), 1e-4)
    }

    @Test fun filterConvergesToSteadyReading() {
        val f = OrientationFilter()
        f.update(CameraOrientation(0f, 0f, 0f))
        var last: CameraOrientation = f.update(CameraOrientation(90f, 10f, 0f))
        repeat(40) { last = f.update(CameraOrientation(90f, 10f, 0f)) }
        assertClose(90.0, last.azimuthDeg.toDouble(), 0.1)
        assertClose(10.0, last.altitudeDeg.toDouble(), 0.1)
    }

    @Test fun filterWrapsAzimuthAcrossNorth() {
        val f = OrientationFilter()
        f.update(CameraOrientation(355f, 0f, 0f))
        var last = f.update(CameraOrientation(5f, 0f, 0f))
        repeat(30) { last = f.update(CameraOrientation(5f, 0f, 0f)) }
        val diffTo5 = minOf(abs(last.azimuthDeg - 5f), 360f - abs(last.azimuthDeg - 5f))
        assertTrue("az ${last.azimuthDeg}", diffTo5 < 0.5f)
        // 180도 반대 방향으로 튀지 않았는지
        assertFalse(last.azimuthDeg in 100f..260f)
    }

    @Test fun filterHoldsAzimuthAndRollNearGimbalLock() {
        val f = OrientationFilter()
        f.update(CameraOrientation(120f, 40f, 3f))
        val out = f.update(CameraOrientation(200f, 88.5f, -30f, nearVertical = true))
        assertClose(120.0, out.azimuthDeg.toDouble(), 0.01)
        assertClose(3.0, out.rollDeg.toDouble(), 0.01)
        assertTrue("alt should move up: ${out.altitudeDeg}", out.altitudeDeg > 40f)
    }

    @Test fun filterResetClearsState() {
        val f = OrientationFilter()
        f.update(CameraOrientation(10f, 10f, 10f))
        f.reset()
        assertFalse(f.initialized)
        val out = f.update(CameraOrientation(200f, 15f, -20f))
        assertClose(200.0, out.azimuthDeg.toDouble(), 1e-4)
    }

    @Test fun filterRollWrapsAcrossPlusMinus180() {
        val f = OrientationFilter()
        f.update(CameraOrientation(0f, 0f, 179f))
        var last = f.update(CameraOrientation(0f, 0f, -179f))
        repeat(30) { last = f.update(CameraOrientation(0f, 0f, -179f)) }
        val diff = minOf(abs(last.rollDeg + 179f), abs(last.rollDeg - 181f))
        assertTrue("roll ${last.rollDeg}", diff < 0.6f)
    }
}
