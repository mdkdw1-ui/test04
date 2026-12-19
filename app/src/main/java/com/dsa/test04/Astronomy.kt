package com.dsa.test04

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

object Astronomy {

fun julianDate(millis: Long): Double = millis / 86400000.0 + 2440587.5

fun localSiderealDeg(millis: Long, lonDeg: Double): Double {
val d = julianDate(millis) - 2451545.0
var gmst = 280.46061837 + 360.98564736629 * d
gmst %= 360.0
if (gmst < 0) gmst += 360.0
var lst = gmst + lonDeg
lst %= 360.0
if (lst < 0) lst += 360.0
return lst
}

fun computeAltAz(
raHours: Double,
decDeg: Double,
latDeg: Double,
lonDeg: Double,
millis: Long
): Pair<Double, Double> {
val lst = localSiderealDeg(millis, lonDeg)
val raDeg = raHours * 15.0
var hourAngle = lst - raDeg
hourAngle %= 360.0
if (hourAngle < 0) hourAngle += 360.0

val h = Math.toRadians(hourAngle)
val dec = Math.toRadians(decDeg)
val lat = Math.toRadians(latDeg)

val sinAlt = sin(dec) * sin(lat) + cos(dec) * cos(lat) * cos(h)
val alt = asin(sinAlt.coerceIn(-1.0, 1.0))
val cosAlt = cos(alt)

var azRad = 0.0
if (cosAlt > 1e-6) {
val sinA = -cos(dec) * sin(h) / cosAlt
val cosA = (sin(dec) - sin(lat) * sinAlt) / (cos(lat) * cosAlt)
azRad = atan2(sinA, cosA)
if (azRad < 0) azRad += 2 * Math.PI
}
return Pair(Math.toDegrees(alt), Math.toDegrees(azRad))
}
}
