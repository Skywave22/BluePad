package com.aeropad.console.service

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A2 — after a reboot (or an app update) the HID service must come up on its
 * own when Bluetooth permissions already exist, so every input screen works
 * without the user first finding the pairing screen. Without permissions it
 * must stay silent. The manifest declaration is asserted separately because
 * that is what Android uses to route BOOT_COMPLETED.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BootReceiverTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    private val btPermissions = arrayOf(
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_ADVERTISE,
    )

    @Test
    fun `BootReceiver is declared in the manifest for system broadcasts`() {
        val app = app()
        val info = app.packageManager.getReceiverInfo(
            ComponentName(app.packageName, BootReceiver::class.java.name),
            PackageManager.GET_META_DATA,
        )
        assertNotNull("BootReceiver must be manifest-declared", info)
    }

    @Test
    fun `BOOT_COMPLETED starts the HID service when permissions are granted`() {
        val app = app()
        shadowOf(app).grantPermissions(*btPermissions)
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        val started = shadowOf(app).nextStartedService
        assertNotNull("HidService must start after boot when already permitted", started)
        assertEquals(HidService::class.java.name, started.component?.className)
    }

    @Test
    fun `BOOT_COMPLETED is a no-op without Bluetooth permissions`() {
        val app = app()
        shadowOf(app).denyPermissions(*btPermissions)
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNull("A fresh install must not start the service on boot", shadowOf(app).nextStartedService)
    }

    @Test
    fun `MY_PACKAGE_REPLACED restarts the engine after an update`() {
        val app = app()
        shadowOf(app).grantPermissions(*btPermissions)
        BootReceiver().onReceive(app, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        val started = shadowOf(app).nextStartedService
        assertNotNull(started)
        assertEquals(HidService::class.java.name, started.component?.className)
    }
}
