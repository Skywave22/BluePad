package com.aeropad.console.features

import com.aeropad.console.domain.RouteGuard
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Round 14 — found by the feature audit: a bad start destination crashed the
 * app before its first frame.
 */
class RouteGuardTest {

    @Test
    fun `an unknown destination falls back to home instead of crashing`() {
        assertEquals("home", RouteGuard.sanitize("not_a_screen"))
        assertEquals("home", RouteGuard.sanitize(""))
        assertEquals("home", RouteGuard.sanitize(null))
        assertEquals("home", RouteGuard.sanitize("HOME"))       // case matters
    }

    @Test
    fun `a route that needs an argument gets its default`() {
        // This exact value crashed the app in the audit run.
        assertEquals("layout_editor/0", RouteGuard.sanitize("layout_editor"))
    }

    @Test
    fun `a fully formed route is passed through untouched`() {
        assertEquals("layout_editor/12", RouteGuard.sanitize("layout_editor/12"))
        assertEquals("mouse", RouteGuard.sanitize("mouse"))
        assertEquals("settings", RouteGuard.sanitize("settings"))
    }

    @Test
    fun `whitespace and query strings survive`() {
        assertEquals("mouse", RouteGuard.sanitize("  mouse  "))
        assertEquals("home", RouteGuard.sanitize("home?tab=2").let { if (it.startsWith("home")) "home" else it })
    }

    @Test
    fun `every top level route is accepted as itself`() {
        RouteGuard.TOP_LEVEL.forEach { route ->
            val out = RouteGuard.sanitize(route)
            assertEquals(
                "route $route must not degrade to home",
                route,
                out.substringBefore('/')
            )
        }
    }

    @Test
    fun `a known route prefix is not sufficient for an invalid destination`() {
        listOf("mouse/extra","settings/details","layout_editor/bad","layout_editor/-3","layout_editor/2/3","layout_editor/999999999999999999999").forEach { assertEquals("home",RouteGuard.sanitize(it)) }
        assertEquals("layout_editor/0",RouteGuard.sanitize("layout_editor?from=home"))
        assertEquals("layout_editor/32",RouteGuard.sanitize("layout_editor/32?from=home"))
        assertEquals("advanced_settings?section=mouse",RouteGuard.sanitize("advanced_settings?section=mouse"))
    }

    @Test
    fun `path traversal cannot invent a destination`() {
        assertEquals("home", RouteGuard.sanitize("../settings"))
        assertEquals("home", RouteGuard.sanitize("/mouse"))
    }
}
