package com.aeropad.console.permission

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * D3 — permission-denial gate: the connection UI branches on
 * [PermissionManager.hasAllBluetoothPermissions], so a denial must surface as
 * "missing" (driving the Allow Bluetooth prompt) and a grant must clear it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PermissionGateTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun deniedBluetoothPermissionsAreReportedMissing() {
        shadowOf(app).denyPermissions(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE
        )
        val pm = PermissionManager(app)
        assertFalse(pm.hasAllBluetoothPermissions())
        assertTrue(pm.missingPermissions().contains(Manifest.permission.BLUETOOTH_CONNECT))
        assertTrue(pm.missingPermissions().contains(Manifest.permission.BLUETOOTH_SCAN))
    }

    @Test
    fun grantedPermissionsClearTheGate() {
        shadowOf(app).grantPermissions(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            // optional on API 33+, but missingPermissions() reports it too
            Manifest.permission.POST_NOTIFICATIONS
        )
        val pm = PermissionManager(app)
        assertTrue(pm.hasAllBluetoothPermissions())
        assertTrue(pm.missingPermissions().isEmpty())
    }
}
