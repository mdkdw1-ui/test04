package com.dsa.test04

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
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
    var showLabels: Boolean = true
    var showLines: Boolean = true
    var lat: Double = 0.0
    var lon: Double = 0.0
    var hasLocation: Boolean = false
    var selectedConstellation: String? = null
    var onConstellationTapped: ((String) -> Unit)? = null
    var onHudChanged: ((az: Float, alt: Float, visible: Int, nearest: String?) -> Unit)? = null

    private val hFovDeg = 65.0
    private val constellationCenters = HashMap<String, PointF>()
    private val constellationAltAz = HashMap<String, Pair<Double, Double>>()
    private val starPoints = HashMap<String, PointF>()
    private var lastHudSecond = -1L

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val horizonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    private val reticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    init { isClickable = true }

    fun updateOrientation(az: Float, alt: Float, r: Float) {
        azimuth = az; altitude = alt; roll = r; invalidate()
    }

    private fun project(az: Double, alt: Double, clamp: Boolean = false): PointF? {
        if (width == 0 || height == 0) return null
        val camAz = (azimuth + azOffset).toDouble()
        val camAlt = altitude.toDouble()
        var dAz = az - camAz
        while (dAz > 180.0) dAz -= 360.0
        while (dAz < -180.0) dAz += 360.0
        val x = dAz * cos(Math.toRadians(camAlt))
        val y = alt - camAlt
        val rollRad = Math.toRadians(-roll.toDouble())
        var rx = x * cos(rollRad) - y * sin(rollRad)
        var ry = x * sin(rollRad) + y * cos(rollRad)
        val vFovDeg = hFovDeg * height / width
        if (!clamp && (Math.abs(rx) > hFovDeg / 2 + 4 || Math.abs(ry) > vFovDeg / 2 + 4)) return null
        if (clamp) {
            rx = rx.coerceIn(-hFovDeg / 2 + 6, hFovDeg / 2 - 6)
            ry = ry.coerceIn(-vFovDeg / 2 + 6, vFovDeg / 2 - 6)
        }
        val sx = (width / 2.0 + rx / hFovDeg * width).toFloat()
        val sy = (height / 2.0 - ry / vFovDeg * height).toFloat()
        return PointF(sx, sy)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        constellationCenters.clear(); starPoints.clear(); constellationAltAz.clear()
        val density = resources.displayMetrics.density
        if (width == 0 || height == 0) return

        drawHorizon(canvas, density)
        drawReticle(canvas, density)

        if (!hasLocation) {
            drawCenterMessage(canvas, "위치를 확인하는 중입니다", density)
            return
        }

        val now = System.currentTimeMillis()
        for (star in StarData.stars) {
            val altAz = Astronomy.computeAltAz(star.raHours, star.decDeg, lat, lon, now)
            if (altAz.first < -5.0) continue
            val p = project(altAz.second, altAz.first) ?: continue
            starPoints[star.name] = p
        }

        var visibleCount = 0
        var nearestName: String? = null
        var nearestDist = Double.MAX_VALUE
        val camAz = (azimuth + azOffset).toDouble()

        for (c in StarData.constellations) {
            // 별자리 중심(평균 적경/적위) 고도·방위
            val memberStars = StarData.stars.filter { it.constellation == c.name }
            if (memberStars.isNotEmpty()) {
                val ra = memberStars.map { it.raHours }.average()
                val dec = memberStars.map { it.decDeg }.average()
                val aa = Astronomy.computeAltAz(ra, dec, lat, lon, now)
                constellationAltAz[c.name] = aa
                var dAz = aa.second - camAz
                while (dAz > 180) dAz -= 360; while (dAz < -180) dAz += 360
                val dist = hypot(dAz, aa.first - altitude)
                if (aa.first > 0 && dist < nearestDist) { nearestDist = dist; nearestName = c.koreanName }
            }

            val pts = c.lines.flatMap { listOf(it.first, it.second) }.distinct()
                .mapNotNull { starPoints[it] }
            if (pts.size < 2) continue
            visibleCount++
            val selected = c.name == selectedConstellation
            val color = constellationColor(selected)

            if (showLines) {
                // 글로우 라인 + 본선
                linePaint.color = Color.argb(if (selected) 90 else 45, Color.red(color), Color.green(color), Color.blue(color))
                linePaint.strokeWidth = (if (selected) 9f else 6f) * density * 0.6f
                for (line in c.lines) {
                    val p1 = starPoints[line.first] ?: continue
                    val p2 = starPoints[line.second] ?: continue
                    canvas.drawLine(p1.x, p1.y, p2.x, p2.y, linePaint)
                }
                linePaint.color = color
                linePaint.strokeWidth = (if (selected) 3.2f else 2f) * density * 0.7f
                for (line in c.lines) {
                    val p1 = starPoints[line.first] ?: continue
                    val p2 = starPoints[line.second] ?: continue
                    canvas.drawLine(p1.x, p1.y, p2.x, p2.y, linePaint)
                }
            }

            val cx = pts.map { it.x }.average().toFloat()
            val cy = pts.map { it.y }.average().toFloat()
            constellationCenters[c.name] = PointF(cx, cy)
            if (showLabels) drawLabel(canvas, c.koreanName, cx, cy - 18f * density, color, selected, density)
        }

        // 별 (글로우 + 코어 + 밝은 별 십자 광채)
        for (star in StarData.stars) {
            val p = starPoints[star.name] ?: continue
            val base = (6.0 - star.mag).coerceIn(1.0, 6.0).toFloat()
            val radius = base * 1.5f * density * 0.75f
            val alpha = when {
                star.mag < 1.5 -> 255; star.mag < 2.5 -> 225; star.mag < 3.5 -> 180; else -> 130
            }
            val r = if (nightMode) 255 else 255
            val g = if (nightMode) 110 else 248
            val b = if (nightMode) 110 else 230
            glowPaint.color = Color.argb(alpha / 4, r, g, b)
            canvas.drawCircle(p.x, p.y, radius * 3.2f, glowPaint)
            starPaint.color = Color.argb(alpha, r, g, b)
            canvas.drawCircle(p.x, p.y, radius, starPaint)
            if (star.mag < 1.6) {
                linePaint.color = Color.argb(110, r, g, b)
                linePaint.strokeWidth = 1.4f * density * 0.6f
                val s = radius * 4.5f
                canvas.drawLine(p.x - s, p.y, p.x + s, p.y, linePaint)
                canvas.drawLine(p.x, p.y - s, p.x, p.y + s, linePaint)
            }
        }

        drawGuideArrow(canvas, density)

        val sec = now / 500
        if (sec != lastHudSecond) {
            lastHudSecond = sec
            onHudChanged?.invoke((azimuth + azOffset + 360f) % 360f, altitude, visibleCount, nearestName)
        }
    }

    private fun drawLabel(canvas: Canvas, text: String, cx: Float, cy: Float, color: Int, selected: Boolean, density: Float) {
        textPaint.textSize = (if (selected) 17f else 15f) * density
        val w = textPaint.measureText(text) + 22f * density
        val h = 28f * density
        val rect = RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        pillPaint.color = if (nightMode) Color.argb(165, 40, 4, 4) else Color.argb(150, 6, 12, 32)
        canvas.drawRoundRect(rect, h / 2, h / 2, pillPaint)
        pillPaint.style = Paint.Style.STROKE
        pillPaint.strokeWidth = 1.2f * density
        pillPaint.color = Color.argb(if (selected) 230 else 130, Color.red(color), Color.green(color), Color.blue(color))
        canvas.drawRoundRect(rect, h / 2, h / 2, pillPaint)
        pillPaint.style = Paint.Style.FILL
        textPaint.color = if (selected) Color.rgb(255, 232, 170) else Color.WHITE
        if (nightMode) textPaint.color = Color.rgb(255, 150, 150)
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2
        canvas.drawText(text, cx, baseline, textPaint)
    }

    private fun drawHorizon(canvas: Canvas, density: Float) {
        // 지평선(고도 0) + 방위 표시
        val left = project((azimuth + azOffset - 40).toDouble(), 0.0) ?: return
        val right = project((azimuth + azOffset + 40).toDouble(), 0.0) ?: return
        horizonPaint.color = if (nightMode) Color.argb(140, 255, 90, 90) else Color.argb(120, 140, 200, 255)
        canvas.drawLine(0f, left.y, width.toFloat(), right.y, horizonPaint)
        val cardinals = listOf(0.0 to "북", 45.0 to "북동", 90.0 to "동", 135.0 to "남동",
            180.0 to "남", 225.0 to "남서", 270.0 to "서", 315.0 to "북서")
        textPaint.textSize = 14f * density
        for ((az, name) in cardinals) {
            val p = project(az, 0.0) ?: continue
            if (p.x < 0 || p.x > width) continue
            textPaint.color = if (name == "북") Color.rgb(255, 210, 120) else Color.argb(210, 255, 255, 255)
            if (nightMode) textPaint.color = Color.rgb(255, 140, 140)
            canvas.drawText(name, p.x, p.y - 10f * density, textPaint)
            canvas.drawLine(p.x, p.y - 4f * density, p.x, p.y + 8f * density, horizonPaint)
        }
    }

    private fun drawReticle(canvas: Canvas, density: Float) {
        val cx = width / 2f; val cy = height / 2f
        reticlePaint.color = if (nightMode) Color.argb(150, 255, 110, 110) else Color.argb(130, 255, 255, 255)
        canvas.drawCircle(cx, cy, 26f * density, reticlePaint)
        canvas.drawLine(cx - 38f * density, cy, cx - 14f * density, cy, reticlePaint)
        canvas.drawLine(cx + 14f * density, cy, cx + 38f * density, cy, reticlePaint)
        canvas.drawLine(cx, cy - 38f * density, cx, cy - 14f * density, reticlePaint)
        canvas.drawLine(cx, cy + 14f * density, cx, cy + 38f * density, reticlePaint)
    }

    private fun drawGuideArrow(canvas: Canvas, density: Float) {
        val sel = selectedConstellation ?: return
        val aa = constellationAltAz[sel] ?: return
        if (constellationCenters.containsKey(sel)) return // 이미 화면 안
        val p = project(aa.second, aa.first, clamp = true) ?: return
        val cx = width / 2f; val cy = height / 2f
        val angle = atan2((p.y - cy).toDouble(), (p.x - cx).toDouble())
        val ax = cx + (cos(angle) * 90 * density).toFloat()
        val ay = cy + (sin(angle) * 90 * density).toFloat()
        val color = constellationColor(true)
        val path = Path()
        val s = 16f * density
        path.moveTo(ax + (cos(angle) * s).toFloat(), ay + (sin(angle) * s).toFloat())
        path.lineTo(ax + (cos(angle + 2.5) * s).toFloat(), ay + (sin(angle + 2.5) * s).toFloat())
        path.lineTo(ax + (cos(angle - 2.5) * s).toFloat(), ay + (sin(angle - 2.5) * s).toFloat())
        path.close()
        pillPaint.color = color
        canvas.drawPath(path, pillPaint)
        val name = StarData.constellationByName(sel)?.koreanName ?: return
        drawLabel(canvas, "$name 쪽으로", ax, ay - 30f * density, color, true, density)
    }

    private fun drawCenterMessage(canvas: Canvas, msg: String, density: Float) {
        textPaint.textSize = 16f * density
        textPaint.color = Color.WHITE
        canvas.drawText(msg, width / 2f, height / 2f + 60f * density, textPaint)
    }

    private fun constellationColor(selected: Boolean): Int = if (nightMode) {
        if (selected) Color.rgb(255, 120, 120) else Color.rgb(210, 70, 70)
    } else {
        if (selected) Color.rgb(255, 214, 110) else Color.rgb(130, 200, 255)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            val density = resources.displayMetrics.density
            var hitStar: Star? = null
            var starDist = 44f * density
            for (star in StarData.stars) {
                val p = starPoints[star.name] ?: continue
                val d = hypot(event.x - p.x, event.y - p.y)
                if (d < starDist) { starDist = d; hitStar = star }
            }
            if (hitStar != null) {
                selectedConstellation = hitStar.constellation
                onConstellationTapped?.invoke(hitStar.constellation)
                invalidate(); return true
            }
            var hitConst: String? = null
            var constDist = 140f * density
            for ((name, center) in constellationCenters) {
                val d = hypot(event.x - center.x, event.y - center.y)
                if (d < constDist) { constDist = d; hitConst = name }
            }
            if (hitConst != null) {
                selectedConstellation = hitConst
                onConstellationTapped?.invoke(hitConst)
                invalidate(); return true
            }
        }
        return super.onTouchEvent(event)
    }
}
