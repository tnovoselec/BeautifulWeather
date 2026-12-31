package com.tnovoselec.beautifulweather.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import com.tnovoselec.beautifulweather.domain.LocationProvider
import com.tnovoselec.beautifulweather.domain.LocationResult
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Pure permission evaluation helpers for Android location authorization.
 * Accepts either [Manifest.permission.ACCESS_FINE_LOCATION] or
 * [Manifest.permission.ACCESS_COARSE_LOCATION] (fixing legacy defect D4, REQ-203).
 */
object AndroidLocationPermissionHelper {
    val LOCATION_PERMISSIONS: Array<String> = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    fun hasAnyLocationPermission(
        fineGranted: Boolean,
        coarseGranted: Boolean,
    ): Boolean = fineGranted || coarseGranted

    fun hasAnyLocationPermission(grantResults: Map<String, Boolean>): Boolean =
        hasAnyLocationPermission(
            fineGranted = grantResults[Manifest.permission.ACCESS_FINE_LOCATION] == true,
            coarseGranted = grantResults[Manifest.permission.ACCESS_COARSE_LOCATION] == true,
        )

    fun hasAnyLocationPermission(context: Context): Boolean =
        hasAnyLocationPermission(
            fineGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED,
            coarseGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED,
        )

    fun isPermanentlyDeniedAfterRequest(
        grantResults: Map<String, Boolean>,
        shouldShowFineRationale: Boolean,
        shouldShowCoarseRationale: Boolean,
    ): Boolean {
        val granted = hasAnyLocationPermission(grantResults)
        return !granted && !shouldShowFineRationale && !shouldShowCoarseRationale
    }
}

/**
 * Android [LocationProvider] backed by Google Play Services [FusedLocationProviderClient].
 *
 * Performs a single-shot location fetch (`getCurrentLocation` with fallback to `lastLocation`),
 * accepts either fine or coarse location permission, and cleanly cancels the Play Services
 * [CancellationTokenSource] when the calling coroutine is cancelled.
 *
 * Satisfies REQ-201, REQ-202, and REQ-203.
 */
class AndroidLocationProvider(
    context: Context,
    private val isPermanentlyDenied: () -> Boolean = { false },
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context.applicationContext ?: context),
) : LocationProvider {

    private val appContext: Context = context.applicationContext ?: context

    override suspend fun getCurrentLocation(): LocationResult {
        if (!AndroidLocationPermissionHelper.hasAnyLocationPermission(appContext)) {
            return LocationResult.PermissionDenied(
                permanentlyDenied = isPermanentlyDenied(),
            )
        }

        return try {
            var lastError: Exception? = null
            val fusedLocation = try {
                fetchCurrentLocation() ?: fetchLastLocation()
            } catch (e: SecurityException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                null
            }

            // Fall back to the platform LocationManager when Play Services is unavailable
            // or disconnected (e.g. AOSP emulators without GMS).
            val location = fusedLocation ?: try {
                fetchPlatformLocation()
            } catch (e: SecurityException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (lastError == null) lastError = e
                null
            }

            if (location != null) {
                LocationResult.Success(
                    Coordinates(
                        latitude = location.latitude,
                        longitude = location.longitude,
                    ),
                )
            } else {
                LocationResult.Unavailable(
                    reason = lastError?.message?.takeIf { it.isNotBlank() }
                        ?: DEFAULT_UNAVAILABLE_REASON,
                )
            }
        } catch (_: SecurityException) {
            LocationResult.PermissionDenied(
                permanentlyDenied = isPermanentlyDenied(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LocationResult.Unavailable(
                reason = e.message?.takeIf { it.isNotBlank() } ?: DEFAULT_UNAVAILABLE_REASON,
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchPlatformLocation(): Location? {
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }

        val cached = providers
            .mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }
            .maxByOrNull { it.time }
        if (cached != null) return cached

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val activeProvider = providers.firstOrNull { provider ->
                provider != LocationManager.PASSIVE_PROVIDER &&
                    runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
            } ?: return null

            return withTimeoutOrNull(PLATFORM_LOCATION_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val signal = CancellationSignal()
                    continuation.invokeOnCancellation { signal.cancel() }
                    try {
                        manager.getCurrentLocation(
                            activeProvider,
                            signal,
                            appContext.mainExecutor,
                        ) { loc ->
                            if (continuation.isActive) {
                                continuation.resume(loc)
                            }
                        }
                    } catch (e: Exception) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(e)
                        }
                    }
                }
            }
        }

        return null
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchCurrentLocation(): Location? {
        val cancellationTokenSource = CancellationTokenSource()
        return awaitTask(
            task = fusedLocationClient.getCurrentLocation(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                cancellationTokenSource.token,
            ),
            onCancel = { cancellationTokenSource.cancel() },
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchLastLocation(): Location? =
        awaitTask(task = fusedLocationClient.lastLocation)

    private suspend fun <T> awaitTask(
        task: Task<T>,
        onCancel: (() -> Unit)? = null,
    ): T? = suspendCancellableCoroutine { continuation ->
        if (onCancel != null) {
            continuation.invokeOnCancellation { onCancel() }
        }

        if (task.isComplete) {
            when {
                task.isCanceled -> continuation.resume(null)
                task.exception != null -> continuation.resumeWithException(task.exception!!)
                else -> continuation.resume(task.result)
            }
            return@suspendCancellableCoroutine
        }

        task.addOnCompleteListener { completedTask ->
            if (!continuation.isActive) return@addOnCompleteListener
            when {
                completedTask.isCanceled -> continuation.resume(null)
                completedTask.exception != null ->
                    continuation.resumeWithException(completedTask.exception!!)
                else -> continuation.resume(completedTask.result)
            }
        }
    }

    private companion object {
        const val DEFAULT_UNAVAILABLE_REASON = "Unable to determine device location."
        const val PLATFORM_LOCATION_TIMEOUT_MS = 10_000L
    }
}
