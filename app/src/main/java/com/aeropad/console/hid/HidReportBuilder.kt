package com.aeropad.console.hid

import com.aeropad.console.model.GamepadSnapshot
import com.aeropad.console.model.MouseButton
import com.aeropad.console.model.TouchContact
import kotlin.math.abs

/**
 * Pure functions that build HID report payloads.
 *
 * No Android dependencies — 100% unit-testable on the JVM.
 * Every byte layout here MUST match [HidDescriptors]; the unit tests in
 * `HidReportBuilderTest` lock the contract.
 */
object HidReportBuilder {

    /**
     * Keyboard report layout: modifiers, reserved 0, then key1..key6.
     * Up to 6 simultaneous keys (6-key rollover). Extra keys are ignored.
     */
    fun keyboard(modifiers: Byte = 0, keys: List<Byte> = emptyList()): ByteArray {
        val report = ByteArray(HidDescriptors.SIZE_KEYBOARD)
        report[0] = modifiers
        // report[1] is the reserved byte, always 0.
        keys.take(6).forEachIndexed { index, key ->
            report[2 + index] = key
        }
        return report
    }

    /** All-zero keyboard report — releases every key and modifier. */
    fun keyboardRelease(): ByteArray = ByteArray(HidDescriptors.SIZE_KEYBOARD)

    /**
     * Bluetooth HID Boot Protocol mouse report layout (3 bytes): buttons, dx, dy.
     * Boot Protocol omits the scroll wheel byte; hosts that issue `SET_PROTOCOL(0)`
     * (common during macOS Bluetooth HID setup) require this exact 3-byte frame.
     */
    fun bootMouse(buttons: Byte = 0, dx: Int = 0, dy: Int = 0): ByteArray {
        return byteArrayOf(
            buttons,
            dx.coerceIn(-127, 127).toByte(),
            dy.coerceIn(-127, 127).toByte()
        )
    }

    /**
     * Report Protocol mouse layout (4 bytes): buttons, dx, dy, wheel.
     * dx/dy/wheel are clamped to -127..127 to stay inside the declared logical range.
     */
    fun mouse(buttons: Byte = 0, dx: Int = 0, dy: Int = 0, wheel: Int = 0): ByteArray {
        return byteArrayOf(
            buttons,
            dx.coerceIn(-127, 127).toByte(),
            dy.coerceIn(-127, 127).toByte(),
            wheel.coerceIn(-127, 127).toByte()
        )
    }

    /**
     * Preserve coalesced travel beyond one signed-byte report.
     * Bounds outliers to 64 packets and divides both axes together to keep trajectory.
     */
    internal inline fun relativeSteps(dx: Int, dy: Int, emit: (Int, Int) -> Unit) {
        val x = dx.coerceIn(-8128, 8128)
        val y = dy.coerceIn(-8128, 8128)
        val steps = (maxOf(abs(x), abs(y)) + 126) / 127
        var prevX = 0
        var prevY = 0
        for (i in 1..steps) {
            val nextX = x * i / steps
            val nextY = y * i / steps
            emit(nextX - prevX, nextY - prevY)
            prevX = nextX
            prevY = nextY
        }
    }

    /** Parallel digitizer frame. Tip-up contacts count too; unused slots are zero. */
    fun touchFrame(contacts: List<TouchContact>): ByteArray {
        val frame = ByteArray(HidDescriptors.SIZE_TOUCH_FRAME)
        val valid = contacts
            .filter { it.id in 0 until HidDescriptors.MAX_CONTACTS }
            .distinctBy { it.id }

        for ((index, contact) in valid.withIndex()) {
            val offset = index * 6
            val x = (contact.x.coerceIn(0f, 1f) * 32767f).toInt()
            val y = (contact.y.coerceIn(0f, 1f) * 32767f).toInt()
            val field = touch(contact.down, x, y)
            frame[offset] = field[0]
            frame[offset + 1] = contact.id.toByte()
            field.copyInto(frame, offset + 2, 1, field.size)
        }
        frame[frame.lastIndex] = valid.size.toByte()
        return frame
    }

    /** Mouse report with a set of pressed buttons and no movement. */
    fun mouseButtons(pressed: Set<MouseButton>): ByteArray {
        var mask = 0
        pressed.forEach { mask = mask or it.mask.toInt() }
        return mouse(buttons = mask.toByte())
    }

    /**
     * Consumer report: 16-bit usage, little-endian. Usage is clamped to the
     * descriptor's declared 0..0x03FF range.
     */
    fun consumer(usage: Int): ByteArray {
        val clamped = usage.coerceIn(0, 0x03FF)
        return byteArrayOf(
            (clamped and 0xFF).toByte(),
            ((clamped shr 8) and 0xFF).toByte()
        )
    }

    /** Consumer release (usage 0). */
    fun consumerRelease(): ByteArray = ByteArray(HidDescriptors.SIZE_CONSUMER)

    /** System report: single byte, bits from [com.aeropad.console.model.HidSystem]. */
    fun system(bits: Byte): ByteArray = byteArrayOf(bits)

    /** System release. */
    fun systemRelease(): ByteArray = ByteArray(HidDescriptors.SIZE_SYSTEM)

    /**
     * Touch screen (digitizer) — single absolute contact, Report ID 6 payload.
     * [x]/[y] are 0..32767 (clamped); [contact] drives both Tip Switch and In Range.
     */
    fun touch(contact: Boolean, x: Int, y: Int): ByteArray {
        val cx = x.coerceIn(0, 32767)
        val cy = y.coerceIn(0, 32767)
        return byteArrayOf(
            if (contact) 0x03 else 0x00,
            (cx and 0xFF).toByte(),
            (cx shr 8 and 0xFF).toByte(),
            (cy and 0xFF).toByte(),
            (cy shr 8 and 0xFF).toByte()
        )
    }

    /**
     * Gamepad report layout (9 bytes, matches [HidDescriptors.GAMEPAD]):
     * btnLo, btnHi, hat, lx, ly, rx, ry, lt, rt.
     */
    fun gamepad(snapshot: GamepadSnapshot): ByteArray {
        val buttons = snapshot.buttons and 0xFFFF
        return byteArrayOf(
            (buttons and 0xFF).toByte(),
            ((buttons shr 8) and 0xFF).toByte(),
            snapshot.hat.coerceIn(0, 8).toByte(),
            axisToByte(snapshot.leftX),
            axisToByte(snapshot.leftY),
            axisToByte(snapshot.rightX),
            axisToByte(snapshot.rightY),
            triggerToByte(snapshot.leftTrigger),
            triggerToByte(snapshot.rightTrigger)
        )
    }

    /** Neutral gamepad report (no buttons, hat neutral = 8, sticks centered). */
    fun gamepadNeutral(): ByteArray = gamepad(GamepadSnapshot())

    /** 0..1 trigger pressure → unsigned axis byte. */
    fun triggerToByte(t: Float): Byte =
        (t.coerceIn(0f, 1f) * 255f).toInt().toByte()

    /** Map -1.0..1.0 to 0..255 with 128 center. NaN is treated as center. */
    internal fun axisToByte(value: Float): Byte {
        val safe = if (value.isNaN()) 0f else value.coerceIn(-1f, 1f)
        val scaled = ((safe + 1f) / 2f * 255f).toInt().coerceIn(0, 255)
        return scaled.toByte()
    }
}

/**
 * Tracks which mouse buttons are currently held down across HID reports.
 *
 * A HID mouse report is a complete snapshot of currently held buttons, not a delta.
 * Keeping the active button bitmask here ensures that MouseMove, MouseScroll,
 * and idle keep-alives never zero out a held button (such as Drag Lock or
 * holding L/M/R while moving).
 */
class MouseButtonTracker {
    private var held: Int = 0
    private var tapping: Int = 0

    val mask: Int get() = held or tapping
    val currentByte: Byte get() = (mask and 0xFF).toByte()
    val hasHeldButtons: Boolean get() = mask != 0

    fun onDown(button: MouseButton): Byte {
        held = held or (button.mask.toInt() and 0xFF)
        return currentByte
    }

    fun onUp(button: MouseButton): Byte {
        held = held and (button.mask.toInt() and 0xFF).inv()
        return currentByte
    }

    fun withTransientPress(button: MouseButton): Byte =
        ((mask or (button.mask.toInt() and 0xFF)) and 0xFF).toByte()

    fun beginTap(button: MouseButton): Byte {
        tapping = tapping or button.mask.toInt()
        return currentByte
    }

    fun endTap(button: MouseButton): Byte {
        tapping = tapping and button.mask.toInt().inv()
        return currentByte
    }

    fun clear() {
        held = 0
        tapping = 0
    }
}
