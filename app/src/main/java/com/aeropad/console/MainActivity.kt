package com.aeropad.console

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Modifier
import androidx.compose.runtime.SideEffect
import android.annotation.SuppressLint
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.model.ThemeMode
import com.aeropad.console.ui.components.LocalHapticIntensity
import com.aeropad.console.ui.components.IconPack
import com.aeropad.console.ui.components.LocalIconPack
import com.aeropad.console.ui.components.LocalQuality3D
import com.aeropad.console.ui.components.LocalReduceMotion
import com.aeropad.console.ui.components.Quality3D
import com.aeropad.console.ui.navigation.AeroPadApp
import com.aeropad.console.ui.theme.AeroPadAppTheme
import com.aeropad.console.ui.theme.AeroPadSpecs
import com.aeropad.console.ui.theme.ThemedBackground
import com.aeropad.console.viewmodel.SettingsViewModel

/**
 * Round 14 — audit hook: a debug build can be launched straight onto any route
 * via `am start --es com.aeropad.console.EXTRA_ROUTE <route>`.
 */
private const val EXTRA_ROUTE = "com.aeropad.console.EXTRA_ROUTE"

/**
 * Single-activity host. Applies live app settings:
 *  - appearance (Light / Dark / Follow system — the ONLY appearance choice)
 *  - keep screen on
 *  - secure screen (FLAG_SECURE)
 *  - fullscreen (immersive) mode
 */

class MainActivity : ComponentActivity() {

    /** Installed only by a visible, opted-in remote with an available transport. */
    internal var remoteVolumeKey: ((Boolean) -> Unit)? = null
    private val routedVolumeKeys = mutableMapOf<Int, ((Boolean) -> Unit)?>()
    // RestrictedApi: super.dispatchKeyEvent resolves into androidx.core's
    // ComponentActivity (library-group restricted). Overriding and calling
    // super here is the documented Activity contract — not a library misuse.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val key = event.keyCode
        if (key != android.view.KeyEvent.KEYCODE_VOLUME_UP && key != android.view.KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(event)
        val down = event.action == android.view.KeyEvent.ACTION_DOWN
        if (down && event.repeatCount == 0) {
            // Decide on the initial down only. Opening a remote mid-press must
            // not steal a volume key that Android already owns.
            routedVolumeKeys.remove(key)
            remoteVolumeKey?.takeIf { hasWindowFocus() && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) }?.let { routedVolumeKeys[key] = it }
        }
        if (routedVolumeKeys.containsKey(key)) {
            if (down && hasWindowFocus()) routedVolumeKeys[key]?.takeIf { it === remoteVolumeKey }?.invoke(key == android.view.KeyEvent.KEYCODE_VOLUME_UP)
            if (event.action == android.view.KeyEvent.ACTION_UP) routedVolumeKeys.remove(key)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onPause() {
        // Swallow the matching release, but never send a repeat after pausing.
        routedVolumeKeys.keys.toList().forEach { routedVolumeKeys[it] = null }
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Boot the HID engine on EVERY launch (no-op until Bluetooth runtime
        // permissions are granted). Previously the foreground service only
        // started from the Pairing/Devices screens, so after a reboot or a
        // task-swipe the engine stayed dead and every input screen silently
        // did nothing until the user found their way back to Pairing.
        com.aeropad.console.service.HidService.start(this)
        enableEdgeToEdge()
        setContent {
            val settingsViewModel: SettingsViewModel = studioViewModel()
            val app by settingsViewModel.app.collectAsStateWithLifecycle()

            // Pure two-mode appearance: Light / Dark / Follow system.
            val powerManager = androidx.compose.runtime.remember { getSystemService(android.os.PowerManager::class.java) }
            var powerSaving by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(powerManager?.isPowerSaveMode == true) }
            DisposableEffect(powerManager) {
                val receiver = object: android.content.BroadcastReceiver() {
                    override fun onReceive(c:android.content.Context?, i:android.content.Intent?) { powerSaving = powerManager?.isPowerSaveMode == true }
                }
                androidx.core.content.ContextCompat.registerReceiver(this@MainActivity,receiver,android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
                onDispose { unregisterReceiver(receiver) }
            }
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (app.theme) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemDark
            }

            // Apply window-level settings as side effects, restoring on change.
            DisposableEffect(app.keepScreenOn, app.secureScreen, app.fullscreenMode) {
                if (app.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                if (app.secureScreen) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (app.fullscreenMode) {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
                onDispose { }
            }

            val finish = androidx.compose.runtime.remember(app.uiStyle, app.accentColor, darkTheme) {
                AeroPadSpecs.accented(AeroPadSpecs.styled(app.uiStyle,darkTheme), app.accentColor)
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalReduceMotion provides app.reduceMotion) {
            AeroPadAppTheme(spec = finish) {
                val iconPack = runCatching { IconPack.valueOf(app.iconPack) }
                    .getOrDefault(IconPack.ROUNDED)
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalHapticIntensity provides app.hapticIntensity,
                    com.aeropad.console.ui.components.LocalTouchFeedback provides app.touchVibrations,
                    com.aeropad.console.ui.gestures.LocalContactInk provides app.showTouches,
                    LocalIconPack provides iconPack,
                    // Battery-aware: real PowerManager saver state
                    // auto-drops 3D to FLAT (user pref untouched).
                    LocalQuality3D provides run {
                        if (powerSaving) Quality3D.FLAT
                        else runCatching { Quality3D.valueOf(app.quality3D) }.getOrDefault(Quality3D.FULL)
                    },
                ) {
                    androidx.compose.runtime.LaunchedEffect(finish.isDark) {
                        val light = !finish.isDark
                        WindowCompat.getInsetsController(window, window.decorView).apply {
                            isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light
                        }
                    }
                    ThemedBackground {
                        // Launcher shortcuts: the intent action picks the
                        // start screen (pure mapping, HOME default).
                        // Round 14 - automated audit hook. Debug builds accept an explicit
                        // route extra so a test harness can drive every screen directly:
                        //   adb shell am start -n com.aeropad.console/.MainActivity \
                        //     --es com.aeropad.console.EXTRA_ROUTE settings
                        // Release builds ignore the extra entirely.
                        val auditedRoute = if (com.aeropad.console.BuildConfig.DEBUG) {
                            intent?.getStringExtra(EXTRA_ROUTE)
                        } else {
                            null
                        }
                        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) { AeroPadApp(
                            startRoute = com.aeropad.console.domain.RouteGuard.sanitize(
                                auditedRoute
                                    ?: com.aeropad.console.domain.ShortcutActions.routeFor(intent?.action)
                            )
                        ) }
                    }
                }
            }
            }
        }
    }
}
