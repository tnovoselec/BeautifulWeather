package com.tnovoselec.beautifulweather.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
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
            var currentLocationError: Exception? = null
            val currentLocation = try {
                fetchCurrentLocation()
            } catch (e: SecurityException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentLocationError = e
                null
            }

            val location = currentLocation ?: fetchLastLocation()
            if (location != null) {
                LocationResult.Success(
                    Coordinates(
                        latitude = location.latitude,
                        longitude = location.longitude,
                    ),
                )
            } else {
                LocationResult.Unavailable(
                    reason = currentLocationError?.message?.takeIf { it.isNotBlank() }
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
    }
}
