package com.magnit.pricefinder.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import kotlin.coroutines.resume

object LocationHelper {
  fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  @SuppressLint("MissingPermission")
  suspend fun getCurrentLocation(context: Context): Pair<Double, Double>? {
    if (!hasLocationPermission(context)) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null

    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    val lastKnown = providers.mapNotNull { provider ->
      runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
    }.maxByOrNull { it.time }

    if (lastKnown != null && (System.currentTimeMillis() - lastKnown.time) < 5 * 60 * 1000) {
      return lastKnown.latitude to lastKnown.longitude
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val activeProvider = providers.firstOrNull { p ->
        runCatching { lm.isProviderEnabled(p) }.getOrDefault(false)
      } ?: return lastKnown?.let { it.latitude to it.longitude }

      return suspendCancellableCoroutine { cont ->
        val signal = CancellationSignal()
        cont.invokeOnCancellation { signal.cancel() }
        lm.getCurrentLocation(
          activeProvider,
          signal,
          Executors.newSingleThreadExecutor(),
        ) { loc: Location? ->
          if (cont.isActive) {
            val chosen = loc ?: lastKnown
            cont.resume(chosen?.let { it.latitude to it.longitude })
          }
        }
      }
    }

    return lastKnown?.let { it.latitude to it.longitude }
  }
}
