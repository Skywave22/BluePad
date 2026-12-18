package com.aeropad.console.ui.screens.numpad

import com.aeropad.console.model.HidKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies the full-screen 4×5 blind-touch numpad keymap and layout structure.
 */
class FullScreenNumpadTest {

    @Test
    fun `numpad columns define exact 4x5 layout with 2-row Enter key`() {
        assertEquals(
            listOf("NUM", "7", "4", "1", "0"),
            FullScreenNumpadLayout.column1.map { it.label }
        )
        assertEquals(
            listOf("/", "8", "5", "2", "="),
            FullScreenNumpadLayout.column2.map { it.label }
        )
        assertEquals(
            listOf("*", "9", "6", "3", "."),
            FullScreenNumpadLayout.column3.map { it.label }
        )
        assertEquals(
            listOf("⌫", "-", "+"),
            FullScreenNumpadLayout.column4SingleKeys.map { it.label }
        )
        assertEquals("Enter", FullScreenNumpadLayout.enterKey.label)
    }

    @Test
    fun `every numpad key maps to its expected USB HID usage`() {
        val allKeys = FullScreenNumpadLayout.column1 +
            FullScreenNumpadLayout.column2 +
            FullScreenNumpadLayout.column3 +
            FullScreenNumpadLayout.column4SingleKeys +
            FullScreenNumpadLayout.enterKey

        assertEquals(19, allKeys.size)
        val byLabel = allKeys.associateBy { it.label }

        assertEquals(HidKeys.NUM_LOCK, byLabel.getValue("NUM").keyCode)
        assertEquals(HidKeys.KP_DIVIDE, byLabel.getValue("/").keyCode)
        assertEquals(HidKeys.KP_MULTIPLY, byLabel.getValue("*").keyCode)
        assertEquals(HidKeys.BACKSPACE, byLabel.getValue("⌫").keyCode)
        assertTrue(byLabel.getValue("⌫").isBackspaceIcon)
        assertTrue(byLabel.getValue("⌫").repeatable)

        assertEquals(HidKeys.KP_7, byLabel.getValue("7").keyCode)
        assertEquals(HidKeys.KP_8, byLabel.getValue("8").keyCode)
        assertEquals(HidKeys.KP_9, byLabel.getValue("9").keyCode)
        assertEquals(HidKeys.KP_MINUS, byLabel.getValue("-").keyCode)

        assertEquals(HidKeys.KP_4, byLabel.getValue("4").keyCode)
        assertEquals(HidKeys.KP_5, byLabel.getValue("5").keyCode)
        assertEquals(HidKeys.KP_6, byLabel.getValue("6").keyCode)
        assertEquals(HidKeys.KP_PLUS, byLabel.getValue("+").keyCode)

        assertEquals(HidKeys.KP_1, byLabel.getValue("1").keyCode)
        assertEquals(HidKeys.KP_2, byLabel.getValue("2").keyCode)
        assertEquals(HidKeys.KP_3, byLabel.getValue("3").keyCode)

        assertEquals(HidKeys.KP_0, byLabel.getValue("0").keyCode)
        assertEquals(HidKeys.EQUAL, byLabel.getValue("=").keyCode)
        assertEquals(HidKeys.KP_PERIOD, byLabel.getValue(".").keyCode)
        assertEquals(HidKeys.KP_ENTER, byLabel.getValue("Enter").keyCode)
        assertFalse(byLabel.getValue("Enter").repeatable)
    }
}
