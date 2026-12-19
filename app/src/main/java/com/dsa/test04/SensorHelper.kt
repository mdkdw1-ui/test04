package com.dsa.test04

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * 자세 센서 래퍼.
 *  - 가능하면 TYPE_ROTATION_VECTOR(자이로+가속도+자기 융합)를 사용하고,
 *    없으면 가속도+자기장 저역통과 필터 경로로 폴백한다.
 *  - 화면 회전(가로/세로)에 맞춰 회전행렬을 재매핑하고, 적응형 저역통과 필터와
 *    짐벌락 보호를 적용한다.
 *  - register/unregister를 추적해 리스너 누수를 막는다.
 */
class SensorHelper(
    context: Context,
    private val onOrientation: (CameraOrientation) -> Unit
) : SensorEventListener {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gameRotationSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val filter = OrientationFilter()
    private val rotationMatrix = FloatArray(9)
    private val accelValues = FloatArray(3)
    private val magValues = FloatArray(3)
    private var hasAccel = false
    private var hasMag = false
    private var listening = false
    private var useRotationVector = false
    private var useGameRotationVector = false

    var displayRotation: Int = OrientationMath.ROTATION_0
        set(value) {
            if (field != value) {
                field = value
                filter.reset()
            }
        }

    val hasCompass: Boolean
        get() = rotationSensor != null || magnetometer != null

    fun start() {
        if (listening) return
        filter.reset()
        hasAccel = false
        hasMag = false
        listening = true
        useRotationVector = false
        useGameRotationVector = false

        val rv = rotationSensor
        if (rv != null) {
            useRotationVector = sensorManager.registerListener(this, rv, SensorManager.SENSOR_DELAY_GAME)
        }
        if (!useRotationVector) {
            val grv = gameRotationSensor
            if (grv != null) {
                useGameRotationVector = sensorManager.registerListener(this, grv, SensorManager.SENSOR_DELAY_GAME)
            }
        }
        if (!useRotationVector && !useGameRotationVector) {
            accelerometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
            magnetometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        }
        if (!useRotationVector && !useGameRotationVector && accelerometer == null && magnetometer == null) {
            listening = false
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        listening = false
        filter.reset()
    }

    fun isRunning(): Boolean = listening

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                val r = OrientationMath.rotationMatrixFromVector(event.values)
                r.copyInto(rotationMatrix)
                emit(rotationMatrix)
            }
            Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                val r = OrientationMath.rotationMatrixFromVector(event.values)
                r.copyInto(rotationMatrix)
                emit(rotationMatrix)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                OrientationMath.lowPass(accelValues, event.values, 0.25f)
                hasAccel = true
                computeFromAccelMag()
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                OrientationMath.lowPass(magValues, event.values, 0.25f)
                hasMag = true
                computeFromAccelMag()
            }
        }
    }

    private fun computeFromAccelMag() {
        if (!hasAccel || !hasMag) return
        val ok = SensorManager.getRotationMatrix(rotationMatrix, null, accelValues, magValues)
        if (ok) emit(rotationMatrix)
    }

    private fun emit(matrix: FloatArray) {
        val remapped = OrientationMath.remapForDisplayRotation(matrix, displayRotation)
        val raw = OrientationMath.cameraOrientationFromMatrix(remapped)
        val smooth = filter.update(raw)
        onOrientation(smooth)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // 정확도가 떨어졌다고 필터를 초기화하면 오히려 값이 튀므로, 기존 저역통과 흐름을 유지한다.
    }
}
