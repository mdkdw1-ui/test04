package com.dsa.test04

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathEffect
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

data class HudState(
    val azimuthDeg: Float,
    val altitudeDeg: Float,
    val visibleConstellations: Int,
    val nearestName: String?,
    val fovDeg: Double,
    val visibleStars: Int
)

class StarOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // ---------- 공개 상태 ----------
    var azimuth: Float = 0f
    var altitude: Float = 0f
    var roll: Float = 0f
    var azOffset: Float = 0f
    // 자기 편각(도). 센서 방위각은 자북 기준이라 진북 기준 별 위치와 맞추려면 더해야 한다.
    // 서울은 약 -9도로, 빼먹으면 오버레이 전체가 그만큼 틀어지고 자동 보정 탐색 범위(6도)도 벗어난다.
    var declinationDeg: Float = 0f
    // 카메라 별 인식 자동 보정(수동 azOffset과 합산). 인식 실패가 이어지면 0으로 되돌아간다.
    var autoAzOffset: Float = 0f
    var autoAltOffset: Float = 0f
    private var detectedMarkers: List<StarMatch.DetectedPoint> = emptyList()

    fun camAzDeg(): Double =
        StarMatch.trueAzimuthDeg(azimuth.toDouble(), declinationDeg.toDouble()) + azOffset + autoAzOffset
    fun camAltDeg(): Double = (altitude + autoAltOffset).toDouble()

    fun setDetectedMarkers(points: List<StarMatch.DetectedPoint>) {
        detectedMarkers = points
        invalidate()
    }

    /**
     * 지금 화면 안에 있을 밝은 별들의 예측 위치(정규화 좌표). 카메라 매칭용.
     * 오버레이 표시와 같은 카메라 직선투영으로 계산하되, 핀치 줌
     * (오버레이 전용)에는 영향받지 않는다.
     */
    fun predictedBrightStars(maxMag: Double = 2.6): List<StarMatch.PredictedPoint> {
        if (!hasLocation || !CelestialData.isLoaded() || width == 0 || height == 0) return emptyList()
        ensureCaches()
        val m = Astronomy.equatorialToHorizontalMatrix(simTimeMs, lat, lon)
        val aspect = width.toDouble() / height.toDouble()
        val out = ArrayList<StarMatch.PredictedPoint>()
        val stars = CelestialData.stars
        for (si in stars.indices) {
            val star = stars[si]
            if (star.mag > maxMag) continue
            val vx = starVecs[si * 3]; val vy = starVecs[si * 3 + 1]; val vz = starVecs[si * 3 + 2]
            val sAlt = altFromMatrix(m, vx, vy, vz)
            if (sAlt < 2.0) continue
            val pt = StarMatch.projectRectilinear(
                azFromMatrix(m, vx, vy, vz), sAlt,
                camAzDeg(), camAltDeg(), roll.toDouble(), aspect
            ) ?: continue
            if (pt[0] < 0.03 || pt[0] > 0.97 || pt[1] < 0.03 || pt[1] > 0.97) continue
            out.add(StarMatch.PredictedPoint(star.displayName, pt[0], pt[1], star.mag))
        }
        // 어두운 예측 별이 잡음 검출점을 가로채 잔차를 흩뜨리지 않게 밝은 순으로 제한.
        // 10개까지 넣으면 도심에서 옅은 별이 잡음과 짝지어져 인라이어 비율이
        // 떨어지고 정상 매치가 기각되므로 밝은 순 6개까지만 쓴다.
        return out.sortedBy { it.mag }.take(6)
    }

    /** 실제 카메라 수평 화각(도). 자동 보정 잔차 계산용. */
    fun cameraHFovDeg(): Double =
        if (width > 0 && height > 0) StarMatch.cameraHFovDeg(width.toDouble() / height.toDouble()) else 40.0

    /** 실제 카메라 수직 화각(도). 자동 보정 잔차 계산용. */
    fun cameraVFovDeg(): Double =
        if (width > 0 && height > 0) StarMatch.cameraVFovDeg(width.toDouble() / height.toDouble()) else 72.0

    var nightMode: Boolean = false
        set(value) { field = value; invalidate() }
    var showConstellationLines: Boolean = true
    var showConstellationLabels: Boolean = true
    var showStarNames: Boolean = true
    var showPlanets: Boolean = true
    var showMessier: Boolean = false
    var messierAllMagnitudes: Boolean = false
    var showMoon: Boolean = true
    var showSun: Boolean = true
    var showHorizon: Boolean = true
    var showStars: Boolean = true
    // 황도 점선 + 은하수 글로우 밴드 표시(필터 패널의 '황도·은하수', 기본 ON)
    var showSkyGuides: Boolean = true
    var lat: Double = 0.0
    var lon: Double = 0.0
    var hasLocation: Boolean = false
    var simTimeMs: Long = System.currentTimeMillis()
        set(value) { field = value; invalidate() }
    var selectedConstellation: String? = null
        set(value) { field = value; invalidate() }
    var target: SkyObject? = null
        set(value) { field = value; invalidate() }
    var zoomFactor: Double = 1.0
        set(value) {
            field = value.coerceIn(MIN_ZOOM, MAX_ZOOM)
            onZoomChanged?.invoke(currentHFovDeg())
            invalidate()
        }

    var onObjectTapped: ((SkyObject) -> Unit)? = null
    var onHudChanged: ((HudState) -> Unit)? = null
    var onZoomChanged: ((Double) -> Unit)? = null

    companion object {
        const val MIN_ZOOM = 0.45
        const val MAX_ZOOM = 1.85
        // 같은 우선순위(③) 안에서 별자리 이름은 1등성 별들의 중간쯤 순서로 둔다.
        private const val CONSTELLATION_LABEL_ORDER = 1.0f
    }

    // ---------- 캐시 ----------
    private class ConstCache(val polys: List<DoubleArray>, val centerVec: DoubleArray)
    private var starCacheRef: List<CatalogStar>? = null
    private var starVecs: DoubleArray = DoubleArray(0)
    private var constCacheRef: List<CatalogConstellation>? = null
    private var constCache: Array<ConstCache> = emptyArray()
    private var mesCacheRef: List<CatalogMessier>? = null
    private var mesVecs: DoubleArray = DoubleArray(0)

    private class Hit(val obj: SkyObject, val x: Float, val y: Float, val radiusPx: Float, val priority: Int)
    private val hits = ArrayList<Hit>(160)

    // 프레임마다 라벨 후보를 모아 우선순위·충돌 검사 후 배치한다(겹침 방지).
    private val labelCandidates = ArrayList<LabelCandidate>(96)
    private val collision = LabelCollisionPolicy()

    // 황도·은하수 적도 단위벡터 캐시(한 번만 계산)
    private var guideEclipticVecs: DoubleArray = DoubleArray(0)
    private var guideGalacticVecs: DoubleArray = DoubleArray(0)
    private var guideDashDensity = -1f
    private var guideDashEffect: PathEffect? = null

    private var lastHudMs = 0L
    private var lastHudAz = Float.NaN
    private var lastHudAlt = Float.NaN

    // 프레임마다 한 번만 계산해 두는 투영 상수(별 수천 개에 대한 삼각함수 호출 최소화)
    private var fCosCamAlt = 1.0
    private var fCosRoll = 1.0
    private var fSinRoll = 0.0
    private var fHFov = 50.0
    private var fVFov = 100.0
    private var fPxPerDegX = 1.0
    private var fPxPerDegY = 1.0
    private var fWidthHalf = 0.0
    private var fHeightHalf = 0.0

    // ---------- 페인트 ----------
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val smallTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val reticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }

    init { isClickable = true }

    fun updateOrientation(az: Float, alt: Float, r: Float) {
        azimuth = az
        altitude = alt
        roll = r
        invalidate()
    }

    fun currentHFovDeg(): Double {
        // 카메라 중심부 배율(각도당 픽셀)과 맞춘 등가 화각. HUD 표시와
        // 지평선 clamp·화면 밖 여유 계산에 쓰인다.
        val base = if (width > 0 && height > 0) {
            val tanH = StarMatch.cameraTanHalf(width.toDouble() / height.toDouble())[0]
            Math.toDegrees(2.0 * tanH)
        } else 42.0
        return base * zoomFactor
    }

    private fun nightColor(r: Int, g: Int, b: Int, a: Int = 255): Int {
        if (!nightMode) return Color.argb(a, r, g, b)
        val lum = (0.30 * r + 0.59 * g + 0.11 * b).toInt().coerceIn(0, 255)
        val nr = (70 + lum * 0.72).toInt().coerceIn(0, 255)
        val ng = (lum * 0.10).toInt().coerceIn(0, 40)
        val nb = (lum * 0.10).toInt().coerceIn(0, 40)
        return Color.argb(a, nr, ng, nb)
    }

    private fun ensureCaches() {
        val starsList = CelestialData.stars
        if (starCacheRef !== starsList) {
            starCacheRef = starsList
            val arr = DoubleArray(starsList.size * 3)
            var i = 0
            for (s in starsList) {
                val v = Astronomy.unitVector(s.raDeg, s.decDeg)
                arr[i] = v[0]; arr[i + 1] = v[1]; arr[i + 2] = v[2]
                i += 3
            }
            starVecs = arr
        }
        val conList = CelestialData.constellations
        if (constCacheRef !== conList) {
            constCacheRef = conList
            constCache = Array(conList.size) { idx ->
                val c = conList[idx]
                val polys = c.polylines.map { poly ->
                    val flat = DoubleArray(poly.size * 3)
                    var k = 0
                    for ((ra, dec) in poly) {
                        val v = Astronomy.unitVector(ra, dec)
                        flat[k] = v[0]; flat[k + 1] = v[1]; flat[k + 2] = v[2]
                        k += 3
                    }
                    flat
                }
                ConstCache(polys, Astronomy.unitVector(c.centerRaDeg, c.centerDecDeg))
            }
        }
        val mesList = CelestialData.messier
        if (mesCacheRef !== mesList) {
            mesCacheRef = mesList
            val arr = DoubleArray(mesList.size * 3)
            var i = 0
            for (m in mesList) {
                val v = Astronomy.unitVector(m.raDeg, m.decDeg)
                arr[i] = v[0]; arr[i + 1] = v[1]; arr[i + 2] = v[2]
                i += 3
            }
            mesVecs = arr
        }
    }

    private fun updateProjectionCache() {
        val rollRad = Math.toRadians(-roll.toDouble())
        fCosCamAlt = cos(Math.toRadians(camAltDeg()))
        fCosRoll = cos(rollRad)
        fSinRoll = sin(rollRad)
        fHFov = currentHFovDeg()
        fVFov = fHFov * height / width
        fPxPerDegX = width / fHFov
        fPxPerDegY = height / fVFov
        fWidthHalf = width / 2.0
        fHeightHalf = height / 2.0
    }

    /**
     * 고도·방위각을 화면 좌표로 투영. 매칭 예측과 같은 카메라 직선투영을
     * 써서, 자동 보정이 맞춘 별이 오버레이에서도 실제 별 위에 겹치게 한다.
     * (선형 투영은 중심에서 30도 떨어진 별이 실제 위치보다 약 2.4도
     * 중심 쪽에 그려졌다.) 핀치 줌은 zoomFactor로 반영한다.
     * clamp=true(지평선 폴리라인)는 화면 밖 점을 가장자리에 붙여야 하므로
     * 기존 선형 투영 경로를 그대로 쓴다.
     */
    private fun projectAltAz(azDeg: Double, altDeg: Double, clamp: Boolean = false): PointF? {
        if (width == 0 || height == 0) return null
        if (clamp) {
            var dAz = azDeg - camAzDeg()
            while (dAz > 180.0) dAz -= 360.0
            while (dAz < -180.0) dAz += 360.0
            val x = dAz * fCosCamAlt
            val y = altDeg - camAltDeg()
            val rx = (x * fCosRoll - y * fSinRoll).coerceIn(-fHFov / 2 + 2, fHFov / 2 - 2)
            val ry = (x * fSinRoll + y * fCosRoll).coerceIn(-fVFov / 2 + 2, fVFov / 2 - 2)
            return PointF(
                (fWidthHalf + rx * fPxPerDegX).toFloat(),
                (fHeightHalf - ry * fPxPerDegY).toFloat()
            )
        }
        val pt = StarMatch.projectRectilinear(
            azDeg, altDeg, camAzDeg(), camAltDeg(), roll.toDouble(),
            width.toDouble() / height.toDouble(), zoomFactor
        ) ?: return null
        val sx = (pt[0] * width).toFloat()
        val sy = (pt[1] * height).toFloat()
        // 기존 선형 투영과 같은 화면 밖 여유(각 방향 5도 상당)까지만 그린다
        val marginX = (5.0 * fPxPerDegX).toFloat()
        val marginY = (5.0 * fPxPerDegY).toFloat()
        if (sx < -marginX || sx > width + marginX || sy < -marginY || sy > height + marginY) {
            return null
        }
        return PointF(sx, sy)
    }

    /** 할당 없이 회전행렬에서 고도만 계산(프레임마다 수천 개 별을 처리하기 위한 최적화). */
    private fun altFromMatrix(m: DoubleArray, vx: Double, vy: Double, vz: Double): Double {
        val up = m[6] * vx + m[7] * vy + m[8] * vz
        return asin(up.coerceIn(-1.0, 1.0)) * Astronomy.RAD
    }

    /** 할당 없이 회전행렬에서 방위각만 계산. */
    private fun azFromMatrix(m: DoubleArray, vx: Double, vy: Double, vz: Double): Double {
        val e = m[0] * vx + m[1] * vy + m[2] * vz
        val n = m[3] * vx + m[4] * vy + m[5] * vz
        var a = atan2(e, n) * Astronomy.RAD
        if (a < 0) a += 360.0
        return a
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        if (width == 0 || height == 0) return
        hits.clear()
        labelCandidates.clear()
        collision.clear()
        collision.gapPx = 3f * density
        // v1.12: 카메라 영상 위에서도 글자가 묻히지 않게 라벨에 어두운 그림자를 깐다.
        textPaint.setShadowLayer(3.2f * density, 0f, 1.2f * density, Color.BLACK)
        smallTextPaint.setShadowLayer(2.6f * density, 0f, 1f * density, Color.BLACK)

        if (!CelestialData.isLoaded()) {
            val msg = if (CelestialData.loadError != null) "천체 카탈로그를 불러오지 못했습니다"
            else "천체 카탈로그를 준비하는 중입니다"
            drawCenterMessage(canvas, msg, density)
            return
        }
        ensureCaches()
        updateProjectionCache()

        val now = simTimeMs
        val m = if (hasLocation) Astronomy.equatorialToHorizontalMatrix(now, lat, lon) else null

        drawHorizon(canvas, density)
        drawReticle(canvas, density)

        if (!hasLocation || m == null) {
            drawCenterMessage(canvas, "위치를 확인하는 중입니다", density)
            return
        }

        // 0) 황도 점선·은하수 글로우 밴드 (별자리 선 뒤에 그려 밤하늘 깊이감을 살린다)
        drawSkyGuides(canvas, density, m)

        // 1) 별자리 선 (+중심 계산)
        var visibleConstellations = 0
        var nearestName: String? = null
        var nearestDist = Double.MAX_VALUE
        val camAz = camAzDeg()
        val camAlt = camAltDeg()
        val selected = selectedConstellation

        for (ci in CelestialData.constellations.indices) {
            val c = CelestialData.constellations[ci]
            val cache = constCache[ci]
            var anyVisible = false
            val isSel = c.id == selected
            val lineColor = constellationColor(isSel)

            if (showConstellationLines) {
                for (poly in cache.polys) {
                    val n = poly.size / 3
                    var prev: PointF? = null
                    for (vi in 0 until n) {
                        val vx = poly[vi * 3]
                        val vy = poly[vi * 3 + 1]
                        val vz = poly[vi * 3 + 2]
                        val vAlt = altFromMatrix(m, vx, vy, vz)
                        val p = if (vAlt > -2.0) projectAltAz(azFromMatrix(m, vx, vy, vz), vAlt) else null
                        if (p != null && prev != null) {
                            if (!anyVisible) anyVisible = true
                            // 글로우
                            linePaint.color = Color.argb(if (isSel) 95 else (if (nightMode) 40 else 46), Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor))
                            linePaint.strokeWidth = (if (isSel) 7.5f else 5.5f) * density
                            canvas.drawLine(prev.x, prev.y, p.x, p.y, linePaint)
                            // 본선
                            linePaint.color = lineColor
                            linePaint.strokeWidth = (if (isSel) 2.6f else 1.5f) * density
                            canvas.drawLine(prev.x, prev.y, p.x, p.y, linePaint)
                        }
                        prev = p
                    }
                }
            }

            // 중심 라벨
            val cVx = cache.centerVec[0]
            val cVy = cache.centerVec[1]
            val cVz = cache.centerVec[2]
            val cAlt = altFromMatrix(m, cVx, cVy, cVz)
            val cAz = azFromMatrix(m, cVx, cVy, cVz)
            if (cAlt > 0.0) {
                var dAz = cAz - camAz
                while (dAz > 180) dAz -= 360.0
                while (dAz < -180) dAz += 360.0
                val dist = hypot(dAz * cos(Math.toRadians(camAlt)), cAlt - camAlt)
                if (dist < nearestDist) {
                    nearestDist = dist
                    nearestName = c.koreanName
                }
                val cp = projectAltAz(cAz, cAlt)
                if (cp != null) {
                    anyVisible = true
                    // v1.14: 별자리 이름 라벨을 꺼 두어도 중심 부근을 탭하면 상세 정보를 열 수 있게 한다.
                    hits.add(Hit(
                        SkyObject(SkyKind.CONSTELLATION, c.id, c.koreanName, c.latinName),
                        cp.x, cp.y, 62f * density, 1
                    ))
                    if (showConstellationLabels) {
                        addPillLabel(
                            c.koreanName, cp.x, cp.y, lineColor, isSel, density,
                            LabelPriority.forConstellation(), CONSTELLATION_LABEL_ORDER
                        )
                    }
                }
            }
            if (anyVisible) visibleConstellations++
        }

        // 2) 메시에 딥스카이
        if (showMessier) {
            for (mi in CelestialData.messier.indices) {
                val obj = CelestialData.messier[mi]
                if (!messierAllMagnitudes && obj.mag > 7.5) continue
                val vx = mesVecs[mi * 3]
                val vy = mesVecs[mi * 3 + 1]
                val vz = mesVecs[mi * 3 + 2]
                val mAlt = altFromMatrix(m, vx, vy, vz)
                if (mAlt <= 0.0) continue
                val p = projectAltAz(azFromMatrix(m, vx, vy, vz), mAlt) ?: continue
                val col = nightColor(255, 170, 230)
                val s = 5.5f * density
                val path = Path()
                path.moveTo(p.x, p.y - s); path.lineTo(p.x + s, p.y)
                path.lineTo(p.x, p.y + s); path.lineTo(p.x - s, p.y); path.close()
                glowPaint.color = Color.argb(60, Color.red(col), Color.green(col), Color.blue(col))
                canvas.drawCircle(p.x, p.y, s * 2.6f, glowPaint)
                strokePaint.color = col
                strokePaint.strokeWidth = 1.4f * density
                canvas.drawPath(path, strokePaint)
                val label = if (currentHFovDeg() < 46.0) "${obj.id} ${obj.koreanName}" else obj.id
                addPlainLabel(
                    label, p.x + s * 1.6f, p.y - s * 1.2f, col, 10.5f * density, density,
                    LabelPriority.forMessier(), obj.mag.toFloat()
                )
                hits.add(Hit(SkyObject(SkyKind.MESSIER, obj.id, "${obj.id} ${obj.koreanName}", obj.englishName), p.x, p.y, 34f * density, 4))
            }
        }

        // 3) 별
        var visibleStars = 0
        if (showStars) {
            val stars = CelestialData.stars
            val hFov = currentHFovDeg()
            for (si in stars.indices) {
                val star = stars[si]
                val vx = starVecs[si * 3]
                val vy = starVecs[si * 3 + 1]
                val vz = starVecs[si * 3 + 2]
                val sAlt = altFromMatrix(m, vx, vy, vz)
                if (sAlt < -1.0) continue
                val p = projectAltAz(azFromMatrix(m, vx, vy, vz), sAlt) ?: continue
                visibleStars++
                val radius = Astronomy.starRadius(star.mag).toFloat() * density * 0.95f
                val alpha = when {
                    star.mag < 1.5 -> 255
                    star.mag < 2.5 -> 232
                    star.mag < 3.5 -> 190
                    star.mag < 4.5 -> 150
                    else -> 115
                }
                val cr = if (nightMode) 255 else 228
                val cg = if (nightMode) 70 else 236
                val cb = if (nightMode) 70 else 255

                if (star.mag < 3.2) {
                    glowPaint.color = Color.argb(alpha / 4, cr, cg, cb)
                    canvas.drawCircle(p.x, p.y, radius * 3.0f, glowPaint)
                }
                fillPaint.color = Color.argb(alpha, cr, cg, cb)
                canvas.drawCircle(p.x, p.y, radius, fillPaint)

                if (star.mag < 1.6) {
                    strokePaint.color = Color.argb(120, cr, cg, cb)
                    strokePaint.strokeWidth = 1.1f * density
                    val s = radius * 4.4f
                    canvas.drawLine(p.x - s, p.y, p.x + s, p.y, strokePaint)
                    canvas.drawLine(p.x, p.y - s, p.x, p.y + s, strokePaint)
                }

                if (star.hasName) {
                    val showName = showStarNames && (
                        star.mag < 1.7 ||
                            (star.mag < 2.7 && hFov < 58.0) ||
                            (star.mag < 3.6 && hFov < 42.0)
                        )
                    if (showName) {
                        addPlainLabel(
                            star.displayName,
                            p.x + radius + 3.5f * density,
                            p.y + radius + 8f * density,
                            nightColor(200, 222, 255, if (star.mag < 1.5) 245 else 210),
                            (if (star.mag < 1.5) 12f else 10.5f) * density,
                            density,
                            LabelPriority.forStar(star.mag),
                            star.mag.toFloat()
                        )
                    }
                }
                if (star.hasName && star.mag <= 3.8) {
                    hits.add(Hit(SkyObject(SkyKind.STAR, star.hip.toString(), star.displayName.ifBlank { star.enName }, star.enName), p.x, p.y, 34f * density, 3))
                }
            }
        }

        // 4) 태양·달·행성
        if (showSun) {
            val sun = SolarSystem.sunEquatorial(now)
            val aa = Astronomy.altAzOf(sun.raDeg, sun.decDeg, lat, lon, now)
            if (aa.altitudeDeg > -4.0) {
                val p = projectAltAz(aa.azimuthDeg, aa.altitudeDeg)
                if (p != null) {
                    val col = nightColor(255, 214, 120)
                    glowPaint.color = Color.argb(70, Color.red(col), Color.green(col), Color.blue(col))
                    canvas.drawCircle(p.x, p.y, 24f * density, glowPaint)
                    fillPaint.color = col
                    canvas.drawCircle(p.x, p.y, 9f * density, fillPaint)
                    addPillLabel("☀ 태양", p.x, p.y - 28f * density, col, false, density, LabelPriority.SOLAR_SYSTEM)
                    if (aa.altitudeDeg > 0.0) {
                        hits.add(Hit(SkyObject(SkyKind.SUN, "sun", "태양"), p.x, p.y, 36f * density, 5))
                    }
                }
            }
        }
        if (showMoon) {
            val mi = SolarSystem.moonInfo(now)
            val aa = Astronomy.altAzOf(mi.raDeg, mi.decDeg, lat, lon, now)
            if (aa.altitudeDeg > -2.0) {
                val p = projectAltAz(aa.azimuthDeg, aa.altitudeDeg)
                if (p != null) {
                    drawMoonDisc(canvas, p.x, p.y, 13f * density, mi.illumination.toFloat(), mi.waxing, density)
                    addPillLabel("달 ${(mi.illumination * 100).toInt()}%", p.x, p.y - 30f * density, moonLabelColor(), false, density, LabelPriority.SOLAR_SYSTEM)
                    hits.add(Hit(SkyObject(SkyKind.MOON, "moon", "달 (Moon)"), p.x, p.y, 38f * density, 5))
                }
            }
        }
        if (showPlanets) {
            val planetColors = mapOf(
                "mer" to intArrayOf(200, 200, 190),
                "ven" to intArrayOf(255, 245, 210),
                "mar" to intArrayOf(255, 140, 90),
                "jup" to intArrayOf(255, 205, 130),
                "sat" to intArrayOf(245, 220, 150),
                "ura" to intArrayOf(150, 230, 235),
                "nep" to intArrayOf(120, 160, 255),
                "plu" to intArrayOf(210, 170, 140)
            )
            for (planet in SolarSystem.planets(now)) {
                val aa = Astronomy.altAzOf(planet.raDeg, planet.decDeg, lat, lon, now)
                if (aa.altitudeDeg <= -1.0) continue
                val p = projectAltAz(aa.azimuthDeg, aa.altitudeDeg) ?: continue
                val rgb = planetColors[planet.id] ?: intArrayOf(255, 255, 255)
                val col = nightColor(rgb[0], rgb[1], rgb[2])
                val r = (if (planet.magnitude < 0.5) 7.5f else 5.5f) * density
                glowPaint.color = Color.argb(70, Color.red(col), Color.green(col), Color.blue(col))
                canvas.drawCircle(p.x, p.y, r * 2.8f, glowPaint)
                fillPaint.color = col
                canvas.drawCircle(p.x, p.y, r, fillPaint)
                if (planet.id == "sat") {
                    strokePaint.color = nightColor(245, 220, 150, 190)
                    strokePaint.strokeWidth = 1.3f * density
                    val rw = r * 2.2f
                    canvas.drawOval(p.x - rw, p.y - r * 0.45f, p.x + rw, p.y + r * 0.45f, strokePaint)
                }
                addPillLabel("${planet.symbol} ${planet.koName}", p.x, p.y - 24f * density, col, false, density, LabelPriority.SOLAR_SYSTEM)
                hits.add(Hit(SkyObject(SkyKind.PLANET, planet.id, planet.koName, planet.enName), p.x, p.y, 40f * density, 5))
            }
        }

        // 5) 찾아가기 화살표 & 선택 강조
        drawTargetGuide(canvas, density)

        // 5-0) 라벨 배치: 우선순위 순으로 충돌 검사 후 겹치면 오프셋 재시도/생략
        drawPlacedLabels(canvas, density)

        // 5-1) 카메라에서 검출한 밝은 별 표시(인식 상태 확인용 작은 링)
        if (detectedMarkers.isNotEmpty()) {
            strokePaint.color = if (nightMode) Color.argb(200, 255, 90, 90) else Color.argb(210, 120, 255, 170)
            strokePaint.strokeWidth = 1.4f * density
            for (d in detectedMarkers) {
                canvas.drawCircle((d.x * width).toFloat(), (d.y * height).toFloat(), 7f * density, strokePaint)
            }
        }

        // 6) HUD 콜백
        val t = System.currentTimeMillis()
        val curAz = ((camAzDeg() % 360.0 + 360.0) % 360.0).toFloat()
        if (t - lastHudMs >= 220 || abs(curAz - lastHudAz) > 1.5f || abs(altitude - lastHudAlt) > 1.0f) {
            lastHudMs = t
            lastHudAz = curAz
            lastHudAlt = altitude
            onHudChanged?.invoke(HudState(curAz % 360f, camAltDeg().toFloat(), visibleConstellations, nearestName, currentHFovDeg(), visibleStars))
        }
    }

    // ---------- 황도·은하수 안내선 ----------
    private fun ensureGuideCaches() {
        if (guideEclipticVecs.isEmpty()) guideEclipticVecs = SkyGuideLines.eclipticUnitVectors()
        if (guideGalacticVecs.isEmpty()) guideGalacticVecs = SkyGuideLines.galacticPlaneUnitVectors()
    }

    /**
     * 적도 단위벡터 경로를 현재 시선·직선투영으로 화면 Path로 만든다.
     * 지평선 아래(-2°)이거나 화면 밖인 구간에서 펜을 떼어 끊긴다.
     */
    private fun buildSkyPath(vecs: DoubleArray, m: DoubleArray): Path {
        val path = Path()
        val n = vecs.size / 3
        var penDown = false
        for (i in 0 until n) {
            val vx = vecs[i * 3]
            val vy = vecs[i * 3 + 1]
            val vz = vecs[i * 3 + 2]
            val alt = altFromMatrix(m, vx, vy, vz)
            val p = if (alt > -2.0) projectAltAz(azFromMatrix(m, vx, vy, vz), alt) else null
            if (p == null) {
                penDown = false
            } else if (!penDown) {
                path.moveTo(p.x, p.y)
                penDown = true
            } else {
                path.lineTo(p.x, p.y)
            }
        }
        return path
    }

    /**
     * ① 은하수 밴드: 은하 적도(b=0°) 중심선을 따라 두꺼운 반투명 글로우 3겹
     * (바깥→안쪽으로 좁고 진하게, 중심 합성 알파 약 28).
     * ② 황도선: 행성·달·태양이 지나는 길을 얇은 금빛/주황빛 점선으로 표시
     * (적색 야간모드에서는 어두운 적색 점선).
     */
    private fun drawSkyGuides(canvas: Canvas, density: Float, m: DoubleArray) {
        if (!showSkyGuides) return
        ensureGuideCaches()

        // ① 은하수 은은한 글로우 밴드
        val galPath = buildSkyPath(guideGalacticVecs, m)
        if (!galPath.isEmpty) {
            val col = if (nightMode) nightColor(150, 170, 255) else Color.rgb(150, 176, 255)
            val cr = Color.red(col)
            val cg = Color.green(col)
            val cb = Color.blue(col)
            val widthsDp = floatArrayOf(74f, 40f, 16f)
            val alphas = if (nightMode) intArrayOf(6, 9, 11) else intArrayOf(7, 10, 12)
            guidePaint.pathEffect = null
            guidePaint.strokeCap = Paint.Cap.ROUND
            for (i in 0 until 3) {
                guidePaint.color = Color.argb(alphas[i], cr, cg, cb)
                guidePaint.strokeWidth = widthsDp[i] * density
                canvas.drawPath(galPath, guidePaint)
            }
        }

        // ② 황도 점선
        val ecPath = buildSkyPath(guideEclipticVecs, m)
        if (!ecPath.isEmpty) {
            if (guideDashDensity != density) {
                guideDashEffect = DashPathEffect(floatArrayOf(9f * density, 7f * density), 0f)
                guideDashDensity = density
            }
            guidePaint.pathEffect = guideDashEffect
            guidePaint.strokeCap = Paint.Cap.BUTT
            guidePaint.strokeWidth = 1.5f * density
            guidePaint.color = if (nightMode) nightColor(255, 176, 96, 150) else Color.argb(155, 255, 192, 110)
            canvas.drawPath(ecPath, guidePaint)
            guidePaint.pathEffect = null
        }
    }

    // ---------- 라벨 수집·겹침 방지 배치 ----------
    private fun addPillLabel(
        text: String,
        cx: Float,
        cy: Float,
        color: Int,
        selected: Boolean,
        density: Float,
        priority: Int,
        order: Float = 0f
    ) {
        textPaint.textSize = (if (selected) 16.5f else 13.5f) * density
        val w = textPaint.measureText(text) + 24f * density
        val h = (if (selected) 30f else 25f) * density
        val box = LabelBox(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        labelCandidates.add(
            LabelCandidate(
                text = text,
                style = LabelStyle.PILL,
                anchorX = cx,
                anchorY = cy,
                nominal = box,
                priority = priority,
                order = order,
                color = color,
                textSizePx = textPaint.textSize,
                selected = selected
            )
        )
    }

    /** 왼쪽 정렬 일반 텍스트 라벨(별 이름·메시에). x, baselineY는 그리기 기준점이다. */
    private fun addPlainLabel(
        text: String,
        x: Float,
        baselineY: Float,
        color: Int,
        textSizePx: Float,
        density: Float,
        priority: Int,
        order: Float = 0f
    ) {
        smallTextPaint.textSize = textSizePx
        val pad = 2f * density
        val w = smallTextPaint.measureText(text)
        val box = LabelBox(
            x - pad,
            baselineY + smallTextPaint.ascent() - pad,
            x + w + pad,
            baselineY + smallTextPaint.descent() + pad
        )
        labelCandidates.add(
            LabelCandidate(
                text = text,
                style = LabelStyle.PLAIN,
                anchorX = x,
                anchorY = baselineY,
                nominal = box,
                priority = priority,
                order = order,
                color = color,
                textSizePx = textSizePx
            )
        )
    }

    private fun drawPlacedLabels(canvas: Canvas, density: Float) {
        if (labelCandidates.isEmpty()) return
        for (c in LabelPriority.ordered(labelCandidates)) {
            val box = collision.tryPlace(c.nominal) ?: continue
            val dx = box.left - c.nominal.left
            val dy = box.top - c.nominal.top
            when (c.style) {
                LabelStyle.PILL -> drawPillLabel(canvas, c.text, c.anchorX + dx, c.anchorY + dy, c.color, c.selected, density)
                LabelStyle.PLAIN -> {
                    smallTextPaint.textSize = c.textSizePx
                    smallTextPaint.color = c.color
                    canvas.drawText(c.text, c.anchorX + dx, c.anchorY + dy, smallTextPaint)
                }
            }
        }
        labelCandidates.clear()
    }

    private fun constellationColor(selected: Boolean): Int = if (nightMode) {
        if (selected) nightColor(255, 170, 110) else nightColor(190, 90, 70)
    } else {
        if (selected) Color.rgb(255, 214, 110) else Color.rgb(120, 190, 255)
    }

    private fun moonLabelColor(): Int = nightColor(255, 240, 200)

    private fun drawPillLabel(canvas: Canvas, text: String, cx: Float, cy: Float, color: Int, selected: Boolean, density: Float) {
        textPaint.textSize = (if (selected) 16.5f else 13.5f) * density
        val w = textPaint.measureText(text) + 24f * density
        val h = (if (selected) 30f else 25f) * density
        val rect = RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        pillPaint.style = Paint.Style.FILL
        // v1.12: 밝은 카메라 영상·별 위에서도 읽히도록 알약 배경을 조금 더 진하게 깐다.
        pillPaint.color = if (nightMode) Color.argb(192, 30, 4, 4) else Color.argb(176, 4, 9, 26)
        canvas.drawRoundRect(rect, h / 2, h / 2, pillPaint)
        pillPaint.style = Paint.Style.STROKE
        pillPaint.strokeWidth = (if (selected) 1.5f else 1.1f) * density
        pillPaint.color = Color.argb(if (selected) 240 else 155, Color.red(color), Color.green(color), Color.blue(color))
        canvas.drawRoundRect(rect, h / 2, h / 2, pillPaint)
        pillPaint.style = Paint.Style.FILL
        textPaint.color = if (nightMode) {
            if (selected) nightColor(255, 232, 205) else nightColor(255, 190, 170)
        } else {
            if (selected) Color.rgb(255, 236, 180) else Color.WHITE
        }
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2
        canvas.drawText(text, cx, baseline, textPaint)
    }

    private fun drawHorizon(canvas: Canvas, density: Float) {
        if (!showHorizon) return
        if (abs(altitude) > 72f) return
        val camAz = camAzDeg()
        val pts = ArrayList<PointF>(37)
        var a = -90.0
        while (a <= 90.0) {
            val p = projectAltAz((camAz + a + 360.0) % 360.0, 0.0, clamp = true)
            if (p != null) pts.add(p)
            a += 5.0
        }
        if (pts.size < 2) return
        // 지평선 아래 어두운 그라디언트
        val path = Path()
        path.moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) path.lineTo(pts[i].x, pts[i].y)
        path.lineTo(pts[pts.size - 1].x, height.toFloat())
        path.lineTo(pts[0].x, height.toFloat())
        path.close()
        fillPaint.color = if (nightMode) Color.argb(60, 30, 0, 0) else Color.argb(70, 2, 6, 18)
        canvas.drawPath(path, fillPaint)

        // 지평선 본선
        linePaint.color = if (nightMode) Color.argb(150, 255, 80, 80) else Color.argb(140, 150, 205, 255)
        linePaint.strokeWidth = 1.8f * density
        for (i in 1 until pts.size) canvas.drawLine(pts[i - 1].x, pts[i - 1].y, pts[i].x, pts[i].y, linePaint)

        // 방위 눈금
        val cardinals = listOf(
            0.0 to "북", 45.0 to "북동", 90.0 to "동", 135.0 to "남동",
            180.0 to "남", 225.0 to "남서", 270.0 to "서", 315.0 to "북서"
        )
        textPaint.textSize = 13f * density
        for ((az, name) in cardinals) {
            val p = projectAltAz(az, 0.0) ?: continue
            if (p.x < 0 || p.x > width) continue
            textPaint.color = if (name == "북") nightColor(255, 210, 120) else nightColor(225, 238, 255, 220)
            canvas.drawText(name, p.x, p.y - 12f * density, textPaint)
            // 방위 이름이 이미 차지한 영역은 다른 라벨이 비켜 가게 예약한다
            val tw = textPaint.measureText(name)
            val baseline = p.y - 12f * density
            collision.reserve(
                LabelBox(
                    p.x - tw / 2f - 2f * density,
                    baseline + textPaint.ascent() - 2f * density,
                    p.x + tw / 2f + 2f * density,
                    baseline + textPaint.descent() + 2f * density
                )
            )
            linePaint.strokeWidth = 1.6f * density
            canvas.drawLine(p.x, p.y - 5f * density, p.x, p.y + 8f * density, linePaint)
        }
        // 15도 보조 눈금
        strokePaint.color = if (nightMode) Color.argb(90, 255, 80, 80) else Color.argb(90, 170, 215, 255)
        strokePaint.strokeWidth = 1.1f * density
        var tick = 0.0
        while (tick < 360.0) {
            if (tick % 45.0 != 0.0) {
                val p = projectAltAz(tick, 0.0)
                if (p != null && p.x in 0f..width.toFloat()) {
                    canvas.drawLine(p.x, p.y - 3f * density, p.x, p.y + 5f * density, strokePaint)
                }
            }
            tick += 15.0
        }
    }

    private fun drawReticle(canvas: Canvas, density: Float) {
        val cx = width / 2f
        val cy = height / 2f
        reticlePaint.color = if (nightMode) Color.argb(150, 255, 90, 90) else Color.argb(125, 230, 240, 255)
        reticlePaint.strokeWidth = 1.6f * density
        canvas.drawCircle(cx, cy, 22f * density, reticlePaint)
        canvas.drawLine(cx - 36f * density, cy, cx - 12f * density, cy, reticlePaint)
        canvas.drawLine(cx + 12f * density, cy, cx + 36f * density, cy, reticlePaint)
        canvas.drawLine(cx, cy - 36f * density, cx, cy - 12f * density, reticlePaint)
        canvas.drawLine(cx, cy + 12f * density, cx, cy + 36f * density, reticlePaint)
    }

    private fun drawMoonDisc(canvas: Canvas, cx: Float, cy: Float, r: Float, illum: Float, waxing: Boolean, density: Float) {
        // 달 글로우
        glowPaint.color = if (nightMode) Color.argb(60, 255, 120, 90) else Color.argb(55, 255, 245, 210)
        canvas.drawCircle(cx, cy, r * 2.4f, glowPaint)
        // 어두운 면
        fillPaint.color = if (nightMode) Color.argb(180, 40, 8, 8) else Color.argb(190, 24, 30, 48)
        canvas.drawCircle(cx, cy, r, fillPaint)
        // 밝은 면 (위상)
        canvas.save()
        canvas.translate(cx, cy)
        if (!waxing) canvas.scale(-1f, 1f)
        val k = illum.coerceIn(0.001f, 0.999f)
        val rx = r * abs(1f - 2f * k)
        val path = Path()
        path.moveTo(0f, -r)
        // 오른쪽 반원 (위 -> 오른쪽 -> 아래)
        path.arcTo(RectF(-r, -r, r, r), -90f, 180f, false)
        // 터미네이터 곡선 (아래 -> 위)
        if (k < 0.5f) {
            path.arcTo(RectF(-rx, -r, rx, r), 90f, -180f, false)
        } else {
            path.arcTo(RectF(-rx, -r, rx, r), 90f, 180f, false)
        }
        path.close()
        fillPaint.color = if (nightMode) nightColor(255, 236, 196) else Color.rgb(255, 248, 224)
        canvas.drawPath(path, fillPaint)
        canvas.restore()
        // 외곽선
        strokePaint.color = if (nightMode) Color.argb(160, 255, 120, 90) else Color.argb(120, 255, 250, 235)
        strokePaint.strokeWidth = 1f * density
        canvas.drawCircle(cx, cy, r, strokePaint)
    }

    private fun drawTargetGuide(canvas: Canvas, density: Float) {
        val t = target ?: return
        val aa = t.altAz(simTimeMs, lat, lon) ?: return
        val name = t.primaryName
        val col = nightColor(255, 214, 110)
        val camAz = camAzDeg()
        val camAlt = camAltDeg()
        val sep = Astronomy.angularSeparationDeg(camAlt, camAz, aa.altitudeDeg, aa.azimuthDeg)
        val p = if (aa.altitudeDeg > -0.5) projectAltAz(aa.azimuthDeg, aa.altitudeDeg) else null
        val dirText = buildString {
            append(Astronomy.compassName(aa.azimuthDeg)).append("쪽 고도 ").append(Astronomy.formatAltitude(aa.altitudeDeg))
            if (aa.altitudeDeg <= -0.5) append(" · 지평선 아래")
        }

        val isPolaris = t.kind == SkyKind.STAR && t.id == CelestialData.POLARIS_HIP.toString()
        if (p != null) {
            if (isPolaris) {
                // 북극성 강조: 화면 중심에서 목표까지 유도선 + 십자선
                strokePaint.color = Color.argb(150, Color.red(col), Color.green(col), Color.blue(col))
                strokePaint.strokeWidth = 1.6f * density
                canvas.drawLine(width / 2f, height / 2f, p.x, p.y, strokePaint)
                val arm = 30f * density
                canvas.drawLine(p.x - arm, p.y, p.x + arm, p.y, strokePaint)
                canvas.drawLine(p.x, p.y - arm, p.x, p.y + arm, strokePaint)
            }
            // 화면 안: 맥동 링 + 라벨
            val pulse = (System.currentTimeMillis() % 1400L) / 1400f
            val ringR = (26f + pulse * 10f) * density
            targetPaint.color = Color.argb((200 * (1f - pulse)).toInt().coerceIn(30, 200), Color.red(col), Color.green(col), Color.blue(col))
            targetPaint.strokeWidth = 2.2f * density
            canvas.drawCircle(p.x, p.y, ringR, targetPaint)
            targetPaint.color = col
            targetPaint.strokeWidth = 2f * density
            canvas.drawCircle(p.x, p.y, 18f * density, targetPaint)
            val safeMargin = 90f * density
            val labelX = p.x.coerceIn(minOf(safeMargin, width / 2f), maxOf(width - safeMargin, width / 2f))
            val labelY = (p.y - 40f * density).coerceAtLeast(70f * density)
            val inLabel = when {
                isPolaris && sep < 2.0 -> "★ $name · 거의 중심입니다 (${String.format(java.util.Locale.US, "%.1f", sep)}°)"
                isPolaris -> "★ $name · 화면 안 · 중심까지 ${sep.toInt()}°"
                else -> "$name · 화면 안 (${sep.toInt()}°)"
            }
            // ① 최우선: 사용자가 찾아가는 타겟/북극성 라벨은 겹침 검사보다 먼저 자리를 잡는다
            addPillLabel(inLabel, labelX, labelY, col, true, density, LabelPriority.TARGET)
        } else {
            // 화면 밖: 중심 둘레 방향 화살표
            var dAz = aa.azimuthDeg - camAz
            while (dAz > 180) dAz -= 360.0
            while (dAz < -180) dAz += 360.0
            val x = dAz * cos(Math.toRadians(camAlt))
            val y = aa.altitudeDeg - camAlt
            val rollRad = Math.toRadians(-roll.toDouble())
            val rx = x * cos(rollRad) - y * sin(rollRad)
            val ry = x * sin(rollRad) + y * cos(rollRad)
            val angle = atan2((-ry).toDouble(), rx).toFloat() // 화면 y는 아래쪽이 양수
            val cx = width / 2f
            val cy = height / 2f
            val radius = 96f * density
            val ax = cx + cos(angle) * radius
            val ay = cy + sin(angle) * radius

            // 유도 링
            strokePaint.color = Color.argb(110, Color.red(col), Color.green(col), Color.blue(col))
            strokePaint.strokeWidth = 1.6f * density
            canvas.drawCircle(cx, cy, radius, strokePaint)

            // 화살촉
            val path = Path()
            val s = 17f * density
            path.moveTo(ax + cos(angle) * s, ay + sin(angle) * s)
            path.lineTo(ax + cos(angle + 2.55f) * s, ay + sin(angle + 2.55f) * s)
            path.lineTo(ax + cos(angle - 2.55f) * s, ay + sin(angle - 2.55f) * s)
            path.close()
            glowPaint.color = Color.argb(80, Color.red(col), Color.green(col), Color.blue(col))
            canvas.drawCircle(ax, ay, 26f * density, glowPaint)
            fillPaint.color = col
            canvas.drawPath(path, fillPaint)

            // 안내 칩: 이름 · 방향 · 고도 · 거리
            val chipText = if (isPolaris) "★ $name · $dirText · ${sep.toInt()}° 남음"
                else "$name · $dirText · ${sep.toInt()}°"
            addPillLabel(chipText, cx, cy + radius + 34f * density, col, true, density, LabelPriority.TARGET)
        }
    }

    private fun drawCenterMessage(canvas: Canvas, msg: String, density: Float) {
        textPaint.textSize = 15f * density
        textPaint.color = nightColor(235, 242, 255, 230)
        val w = textPaint.measureText(msg) + 32f * density
        val h = 32f * density
        val cy = height / 2f + 86f * density
        val rect = RectF(width / 2f - w / 2, cy - h / 2, width / 2f + w / 2, cy + h / 2)
        pillPaint.style = Paint.Style.FILL
        pillPaint.color = if (nightMode) Color.argb(170, 34, 4, 4) else Color.argb(160, 6, 12, 32)
        canvas.drawRoundRect(rect, h / 2, h / 2, pillPaint)
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2
        canvas.drawText(msg, width / 2f, baseline, textPaint)
    }

    // ---------- 터치: 탭 선택 / 핀치 줌 ----------
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private var pinchStartDist = 0f
    private var pinchStartZoom = 1.0
    private var activePointerCount = 0

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val density = resources.displayMetrics.density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                moved = false
                activePointerCount = 1
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) {
                    activePointerCount = event.pointerCount
                    pinchStartDist = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
                    pinchStartZoom = zoomFactor
                    moved = true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2 && pinchStartDist > 1f) {
                    val d = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
                    zoomFactor = (pinchStartZoom * pinchStartDist / d).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    moved = true
                } else if (hypot(event.x - downX, event.y - downY) > 14f * density) {
                    moved = true
                }
            }
            MotionEvent.ACTION_UP -> {
                if (!moved && activePointerCount <= 1) {
                    handleTap(event.x, event.y, density)
                }
                activePointerCount = 0
            }
            MotionEvent.ACTION_CANCEL -> {
                activePointerCount = 0
                moved = false
            }
        }
        return true
    }

    private fun handleTap(x: Float, y: Float, density: Float) {
        var best: Hit? = null
        var bestScore = Float.MAX_VALUE
        for (h in hits) {
            val d = hypot(x - h.x, y - h.y)
            if (d <= h.radiusPx) {
                val score = d - h.priority * 14f * density
                if (score < bestScore) {
                    bestScore = score
                    best = h
                }
            }
        }
        if (best != null) {
            if (best.obj.kind == SkyKind.CONSTELLATION) {
                selectedConstellation = best.obj.id
            }
            invalidate()
            performClick()
            onObjectTapped?.invoke(best.obj)
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
