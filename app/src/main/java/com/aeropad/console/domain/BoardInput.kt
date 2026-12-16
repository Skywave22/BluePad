package com.aeropad.console.domain

import com.aeropad.console.hid.CharToHidMapper
import com.aeropad.console.model.HidAction
import com.aeropad.console.model.HidKeys
import com.aeropad.console.model.HidModifiers
import com.aeropad.console.model.keyboard.KeySpec

/** A US-QWERTY legend is derived from the exact key usage and modifier mask sent. */
object BoardInput {
    const val SHIFT_BITS = 0x22
    private val legends = ('!'..'~').mapNotNull { c -> CharToHidMapper.map(c)?.let { (it.key to (it.modifiers.toInt() and SHIFT_BITS != 0)) to c.toString() } }.toMap()
    fun modifiers(code: Byte, mask: Int, caps: Boolean): Byte {
        // Caps changes printable letter case, not shortcut identity. In
        // particular, local Caps must never turn Ctrl+C into Ctrl+Shift+C.
        if (!caps || code !in HidKeys.A..HidKeys.Z || (mask and 0xDD) != 0) return mask.toByte()
        return (if (mask and SHIFT_BITS != 0) mask and SHIFT_BITS.inv() else mask or HidModifiers.LEFT_SHIFT.toInt()).toByte()
    }
    /** Host LED reports are optional. When provided, compensate only printable
     * letters, never raw shortcut modifier masks (Ctrl+Shift+C is not Ctrl+C). */
    fun forHost(code: Byte, mask: Byte, reportedCaps: Boolean): Byte =
        if ((mask.toInt() and 0xDD) != 0) mask else modifiers(code, mask.toInt(), reportedCaps)

    fun legend(key: KeySpec, active: Int, caps: Boolean): String {
        val glyph = key.label.singleOrNull() ?: return key.label
        if (key.consumerUsage != null || !key.typeText.isNullOrEmpty() || CharToHidMapper.map(glyph)?.key != key.keyCode) return key.label
        val shifted = modifiers(key.keyCode, active or key.modifiers.toInt(), caps).toInt() and SHIFT_BITS != 0
        return legends[key.keyCode to shifted] ?: key.label
    }
}

/** One entry per pressed keycap, preserving other fingers on every release. */
class BoardContacts {
    private val down = linkedMapOf<String, Pair<Byte,Byte>>()
    val empty: Boolean get() = down.isEmpty()
    val physicalMask: Int get() = down.values.fold(0) { mask, entry -> mask or (entry.second.toInt() and 255) }
    fun press(id: String, code: Byte, modifiers: Byte) { down[id] = code to modifiers }
    fun release(id: String) { down.remove(id) }
    fun clear() { down.clear() }
    fun frame(caps: Boolean = false): HidAction.KeyboardFrame {
        val keys = down.values.map { it.first }.filter { it != HidKeys.NONE }.distinct().take(6)
        // A HID frame has one modifier byte for all fingers. Match the newest
        // key-down, so adding '1' while Caps+A is held does not type '!'.
        val newest = keys.lastOrNull() ?: HidKeys.NONE
        return HidAction.KeyboardFrame(BoardInput.modifiers(newest,physicalMask,caps),keys)
    }
}
