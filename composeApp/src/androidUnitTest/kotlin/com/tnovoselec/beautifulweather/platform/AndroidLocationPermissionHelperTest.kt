package com.tnovoselec.beautifulweather.platform

import android.Manifest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies Android fine-or-coarse location permission evaluation (REQ-202 / REQ-203, defect D4).
 */
class AndroidLocationPermissionHelperTest {

    @Test
    fun hasAnyLocationPermission_acceptsFineOnly() {
        assertTrue(
            AndroidLocationPermissionHelper.hasAnyLocationPermission(
                fineGranted = true,
                coarseGranted = false,
            ),
        )
        assertTrue(
            AndroidLocationPermissionHelper.hasAnyLocationPermission(
                mapOf(
                    Manifest.permission.ACCESS_FINE_LOCATION to true,
                    Manifest.permission.ACCESS_COARSE_LOCATION to false,
                ),
            ),
        )
    }

    @Test
    fun hasAnyLocationPermission_acceptsCoarseOnly() {
        assertTrue(
            AndroidLocationPermissionHelper.hasAnyLocationPermission(
                fineGranted = false,
                coarseGranted = true,
            ),
        )
        assertTrue(
            AndroidLocationPermissionHelper.hasAnyLocationPermission(
                mapOf(
                    Manifest.permission.ACCESS_FINE_LOCATION to false,
                    Manifest.permission.ACCESS_COARSE_LOCATION to true,
                ),
            ),
        )
    }

    @Test
    fun hasAnyLocationPermission_acceptsBothFineAndCoarse() {
        assertTrue(
            AndroidLocationPermissionHelper.hasAnyLocationPermission(
                fineGranted = true,
                coarseGranted = true,
            ),
        )
        assertTrue(
            AndroidLocationPermissionHelper.hasAnyLocationPermission(
                mapOf(
                    Manifest.permission.ACCESS_FINE_LOCATION to true,
                    Manifest.permission.ACCESS_COARSE_LOCATION to true,
                ),
            ),
        )
    }

    @Test
    fun hasAnyLocationPermission_deniesWhenNeitherGrantedOrEmpty() {
        assertFalse(
            AndroidLocationPermissionHelper.hasAnyLocationPermission(
                fineGranted = false,
                coarseGranted = false,
            ),
        )
        assertFalse(
            AndroidLocationPermissionHelper.hasAnyLocationPermission(
                mapOf(
                    Manifest.permission.ACCESS_FINE_LOCATION to false,
                    Manifest.permission.ACCESS_COARSE_LOCATION to false,
                ),
            ),
        )
        assertFalse(AndroidLocationPermissionHelper.hasAnyLocationPermission(emptyMap()))
    }

    @Test
    fun isPermanentlyDeniedAfterRequest_falseWhenAnyPermissionGranted() {
        val coarseGranted = mapOf(
            Manifest.permission.ACCESS_FINE_LOCATION to false,
            Manifest.permission.ACCESS_COARSE_LOCATION to true,
        )
        assertFalse(
            AndroidLocationPermissionHelper.isPermanentlyDeniedAfterRequest(
                grantResults = coarseGranted,
                shouldShowFineRationale = false,
                shouldShowCoarseRationale = false,
            ),
        )
    }

    @Test
    fun isPermanentlyDeniedAfterRequest_falseWhenRationaleShouldBeShown() {
        val denied = mapOf(
            Manifest.permission.ACCESS_FINE_LOCATION to false,
            Manifest.permission.ACCESS_COARSE_LOCATION to false,
        )
        assertFalse(
            AndroidLocationPermissionHelper.isPermanentlyDeniedAfterRequest(
                grantResults = denied,
                shouldShowFineRationale = true,
                shouldShowCoarseRationale = false,
            ),
        )
        assertFalse(
            AndroidLocationPermissionHelper.isPermanentlyDeniedAfterRequest(
                grantResults = denied,
                shouldShowFineRationale = false,
                shouldShowCoarseRationale = true,
            ),
        )
    }

    @Test
    fun isPermanentlyDeniedAfterRequest_trueWhenDeniedAndNoRationale() {
        val denied = mapOf(
            Manifest.permission.ACCESS_FINE_LOCATION to false,
            Manifest.permission.ACCESS_COARSE_LOCATION to false,
        )
        assertTrue(
            AndroidLocationPermissionHelper.isPermanentlyDeniedAfterRequest(
                grantResults = denied,
                shouldShowFineRationale = false,
                shouldShowCoarseRationale = false,
            ),
        )
    }
}
