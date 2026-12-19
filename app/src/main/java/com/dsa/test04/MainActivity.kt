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

val root = findViewById<View>(R.id.rootLayout)
ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
val bars = insets.getInsets(
WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
)
view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
insets
}

overlay.onConstellationTapped = { name -> showMythology(name) }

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
overlay.lat = location.latitude
overlay.lon = location.longitude
overlay.hasLocation = true
overlay.invalidate()
}

private fun showMythology(constellationName: String) {
val c = StarData.constellationByName(constellationName) ?: return
AlertDialog.Builder(this)
.setTitle("
𝑐
.
𝑘
𝑜
𝑟
𝑒
𝑎
𝑛
𝑁
𝑎
𝑚
𝑒
(
c.koreanName({c.name})")
.setMessage(c.mythology)
.setPositiveButton("닫기", null)
.show()
}
}
