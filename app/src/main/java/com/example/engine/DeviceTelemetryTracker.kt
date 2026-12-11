package com.example.engine

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.MotionState
import com.example.data.NetworkTransport
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

data class LocalSensorSnapshot(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val speedKmh: Double = 0.0,
    val accelMagnitude: Double = 0.0,
    val motionState: MotionState = MotionState.STATIONARY,
    val batteryPercent: Int = 100,
    val charging: Boolean = false,
    val networkType: NetworkTransport = NetworkTransport.WIFI,
    val hasLocationLock: Boolean = false,
    val updatedAtMs: Long = 0L
)

/**
 * Hardware telemetry tracker combining FusedLocationProviderClient GPS,
 * SensorManager Accelerometer linear-motion detection, BatteryManager, and ConnectivityManager.
 */
class DeviceTelemetryTracker(private val context: Context) : SensorEventListener {

    companion object {
        private const val TAG = "DeviceTelemetryTracker"
    }

    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val gravity = floatArrayOf(0f, 0f, 9.81f)
    private var smoothedLinearAccel = 0.0
    private var lastAccelEmitMs = 0L
    private var trackingActive = false

    private val _snapshot = MutableStateFlow(readInitialDeviceHealth())
    val snapshot: StateFlow<LocalSensorSnapshot> = _snapshot.asStateFlow()

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            updateFromLocation(loc)
        }
    }

    fun startTracking() {
        if (trackingActive) return
        trackingActive = true

        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }

        if (hasLocationPermission()) {
            val request = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 10000L)
                .setMinUpdateIntervalMillis(6000L)
                .setMinUpdateDistanceMeters(5f)
                .build()
            try {
                fusedClient.lastLocation.addOnSuccessListener { last ->
                    if (last != null) updateFromLocation(last)
                }
                fusedClient.requestLocationUpdates(
                    request,
                    locationCallback,
                    Looper.getMainLooper()
                )
            } catch (e: SecurityException) {
                Log.w(TAG, "Location permission missing: ${e.message}")
            }
        }
        refreshDeviceHealth()
    }

    fun stopTracking() {
        if (!trackingActive) return
        trackingActive = false
        try {
            sensorManager.unregisterListener(this)
            fusedClient.removeLocationUpdates(locationCallback)
        } catch (_: Exception) {
        }
    }

    fun refreshDeviceHealth(): LocalSensorSnapshot {
        val (battery, charging) = readBattery()
        val net = readNetwork()
        val updated = _snapshot.value.copy(
            batteryPercent = battery,
            charging = charging,
            networkType = net,
            updatedAtMs = System.currentTimeMillis()
        )
        _snapshot.value = updated
        return updated
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun updateFromLocation(loc: Location) {
        val speedKmh = if (loc.hasSpeed()) (loc.speed * 3.6).coerceIn(0.0, 500.0) else 0.0
        val (battery, charging) = readBattery()
        val net = readNetwork()
        val motion = classifyMotion(speedKmh, smoothedLinearAccel)

        _snapshot.value = _snapshot.value.copy(
            latitude = loc.latitude,
            longitude = loc.longitude,
            accuracyMeters = loc.accuracy.toDouble().coerceAtLeast(0.0),
            speedKmh = speedKmh,
            accelMagnitude = smoothedLinearAccel,
            motionState = motion,
            batteryPercent = battery,
            charging = charging,
            networkType = net,
            hasLocationLock = true,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val now = System.currentTimeMillis()
        if (now - lastAccelEmitMs < 500L) return
        lastAccelEmitMs = now

        val alpha = 0.8f
        gravity[0] = alpha * gravity[0] + (1 - alpha) * event.values[0]
        gravity[1] = alpha * gravity[1] + (1 - alpha) * event.values[1]
        gravity[2] = alpha * gravity[2] + (1 - alpha) * event.values[2]

        val lx = event.values[0] - gravity[0]
        val ly = event.values[1] - gravity[1]
        val lz = event.values[2] - gravity[2]
        val mag = sqrt((lx * lx + ly * ly + lz * lz).toDouble()).coerceIn(0.0, 100.0)
        smoothedLinearAccel = smoothedLinearAccel * 0.7 + mag * 0.3

        val cur = _snapshot.value
        val motion = classifyMotion(cur.speedKmh, smoothedLinearAccel)
        if (kotlin.math.abs(smoothedLinearAccel - cur.accelMagnitude) > 0.35 || motion != cur.motionState) {
            val (battery, charging) = readBattery()
            _snapshot.value = cur.copy(
                accelMagnitude = smoothedLinearAccel,
                motionState = motion,
                batteryPercent = battery,
                charging = charging,
                networkType = readNetwork(),
                updatedAtMs = now
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun classifyMotion(speedKmh: Double, linearAccel: Double): MotionState {
        return when {
            speedKmh >= 15.0 || linearAccel >= 4.2 -> MotionState.MOVING_FAST
            speedKmh >= 2.0 || linearAccel >= 1.15 -> MotionState.WALKING
            else -> MotionState.STATIONARY
        }
    }

    private fun readInitialDeviceHealth(): LocalSensorSnapshot {
        val (battery, charging) = readBattery()
        return LocalSensorSnapshot(
            batteryPercent = battery,
            charging = charging,
            networkType = readNetwork(),
            updatedAtMs = System.currentTimeMillis()
        )
    }

    private fun readBattery(): Pair<Int, Boolean> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) ((level * 100) / scale).coerceIn(0, 100) else 100
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return pct to isCharging
    }

    private fun readNetwork(): NetworkTransport {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return NetworkTransport.OFFLINE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            else -> NetworkTransport.OFFLINE
        }
    }
}
