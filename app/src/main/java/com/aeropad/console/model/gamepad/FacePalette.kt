package com.aeropad.console.model.gamepad

/**
 * Canonical A/B/X/Y face-button palette.
 *
 * Every surface that draws ABXY — the Gamepad screen (portrait AND
 * landscape), the builder previews and the seeded templates — must use
 * these four colors. Mixing per-screen palettes (washed-out pastels in
 * one orientation, saturated primaries in another) made the same
 * controller look like a different product after rotating the phone.
 * Stored as ARGB Longs so the data layer can seed Room rows without a
 * Compose dependency; UI layers convert with `toComposeColor()`.
 */
object FacePalette {
    const val A = 0xFF2ECC71L
    const val B = 0xFFE74C3CL
    const val X = 0xFF2F6BFFL
    const val Y = 0xFFF5A623L
}
