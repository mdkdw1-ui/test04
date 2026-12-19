package com.dsa.test04

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

class SensorHelper(
context: Context,
private val onOrientation: (azimuth: Float, pitch: Float, roll: Float) -> Unit
) : SensorEventListener {

private val sensorManager =
context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
private val magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

private val accelValues = FloatArray(3)
private val magValues = FloatArray(3)
private var hasAccel = false
private var hasMag = false

private var filteredAz = Float.NaN
private var filteredPitch = Float.NaN
private var filteredRoll = Float.NaN
private val alpha = 0.15f

fun start() {
sensorManager.unregisterListener(this)
accelerometer?.let {
sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
}
magnetometer?.let {
sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
}
}

fun stop() {
sensorManager.unregisterListener(this)
}

override fun onSensorChanged(event: SensorEvent) {
when (event.sensor.type) {
Sensor.TYPE_ACCELEROMETER -> {
event.values.copyInto(accelValues)
hasAccel = true
}
Sensor.TYPE_MAGNETIC_FIELD -> {
event.values.copyInto(magValues)
hasMag = true
}
}
if (hasAccel && hasMag) {
val rotation = FloatArray(9)
val inclination = FloatArray(9)
if (SensorManager.getRotationMatrix(rotation, inclination, accelValues, magValues)) {
val orientation = FloatArray(3)
SensorManager.getOrientation(rotation, orientation)
var az = Math.toDegrees(orientation[0].toDouble()).toFloat()
if (az < 0f) az += 360f
val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
val roll = Math.toDegrees(orientation[2].toDouble()).toFloat()

filteredAz = if (filteredAz.isNaN()) az else lerpAngle(filteredAz, az, alpha)
filteredPitch = if (filteredPitch.isNaN()) pitch
else filteredPitch + alpha * (pitch - filteredPitch)
filteredRoll = if (filteredRoll.isNaN()) roll
else filteredRoll + alpha * (roll - filteredRoll)

onOrientation(filteredAz, filteredPitch, filteredRoll)
}
}
}

override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

private fun lerpAngle(a: Float, b: Float, t: Float): Float {
var diff = b - a
while (diff > 180f) diff -= 360f
while (diff < -180f) diff += 360f
var r = a + t * diff
if (r < 0f) r += 360f
if (r >= 360f) r -= 360f
return r
}
}
