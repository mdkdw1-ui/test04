package com.dsa.test04

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.hardware.GeomagneticField
import android.hardware.display.DisplayManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaActionSound
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Display
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    companion object {
        /** v1.14: 야간 모드에서 대화상자 안 칩 버튼의 배경을 붉게 바꿀 때 쓰는 태그. */
        const val DIALOG_CHIP_TAG = "dialog_chip"
    }

    private lateinit var previewView: PreviewView
    private lateinit var overlay: StarOverlayView
    private lateinit var nightTint: View
    private lateinit var shutterFlash: View
    private lateinit var permissionOverlay: LinearLayout
    private lateinit var permissionText: TextView
    private lateinit var permissionBtn: Button
    private lateinit var settingsBtn: Button
    private lateinit var calibSeek: SeekBar
    private lateinit var calibLabel: TextView
    private lateinit var calibCard: LinearLayout
    private lateinit var autoMatchBtn: Button
    private lateinit var autoMatchLabel: TextView
    private lateinit var nightBtn: ImageButton
    private lateinit var timeBtn: ImageButton
    private lateinit var filterBtn: ImageButton
    private lateinit var calibBtn: View
    private lateinit var settingsChip: ImageButton
    private lateinit var hudHeader: LinearLayout
    private lateinit var hudToggle: TextView
    private lateinit var hudDetails: LinearLayout
    private lateinit var hudSensorTip: TextView

    private lateinit var hudDirection: TextView
    private lateinit var hudInfo: TextView
    private lateinit var hudSky: TextView
    private lateinit var hudSkyTip: TextView
    private lateinit var hudSunTimes: TextView
    private lateinit var hudClock: TextView
    private lateinit var timeBadge: TextView

    private lateinit var detailCard: LinearLayout
    private lateinit var detailTitle: TextView
    private lateinit var detailMeta: TextView
    private lateinit var detailBody: TextView
    private lateinit var detailGuideBtn: Button
    /** v1.16: 상세 시트에 마지막으로 그린 내용(공유 버튼이 그대로 내보냄). */
    private var detailData: ObjectDetail? = null
    private lateinit var detailClearBtn: Button

    private lateinit var timePanel: LinearLayout
    private lateinit var filterPanel: LinearLayout
    private lateinit var timeLabel: TextView
    private lateinit var timeSeek: SeekBar
    private var presetButtons: Map<SkyObservation.Preset, Button> = emptyMap()

    private lateinit var prefs: SharedPreferences

    private var lastLat = 0.0
    private var lastLon = 0.0
    private var lastHud: HudState? = null
    private var detailObject: SkyObject? = null
    private var timeOverrideMs: Long? = null
    private var suppressSeek = false
    private var cachedSunDayKey = ""
    private var cachedSunTimes: SunTimes? = null

    // v1.12: HUD 접기·위치 안내·나침반 정확도·야간 촬영 노출·설정 화면 상태
    private var hudCollapsed = false
    private var locationRequestedAt = 0L
    private var lastCompassAccuracy = -1
    private var cameraDeniedHard = false
    private var locationDeniedHard = false
    private var camera: Camera? = null
    private var exposureSupported = false
    private var exposureMin = 0
    private var exposureMax = 0
    private var exposureStep = 0.0
    private var suppressExposureSeek = false
    private var settingsDialog: AlertDialog? = null
    private var settingsView: View? = null
    // v1.13: 별자리 목록 대화상자(항목을 누르면 닫습니다).
    private var dialogList: AlertDialog? = null

    private var sensorHelper: SensorHelper? = null
    private var locationManager: LocationManager? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var started = false
    private var shutterSound: MediaActionSound? = null
    private var autoMatchEnabled = true
    private var autoMatchBusy = false
    private var lastAutoMatchMs = 0L
    // 잘못된 한 프레임 매치가 화면을 틀지 않게, 첫 보정은 연속 2회 같은 잔차일 때만 적용.
    // 중간에 인식 실패(null)가 한 번 끼어도 바로 버리지 않고 5초까지 유효하게 둔다.
    private var pendingResidualDx: Double? = null
    private var pendingResidualDy: Double? = null
    private var pendingResidualAtMs: Long = 0L
    private var autoMatchLocked = false
    private val autoMatchExecutor = Executors.newSingleThreadExecutor()
    private val autoMatchLoop = object : Runnable {
        override fun run() {
            runAutoMatchOnce()
            handler.postDelayed(this, 1400L)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var detailTick = 0

    private val cameraPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraDeniedHard = false
            requestLocationPermission()
        } else {
            cameraDeniedHard = !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            showPrompt(PermissionGuidance.cameraDenied(cameraDeniedHard))
        }
    }

    private val locationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val fine = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fine || coarse) {
            locationDeniedHard = false
            hidePermissionOverlay()
            startServicesIfPossible()
            refreshSkyHud()
        } else {
            locationDeniedHard = !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) &&
                !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)
            showPrompt(PermissionGuidance.locationDenied(locationDeniedHard))
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            updateLocation(location)
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) {
                sensorHelper?.displayRotation = currentDisplayRotation()
            }
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (timeOverrideMs == null) {
                overlay.simTimeMs = now
            }
            updateTimeUi()
            refreshSkyHud()
            detailTick++
            if (detailCard.visibility == View.VISIBLE && detailTick % 2 == 0) {
                refreshDetailIfVisible()
            }
            handler.postDelayed(this, 500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        prefs = getSharedPreferences("star_cam_prefs", Context.MODE_PRIVATE)

        // 천체 카탈로그(자산 TSV) 로드 — 수십 ms 내 완료
        try {
            CelestialData.load(this)
        } catch (_: Exception) {
        }

        previewView = findViewById(R.id.previewView)
        overlay = findViewById(R.id.starOverlay)
        nightTint = findViewById(R.id.nightTint)
        shutterFlash = findViewById(R.id.shutterFlash)
        permissionOverlay = findViewById(R.id.permissionOverlay)
        permissionText = findViewById(R.id.permissionText)
        permissionBtn = findViewById(R.id.permissionBtn)
        settingsBtn = findViewById(R.id.settingsBtn)
        calibSeek = findViewById(R.id.calibSeek)
        calibLabel = findViewById(R.id.calibLabel)
        calibCard = findViewById(R.id.calibCard)
        autoMatchBtn = findViewById(R.id.autoMatchBtn)
        autoMatchLabel = findViewById(R.id.autoMatchLabel)
        nightBtn = findViewById(R.id.nightBtn)
        timeBtn = findViewById(R.id.timeBtn)
        filterBtn = findViewById(R.id.filterBtn)
        calibBtn = findViewById(R.id.calibBtn)
        settingsChip = findViewById(R.id.settingsChip)
        hudHeader = findViewById(R.id.hudHeader)
        hudToggle = findViewById(R.id.hudToggle)
        hudDetails = findViewById(R.id.hudDetails)
        hudSensorTip = findViewById(R.id.hudSensorTip)

        hudDirection = findViewById(R.id.hudDirection)
        hudInfo = findViewById(R.id.hudInfo)
        hudSky = findViewById(R.id.hudSky)
        hudSkyTip = findViewById(R.id.hudSkyTip)
        hudSunTimes = findViewById(R.id.hudSunTimes)
        hudClock = findViewById(R.id.hudClock)
        timeBadge = findViewById(R.id.timeBadge)

        detailCard = findViewById(R.id.detailCard)
        detailTitle = findViewById(R.id.detailTitle)
        detailMeta = findViewById(R.id.detailMeta)
        detailBody = findViewById(R.id.detailBody)
        detailGuideBtn = findViewById(R.id.detailGuideBtn)
        detailClearBtn = findViewById(R.id.detailClearBtn)

        timePanel = findViewById(R.id.timePanel)
        filterPanel = findViewById(R.id.filterPanel)
        timeLabel = findViewById(R.id.timeLabel)
        timeSeek = findViewById(R.id.timeSeek)

        val root = findViewById<View>(R.id.rootLayout)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
        // 기본 PERFORMANCE(SurfaceView)에서는 PreviewView.bitmap이 비동기 PixelCopy라
        // 즉시 읽으면 빈 프레임이 돌아와 별 검출이 항상 실패한다. TextureView로 고정한다.
        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        overlay.onObjectTapped = { obj -> onObjectSelected(obj, autoTarget = false) }
        overlay.onHudChanged = { state -> updateHud(state) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    detailCard.visibility == View.VISIBLE -> {
                        detailCard.visibility = View.GONE
                        detailObject = null
                        overlay.invalidate()
                    }
                    timePanel.visibility == View.VISIBLE || filterPanel.visibility == View.VISIBLE || calibCard.visibility == View.VISIBLE ->
                        closePanels()
                    overlay.target != null -> {
                        overlay.target = null
                        refreshDetailGuideButtons()
                        overlay.invalidate()
                    }
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })

        setupDetailButtons()
        setupTimePanel()
        setupFilterPanel()
        setupCalibration()
        setupNightMode()
        setupRailButtons()

        hudCollapsed = prefs.getBoolean("hud_collapsed", false)
        applyHudCollapsed()
        hudHeader.setOnClickListener { toggleHudCollapsed() }
        settingsChip.setOnClickListener { showSettingsDialog() }

        permissionBtn.setOnClickListener {
            when {
                !hasCameraPermission() -> {
                    if (cameraDeniedHard) openAppSettings()
                    else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                }
                !hasLocationPermission() -> {
                    if (locationDeniedHard) openAppSettings()
                    else requestLocationPermission()
                }
                else -> {
                    hidePermissionOverlay()
                    startServicesIfPossible()
                }
            }
        }
        settingsBtn.setOnClickListener { openAppSettings() }

        // 초기 상태 반영
        overlay.simTimeMs = System.currentTimeMillis()
        updateTimeUi()
        refreshSkyHud()

        if (hasCameraPermission() && hasLocationPermission()) {
            hidePermissionOverlay()
            startServicesIfPossible()
        } else if (!hasCameraPermission()) {
            showPrompt(PermissionGuidance.bothMissing())
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        } else {
            showPrompt(PermissionGuidance.locationDenied(false))
            requestLocationPermission()
        }
    }

    // ---------------- 생명주기 ----------------
    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        try {
            displayManager().registerDisplayListener(displayListener, handler)
        } catch (_: Exception) {
        }
        sensorHelper?.displayRotation = currentDisplayRotation()
        handler.removeCallbacks(autoMatchLoop)
        handler.postDelayed(autoMatchLoop, 900L)
        if (started) {
            sensorHelper?.start()
            requestLocationUpdates()
        }
        if (!hasCameraPermission() || !hasLocationPermission()) {
            syncPermissionOverlayAfterResume()
        } else if (!started) {
            hidePermissionOverlay()
            startServicesIfPossible()
        }
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(autoMatchLoop)
        handler.removeCallbacks(ticker)
        try {
            displayManager().unregisterDisplayListener(displayListener)
        } catch (_: Exception) {
        }
        sensorHelper?.stop()
        stopLocationUpdates()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        sensorHelper?.stop()
        sensorHelper = null
        stopLocationUpdates()
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
        }
        cameraProvider = null
        camera = null
        try {
            shutterSound?.release()
        } catch (_: Exception) {
        }
        shutterSound = null
        autoMatchExecutor.shutdownNow()
    }

    private fun displayManager(): DisplayManager =
        getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

    private fun currentDisplayRotation(): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display?.rotation ?: Surface.ROTATION_0
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay.rotation
            }
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
    }

    // ---------------- 권한 ----------------
    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun requestLocationPermission() {
        if (hasLocationPermission()) {
            hidePermissionOverlay()
            startServicesIfPossible()
            refreshSkyHud()
        } else {
            locationPermLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun showPrompt(prompt: PermissionGuidance.Prompt) {
        permissionText.text = prompt.message
        permissionBtn.text = prompt.buttonLabel
        settingsBtn.visibility = if (prompt.showSettings) View.VISIBLE else View.GONE
        permissionOverlay.visibility = View.VISIBLE
    }

    private fun hidePermissionOverlay() {
        permissionOverlay.visibility = View.GONE
    }

    /** 앱 설정에서 일부 권한만 허용하고 돌아왔을 때 안내를 갱신한다. */
    private fun syncPermissionOverlayAfterResume() {
        if (permissionOverlay.visibility != View.VISIBLE) return
        if (!hasCameraPermission()) {
            showPrompt(PermissionGuidance.cameraDenied(cameraDeniedHard))
        } else if (!hasLocationPermission()) {
            showPrompt(PermissionGuidance.locationDenied(locationDeniedHard))
        }
    }

    private fun openAppSettings() {
        try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "앱 설정을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------------- 카메라·센서·위치 ----------------
    private fun startServicesIfPossible() {
        if (started) return
        if (!hasCameraPermission() || !hasLocationPermission()) return
        started = true
        startCamera()
        startSensors()
        requestLocationUpdates()
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider
                val preview = Preview.Builder().build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                provider.unbindAll()
                val bound = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                camera = bound
                applySavedExposure(bound)
            } catch (e: Exception) {
                onCameraStartFailed(e.message ?: e.javaClass.simpleName)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /** 카메라 시작 실패: 무한 재시도를 막고 안내 오버레이로 다시 시도할 수 있게 한다. */
    private fun onCameraStartFailed(detail: String?) {
        started = false
        camera = null
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
        }
        cameraProvider = null
        sensorHelper?.stop()
        stopLocationUpdates()
        showPrompt(PermissionGuidance.cameraStartFailed(detail))
    }

    private fun startSensors() {
        if (sensorHelper != null) {
            sensorHelper?.displayRotation = currentDisplayRotation()
            return
        }
        val helper = SensorHelper(this) { orientation ->
            overlay.updateOrientation(
                orientation.azimuthDeg,
                orientation.altitudeDeg,
                orientation.rollDeg
            )
        }
        helper.onCompassAccuracy = { accuracy ->
            runOnUiThread { updateCompassTip(accuracy) }
        }
        helper.displayRotation = currentDisplayRotation()
        sensorHelper = helper
        helper.start()
    }

    @SuppressLint("MissingPermission")
    private fun requestLocationUpdates() {
        if (!hasLocationPermission()) return
        locationRequestedAt = System.currentTimeMillis()
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        locationManager = lm
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        for (p in providers) {
            try {
                if (lm.isProviderEnabled(p)) {
                    lm.requestLocationUpdates(p, 1500L, 0f, locationListener)
                }
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
        for (p in providers) {
            try {
                val loc = lm.getLastKnownLocation(p)
                if (loc != null) updateLocation(loc)
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
    }

    private fun stopLocationUpdates() {
        try {
            locationManager?.removeUpdates(locationListener)
        } catch (_: Exception) {
        }
    }

    private fun updateLocation(location: Location) {
        lastLat = location.latitude
        lastLon = location.longitude
        overlay.lat = lastLat
        overlay.lon = lastLon
        // 센서 방위각(자북)을 진북으로 바꾸는 편각. 서울 약 -9도.
        try {
            overlay.declinationDeg = GeomagneticField(
                lastLat.toFloat(), lastLon.toFloat(),
                location.altitude.toFloat(), System.currentTimeMillis()
            ).declination
        } catch (_: Exception) {
        }
        overlay.hasLocation = true
        cachedSunDayKey = ""
        refreshSkyHud()
        overlay.invalidate()
    }

    // ---------------- HUD ----------------
    private fun updateHud(state: HudState) {
        lastHud = state
        val az = ((state.azimuthDeg % 360f) + 360f) % 360f
        val azInt = az.roundToInt() % 360
        hudDirection.text = "${Astronomy.compassName(az.toDouble())}쪽 · 방위 $azInt° · 고도 ${Astronomy.formatAltitude(state.altitudeDeg.toDouble())}"
        val loc = if (overlay.hasLocation) {
            String.format(Locale.US, "위도 %.4f · 경도 %.4f", lastLat, lastLon)
        } else "위치 확인 중"
        val nearest = state.nearestName?.let { " · 가까운 별자리 $it" } ?: ""
        hudInfo.text = "화면 안 별자리 ${state.visibleConstellations}개 · 별 ${state.visibleStars}개 · 화각 ${state.fovDeg.roundToInt()}°$nearest\n$loc"
    }

    /** 나침반(회전벡터·자기장) 정확도가 낮으면 HUD에 8자 흔들기 안내를 띄운다. */
    private fun updateCompassTip(accuracy: Int) {
        lastCompassAccuracy = accuracy
        val tip = CompassGuidance.tip(accuracy)
        hudSensorTip.text = tip ?: ""
        hudSensorTip.visibility = if (tip != null) View.VISIBLE else View.GONE
        refreshSettingsUi()
    }

    private fun locationProviderEnabled(): Boolean {
        return try {
            val lm = locationManager
                ?: (getSystemService(Context.LOCATION_SERVICE) as LocationManager).also { locationManager = it }
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        } catch (_: Exception) {
            true
        }
    }

    private fun computeSunTimes(nowMs: Long, lat: Double, lon: Double, tz: TimeZone): SunTimes {
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = nowMs
        val dayKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}-${lat.toInt()}-${lon.toInt()}"
        cachedSunTimes?.let { if (dayKey == cachedSunDayKey) return it }
        val startCal = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = startCal.timeInMillis
        val endCal = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val len = endCal.timeInMillis - start
        val times = SkyObservation.sunTimes(start, len, lat, lon)
        cachedSunDayKey = dayKey
        cachedSunTimes = times
        return times
    }

    private fun refreshSkyHud() {
        val now = overlay.simTimeMs
        if (!overlay.hasLocation) {
            hudSky.text = "관측 여건 · 위치 확인 중"
            hudSkyTip.text = if (!hasLocationPermission()) {
                "위치 권한을 허용하면 일출·일몰과 관측 팁을 보여드립니다."
            } else {
                val waited = if (locationRequestedAt > 0L) System.currentTimeMillis() - locationRequestedAt else 0L
                val state = LocationGuidance.state(false, locationProviderEnabled(), waited)
                LocationGuidance.tip(state)
            }
            hudSunTimes.text = "🌅 --:--  🌇 --:--  · 달 위상 확인 중"
            return
        }
        val sunAlt = SkyObservation.sunAltitudeDeg(now, lastLat, lastLon)
        val moon = SolarSystem.moonInfo(now)
        val moonAlt = Astronomy.altAzOf(moon.raDeg, moon.decDeg, lastLat, lastLon, now).altitudeDeg
        val status = SkyObservation.skyStatus(true, sunAlt, moon.illumination, moonAlt, moon.waxing)
        hudSky.text = status.headline
        hudSkyTip.text = status.tip

        val tz = TimeZone.getDefault()
        val times = computeSunTimes(now, lastLat, lastLon, tz)
        val sb = StringBuilder()
        sb.append("🌅 ").append(SkyObservation.formatClock(times.sunriseMs, tz))
        sb.append("  🌇 ").append(SkyObservation.formatClock(times.sunsetMs, tz))
        sb.append("  ").append(SkyObservation.moonPhaseEmoji(moon.illumination, moon.waxing))
        sb.append(" ").append((moon.illumination * 100).roundToInt()).append("% ")
        sb.append(moon.phaseName)
        sb.append("\n")
        if (sunAlt > SkyObservation.SUNRISE_ALT) {
            sb.append("천문박명 종료 ").append(SkyObservation.formatClock(times.astroDuskMs ?: times.civilDuskMs, tz))
            sb.append(" · 천문황혼 시작 ").append(SkyObservation.formatClock(times.astroDawnMs ?: times.civilDawnMs, tz))
        } else {
            sb.append("천문황혼 시작 ").append(SkyObservation.formatClock(times.astroDawnMs ?: times.civilDawnMs, tz))
            sb.append(" · 천문박명 종료 ").append(SkyObservation.formatClock(times.astroDuskMs ?: times.civilDuskMs, tz))
        }
        hudSunTimes.text = sb.toString()
    }

    // ---------------- 타임머신 ----------------
    private fun setupTimePanel() {
        presetButtons = mapOf(
            SkyObservation.Preset.NOW to findViewById(R.id.presetNow),
            SkyObservation.Preset.NIGHT to findViewById(R.id.presetNight),
            SkyObservation.Preset.MIDNIGHT to findViewById(R.id.presetMidnight),
            SkyObservation.Preset.DAWN to findViewById(R.id.presetDawn),
            SkyObservation.Preset.TOMORROW_NIGHT to findViewById(R.id.presetTomorrow),
            SkyObservation.Preset.NEXT_WEEK to findViewById(R.id.presetWeek)
        )
        for ((preset, btn) in presetButtons) {
            btn.setOnClickListener { applyPreset(preset) }
        }
        findViewById<Button>(R.id.pickDateBtn).setOnClickListener { showDateTimePickers() }
        timeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser || suppressSeek) return
                val offsetMin = (progress - 48) * 15
                val base = System.currentTimeMillis()
                setFixedTime(base + offsetMin * 60_000L, null)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun applyPreset(preset: SkyObservation.Preset) {
        if (preset == SkyObservation.Preset.NOW) {
            timeOverrideMs = null
            overlay.simTimeMs = System.currentTimeMillis()
            refreshPresetSelection(preset)
            syncTimeSeekToNow()
            updateTimeUi()
            refreshSkyHud()
            refreshDetailIfVisible()
            return
        }
        val target = SkyObservation.presetTime(preset, System.currentTimeMillis(), TimeZone.getDefault())
        setFixedTime(target, preset)
        syncTimeSeekFromNow(target)
    }

    private fun setFixedTime(ms: Long, preset: SkyObservation.Preset?) {
        timeOverrideMs = ms
        overlay.simTimeMs = ms
        refreshPresetSelection(preset)
        updateTimeUi()
        refreshSkyHud()
        refreshDetailIfVisible()
    }

    private fun syncTimeSeekToNow() {
        suppressSeek = true
        timeSeek.progress = 48
        suppressSeek = false
    }

    private fun syncTimeSeekFromNow(targetMs: Long) {
        val diffMin = ((targetMs - System.currentTimeMillis()) / 60000.0)
        val clamped = diffMin.coerceIn(-720.0, 720.0)
        suppressSeek = true
        timeSeek.progress = (48 + clamped / 15.0).roundToInt().coerceIn(0, 96)
        suppressSeek = false
    }

    private fun refreshPresetSelection(active: SkyObservation.Preset?) {
        for ((preset, btn) in presetButtons) {
            btn.isSelected = preset == active
        }
    }

    private fun updateTimeUi() {
        val tz = TimeZone.getDefault()
        val sim = overlay.simTimeMs
        hudClock.text = SkyObservation.formatClock(sim, tz)
        val fixed = timeOverrideMs
        if (fixed == null) {
            timeBadge.text = "지금"
            timeBadge.isSelected = false
            timeLabel.text = "지금 하늘"
        } else {
            val cal = Calendar.getInstance(tz)
            cal.timeInMillis = sim
            timeBadge.text = String.format(
                Locale.US, "⏳ %d/%d %02d:%02d",
                cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH),
                cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)
            )
            timeBadge.isSelected = true
            timeLabel.text = SkyObservation.formatDateTime(sim, tz)
        }
    }

    private fun showDateTimePickers() {
        val tz = TimeZone.getDefault()
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = overlay.simTimeMs
        android.app.DatePickerDialog(this, { _, year, month, day ->
            android.app.TimePickerDialog(this, { _, hour, minute ->
                val c = Calendar.getInstance(tz)
                c.set(Calendar.YEAR, year)
                c.set(Calendar.MONTH, month)
                c.set(Calendar.DAY_OF_MONTH, day)
                c.set(Calendar.HOUR_OF_DAY, hour)
                c.set(Calendar.MINUTE, minute)
                c.set(Calendar.SECOND, 0)
                c.set(Calendar.MILLISECOND, 0)
                setFixedTime(c.timeInMillis, null)
                syncTimeSeekFromNow(c.timeInMillis)
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    // ---------------- 필터 ----------------
    private fun setupFilterPanel() {
        bindFilter(findViewById(R.id.fLinesBtn), "show_lines", true) { overlay.showConstellationLines = it }
        bindFilter(findViewById(R.id.fLabelsBtn), "show_labels", true) { overlay.showConstellationLabels = it }
        bindFilter(findViewById(R.id.fStarNamesBtn), "star_names", true) { overlay.showStarNames = it }
        bindFilter(findViewById(R.id.fPlanetsBtn), "planets", true) { overlay.showPlanets = it }
        bindFilter(findViewById(R.id.fMoonBtn), "moon", true) { overlay.showMoon = it }
        bindFilter(findViewById(R.id.fSunBtn), "sun", true) { overlay.showSun = it }
        bindFilter(findViewById(R.id.fMessierBtn), "messier", false) { overlay.showMessier = it }
        bindFilter(findViewById(R.id.fMessierAllBtn), "messier_all", false) { overlay.messierAllMagnitudes = it }
        bindFilter(findViewById(R.id.fHorizonBtn), "horizon", true) { overlay.showHorizon = it }
        bindFilter(findViewById(R.id.fGuidesBtn), "sky_guides", true) { overlay.showSkyGuides = it }
    }

    private fun bindFilter(btn: Button, key: String, default: Boolean, apply: (Boolean) -> Unit) {
        var on = prefs.getBoolean(key, default)
        btn.tag = btn.text.toString()
        btn.isSelected = on
        btn.text = chipText(btn, on)
        apply(on)
        btn.setOnClickListener {
            on = !on
            btn.isSelected = on
            btn.text = chipText(btn, on)
            prefs.edit().putBoolean(key, on).apply()
            apply(on)
            overlay.invalidate()
        }
    }

    private fun chipText(btn: Button, on: Boolean): String {
        val base = btn.tag as? String ?: btn.text.toString().removePrefix("✓ ")
        return if (on) "✓ $base" else base
    }

    // ---------------- 보정 ----------------
    private fun setupCalibration() {
        // 1.08부터 자기 편각을 자동 반영하므로, 그 전에 수동으로 맞춘
        // az_offset에는 편각(서울 약 -9도)이 섞여 있어 그대로 두면 이중
        // 보정이 된다. 첫 실행 때 한 번만 0으로 초기화하고 플래그를 세워,
        // 이후 새로 맞춘 수동 보정은 지우지 않는다.
        if (!prefs.getBoolean("az_offset_decl_migrated", false)) {
            prefs.edit()
                .putFloat("az_offset", 0f)
                .putBoolean("az_offset_decl_migrated", true)
                .apply()
        }
        val savedOffset = prefs.getFloat("az_offset", 0f)
        overlay.azOffset = savedOffset
        calibLabel.text = String.format(Locale.US, "방위각 보정: %+.1f°", savedOffset)
        suppressSeek = true
        calibSeek.progress = (300 + savedOffset * 10f).roundToInt().coerceIn(0, 600)
        suppressSeek = false
        calibSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val offset = (progress - 300) / 10f
                overlay.azOffset = offset
                calibLabel.text = String.format(Locale.US, "방위각 보정: %+.1f°", offset)
                prefs.edit().putFloat("az_offset", offset).apply()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        findViewById<Button>(R.id.resetCalibBtn).setOnClickListener {
            calibSeek.progress = 300
            overlay.autoAzOffset = 0f
            overlay.autoAltOffset = 0f
            overlay.setDetectedMarkers(emptyList())
            lastAutoMatchMs = 0L
            clearPendingResidual()
            autoMatchLocked = false
            updateAutoMatchUi("자동 보정을 초기화했습니다.")
        }
        autoMatchEnabled = prefs.getBoolean("auto_match", true)
        updateAutoMatchUi(null)
        autoMatchBtn.setOnClickListener {
            setAutoMatchEnabled(!autoMatchEnabled)
        }
    }

    private fun setAutoMatchEnabled(enabled: Boolean) {
        autoMatchEnabled = enabled
        prefs.edit().putBoolean("auto_match", enabled).apply()
        if (!enabled) {
            overlay.autoAzOffset = 0f
            overlay.autoAltOffset = 0f
            overlay.setDetectedMarkers(emptyList())
            clearPendingResidual()
            autoMatchLocked = false
            updateAutoMatchUi("센서 방식만 사용합니다.")
        } else {
            updateAutoMatchUi("밝은 별을 찾으면 방향 오차를 자동으로 맞춥니다.")
        }
        refreshSettingsUi()
        overlay.invalidate()
    }

    private fun updateAutoMatchUi(status: String?) {
        autoMatchBtn.text = if (autoMatchEnabled) "카메라 별 인식 보정 켜짐" else "카메라 별 인식 보정 꺼짐"
        autoMatchBtn.isSelected = autoMatchEnabled
        if (status != null) autoMatchLabel.text = status
    }

    private fun clearPendingResidual() {
        pendingResidualDx = null
        pendingResidualDy = null
        pendingResidualAtMs = 0L
    }

    /**
     * 카메라 미리보기 프레임에서 밝은 별을 검출해 예측 위치와 비교하고,
     * 공통 오차만큼 방향을 보정한다. 인식이 안 되면 보정량을 서서히
     * 0으로 되돌려 센서 방식으로 자연스럽게 돌아간다.
     */
    private fun runAutoMatchOnce() {
        if (!autoMatchEnabled || autoMatchBusy || !started) return
        val now = System.currentTimeMillis()
        fun decayToSensor(reason: String) {
            if (lastAutoMatchMs != 0L && now - lastAutoMatchMs > 10_000L) {
                overlay.autoAzOffset *= 0.7f
                overlay.autoAltOffset *= 0.7f
                if (abs(overlay.autoAzOffset) < 0.05f) overlay.autoAzOffset = 0f
                if (abs(overlay.autoAltOffset) < 0.05f) overlay.autoAltOffset = 0f
                if (overlay.autoAzOffset == 0f && overlay.autoAltOffset == 0f) {
                    autoMatchLocked = false
                }
                overlay.setDetectedMarkers(emptyList())
            }
            updateAutoMatchUi(reason)
        }
        when {
            timeOverrideMs != null -> { decayToSensor("시간 이동 중에는 카메라 보정을 쉽니다."); return }
            !overlay.hasLocation -> { decayToSensor("위치 확인 후 카메라 보정을 시작합니다."); return }
            abs(overlay.roll) > 25f -> { decayToSensor("폰을 세우면 카메라 보정이 동작합니다."); return }
            overlay.altitude > 72f || overlay.altitude < -5f -> {
                decayToSensor("하늘을 비추면 카메라 보정이 동작합니다."); return
            }
        }
        val predicted = overlay.predictedBrightStars()
        if (predicted.size < 3) {
            decayToSensor("화면 안 밝은 별이 적어 센서 방식으로 표시 중입니다.")
            return
        }
        val frame = try { previewView.bitmap } catch (_: Exception) { null }
        if (frame == null) {
            decayToSensor("카메라 화면을 읽는 중입니다.")
            return
        }
        val hFov = overlay.cameraHFovDeg()
        val vFov = overlay.cameraVFovDeg()
        // 예측과 같은 순간의 카메라 방향을 잡아 둔다. 프레임을 처리하는 동안 폰이
        // 움직였으면 그 잔차는 지금 방향에 맞지 않으므로 적용하지 않는다(v1.12).
        val captureAz = overlay.camAzDeg()
        val captureAlt = overlay.camAltDeg()
        val camAlt = captureAlt
        autoMatchBusy = true
        autoMatchExecutor.execute {
            var detected: List<StarMatch.DetectedPoint> = emptyList()
            var residual: StarMatch.Residual? = null
            try {
                // 원본 프레임 휘도에서 블록 최대값으로 바로 축소한다.
                // bilinear(createScaledBitmap)로 먼저 줄이면 점광원인 별
                // 피크가 주변 배경과 평균돼 임계값 아래로 떨어지므로,
                // 어떤 평균 축소도 거치지 않고 maxPool만으로 줄인다.
                // 블록 크기는 풀링 후 긴 축이 기존과 비슷한 약 720이 되게
                // 맞춘다(긴 축 2920이면 block=4 → 730).
                val longSide = maxOf(frame.width, frame.height).coerceAtLeast(1)
                val block = (longSide / 720.0).roundToInt().coerceIn(2, 6)
                val pixels = IntArray(frame.width * frame.height)
                frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
                // 별도 휘도 배열을 만들지 않고 같은 배열에 휘도를 덮어쓴다
                for (i in pixels.indices) {
                    val c = pixels[i]
                    pixels[i] = (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100
                }
                val pooled = StarMatch.maxPool(pixels, frame.width, frame.height, block = block)
                detected = StarMatch.detectBrightPoints(pooled.lum, pooled.width, pooled.height)
                residual = StarMatch.estimateResidual(detected, predicted, hFov, vFov)
            } catch (_: Exception) {
                detected = emptyList()
                residual = null
            } finally {
                frame.recycle()
            }
            val found = detected
            val res = residual
            handler.post {
                autoMatchBusy = false
                if (!autoMatchEnabled) return@post
                overlay.setDetectedMarkers(found)
                val driftValid = res == null || AutoMatchPolicy.isFrameStillValid(
                    captureAz, captureAlt, overlay.camAzDeg(), overlay.camAltDeg()
                )
                val pendingAge = if (pendingResidualAtMs != 0L)
                    System.currentTimeMillis() - pendingResidualAtMs else null
                val decision = AutoMatchPolicy.decide(
                    res, autoMatchLocked, pendingResidualDx, pendingResidualDy, pendingAge, driftValid
                )
                when (decision) {
                    AutoMatchPolicy.Decision.APPLY -> {
                        val r = res!!
                        clearPendingResidual()
                        autoMatchLocked = true
                        val corr = StarMatch.correctionFor(r, camAlt)
                        // 한 번에 다 움직이지 않고 60%씩, 단계당 최대 1.2도까지만 수렴시킨다
                        val stepAz = (corr[0].toFloat() * 0.6f).coerceIn(-1.2f, 1.2f)
                        val stepAlt = (corr[1].toFloat() * 0.6f).coerceIn(-1.2f, 1.2f)
                        overlay.autoAzOffset = (overlay.autoAzOffset + stepAz).coerceIn(-5f, 5f)
                        overlay.autoAltOffset = (overlay.autoAltOffset + stepAlt).coerceIn(-4f, 4f)
                        lastAutoMatchMs = System.currentTimeMillis()
                        updateAutoMatchUi(
                            String.format(
                                Locale.US,
                                "카메라 별 %d개 매치 · 자동 보정 방위 %+.1f° 고도 %+.1f°",
                                r.matches, overlay.autoAzOffset, overlay.autoAltOffset
                            )
                        )
                    }
                    AutoMatchPolicy.Decision.PENDING -> {
                        val r = res!!
                        pendingResidualDx = r.dxDeg
                        pendingResidualDy = r.dyDeg
                        pendingResidualAtMs = System.currentTimeMillis()
                        updateAutoMatchUi(
                            String.format(
                                Locale.US,
                                "카메라 별 %d개 후보 · 한 번 더 확인 중입니다.",
                                r.matches
                            )
                        )
                    }
                    AutoMatchPolicy.Decision.DISCARD -> {
                        if (res == null) {
                            // 한 번 실패했다고 확인 후보를 버리면 도심에서 연속 2회
                            // 확인이 거의 성립하지 않는다. 5초가 지난 후보만 버린다.
                            if (pendingResidualAtMs != 0L &&
                                System.currentTimeMillis() - pendingResidualAtMs > AutoMatchPolicy.CONFIRM_WINDOW_MS
                            ) {
                                clearPendingResidual()
                            }
                            decayToSensor("밝은 별 인식 대기 중입니다. 센서 방식으로 표시 중입니다.")
                        } else {
                            // 프레임 처리 중에 폰이 움직임: 이전 후보도 다른 방향 기준이므로 버린다.
                            clearPendingResidual()
                            decayToSensor("화면이 움직여 보정을 잠시 멈췄습니다.")
                        }
                    }
                }
                overlay.invalidate()
            }
        }
    }

    // ---------------- 적색 야간 모드 ----------------
    private fun setupNightMode() {
        val saved = prefs.getBoolean("night_mode", false)
        applyNightMode(saved)
        nightBtn.setOnClickListener {
            applyNightMode(!overlay.nightMode, persist = true)
        }
    }

    private fun applyNightMode(on: Boolean, persist: Boolean = false) {
        overlay.nightMode = on
        if (persist) prefs.edit().putBoolean("night_mode", on).apply()
        nightTint.visibility = if (on) View.VISIBLE else View.GONE
        nightBtn.isSelected = on
        applyNightChrome(on)
        try {
            val lp = window.attributes
            lp.screenBrightness = if (on) 0.5f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
        } catch (_: Exception) {
        }
        refreshSettingsUi()
    }

    /** 적색 야간 모드에서는 패널·칩·레일 배경도 붉은 유리 톤으로 바꿔 화면 전체를 한 톤으로 맞춘다. */
    private fun applyNightChrome(on: Boolean) {
        val panel = if (on) R.drawable.bg_glass_panel_night else R.drawable.bg_glass_panel
        val sheet = if (on) R.drawable.bg_detail_sheet_night else R.drawable.bg_detail_sheet
        val chip = if (on) R.drawable.bg_chip_night else R.drawable.bg_chip
        val rail = if (on) R.drawable.bg_rail_button_night else R.drawable.bg_rail_button
        val primary = if (on) R.drawable.bg_rail_button_primary_night else R.drawable.bg_rail_button_primary
        val permission = if (on) R.drawable.bg_permission_night else R.drawable.bg_permission

        for (id in intArrayOf(R.id.hudCard, R.id.timePanel, R.id.filterPanel, R.id.calibCard)) {
            findViewById<View>(id)?.setBackgroundResource(panel)
        }
        findViewById<View>(R.id.detailCard)?.setBackgroundResource(sheet)
        findViewById<View>(R.id.permissionOverlay)?.setBackgroundResource(permission)
        for (id in intArrayOf(
            R.id.searchBtn, R.id.listBtn, R.id.polarisBtn, R.id.timeBtn, R.id.filterBtn, R.id.nightBtn
        )) {
            findViewById<View>(id)?.setBackgroundResource(rail)
        }
        findViewById<View>(R.id.captureBtn)?.setBackgroundResource(primary)
        for (id in intArrayOf(
            R.id.timeBadge, R.id.settingsChip, R.id.detailCloseBtn, R.id.detailGuideBtn, R.id.detailShareBtn, R.id.detailClearBtn,
            R.id.presetNow, R.id.presetNight, R.id.presetMidnight, R.id.presetDawn,
            R.id.presetTomorrow, R.id.presetWeek, R.id.pickDateBtn,
            R.id.fLinesBtn, R.id.fLabelsBtn, R.id.fStarNamesBtn, R.id.fPlanetsBtn, R.id.fMoonBtn,
            R.id.fSunBtn, R.id.fMessierBtn, R.id.fMessierAllBtn, R.id.fHorizonBtn, R.id.fGuidesBtn,
            R.id.calibBtn, R.id.resetCalibBtn, R.id.autoMatchBtn, R.id.permissionBtn, R.id.settingsBtn
        )) {
            findViewById<View>(id)?.setBackgroundResource(chip)
        }
    }

    // ---------------- 우측 레일 ----------------
    private fun setupRailButtons() {
        findViewById<ImageButton>(R.id.searchBtn).setOnClickListener { showSearchDialog() }
        findViewById<ImageButton>(R.id.listBtn).setOnClickListener { showConstellationList() }
        findViewById<ImageButton>(R.id.polarisBtn).setOnClickListener { togglePolarisGuide() }
        timeBtn.setOnClickListener { togglePanel(timePanel, timeBtn) }
        filterBtn.setOnClickListener { togglePanel(filterPanel, filterBtn) }
        calibBtn.setOnClickListener { togglePanel(calibCard, calibBtn) }
        findViewById<ImageButton>(R.id.captureBtn).setOnClickListener { captureAr() }
    }

    private fun togglePanel(panel: LinearLayout, btn: View) {
        val willShow = panel.visibility != View.VISIBLE
        timePanel.visibility = View.GONE
        filterPanel.visibility = View.GONE
        calibCard.visibility = View.GONE
        timeBtn.isSelected = false
        filterBtn.isSelected = false
        calibBtn.isSelected = false
        if (willShow) {
            panel.visibility = View.VISIBLE
            btn.isSelected = true
            if (panel === timePanel) {
                val fixed = timeOverrideMs
                if (fixed == null) syncTimeSeekToNow() else syncTimeSeekFromNow(fixed)
            }
        }
        overlay.invalidate()
    }

    private fun closePanels() {
        timePanel.visibility = View.GONE
        filterPanel.visibility = View.GONE
        calibCard.visibility = View.GONE
        timeBtn.isSelected = false
        filterBtn.isSelected = false
        calibBtn.isSelected = false
    }

    // ---------------- 검색 ----------------
    private fun showSearchDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_search, null)
        val input = view.findViewById<EditText>(R.id.searchInput)
        val list = view.findViewById<ListView>(R.id.searchList)
        val emptyView = view.findViewById<TextView>(R.id.searchEmpty)
        var results: List<SearchResult> = emptyList()
        val adapter = ArrayAdapter<String>(this, R.layout.item_search_result, R.id.searchItemText, ArrayList())
        list.adapter = adapter

        fun refresh(query: String) {
            results = CatalogSearch.search(query, 60)
            adapter.clear()
            adapter.addAll(results.map { it.label })
            adapter.notifyDataSetChanged()
            val empty = results.isEmpty()
            list.visibility = if (empty) View.GONE else View.VISIBLE
            emptyView.visibility = if (empty) View.VISIBLE else View.GONE
        }
        refresh("")

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                refresh(s?.toString() ?: "")
            }
        })

        val dialog = AlertDialog.Builder(this)
            .setTitle("✦ 천체 찾기 · 찾아가기")
            .setView(view)
            .setNegativeButton("닫기", null)
            .create()

        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                val first = results.firstOrNull()
                if (first != null) {
                    dialog.dismiss()
                    onObjectSelected(first.obj, autoTarget = true)
                }
                true
            } else false
        }
        list.setOnItemClickListener { _, _, position, _ ->
            val r = results.getOrNull(position) ?: return@setOnItemClickListener
            dialog.dismiss()
            onObjectSelected(r.obj, autoTarget = true)
        }
        dialog.show()
        if (overlay.nightMode) {
            try {
                input.setBackgroundResource(R.drawable.bg_search_input_night)
            } catch (_: Exception) {
            }
        }
        styleDialog(dialog)
    }

    /**
     * 다이얼로그(별도 윈도우라 nightTint가 닿지 않는다)의 배경과 글자를
     * 적색 야간 모드에 맞춘다.
     */
    private fun styleDialog(dialog: AlertDialog) {
        val night = overlay.nightMode
        try {
            dialog.window?.setBackgroundDrawableResource(
                if (night) R.drawable.bg_glass_panel_night else R.drawable.bg_glass_panel
            )
        } catch (_: Exception) {
        }
        if (!night) return
        try {
            val decor = dialog.window?.decorView ?: return
            decor.post { tintDialogRed(decor) }
        } catch (_: Exception) {
        }
    }

    private fun tintDialogRed(view: View) {
        // v1.14: 대화상자는 nightTint가 닿지 않으므로 칩 배경·체크박스 표시까지 적색으로 바꾼다.
        if (view is Button && view.tag == DIALOG_CHIP_TAG) {
            view.setBackgroundResource(R.drawable.bg_chip_night)
        }
        when (view) {
            is CheckBox -> {
                view.setTextColor(Color.rgb(255, 190, 170))
                view.buttonTintList = ColorStateList.valueOf(Color.rgb(255, 150, 130))
            }
            is EditText -> {
                view.setTextColor(Color.rgb(255, 190, 170))
                view.setHintTextColor(Color.rgb(210, 120, 108))
            }
            is TextView -> view.setTextColor(Color.rgb(255, 170, 150))
            is ListView -> {
                try {
                    view.divider = ColorDrawable(Color.rgb(110, 40, 34))
                } catch (_: Exception) {
                }
            }
        }
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) tintDialogRed(view.getChildAt(i))
        }
    }

    /** 북극성 찾아가기: 전용 버튼으로 안내를 시작하고, 다시 누르면 끈다. */
    private fun togglePolarisGuide() {
        val polaris = CelestialData.polarisObject()
        if (overlay.target == polaris) {
            overlay.target = null
            refreshDetailGuideButtons()
            overlay.invalidate()
            Toast.makeText(this, "북극성 찾아가기 안내를 껐습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        if (CelestialData.polaris() == null) {
            Toast.makeText(this, "별 카탈로그를 불러오는 중입니다. 잠시 후 다시 눌러 주세요.", Toast.LENGTH_SHORT).show()
            return
        }
        overlay.selectedConstellation = "UMi"
        onObjectSelected(polaris, autoTarget = true)
        Toast.makeText(this, "북극성 찾아가기 안내를 시작합니다. 화살표 방향으로 폰을 돌려 주세요.", Toast.LENGTH_SHORT).show()
    }

    private fun onObjectSelected(obj: SkyObject, autoTarget: Boolean) {
        if (obj.kind == SkyKind.CONSTELLATION) {
            overlay.selectedConstellation = obj.id
        }
        if (autoTarget) {
            overlay.target = obj
        }
        closePanels()
        showDetail(obj)
        overlay.invalidate()
    }

    // ---------------- 별자리 목록 ----------------
    private fun showConstellationList() {
        if (CelestialData.constellations.isEmpty()) {
            Toast.makeText(this, "별자리 카탈로그를 불러오는 중입니다. 잠시 후 다시 시도해 주세요.", Toast.LENGTH_SHORT).show()
            return
        }
        // v1.13: 고도 순 정렬 + '지금 보이는 별자리만' 필터 + 요약 한 줄
        val hasLocation = overlay.hasLocation
        val all = ConstellationListPolicy.buildItems(
            CelestialData.constellations, overlay.simTimeMs, lastLat, lastLon, hasLocation
        )
        val view = layoutInflater.inflate(R.layout.dialog_constellation_list, null)
        val summaryView = view.findViewById<TextView>(R.id.listSummary)
        val onlyVisible = view.findViewById<CheckBox>(R.id.listVisibleOnly)
        val listView = view.findViewById<ListView>(R.id.listList)
        val emptyView = view.findViewById<TextView>(R.id.listEmpty)
        val adapter = ArrayAdapter<String>(this, R.layout.item_search_result, R.id.searchItemText, ArrayList())
        listView.adapter = adapter
        var shown: List<ConstellationListPolicy.Item> = all
        fun render() {
            shown = ConstellationListPolicy.filter(all, onlyVisible.isChecked, hasLocation)
            adapter.clear()
            adapter.addAll(shown.map { ConstellationListPolicy.label(it, hasLocation) })
            adapter.notifyDataSetChanged()
            val empty = shown.isEmpty()
            listView.visibility = if (empty) View.GONE else View.VISIBLE
            emptyView.visibility = if (empty) View.VISIBLE else View.GONE
            emptyView.text = ConstellationListPolicy.EMPTY_VISIBLE
            summaryView.text = ConstellationListPolicy.summary(
                ConstellationListPolicy.visibleCount(all), all.size, hasLocation
            )
        }
        onlyVisible.setText(ConstellationListPolicy.ONLY_VISIBLE)
        onlyVisible.isEnabled = ConstellationListPolicy.visibleFilterEnabled(hasLocation)
        onlyVisible.isChecked = false
        onlyVisible.setOnCheckedChangeListener { _, _ -> render() }
        listView.setOnItemClickListener { _, _, position, _ ->
            val item = shown.getOrNull(position) ?: return@setOnItemClickListener
            val c = item.constellation
            dialogList?.dismiss()
            onObjectSelected(SkyObject(SkyKind.CONSTELLATION, c.id, c.koreanName, c.latinName), autoTarget = true)
        }
        render()
        val dialog = AlertDialog.Builder(this)
            .setTitle(ConstellationListPolicy.TITLE)
            .setView(view)
            .setNegativeButton("닫기", null)
            .create()
        dialogList = dialog
        dialog.setOnDismissListener { dialogList = null }
        dialog.show()
        styleDialog(dialog)
    }

    // ---------------- 상세 바텀시트 ----------------
    private fun setupDetailButtons() {
        findViewById<ImageButton>(R.id.detailCloseBtn).setOnClickListener {
            detailCard.visibility = View.GONE
            detailObject = null
            overlay.invalidate()
        }
        detailGuideBtn.setOnClickListener {
            val obj = detailObject ?: return@setOnClickListener
            overlay.target = obj
            if (obj.kind == SkyKind.CONSTELLATION) overlay.selectedConstellation = obj.id
            refreshDetailGuideButtons()
            overlay.invalidate()
            Toast.makeText(this, "${obj.primaryName} 찾아가기 안내를 시작합니다.", Toast.LENGTH_SHORT).show()
        }
        detailClearBtn.setOnClickListener {
            overlay.target = null
            refreshDetailGuideButtons()
            overlay.invalidate()
            Toast.makeText(this, "찾아가기 안내를 껐습니다.", Toast.LENGTH_SHORT).show()
        }
        // v1.16: 지금 보고 있는 천체의 상세 내용을 텍스트로 공유합니다.
        findViewById<Button>(R.id.detailShareBtn).setOnClickListener { shareDetail() }
    }

    /** v1.16: 상세 시트의 제목·메타·설명을 한 편의 글로 만들어 시스템 공유 시트로 보냅니다. */
    private fun shareDetail() {
        val d = detailData ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, d.title)
            putExtra(Intent.EXTRA_TEXT, ObjectShare.format(d, overlay.simTimeMs))
        }
        runCatching { startActivity(Intent.createChooser(send, "천체 정보 공유")) }
            .onFailure { Toast.makeText(this, "공유 창을 열 수 없습니다", Toast.LENGTH_SHORT).show() }
    }

    private fun showDetail(obj: SkyObject) {
        detailObject = obj
        val d = DetailBuilder.build(obj, overlay.simTimeMs, lastLat, lastLon, overlay.hasLocation)
        detailData = d
        detailTitle.text = d.title
        detailMeta.text = d.meta
        detailBody.text = d.body
        detailCard.visibility = View.VISIBLE
        refreshDetailGuideButtons()
    }

    private fun refreshDetailIfVisible() {
        val obj = detailObject ?: return
        if (detailCard.visibility != View.VISIBLE) return
        val d = DetailBuilder.build(obj, overlay.simTimeMs, lastLat, lastLon, overlay.hasLocation)
        detailData = d
        detailMeta.text = d.meta
        detailBody.text = d.body
    }

    private fun refreshDetailGuideButtons() {
        val obj = detailObject
        val isTarget = obj != null && overlay.target == obj
        detailGuideBtn.text = if (isTarget) "🧭 안내 중" else "🧭 찾아가기"
        detailGuideBtn.isSelected = isTarget
        detailClearBtn.visibility = if (overlay.target != null) View.VISIBLE else View.GONE
    }

    // ---------------- AR 촬영·저장 ----------------
    private fun captureAr() {
        val previewBitmap = previewView.bitmap
        if (previewBitmap == null) {
            Toast.makeText(this, "카메라 미리보기를 준비 중입니다. 잠시 후 다시 시도해 주세요.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val out = previewBitmap.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(out)
            canvas.save()
            if (overlay.width > 0 && overlay.height > 0) {
                canvas.scale(out.width.toFloat() / overlay.width, out.height.toFloat() / overlay.height)
            }
            overlay.draw(canvas)
            canvas.restore()

            val tz = TimeZone.getDefault()
            val stamp = SkyObservation.formatDateTime(overlay.simTimeMs, tz)
            val hud = lastHud
            val overlayText = CaptureWatermark.build(
                stampText = stamp,
                compassName = hud?.let { Astronomy.compassName(it.azimuthDeg.toDouble()) },
                altitudeDeg = hud?.altitudeDeg?.toDouble(),
                timeMachine = timeOverrideMs != null
            )
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = if (overlay.nightMode) Color.argb(235, 255, 170, 150) else Color.argb(220, 255, 232, 170)
                textSize = out.width * 0.030f
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
                setShadowLayer(out.width * 0.006f, 0f, 0f, Color.BLACK)
            }
            canvas.drawText(overlayText, out.width * 0.04f, out.height - out.height * 0.035f, paint)

            val fileName = "ConstellationCam_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".png"
            val saved = saveBitmap(out, fileName)
            playShutter()
            showFlash()
            Toast.makeText(this, "AR 화면 저장됨 · ${saved.displayPath}", Toast.LENGTH_LONG).show()
            showCaptureSavedDialog(saved, overlayText)
        } catch (e: Exception) {
            Toast.makeText(this, "저장에 실패했습니다: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /** v1.13: 저장 결과 대화상자 — 공유(시스템 공유 시트) 또는 닫기. */
    private fun showCaptureSavedDialog(saved: CaptureShare.Saved, watermark: String) {
        val builder = AlertDialog.Builder(this)
            .setTitle(CaptureShare.DIALOG_TITLE)
            .setMessage(CaptureShare.savedMessage(saved))
            .setNegativeButton("닫기", null)
        if (saved.canShare()) {
            builder.setPositiveButton("공유") { _, _ -> shareCapture(saved, watermark) }
        }
        val dialog = builder.create()
        dialog.show()
        styleDialog(dialog)
    }

    /** 저장한 사진을 다른 앱으로 보냅니다(방향·고도 워터마크를 설명에 포함). */
    private fun shareCapture(saved: CaptureShare.Saved, watermark: String) {
        val uri = saved.uriString
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = CaptureShare.SHARE_MIME
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, CaptureShare.SHARE_SUBJECT)
            putExtra(Intent.EXTRA_TEXT, CaptureShare.shareText(watermark))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(contentResolver, "capture", uri)
        }
        runCatching {
            startActivity(Intent.createChooser(send, CaptureShare.SHARE_CHOOSER_TITLE))
        }.onFailure {
            Toast.makeText(this, "공유할 수 있는 앱을 찾지 못했습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveBitmap(bitmap: Bitmap, fileName: String): CaptureShare.Saved {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, CaptureShare.SHARE_MIME)
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ConstellationCamera")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore 저장 위치를 만들 수 없습니다")
            try {
                resolver.openOutputStream(uri)?.use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        throw IllegalStateException("사진을 PNG로 저장하지 못했습니다")
                    }
                } ?: throw IllegalStateException("출력 스트림을 열 수 없습니다")
            } catch (e: Exception) {
                // v1.14: 저장이 중간에 실패하면 반쯤 쓰인 항목이 갤러리에 남지 않게 지운다.
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return CaptureShare.Saved(
                displayPath = "Pictures/ConstellationCamera/$fileName",
                uriString = uri.toString(),
                fileName = fileName
            )
        } else {
            val baseDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: filesDir
            val dir = File(baseDir, "ConstellationCamera").apply { mkdirs() }
            val file = File(dir, fileName)
            try {
                FileOutputStream(file).use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        throw IllegalStateException("사진을 PNG로 저장하지 못했습니다")
                    }
                }
            } catch (e: Exception) {
                runCatching { file.delete() }
                throw e
            }
            // Android 9 이하에서도 공유하려면 FileProvider content 주소가 필요합니다.
            val shareUri = runCatching {
                FileProvider.getUriForFile(this, "$packageName.fileprovider", file).toString()
            }.getOrNull()
            return CaptureShare.Saved(
                displayPath = file.absolutePath,
                uriString = shareUri,
                fileName = fileName
            )
        }
    }

    private fun playShutter() {
        try {
            val sound = shutterSound ?: MediaActionSound().also { shutterSound = it }
            sound.play(MediaActionSound.SHUTTER_CLICK)
        } catch (_: Exception) {
        }
    }

    private fun showFlash() {
        // 적색 야간 모드에서는 흰 플래시가 눈을 찌르므로 어두운 붉은빛으로 약하게 친다.
        if (overlay.nightMode) {
            shutterFlash.setBackgroundColor(Color.argb(255, 96, 14, 10))
            shutterFlash.alpha = 0.35f
        } else {
            shutterFlash.setBackgroundColor(Color.WHITE)
            shutterFlash.alpha = 0.65f
        }
        shutterFlash.visibility = View.VISIBLE
        shutterFlash.animate()
            .alpha(0f)
            .setDuration(280L)
            .withEndAction { shutterFlash.visibility = View.GONE }
            .start()
    }

    // ---------------- HUD 접기 ----------------
    private fun toggleHudCollapsed() {
        hudCollapsed = !hudCollapsed
        prefs.edit().putBoolean("hud_collapsed", hudCollapsed).apply()
        applyHudCollapsed()
    }

    private fun applyHudCollapsed() {
        hudDetails.visibility = if (hudCollapsed) View.GONE else View.VISIBLE
        hudToggle.text = if (hudCollapsed) "▸" else "▾"
    }

    // ---------------- 설정 화면 ----------------
    private fun showSettingsDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_settings, null)
        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .setNegativeButton("닫기", null)
            .create()
        settingsDialog = dialog
        settingsView = view
        dialog.setOnDismissListener {
            settingsDialog = null
            settingsView = null
        }

        view.findViewById<Button>(R.id.settingsNightBtn)?.setOnClickListener {
            applyNightMode(!overlay.nightMode, persist = true)
            styleDialog(dialog)
            refreshSettingsUi()
        }
        view.findViewById<Button>(R.id.settingsAutoMatchBtn)?.setOnClickListener {
            setAutoMatchEnabled(!autoMatchEnabled)
        }
        view.findViewById<Button>(R.id.settingsCalibBtn)?.setOnClickListener {
            dialog.dismiss()
            openCalibrationPanel()
        }
        view.findViewById<Button>(R.id.settingsExposureReset)?.setOnClickListener {
            applyExposureEv(0.0)
        }
        view.findViewById<Button>(R.id.settingsReloadCatalog)?.setOnClickListener {
            val ok = CelestialData.reload(this)
            Toast.makeText(
                this,
                if (ok) "카탈로그를 다시 불러왔습니다."
                else "카탈로그를 불러오지 못했습니다: ${CelestialData.loadError ?: "알 수 없는 오류"}",
                Toast.LENGTH_SHORT
            ).show()
            overlay.invalidate()
            refreshSettingsUi()
        }
        view.findViewById<SeekBar>(R.id.settingsExposureSeek)?.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser || suppressExposureSeek || !exposureSupported) return
                    val index = ExposureComp.indexForProgress(progress, exposureMin, exposureMax)
                    applyExposureEv(ExposureComp.evForIndex(index, exposureStep))
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            }
        )

        dialog.show()
        refreshSettingsUi()
        styleDialog(dialog)
    }

    /** 설치된 APK의 versionName(설정 화면 버전 표기용). */
    @Suppress("DEPRECATION")
    private fun packageVersionName(): String? = try {
        packageManager.getPackageInfo(packageName, 0).versionName
    } catch (_: Exception) {
        null
    }

    private fun openCalibrationPanel() {
        closePanels()
        calibCard.visibility = View.VISIBLE
        calibBtn.isSelected = true
        overlay.invalidate()
    }

    private fun refreshSettingsUi() {
        val d = settingsView ?: return
        val night = overlay.nightMode
        // v1.14: 레이아웃에 적어 둔 버전(v1.12)이 낡지 않게 설치된 APK의 versionName을 읽어 표시한다.
        d.findViewById<TextView>(R.id.settingsVersion)?.text =
            AppInfo.versionLabel(packageVersionName())
        val accent = if (night) Color.rgb(255, 160, 140) else Color.rgb(255, 232, 170)
        val accentList = ColorStateList.valueOf(accent)

        d.findViewById<Button>(R.id.settingsNightBtn)?.let {
            it.text = if (night) "✓ 적색 야간 모드 켜짐" else "적색 야간 모드 꺼짐"
            it.isSelected = night
        }
        d.findViewById<Button>(R.id.settingsAutoMatchBtn)?.let {
            it.text = if (autoMatchEnabled) "✓ 별 인식 보정 켜짐" else "별 인식 보정 꺼짐"
            it.isSelected = autoMatchEnabled
        }
        val seek = d.findViewById<SeekBar>(R.id.settingsExposureSeek)
        val reset = d.findViewById<Button>(R.id.settingsExposureReset)
        val label = d.findViewById<TextView>(R.id.settingsExposureLabel)
        val hint = d.findViewById<TextView>(R.id.settingsExposureHint)
        if (exposureSupported) {
            val ev = ExposureComp.clampEv(
                prefs.getFloat("exposure_ev", 0f).toDouble(), exposureStep, exposureMin, exposureMax
            )
            val index = ExposureComp.indexForEv(ev, exposureStep, exposureMin, exposureMax)
            suppressExposureSeek = true
            seek?.max = (exposureMax - exposureMin).coerceAtLeast(0)
            seek?.progress = ExposureComp.progressForIndex(index, exposureMin, exposureMax)
            seek?.progressTintList = accentList
            seek?.thumbTintList = accentList
            suppressExposureSeek = false
            seek?.isEnabled = true
            reset?.isEnabled = true
            val lo = ExposureComp.evForIndex(exposureMin, exposureStep)
            val hi = ExposureComp.evForIndex(exposureMax, exposureStep)
            label?.text = "노출 보정 ${ExposureComp.formatEv(ev)}  (${ExposureComp.formatEv(lo)} ~ ${ExposureComp.formatEv(hi)})"
            hint?.text = "밤하늘 별이 카메라에 안 보이면 +EV로, 하얗게 날아가면 -EV로 조절하세요. 값은 저장됩니다."
        } else {
            seek?.isEnabled = false
            reset?.isEnabled = false
            label?.text = "노출 보정 미지원 기기"
            hint?.text = "이 기기(또는 카메라)는 노출 보정을 지원하지 않아 기본 노출로 촬영합니다."
        }
        d.findViewById<TextView>(R.id.settingsCompassLabel)?.text =
            CompassGuidance.label(lastCompassAccuracy)
        d.findViewById<TextView>(R.id.settingsCatalogInfo)?.text = if (CelestialData.isLoaded()) {
            "별 ${CelestialData.stars.size}개 · 별자리 ${CelestialData.constellations.size}개 · 메시에 ${CelestialData.messier.size}개\n" +
                "검색·상세 정보가 모두 기기 안에서 동작합니다."
        } else {
            "카탈로그를 불러오지 못했습니다" + (CelestialData.loadError?.let { " · $it" } ?: " · 불러오는 중")
        }
    }

    // ---------------- 야간 촬영: 노출 보정 ----------------
    private fun applySavedExposure(cam: Camera) {
        readExposureState(cam)
        if (!exposureSupported) {
            refreshSettingsUi()
            return
        }
        val ev = prefs.getFloat("exposure_ev", 0f).toDouble()
        applyExposureEv(ev, cam)
    }

    private fun readExposureState(cam: Camera) {
        try {
            val state = cam.cameraInfo.exposureState
            exposureSupported = state.isExposureCompensationSupported
            if (exposureSupported) {
                val range = state.exposureCompensationRange
                exposureMin = range.lower
                exposureMax = range.upper
                exposureStep = state.exposureCompensationStep.toDouble()
            }
        } catch (_: Exception) {
            exposureSupported = false
        }
        if (!ExposureComp.isSupported(exposureMin, exposureMax, exposureStep)) {
            exposureSupported = false
            exposureMin = 0
            exposureMax = 0
            exposureStep = 0.0
        }
    }

    private fun applyExposureEv(ev: Double, cam: Camera? = camera) {
        val clamped = if (exposureSupported) {
            ExposureComp.clampEv(ev, exposureStep, exposureMin, exposureMax)
        } else 0.0
        prefs.edit().putFloat("exposure_ev", clamped.toFloat()).apply()
        refreshSettingsUi()
        val c = cam ?: return
        if (!exposureSupported) return
        val index = ExposureComp.indexForEv(clamped, exposureStep, exposureMin, exposureMax)
        try {
            val future = c.cameraControl.setExposureCompensationIndex(index)
            future.addListener({
                try {
                    future.get()
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(this))
        } catch (_: Exception) {
        }
    }
}
