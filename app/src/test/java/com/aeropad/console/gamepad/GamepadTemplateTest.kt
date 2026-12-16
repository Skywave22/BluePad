package com.aeropad.console.gamepad

import com.aeropad.console.data.db.GamepadProfileDao
import com.aeropad.console.data.db.GamepadProfileEntity
import com.aeropad.console.data.gamepad.GamepadProfile
import com.aeropad.console.data.gamepad.GamepadProfileRepository
import com.aeropad.console.domain.ProfileSuggester
import com.aeropad.console.model.gamepad.ArrowDirection
import com.aeropad.console.model.gamepad.FacePalette
import com.aeropad.console.model.gamepad.GamepadControlType
import com.aeropad.console.model.gamepad.GamepadLayoutSpec
import com.aeropad.console.model.gamepad.StickSide
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies all 7 built-in templates: control counts, base-layer visibility,
 * in-bounds frames, landscape design aspect, canonical ABXY palette, GTA
 * dual-stick + vehicle/on-foot bindings, Tekken 4-limb + macro layout,
 * Racing Analog vs Left/Right Buttons steering choice (both with Gas, Brake,
 * Reverse & Handbrake), idempotent seeding, and legacy row normalization.
 */
class GamepadTemplateTest {

    private class MemoryDao : GamepadProfileDao {
        private val state = MutableStateFlow<List<GamepadProfileEntity>>(emptyList())
        private var nextId = 1L
        override fun observeAll() = state
        override suspend fun byId(id: Long) = state.value.firstOrNull { it.id == id }
        override suspend fun upsert(profile: GamepadProfileEntity): Long {
            val assigned = if (profile.id == 0L) nextId++ else profile.id
            val stored = profile.copy(id = assigned)
            state.value = state.value.filterNot { it.id == assigned } + stored
            return assigned
        }
        override suspend fun deleteById(id: Long) {
            state.value = state.value.filterNot { it.id == id }
        }
        override suspend fun count() = state.value.size
    }

    private val repo = GamepadProfileRepository(MemoryDao())

    private val expectedCounts = mapOf(
        "GTA Layout" to 15,
        "Tekken Fighter" to 10,
        "Racing Layout" to 8,
        "Racing (Buttons)" to 8,
        "FPS Layout" to 10,
        "Fighting Layout" to 7,
        "Casual Layout" to 4
    )

    @Test
    fun `template counts match the controls the canvas can render`() {
        val specs = repo.builtinTemplates()
        assertEquals(expectedCounts.keys, specs.map { it.name }.toSet())
        specs.forEach { spec ->
            assertEquals("${spec.name} control count", expectedCounts[spec.name], spec.controls.size)
            assertTrue("${spec.name} tags non-empty", spec.tags.isNotEmpty())
            spec.tags.forEach { tag ->
                assertTrue("${spec.name} tag $tag in vocabulary", tag in ProfileSuggester.ALL_TAGS)
            }
            spec.controls.forEach { c ->
                assertEquals("${spec.name}/${c.id} layer", 0, c.layer)
                val f = c.frame
                assertTrue("${spec.name}/${c.id} x in deck", f.x >= 0f && f.x + f.w <= 1.0001f)
                assertTrue("${spec.name}/${c.id} y in deck", f.y >= 0f && f.y + f.h <= 1.0001f)
            }
            assertTrue("${spec.name} design aspect", spec.designAspect >= 1.5f)
        }
    }

    @Test
    fun `gta tekken and dual racing templates cover required genre controls`() {
        val gta = repo.gtaLayout()
        val sticks = gta.controls.filter { it.type == GamepadControlType.STICK }.map { it.stickSide }.toSet()
        assertEquals(setOf(StickSide.LEFT, StickSide.RIGHT), sticks)
        assertTrue(gta.controls.any { it.label == "CAR" })
        assertTrue(gta.controls.any { it.label == "HORN" })

        val tekken = repo.tekkenLayout()
        assertTrue(tekken.controls.any { it.type == GamepadControlType.DPAD && it.eightWay })
        assertEquals(
            setOf("1 LP", "2 RP", "3 LK", "4 RK", "1+2", "3+4", "HEAT", "RAGE", "Start"),
            tekken.controls.filter { it.type != GamepadControlType.DPAD }.map { it.label }.toSet()
        )

        val racingAnalog = repo.racingLayout()
        assertTrue(racingAnalog.controls.any { it.type == GamepadControlType.STICK && it.stickSide == StickSide.LEFT })
        assertTrue(racingAnalog.controls.map { it.label }.containsAll(listOf("GAS", "BRK", "REV", "H-BRK")))

        val racingButtons = repo.racingButtonsLayout()
        val arrows = racingButtons.controls.filter { it.type == GamepadControlType.ARROW }.map { it.arrowDirection }.toSet()
        assertEquals(setOf(ArrowDirection.LEFT, ArrowDirection.RIGHT), arrows)
        assertTrue(racingButtons.controls.map { it.label }.containsAll(listOf("GAS", "BRK", "REV", "H-BRK")))
    }

    @Test
    fun `seedBuiltIns inserts missing templates without duplicating existing ones`() = runBlocking {
        val dao = MemoryDao()
        val testRepo = GamepadProfileRepository(dao)
        testRepo.save(null, testRepo.fpsLayout(), isBuiltIn = true)
        assertEquals(1, dao.count())

        testRepo.seedBuiltIns()
        assertEquals(7, dao.count())

        // Second call is completely idempotent.
        testRepo.seedBuiltIns()
        assertEquals(7, dao.count())
    }

    @Test
    fun `templates ship with the canonical face palette and Select label`() {
        val fps = repo.fpsLayout()
        assertEquals(FacePalette.X, fps.controls.first { it.id == "f-x" }.color)
        assertEquals(FacePalette.Y, fps.controls.first { it.id == "f-y" }.color)
        assertEquals("Select", fps.controls.first { it.id == "f-select" }.label)
        assertEquals(FacePalette.X, repo.casualLayout().controls.first { it.id == "cs-x" }.color)
    }

    @Test
    fun `normalizeBuiltIn patches legacy rows but leaves user edits alone`() {
        val legacyControls = repo.fpsLayout().controls.map {
            when (it.id) {
                "f-select" -> it.copy(label = "Sel")
                "f-x" -> it.copy(color = 0xFF29C5FFL)
                else -> it
            }
        }
        val legacy = GamepadProfile(
            id = 7,
            spec = repo.fpsLayout().copy(designAspect = 0f, controls = legacyControls),
            isBuiltIn = true
        )

        val patched = repo.normalizeBuiltIn(legacy)
        assertEquals(
            GamepadLayoutSpec.TEMPLATE_DESIGN_ASPECT,
            patched.spec.designAspect,
            0.01f
        )
        assertEquals("Select", patched.spec.controls.first { it.id == "f-select" }.label)
        assertEquals(FacePalette.X, patched.spec.controls.first { it.id == "f-x" }.color)

        val customized = GamepadProfile(
            id = 8,
            spec = legacy.spec.copy(
                controls = legacy.spec.controls.map {
                    if (it.id == "f-x") it.copy(color = 0xFFFF0000L) else it
                }
            ),
            isBuiltIn = true
        )
        assertEquals(
            0xFFFF0000L,
            repo.normalizeBuiltIn(customized).spec.controls.first { it.id == "f-x" }.color
        )

        val userRow = GamepadProfile(9, legacy.spec.copy(designAspect = 0f), isBuiltIn = false)
        assertEquals(0f, repo.normalizeBuiltIn(userRow).spec.designAspect, 0f)
    }

    @Test
    fun `studio catalog uses unified Gamepad Builder naming and genre search aliases`() {
        val item = com.aeropad.console.ui.studio.studioControls.first {
            it.route == com.aeropad.console.ui.navigation.Routes.GAMEPAD_BUILDER
        }
        assertEquals("Gamepad Builder", item.title)
        listOf("Gamepad Builder", "pad", "gta", "tekken", "racing").forEach { query ->
            val found = com.aeropad.console.ui.studio.findControls(query)
            assertTrue(
                "query '$query' should surface Gamepad Builder",
                found.any { it.route == com.aeropad.console.ui.navigation.Routes.GAMEPAD_BUILDER }
            )
        }
    }

    @Test
    fun `console directory and cap contrast follow AeroPad Console branding and WCAG legibility`() {
        val consoleTools = com.aeropad.console.ui.studio.ConsoleDirectory.tools
        assertTrue(consoleTools.any { it.title == "Layout console" && it.category == "Console" })
        assertTrue(consoleTools.any { it.title == "Creator console" && it.category == "Console" })
        assertEquals(
            "Creator console",
            com.aeropad.console.ui.studio.ConsoleDirectory.section(
                com.aeropad.console.ui.navigation.Routes.GAMEPAD_BUILDER
            )
        )
        // Bright yellow/volt caps get dark Ink text; dark hardware caps get crisp White text
        assertEquals(
            com.aeropad.console.ui.theme.Ink,
            com.aeropad.console.ui.gamepad.onCapContentColor(com.aeropad.console.ui.theme.Signal)
        )
        assertEquals(
            androidx.compose.ui.graphics.Color.White,
            com.aeropad.console.ui.gamepad.onCapContentColor(com.aeropad.console.ui.gamepad.HardwareCapColor)
        )
    }
}
