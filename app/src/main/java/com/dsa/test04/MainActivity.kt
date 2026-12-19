package com.dsa.test04

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {

private lateinit var previewView: PreviewView
private lateinit var overlay: StarOverlayView
private lateinit var permissionOverlay: LinearLayout
private lateinit var permissionText: TextView
private lateinit var calibLabel: TextView
private lateinit var nightModeBtn: Button
private lateinit var hudInfo: TextView
private lateinit var hudClock: TextView
private lateinit var mythCard: LinearLayout
private var lastLat = 0.0
private var lastLon = 0.0

private var sensorHelper: SensorHelper? = null
private var locationManager: LocationManager? = null
private var cameraProvider: ProcessCameraProvider? = null
private var started = false

private val cameraPermLauncher = registerForActivityResult(
ActivityResultContracts.RequestPermission()
) { granted ->
if (granted) {
requestLocationPermission()
} else {
showPermissionOverlay("카메라 권한이 필요합니다.")
}
}

private val locationPermLauncher = registerForActivityResult(
ActivityResultContracts.RequestMultiplePermissions()
) { results ->
val fine = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
val coarse = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
if (fine || coarse) {
hidePermissionOverlay()
startServicesIfPossible()
} else {
showPermissionOverlay("위치 권한이 필요합니다.")
}
}

private val locationListener = object : LocationListener {
override fun onLocationChanged(location: Location) {
updateLocation(location)
}
override fun onProviderEnabled(provider: String) {}
override fun onProviderDisabled(provider: String) {}
override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
}

override fun onCreate(savedInstanceState: Bundle?) {
super.onCreate(savedInstanceState)
window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
setContentView(R.layout.activity_main)

previewView = findViewById(R.id.previewView)
overlay = findViewById(R.id.starOverlay)
permissionOverlay = findViewById(R.id.permissionOverlay)
permissionText = findViewById(R.id.permissionText)
calibLabel = findViewById(R.id.calibLabel)
nightModeBtn = findViewById(R.id.nightModeBtn)
hudInfo = findViewById(R.id.hudInfo)
hudClock = findViewById(R.id.hudClock)
mythCard = findViewById(R.id.mythCard)

val root = findViewById<View>(R.id.rootLayout)
ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
val bars = insets.getInsets(
WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
)
view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
insets
}

overlay.onConstellationTapped = { name -> showMythology(name) }
overlay.onHudChanged = { az, alt, visible, nearest -> updateHud(az, alt, visible, nearest) }
findViewById<Button>(R.id.mythCloseBtn).setOnClickListener { mythCard.visibility = View.GONE }
findViewById<Button>(R.id.listBtn).setOnClickListener { showConstellationList() }
val labelBtn = findViewById<Button>(R.id.labelBtn)
labelBtn.setOnClickListener {
overlay.showLabels = !overlay.showLabels
labelBtn.text = if (overlay.showLabels) "이름 끄기" else "이름 켜기"
overlay.invalidate()
}
val lineBtn = findViewById<Button>(R.id.lineBtn)
lineBtn.setOnClickListener {
overlay.showLines = !overlay.showLines
lineBtn.text = if (overlay.showLines) "선 끄기" else "선 켜기"
overlay.invalidate()
}

findViewById<Button>(R.id.permissionBtn).setOnClickListener {
if (!hasCameraPermission()) {
cameraPermLauncher.launch(Manifest.permission.CAMERA)
} else {
requestLocationPermission()
}
}

nightModeBtn.setOnClickListener {
overlay.nightMode = !overlay.nightMode
nightModeBtn.text = if (overlay.nightMode) "일반 모드" else "야간 모드"
overlay.invalidate()
}

val calibSeek = findViewById<SeekBar>(R.id.calibSeek)
calibSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
val offset = (progress - 300) / 10f
overlay.azOffset = offset
calibLabel.text = String.format("방위각 보정: %.1f°", offset)
}
override fun onStartTrackingTouch(seekBar: SeekBar?) {}
override fun onStopTrackingTouch(seekBar: SeekBar?) {}
})

findViewById<Button>(R.id.resetCalibBtn).setOnClickListener {
calibSeek.progress = 300
}

if (hasCameraPermission() && hasLocationPermission()) {
hidePermissionOverlay()
startServicesIfPossible()
} else if (!hasCameraPermission()) {
cameraPermLauncher.launch(Manifest.permission.CAMERA)
} else {
requestLocationPermission()
}
}

override fun onResume() {
super.onResume()
if (started) sensorHelper?.start()
}

override fun onPause() {
super.onPause()
sensorHelper?.stop()
}

override fun onDestroy() {
super.onDestroy()
try {
locationManager?.removeUpdates(locationListener)
} catch (e: Exception) {
}
}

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
} else {
locationPermLauncher.launch(
arrayOf(
Manifest.permission.ACCESS_FINE_LOCATION,
Manifest.permission.ACCESS_COARSE_LOCATION
)
)
}
}

private fun showPermissionOverlay(message: String) {
permissionText.text = message
permissionOverlay.visibility = View.VISIBLE
}

private fun hidePermissionOverlay() {
permissionOverlay.visibility = View.GONE
}

private fun startServicesIfPossible() {
if (started) return
if (!hasCameraPermission() || !hasLocationPermission()) return
started = true
startCamera()
startSensors()
startLocation()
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
provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview)
} catch (e: Exception) {
}
}, ContextCompat.getMainExecutor(this))
}

private fun startSensors() {
val helper = SensorHelper(this) { az, pitch, roll ->
overlay.updateOrientation(az, pitch, roll)
}
sensorHelper = helper
helper.start()
}

@SuppressLint("MissingPermission")
private fun startLocation() {
val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
locationManager = lm
val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
for (p in providers) {
try {
if (lm.isProviderEnabled(p)) {
lm.requestLocationUpdates(p, 1000L, 0f, locationListener)
}
} catch (e: Exception) {
}
}
for (p in providers) {
try {
val loc = lm.getLastKnownLocation(p)
if (loc != null) updateLocation(loc)
} catch (e: Exception) {
}
}
}

private fun updateLocation(location: Location) {
lastLat = location.latitude
lastLon = location.longitude
overlay.lat = location.latitude
overlay.lon = location.longitude
overlay.hasLocation = true
overlay.invalidate()
}

private fun showMythology(constellationName: String) {
val c = StarData.constellationByName(constellationName) ?: return
findViewById<TextView>(R.id.mythTitle).text = "✦ " + c.koreanName + " (" + c.name + ")"
val members = StarData.stars.filter { it.constellation == c.name }
val brightest = members.minByOrNull { it.mag }
findViewById<TextView>(R.id.mythMeta).text =
"구성 별 " + members.size + "개" + (brightest?.let { " · 가장 밝은 별 " + it.name + " (" + it.mag + "등급)" } ?: "")
findViewById<TextView>(R.id.mythBody).text = c.mythology
mythCard.visibility = View.VISIBLE
}

private fun showConstellationList() {
val now = System.currentTimeMillis()
val items = StarData.constellations.map { c ->
val members = StarData.stars.filter { it.constellation == c.name }
val ra = members.map { it.raHours }.average()
val dec = members.map { it.decDeg }.average()
val aa = if (overlay.hasLocation) Astronomy.computeAltAz(ra, dec, lastLat, lastLon, now) else Pair(-99.0, 0.0)
Triple(c, aa.first, aa.second)
}.sortedByDescending { it.second }
val labels = items.map { (c, alt, az) ->
val state = if (!overlay.hasLocation) "위치 확인 중"
else if (alt > 0) String.format("고도 %.0f° · %s쪽", alt, compassName(az))
else "지금은 지평선 아래"
c.koreanName + "  —  " + state
}.toTypedArray()
AlertDialog.Builder(this)
.setTitle("별자리 목록 (지금 잘 보이는 순)")
.setItems(labels) { _, which ->
val c = items[which].first
overlay.selectedConstellation = c.name
showMythology(c.name)
overlay.invalidate()
}
.setNegativeButton("닫기", null)
.show()
}

private fun compassName(az: Double): String {
val names = arrayOf("북", "북동", "동", "남동", "남", "남서", "서", "북서")
val idx = (((az + 22.5) % 360) / 45).toInt()
return names[idx]
}

private fun updateHud(az: Float, alt: Float, visible: Int, nearest: String?) {
val cal = java.util.Calendar.getInstance()
hudClock.text = String.format("%02d:%02d", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE))
val loc = if (overlay.hasLocation) String.format("위도 %.3f · 경도 %.3f", lastLat, lastLon) else "위치 확인 중"
hudInfo.text = String.format(
"%s쪽 %.0f° · 고도 %.0f°\n화면 안 별자리 %d개%s\n%s",
compassName(az.toDouble()), az, alt, visible,
if (nearest != null) " · 가장 가까운 별자리 " + nearest else "", loc
)
}
}
