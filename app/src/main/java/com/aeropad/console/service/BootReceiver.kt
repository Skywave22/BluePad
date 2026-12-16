package com.aeropad.console.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aeropad.console.diagnostics.Timber

/**
 * A2 — restart the HID engine after a reboot.
 *
 * The engine normally boots from the app (MainActivity) or the pairing
 * screens, but after a reboot nothing runs until the user first opens the
 * app — and every input screen silently does nothing until then. This
 * receiver starts [HidService] immediately after boot; the service itself
 * is a no-op until Bluetooth runtime permissions are granted, so fresh
 * installs are unaffected.
 *
 * BOOT_COMPLETED is a protected system broadcast, so the manifest entry
 * stays exported=false — only the system can deliver it.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Timber.i("boot/update (%s) — ensuring HID engine is running", action)
        // Gated internally on Bluetooth runtime permissions.
        HidService.start(context)
    }
}
