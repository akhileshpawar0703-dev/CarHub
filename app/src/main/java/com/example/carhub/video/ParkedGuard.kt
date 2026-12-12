package com.example.carhub.video

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.car.app.CarContext
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.Speed
import androidx.core.content.ContextCompat

/**
 * Decides whether the car is parked.
 *
 * 1. Car speed from Android Auto, when the car reports it.
 * 2. Otherwise the phone's GPS speed.
 * 3. With neither, it stays LOCKED: no proof of parked = no video.
 *
 * It locks immediately on movement and unlocks only after
 * [UNLOCK_AFTER_MS] of being stopped.
 */
class ParkedGuard(
    private val carContext: CarContext,
    private val onChange: (parked: Boolean, reason: String) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())

    private var carSpeed: Float? = null
    private var carSpeedAt = 0L
    private var gpsSpeed: Float? = null
    private var gpsAt = 0L
    private var stoppedSince = 0L

    var parked = false
        private set
    private var lastReason = ""

    private val speedListener = OnCarDataAvailableListener<Speed> { s ->
        val v = s.rawSpeedMetersPerSecond
        if (v.status == CarValue.STATUS_SUCCESS && v.value != null) {
            carSpeed = kotlin.math.abs(v.value!!)
            carSpeedAt = SystemClock.elapsedRealtime()
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (location.hasSpeed()) {
                gpsSpeed = location.speed
                gpsAt = SystemClock.elapsedRealtime()
            }
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    private val tick = object : Runnable {
        override fun run() {
            evaluate()
            handler.postDelayed(this, 1000)
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        try {
            if (carContext.carAppApiLevel >= 3) {
                carContext.getCarService(CarHardwareManager::class.java).carInfo
                    .addSpeedListener(ContextCompat.getMainExecutor(carContext), speedListener)
            }
        } catch (_: Throwable) {
            // Car doesn't share speed or permission refused: fall back to GPS.
        }
        try {
            if (ContextCompat.checkSelfPermission(carContext, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
            ) {
                val lm = carContext.getSystemService(LocationManager::class.java)
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, Looper.getMainLooper())
            }
        } catch (_: Throwable) {
        }
        handler.post(tick)
    }

    fun stop() {
        handler.removeCallbacks(tick)
        try {
            carContext.getCarService(CarHardwareManager::class.java).carInfo.removeSpeedListener(speedListener)
        } catch (_: Throwable) {
        }
        try {
            carContext.getSystemService(LocationManager::class.java).removeUpdates(locationListener)
        } catch (_: Throwable) {
        }
    }

    private fun evaluate() {
        val now = SystemClock.elapsedRealtime()
        val freshCar = carSpeed != null && now - carSpeedAt < 5_000
        val freshGps = gpsSpeed != null && now - gpsAt < 10_000

        val (stopped, reason) = when {
            freshCar -> (carSpeed!! < CAR_STOPPED_MPS) to
                if (carSpeed!! < CAR_STOPPED_MPS) "Car is stopped" else "Car is moving"
            freshGps -> (gpsSpeed!! < GPS_STOPPED_MPS) to
                if (gpsSpeed!! < GPS_STOPPED_MPS) "GPS shows stopped" else "GPS shows moving"
            ContextCompat.checkSelfPermission(carContext, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED ->
                false to "Open Car Hub on your phone and allow Location"
            else -> false to "Waiting for GPS to confirm you're parked"
        }

        if (!stopped) stoppedSince = 0L
        else if (stoppedSince == 0L) stoppedSince = now

        val nowParked = stopped && now - stoppedSince >= UNLOCK_AFTER_MS
        val shownReason = if (stopped && !nowParked) "Checking you're parked…" else reason
        if (nowParked != parked || shownReason != lastReason) {
            parked = nowParked
            lastReason = shownReason
            onChange(parked, shownReason)
        }
    }

    companion object {
        private const val CAR_STOPPED_MPS = 0.3f   // ~1 km/h
        private const val GPS_STOPPED_MPS = 1.4f   // ~5 km/h, allows GPS jitter
        private const val UNLOCK_AFTER_MS = 5_000L
    }
}
