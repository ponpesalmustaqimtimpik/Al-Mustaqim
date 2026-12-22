package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class LiveGpsPoint(
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Double,
    val bearingDeg: Float,
    val accuracyMeters: Float,
    val provider: String,
    val timestampMillis: Long
)

object LiveLocationTracker {

    // Koordinat Pondok Pesantren Al-Mustaqim Timpik, Kab. Semarang
    const val PONDOK_LAT = -7.3506
    const val PONDOK_LNG = 110.5015

    fun hasLocationPermission(context: Context): Boolean {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fineGranted || coarseGranted
    }

    /**
     * Mengalirkan pembaruan koordinat GPS nyata dari FusedLocationProviderClient
     * dengan fallback otomatis ke LocationManager jika Play Services tidak tersedia.
     */
    @SuppressLint("MissingPermission")
    fun observeDeviceLocation(
        context: Context,
        intervalMillis: Long = 5_000L
    ): Flow<LiveGpsPoint> = callbackFlow {
        if (!hasLocationPermission(context)) {
            close(SecurityException("Izin lokasi GPS belum diberikan."))
            return@callbackFlow
        }

        val fusedClient = runCatching {
            LocationServices.getFusedLocationProviderClient(context.applicationContext)
        }.getOrNull()

        fun Location.toLiveGpsPoint(source: String): LiveGpsPoint {
            val speedKmh = if (hasSpeed()) (speed * 3.6).coerceAtLeast(0.0) else 0.0
            return LiveGpsPoint(
                latitude = latitude,
                longitude = longitude,
                speedKmh = speedKmh,
                bearingDeg = if (hasBearing()) bearing else 0f,
                accuracyMeters = if (hasAccuracy()) accuracy else 0f,
                provider = source,
                timestampMillis = if (time > 0L) time else System.currentTimeMillis()
            )
        }

        var locationCallback: LocationCallback? = null
        var frameworkListener: LocationListener? = null
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

        // Emit last known location immediately when available
        if (fusedClient != null) {
            runCatching {
                fusedClient.lastLocation.addOnSuccessListener { loc ->
                    if (loc != null) {
                        trySend(loc.toLiveGpsPoint("Fused LastKnown"))
                    }
                }
            }
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMillis)
                .setMinUpdateIntervalMillis((intervalMillis / 2L).coerceAtLeast(2_000L))
                .setMinUpdateDistanceMeters(5f)
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val latest = result.lastLocation ?: result.locations.lastOrNull() ?: return
                    trySend(latest.toLiveGpsPoint("GPS Fused"))
                }
            }
            locationCallback = callback
            val requested = runCatching {
                fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                true
            }.getOrDefault(false)

            if (!requested && locationManager != null) {
                frameworkListener = registerFrameworkListener(locationManager, intervalMillis) { loc ->
                    trySend(loc.toLiveGpsPoint("GPS System"))
                }
            }
        } else if (locationManager != null) {
            frameworkListener = registerFrameworkListener(locationManager, intervalMillis) { loc ->
                trySend(loc.toLiveGpsPoint("GPS System"))
            }
        } else {
            close(IllegalStateException("Sensor lokasi perangkat tidak tersedia."))
            return@callbackFlow
        }

        awaitClose {
            locationCallback?.let { cb ->
                runCatching { fusedClient?.removeLocationUpdates(cb) }
            }
            frameworkListener?.let { listener ->
                runCatching { locationManager?.removeUpdates(listener) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerFrameworkListener(
        locationManager: LocationManager,
        intervalMillis: Long,
        onLocation: (Location) -> Unit
    ): LocationListener {
        val lastGps = runCatching { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
        val lastNet = runCatching { locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
        (lastGps ?: lastNet)?.let(onLocation)

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onLocation(location)
            }
            @Deprecated("Deprecated in Android API")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        val provider = when {
            runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                LocationManager.GPS_PROVIDER
            else -> LocationManager.NETWORK_PROVIDER
        }
        runCatching {
            locationManager.requestLocationUpdates(provider, intervalMillis, 5f, listener, Looper.getMainLooper())
        }
        return listener
    }

    /**
     * Menghitung jarak Haversine (km) antara dua koordinat bumi.
     */
    fun calculateDistanceKm(
        lat1: Double,
        lon1: Double,
        lat2: Double = PONDOK_LAT,
        lon2: Double = PONDOK_LNG
    ): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    fun formatRelativeUpdate(updatedAtMillis: Long): String {
        if (updatedAtMillis <= 0L) return "Belum ada sinyal"
        val diffSec = ((System.currentTimeMillis() - updatedAtMillis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 10L -> "Baru saja"
            diffSec < 60L -> "$diffSec dtk lalu"
            diffSec < 3600L -> "${diffSec / 60L} mnt lalu"
            else -> "${diffSec / 3600L} jam lalu"
        }
    }

    fun openLocationInGoogleMaps(context: Context, lat: Double, lng: Double, label: String): Boolean {
        val encodedLabel = Uri.encode(label)
        val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng($encodedLabel)")
        val mapIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedGeo = runCatching {
            context.startActivity(mapIntent)
            true
        }.getOrDefault(false)
        if (openedGeo) return true

        val webUri = Uri.parse("https://maps.google.com/?q=$lat,$lng")
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }
}
