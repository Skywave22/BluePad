package com.aeropad.console.gamepad

import com.aeropad.console.data.gamepad.GamepadProfileRepository
import com.aeropad.console.domain.GamepadRuntimeCore
import com.aeropad.console.model.GamepadSnapshot
import com.aeropad.console.model.gamepad.GamepadControlType
import com.aeropad.console.hid.HidReportBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rule 4: presets must produce correct HID output when pressed. */
class PresetHidOutputTest {

    private val repo = GamepadProfileRepository(FakeDao())

    @Test
    fun `fighting preset buttons map to distinct valid HID bits`() {
        val spec = repo.fightingLayout()
        val buttons = spec.controls.filter { it.type != GamepadControlType.DPAD }
        assertEquals(6, buttons.size)
        val idx = buttons.map { it.buttonIndex }
        assertEquals(idx.size, idx.toSet().size)
        idx.forEach { assertTrue(it in 0..15) }
        var st = GamepadSnapshot()
        buttons.forEach { st = GamepadRuntimeCore.withButton(st, it.buttonIndex, true) }
        assertEquals(6, Integer.bitCount(st.buttons))
        val report = HidReportBuilder.gamepad(st)
        assertEquals(com.aeropad.console.hid.HidDescriptors.SIZE_GAMEPAD, report.size)
    }

    @Test
    fun `all built-in presets sanitize cleanly and stay in bounds`() {
        repo.builtinTemplates().forEach { spec ->
            val clean = spec.sanitized()
            assertEquals(spec.controls.size, clean.controls.size)
            clean.controls.forEach { c ->
                val f = c.frame
                assertTrue(f.x >= 0f && f.x + f.w <= 1.0001f)
                assertTrue(f.y >= 0f && f.y + f.h <= 1.0001f)
            }
        }
    }
}

/** Minimal in-memory DAO: template functions never touch it. */
private class FakeDao : com.aeropad.console.data.db.GamepadProfileDao {
    override fun observeAll() = kotlinx.coroutines.flow.flowOf(emptyList<com.aeropad.console.data.db.GamepadProfileEntity>())
    override suspend fun byId(id: Long) = null
    override suspend fun upsert(profile: com.aeropad.console.data.db.GamepadProfileEntity) = 1L
    override suspend fun deleteById(id: Long) {}
    override suspend fun count() = 0
}