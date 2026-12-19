package com.dsa.test04

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class StarOverlayView @JvmOverloads constructor(
context: Context,
attrs: AttributeSet? = null
) : View(context, attrs) {

var azimuth: Float = 0f
var altitude: Float = 0f
var roll: Float = 0f
var azOffset: Float = 0f
var nightMode: Boolean = false
var lat: Double = 0.0
var lon: Double = 0.0
var hasLocation: Boolean = false
var selectedConstellation: String? = null
var onConstellationTapped: ((String) -> Unit)? = null

private val hFovDeg = 65.0
private val constellationCenters = HashMap<String, PointF>()
private val starPoints = HashMap<String, PointF>()

private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
style = Paint.Style.STROKE
strokeWidth = 3f
}
private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
style = Paint.Style.FILL
}
private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
textAlign = Paint.Align.CENTER
textSize = 30f
}

init {
isClickable = true
}

fun updateOrientation(az: Float, alt: Float, r: Float) {
azimuth = az
altitude = alt
roll = r
invalidate()
}

private fun project(az: Double, alt: Double): PointF? {
if (width == 0 || height == 0) return null
val camAz = (azimuth + azOffset).toDouble()
val camAlt = altitude.toDouble()
var dAz = az - camAz
while (dAz > 180.0) dAz -= 360.0
while (dAz < -180.0) dAz += 360.0
val cosAlt = cos(Math.toRadians(camAlt))
val x = dAz * cosAlt
val y = alt - camAlt
val rollRad = Math.toRadians(-roll.toDouble())
val rx = x * cos(rollRad) - y * sin(rollRad)
val ry = x * sin(rollRad) + y * cos(rollRad)
val vFovDeg = hFovDeg * height / width
if (Math.abs(rx) > hFovDeg / 2 || Math.abs(ry) > vFovDeg / 2) return null
val sx = (width / 2.0 + rx / hFovDeg * width).toFloat()
val sy = (height / 2.0 - ry / vFovDeg * height).toFloat()
return PointF(sx, sy)
}

override fun onDraw(canvas: Canvas) {
super.onDraw(canvas)
constellationCenters.clear()
starPoints.clear()
if (!hasLocation || width == 0 || height == 0) return

val now = System.currentTimeMillis()

for (star in StarData.stars) {
val altAz = Astronomy.computeAltAz(star.raHours, star.decDeg, lat, lon, now)
val alt = altAz.first
val az = altAz.second
if (alt < -5.0) continue
val p = project(az, alt) ?: continue
starPoints[star.name] = p
}

for (c in StarData.constellations) {
val selected = c.name == selectedConstellation
val color = constellationColor(selected)
linePaint.color = color
linePaint.strokeWidth = if (selected) 6f else 3f
for (line in c.lines) {
val p1 = starPoints[line.first] ?: continue
val p2 = starPoints[line.second] ?: continue
canvas.drawLine(p1.x, p1.y, p2.x, p2.y, linePaint)
}
val pts = c.lines.flatMap { listOf(it.first, it.second) }
.distinct()
.mapNotNull { starPoints[it] }
if (pts.isNotEmpty()) {
val cx = pts.map { it.x }.average().toFloat()
val cy = pts.map { it.y }.average().toFloat()
constellationCenters[c.name] = PointF(cx, cy)
textPaint.color = color
canvas.drawText(c.koreanName, cx, cy - 12f, textPaint)
}
}

for (star in StarData.stars) {
val p = starPoints[star.name] ?: continue
val base = (6.0 - star.mag).coerceIn(1.0, 6.0).toFloat()
val radius = base * 1.6f
val alpha = when {
star.mag < 1.5 -> 255
star.mag < 2.5 -> 220
star.mag < 3.5 -> 170
else -> 120
}
starPaint.color = if (nightMode) Color.argb(alpha, 255, 90, 90)
else Color.argb(alpha, 255, 255, 255)
canvas.drawCircle(p.x, p.y, radius, starPaint)
}
}

private fun constellationColor(selected: Boolean): Int {
return if (nightMode) {
if (selected) Color.rgb(255, 90, 90) else Color.rgb(190, 50, 50)
} else {
if (selected) Color.rgb(255, 220, 120) else Color.rgb(130, 190, 255)
}
}

override fun onTouchEvent(event: MotionEvent): Boolean {
if (event.action == MotionEvent.ACTION_DOWN) {
val x = event.x.toDouble()
val y = event.y.toDouble()
val density = resources.displayMetrics.density

var hitStar: Star? = null
var starDist = 40f * density
for (star in StarData.stars) {
val p = starPoints[star.name] ?: continue
val d = hypot(x - p.x, y - p.y).toFloat()
if (d < starDist) {
starDist = d
hitStar = star
}
}
if (hitStar != null) {
val cname = hitStar.constellation
selectedConstellation = cname
onConstellationTapped?.invoke(cname)
invalidate()
return true
}

var hitConst: String? = null
var constDist = 130f * density
for ((name, center) in constellationCenters) {
val d = hypot(x - center.x, y - center.y).toFloat()
if (d < constDist) {
constDist = d
hitConst = name
}
}
if (hitConst != null) {
selectedConstellation = hitConst
onConstellationTapped?.invoke(hitConst)
invalidate()
return true
}
}
return super.onTouchEvent(event)
}
}
