package com.vakit.app

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

object Qibla {
    private const val KAABA_LAT = 21.422487
    private const val KAABA_LON = 39.826206

    /** Gerçek kuzeyden saat yönünde kıble açısı (derece, 0..360). */
    fun bearing(lat: Double, lon: Double): Double {
        val phi = Math.toRadians(lat)
        val dLon = Math.toRadians(KAABA_LON - lon)
        val y = sin(dLon)
        val x = cos(phi) * tan(Math.toRadians(KAABA_LAT)) - sin(phi) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }
}
