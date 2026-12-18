package com.aeropad.console.hid

import com.aeropad.console.model.GamepadSnapshot

/**
 * Zero-allocation report buffers for the hot paths (mouse move + gamepad update).
 *
 * Thread-confinement contract: ONLY the single "AeroPad-HID" thread touches
 * these buffers (that thread serializes every send), so reuse is safe without
 * locks and avoids per-packet allocations during high-rate pointer motion.
 */
object ReportPool {

    private val bootMouseBuf = ByteArray(HidDescriptors.SIZE_BOOT_MOUSE)
    private val mouseBuf = ByteArray(HidDescriptors.SIZE_MOUSE)
    private val panBuf = ByteArray(HidDescriptors.SIZE_PAN_MOUSE)
    private val gamepadBuf = ByteArray(HidDescriptors.SIZE_GAMEPAD)
    private val gamepadBufLegacy = ByteArray(HidDescriptors.SIZE_GAMEPAD_LEGACY)

    /** Project a mouse report into the 3-byte Bluetooth HID Boot Mouse layout `[buttons, dx, dy]`. */
    fun bootMouseFrom(base: ByteArray): ByteArray {
        bootMouseBuf[0] = if (base.isNotEmpty()) base[0] else 0
        bootMouseBuf[1] = if (base.size > 1) base[1] else 0
        bootMouseBuf[2] = if (base.size > 2) base[2] else 0
        return bootMouseBuf
    }

    /** All extended mouse reports, including keepalives, use exactly five bytes. */
    fun withPan(base: ByteArray, pan: Int = 0): ByteArray {
        base.copyInto(panBuf, 0, 0, HidDescriptors.SIZE_MOUSE)
        panBuf[4] = pan.coerceIn(-127, 127).toByte()
        return panBuf
    }

    /** Fill + return the reusable 4-byte mouse report (same bytes as [HidReportBuilder.mouse]). */
    fun mouseInto(buttons: Byte, dx: Int, dy: Int, wheel: Int): ByteArray {
        mouseBuf[0] = buttons
        mouseBuf[1] = dx.coerceIn(-127, 127).toByte()
        mouseBuf[2] = dy.coerceIn(-127, 127).toByte()
        mouseBuf[3] = wheel.coerceIn(-127, 127).toByte()
        return mouseBuf
    }

    /**
     * Fill + return the reusable gamepad report. [extended] = true emits the
     * 9-byte report with analog triggers; false emits the classic 7-byte report.
     */
    fun gamepadInto(s: GamepadSnapshot, extended: Boolean = true): ByteArray {
        val buttons = s.buttons and 0xFFFF
        gamepadBuf[0] = (buttons and 0xFF).toByte()
        gamepadBuf[1] = ((buttons shr 8) and 0xFF).toByte()
        gamepadBuf[2] = s.hat.coerceIn(0, 8).toByte()
        gamepadBuf[3] = HidReportBuilder.axisToByte(s.leftX)
        gamepadBuf[4] = HidReportBuilder.axisToByte(s.leftY)
        gamepadBuf[5] = HidReportBuilder.axisToByte(s.rightX)
        gamepadBuf[6] = HidReportBuilder.axisToByte(s.rightY)
        if (!extended) {
            for (i in 0 until HidDescriptors.SIZE_GAMEPAD_LEGACY) {
                gamepadBufLegacy[i] = gamepadBuf[i]
            }
            return gamepadBufLegacy
        }
        gamepadBuf[7] = HidReportBuilder.triggerToByte(s.leftTrigger)
        gamepadBuf[8] = HidReportBuilder.triggerToByte(s.rightTrigger)
        return gamepadBuf
    }
}
