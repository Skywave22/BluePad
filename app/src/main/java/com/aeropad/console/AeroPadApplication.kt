package com.aeropad.console

import android.app.Application
import com.aeropad.console.data.layout.LayoutRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.aeropad.console.diagnostics.Timber

/**
 * Application entry point.
 *
 * - Boots Hilt dependency graph.
 * - Plants Timber logging (debug tree only in debug builds; release stays silent
 *   so no log noise or PII leaks in production).
 */

class AeroPadApplication : Application() {

    /**
     * F2 — seeding must not wait for the Layouts screen to be opened, otherwise
     * a user who upgrades and goes straight to the editor never sees the new
     * shortcut packs.
     */
    val layoutRepository: LayoutRepository get() = com.aeropad.console.di.StudioGraph.layoutRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        com.aeropad.console.di.StudioGraph.initialize(this)
        if (BuildConfig.DEBUG) {
            Timber.enabled = true
        }
        Timber.d("AeroPad Remote v%s starting", BuildConfig.VERSION_NAME)
        appScope.launch {
            runCatching { layoutRepository.seedIfEmpty() }
                .onFailure { Timber.w(it, "startup layout seeding failed") }
        }
    }
}
