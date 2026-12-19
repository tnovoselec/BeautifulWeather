package com.tnovoselec.beautifulweather.platform

import com.tnovoselec.beautifulweather.domain.LocationProvider
import com.tnovoselec.beautifulweather.domain.LocationResult
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.CoreLocation.CLAuthorizationStatus
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLErrorDenied
import platform.CoreLocation.kCLErrorDomain
import platform.CoreLocation.kCLLocationAccuracyKilometer
import platform.Foundation.NSError
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.Foundation.timeIntervalSinceNow
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * iOS [LocationProvider] backed by CoreLocation's [CLLocationManager] (`WhenInUse` authorization).
 *
 * Keeps a strong reference to active `NSObject` delegates so Kotlin/Native GC never collects
 * weak `CLLocationManager.delegate` instances mid-request, executes all CoreLocation interactions
 * on the main thread, and guarantees single-shot continuation resumption with cancellation cleanup.
 *
 * Satisfies REQ-201 and REQ-204.
 */
@OptIn(ExperimentalForeignApi::class)
class IosLocationProvider : LocationProvider {

    private var locationManager: CLLocationManager? = null
    private var activeLocationDelegate: LocationRequestDelegate? = null
    private var activeAuthDelegate: AuthorizationRequestDelegate? = null

    override suspend fun getCurrentLocation(): LocationResult = withContext(Dispatchers.Main) {
        val manager = obtainLocationManager()

        when (val status = manager.authorizationStatus) {
            kCLAuthorizationStatusAuthorizedWhenInUse,
            kCLAuthorizationStatusAuthorizedAlways -> {
                cachedCoordinatesIfFresh(manager)?.let { coordinates ->
                    return@withContext LocationResult.Success(coordinates)
                }
                requestSingleLocation(manager)
            }

            kCLAuthorizationStatusDenied,
            kCLAuthorizationStatusRestricted -> {
                LocationResult.PermissionDenied(permanentlyDenied = true)
            }

            kCLAuthorizationStatusNotDetermined -> {
                requestAuthorizationAndLocation(manager)
            }

            else -> {
                LocationResult.Unavailable("Unsupported location authorization status ($status).")
            }
        }
    }

    /**
     * Triggers iOS `WhenInUse` location authorization if not yet determined, or immediately reports
     * the current authorization state on the main thread.
     */
    fun requestWhenInUseAuthorization(
        onResult: (granted: Boolean, permanentlyDenied: Boolean) -> Unit,
    ) {
        runOnMainThread {
            val manager = obtainLocationManager()
            when (manager.authorizationStatus) {
                kCLAuthorizationStatusAuthorizedWhenInUse,
                kCLAuthorizationStatusAuthorizedAlways -> {
                    onResult(true, false)
                }

                kCLAuthorizationStatusDenied,
                kCLAuthorizationStatusRestricted -> {
                    onResult(false, true)
                }

                kCLAuthorizationStatusNotDetermined -> {
                    clearAuthorizationDelegate(manager)
                    var completed = false
                    val delegate = AuthorizationRequestDelegate(
                        onAuthorizationChanged = { newStatus ->
                            if (completed || newStatus == kCLAuthorizationStatusNotDetermined) {
                                return@AuthorizationRequestDelegate
                            }
                            completed = true
                            clearAuthorizationDelegate(manager)
                            when (newStatus) {
                                kCLAuthorizationStatusAuthorizedWhenInUse,
                                kCLAuthorizationStatusAuthorizedAlways -> onResult(true, false)

                                kCLAuthorizationStatusDenied,
                                kCLAuthorizationStatusRestricted -> onResult(false, true)

                                else -> onResult(false, false)
                            }
                        },
                    )
                    activeAuthDelegate = delegate
                    manager.delegate = delegate
                    manager.requestWhenInUseAuthorization()
                }

                else -> {
                    onResult(false, false)
                }
            }
        }
    }

    /**
     * Opens the app's iOS system Settings page so the user can re-enable denied location access.
     */
    fun openAppSettings() {
        runOnMainThread {
            val settingsUrl = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return@runOnMainThread
            UIApplication.sharedApplication.openURL(
                url = settingsUrl,
                options = emptyMap<Any?, Any?>(),
                completionHandler = null,
            )
        }
    }

    private suspend fun requestSingleLocation(manager: CLLocationManager): LocationResult =
        suspendCancellableCoroutine { continuation ->
            clearLocationDelegate(manager)
            var resumed = false

            fun finish(result: LocationResult) {
                if (resumed) return
                resumed = true
                clearLocationDelegate(manager)
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            }

            val delegate = LocationRequestDelegate(
                onLocations = { locations ->
                    val latest = locations.lastOrNull() as? CLLocation
                    if (latest != null) {
                        finish(LocationResult.Success(latest.toCoordinates()))
                    } else {
                        finish(LocationResult.Unavailable("Unable to determine device location."))
                    }
                },
                onError = { error ->
                    finish(error.toLocationResult())
                },
                onAuthorizationChanged = { status ->
                    if (status == kCLAuthorizationStatusDenied || status == kCLAuthorizationStatusRestricted) {
                        finish(LocationResult.PermissionDenied(permanentlyDenied = true))
                    }
                },
            )

            activeLocationDelegate = delegate
            manager.delegate = delegate

            continuation.invokeOnCancellation {
                runOnMainThread {
                    resumed = true
                    manager.stopUpdatingLocation()
                    clearLocationDelegate(manager)
                }
            }

            manager.requestLocation()
        }

    private suspend fun requestAuthorizationAndLocation(manager: CLLocationManager): LocationResult =
        suspendCancellableCoroutine { continuation ->
            clearLocationDelegate(manager)
            clearAuthorizationDelegate(manager)
            var resumed = false
            var locationRequested = false

            fun finish(result: LocationResult) {
                if (resumed) return
                resumed = true
                clearLocationDelegate(manager)
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            }

            val delegate = LocationRequestDelegate(
                onLocations = { locations ->
                    val latest = locations.lastOrNull() as? CLLocation
                    if (latest != null) {
                        finish(LocationResult.Success(latest.toCoordinates()))
                    } else {
                        finish(LocationResult.Unavailable("Unable to determine device location."))
                    }
                },
                onError = { error ->
                    finish(error.toLocationResult())
                },
                onAuthorizationChanged = { status ->
                    if (resumed) return@LocationRequestDelegate
                    when (status) {
                        kCLAuthorizationStatusAuthorizedWhenInUse,
                        kCLAuthorizationStatusAuthorizedAlways -> {
                            if (!locationRequested) {
                                locationRequested = true
                                val fresh = cachedCoordinatesIfFresh(manager)
                                if (fresh != null) {
                                    finish(LocationResult.Success(fresh))
                                } else {
                                    manager.requestLocation()
                                }
                            }
                        }

                        kCLAuthorizationStatusDenied,
                        kCLAuthorizationStatusRestricted -> {
                            finish(LocationResult.PermissionDenied(permanentlyDenied = true))
                        }

                        kCLAuthorizationStatusNotDetermined -> {
                            // Still awaiting user's decision in the iOS system prompt.
                        }

                        else -> {
                            finish(LocationResult.Unavailable("Unable to determine location authorization."))
                        }
                    }
                },
            )

            activeLocationDelegate = delegate
            manager.delegate = delegate

            continuation.invokeOnCancellation {
                runOnMainThread {
                    resumed = true
                    manager.stopUpdatingLocation()
                    clearLocationDelegate(manager)
                }
            }

            manager.requestWhenInUseAuthorization()
        }

    private fun obtainLocationManager(): CLLocationManager {
        val existing = locationManager
        if (existing != null) return existing
        return CLLocationManager().apply {
            desiredAccuracy = kCLLocationAccuracyKilometer
            locationManager = this
        }
    }

    private fun cachedCoordinatesIfFresh(manager: CLLocationManager): Coordinates? {
        val cached = manager.location ?: return null
        val ageSeconds = abs(cached.timestamp.timeIntervalSinceNow)
        return if (ageSeconds <= FRESH_LOCATION_MAX_AGE_SECONDS) {
            cached.toCoordinates()
        } else {
            null
        }
    }

    private fun clearLocationDelegate(manager: CLLocationManager) {
        if (manager.delegate === activeLocationDelegate) {
            manager.delegate = null
        }
        activeLocationDelegate = null
    }

    private fun clearAuthorizationDelegate(manager: CLLocationManager) {
        if (manager.delegate === activeAuthDelegate) {
            manager.delegate = null
        }
        activeAuthDelegate = null
    }

    private fun CLLocation.toCoordinates(): Coordinates =
        coordinate.useContents {
            Coordinates(latitude = latitude, longitude = longitude)
        }

    private fun NSError.toLocationResult(): LocationResult {
        val isPermissionDenied = domain == kCLErrorDomain && code.toLong() == kCLErrorDenied.toLong()
        return if (isPermissionDenied) {
            LocationResult.PermissionDenied(permanentlyDenied = true)
        } else {
            val detail = localizedDescription.takeIf { it.isNotBlank() }
                ?: "Unable to determine device location."
            LocationResult.Unavailable(detail)
        }
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (NSThread.isMainThread) {
            block()
        } else {
            dispatch_async(dispatch_get_main_queue()) {
                block()
            }
        }
    }

    private class LocationRequestDelegate(
        private val onLocations: (List<*>) -> Unit,
        private val onError: (NSError) -> Unit,
        private val onAuthorizationChanged: (CLAuthorizationStatus) -> Unit,
    ) : NSObject(), CLLocationManagerDelegateProtocol {

        override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
            onLocations(didUpdateLocations)
        }

        override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
            onError(didFailWithError)
        }

        override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
            onAuthorizationChanged(manager.authorizationStatus)
        }
    }

    private class AuthorizationRequestDelegate(
        private val onAuthorizationChanged: (CLAuthorizationStatus) -> Unit,
    ) : NSObject(), CLLocationManagerDelegateProtocol {

        override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
            onAuthorizationChanged(manager.authorizationStatus)
        }
    }

    companion object {
        private const val FRESH_LOCATION_MAX_AGE_SECONDS: Double = 300.0
    }
}
