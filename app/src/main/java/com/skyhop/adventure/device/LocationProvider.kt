package com.skyhop.adventure.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/** Posição pelo GPS (Fused Location) e nome da cidade pelo Geocoder. */
class LocationProvider(private val context: Context) {
    private val client = LocationServices.getFusedLocationProviderClient(context)

    fun hasPermission(): Boolean = PERMISSIONS.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun current(): Location? {
        if (!hasPermission()) return null
        return withTimeoutOrNull(TIMEOUT_MS) { requestCurrent() } ?: lastKnown()
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestCurrent(): Location? = suspendCancellableCoroutine { continuation ->
        val cancel = CancellationTokenSource()
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancel.token)
            .addOnCompleteListener { task ->
                if (continuation.isActive) continuation.resume(if (task.isSuccessful) task.result else null)
            }
        continuation.invokeOnCancellation { cancel.cancel() }
    }

    @SuppressLint("MissingPermission")
    private suspend fun lastKnown(): Location? = suspendCancellableCoroutine { continuation ->
        client.lastLocation.addOnCompleteListener { task ->
            if (continuation.isActive) continuation.resume(if (task.isSuccessful) task.result else null)
        }
    }

    /** Posição legível, usada quando o Geocoder não responde. */
    fun coordinates(location: Location): String =
        String.format(Locale.US, "%.2f, %.2f", location.latitude, location.longitude)

    @Suppress("DEPRECATION")
    suspend fun cityName(location: Location): String? = withContext(Dispatchers.IO) {
        runCatching {
            val address = Geocoder(context, Locale.forLanguageTag("pt-BR"))
                .getFromLocation(location.latitude, location.longitude, 1)
                ?.firstOrNull()
            address?.locality ?: address?.subAdminArea ?: address?.adminArea
        }.getOrNull()
    }

    companion object {
        private const val TIMEOUT_MS = 8_000L
        val PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    }
}
