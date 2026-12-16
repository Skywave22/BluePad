package com.aeropad.console.data.gamepad

import com.aeropad.console.data.db.GamepadProfileDao
import com.aeropad.console.data.db.GamepadProfileEntity
import com.aeropad.console.model.gamepad.ArrowDirection
import com.aeropad.console.model.gamepad.ArrowStyle
import com.aeropad.console.model.gamepad.ControlShape
import com.aeropad.console.model.gamepad.GamepadControlSpec
import com.aeropad.console.model.gamepad.GamepadControlType
import com.aeropad.console.model.gamepad.GamepadLayoutSpec
import com.aeropad.console.model.gamepad.StickSide
import com.aeropad.console.model.gamepad.FacePalette
import com.aeropad.console.model.widgets.WidgetFrame
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import com.aeropad.console.diagnostics.Timber

/** A stored gamepad profile with decoded spec. */
data class GamepadProfile(
    val id: Long,
    val spec: GamepadLayoutSpec,
    val isBuiltIn: Boolean
)

/**
 * Room-backed storage for custom gamepad profiles.
 * Same defensive JSON contract as layouts/macros: decode never throws,
 * corrupt rows dropped, writes sanitized. Seeds built-in genre templates
 * idempotently (FPS, GTA, Tekken, Racing Analog, Racing Buttons, Fighting, Casual).
 */
class GamepadProfileRepository constructor(
    private val dao: GamepadProfileDao
) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "kind"
    }

    fun toJson(spec: GamepadLayoutSpec): String =
        json.encodeToString(GamepadLayoutSpec.serializer(), spec.sanitized())

    fun fromJson(raw: String?): GamepadLayoutSpec? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString(GamepadLayoutSpec.serializer(), raw).sanitized()
        }.onFailure { Timber.w(it, "gamepad JSON decode failed") }.getOrNull()
    }

    fun observeAll(): Flow<List<GamepadProfile>> =
        dao.observeAll().map { entities ->
            entities.mapNotNull { e ->
                fromJson(e.layoutJson)?.let { normalizeBuiltIn(GamepadProfile(e.id, it, e.isBuiltIn)) }
            }
        }.flowOn(Dispatchers.Default)

    suspend fun byId(id: Long): GamepadProfile? = withContext(Dispatchers.Default) {
        val e = dao.byId(id) ?: return@withContext null
        fromJson(e.layoutJson)?.let { normalizeBuiltIn(GamepadProfile(e.id, it, e.isBuiltIn)) }
    }

    suspend fun save(id: Long?, spec: GamepadLayoutSpec, isBuiltIn: Boolean = false): Long {
        val clean = spec.sanitized()
        return dao.upsert(
            GamepadProfileEntity(
                id = id ?: 0,
                name = clean.name,
                layoutJson = toJson(clean),
                isBuiltIn = isBuiltIn,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun delete(id: Long) = dao.deleteById(id)

    suspend fun exportJson(id: Long): String? = byId(id)?.let { toJson(it.spec) }

    suspend fun importJson(raw: String): Long? = withContext(Dispatchers.Default) {
        val spec = runCatching {
            val obj = json.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonObject ?: return@withContext null
            if (obj["controls"] !is kotlinx.serialization.json.JsonArray) return@withContext null
            val decoded = json.decodeFromJsonElement(GamepadLayoutSpec.serializer(), obj)
            val ids = decoded.controls.map { it.id }
            if (ids.size > GamepadLayoutSpec.MAX_CONTROLS || ids.any(String::isBlank) || ids.distinct().size != ids.size) return@withContext null
            decoded.sanitized()
        }.getOrNull() ?: return@withContext null
        save(null, spec.copy(name = spec.name.take(GamepadLayoutSpec.NAME_MAX - 11) + " (imported)"))
    }

    /**
     * Read-time patch for built-in template rows saved before newer schema/templates:
     *  - designAspect 0 → [GamepadLayoutSpec.TEMPLATE_DESIGN_ASPECT]
     *  - legacy ABXY seed colors → [FacePalette]
     *  - abbreviated "Sel" label → "Select"
     *  - unmodified 6-control legacy "Racing Layout" → enriched 8-control layout (adds REV + H-BRK)
     *  - missing tags on legacy built-ins → canonical genre tags
     */
    internal fun normalizeBuiltIn(p: GamepadProfile): GamepadProfile {
        if (!p.isBuiltIn) return p
        var spec = p.spec
        if (spec.designAspect <= 0.05f) {
            spec = spec.copy(designAspect = GamepadLayoutSpec.TEMPLATE_DESIGN_ASPECT)
        }
        val legacyRacingIds = setOf("r-steer", "r-gas", "r-brake", "r-nitro", "r-shift-up", "r-shift-dn")
        if (spec.name == "Racing Layout" && spec.controls.size == 6 &&
            spec.controls.map { it.id }.toSet() == legacyRacingIds
        ) {
            spec = racingLayout()
            return GamepadProfile(p.id, spec, p.isBuiltIn)
        }
        if (spec.tags.isEmpty()) {
            val inferred = when (spec.name) {
                "FPS Layout" -> listOf("FPS")
                "GTA Layout" -> listOf("GTA", "Action")
                "Tekken Fighter" -> listOf("Fighting")
                "Fighting Layout" -> listOf("Fighting")
                "Casual Layout" -> listOf("Casual", "Platformer")
                "Racing Layout" -> listOf("Racing", "Analog")
                "Racing (Buttons)" -> listOf("Racing", "Buttons")
                else -> emptyList()
            }
            if (inferred.isNotEmpty()) spec = spec.copy(tags = inferred)
        }
        var touched = false
        val controls = spec.controls.map { c ->
            val label = if (c.label == "Sel") "Select" else c.label
            val color = when {
                label == "X" && c.color == 0xFF29C5FFL -> FacePalette.X
                label == "Y" && c.color == 0xFFF1C40FL -> FacePalette.Y
                else -> c.color
            }
            if (label != c.label || color != c.color) {
                touched = true
                c.copy(label = label, color = color)
            } else c
        }
        if (touched) spec = spec.copy(controls = controls)
        return if (spec === p.spec) p else GamepadProfile(p.id, spec, p.isBuiltIn)
    }

    private val seedLock = Mutex()

    /** Canonical built-in template list (7 templates covering major genres & steering modes). */
    fun builtinTemplates(): List<GamepadLayoutSpec> = listOf(
        gtaLayout(),
        tekkenLayout(),
        racingLayout(),
        racingButtonsLayout(),
        fpsLayout(),
        fightingLayout(),
        casualLayout()
    )

    /**
     * Idempotent built-in seeding: inserts any built-in template whose name is
     * not yet present in the database, so upgrading users receive newly added
     * templates (GTA, Tekken Fighter, Racing Buttons) without duplicating rows.
     */
    suspend fun seedBuiltIns() {
        seedLock.withLock {
            runCatching {
                val existingEntities = dao.observeAll().first()
                val existingBuiltInNames = existingEntities
                    .filter { it.isBuiltIn }
                    .mapNotNull { fromJson(it.layoutJson)?.name }
                    .toSet()
                var inserted = 0
                builtinTemplates().forEach { tpl ->
                    if (tpl.name !in existingBuiltInNames) {
                        save(null, tpl, isBuiltIn = true)
                        inserted++
                    }
                }
                if (inserted > 0) Timber.i("seeded $inserted built-in gamepad profile(s)")
            }.onFailure { Timber.e(it, "gamepad seeding failed") }
        }
    }

    suspend fun seedIfEmpty() = seedBuiltIns()

    // ------------------------------------------------------------------
    // Built-in templates (landscape fractional coordinates, 1.8:1 aspect)
    // ------------------------------------------------------------------

    private fun btn(
        id: String, x: Float, y: Float, size: Float,
        label: String, index: Int, color: Long
    ) = GamepadControlSpec(
        id = id, type = GamepadControlType.BUTTON,
        frame = WidgetFrame(x, y, size, size * 1.8f),
        shape = ControlShape.CIRCLE, color = color,
        label = label, buttonIndex = index
    )

    /** "FPS Layout": left stick + ABXY diamond + shoulders + dpad. */
    internal fun fpsLayout() = GamepadLayoutSpec(
        name = "FPS Layout",
        designAspect = GamepadLayoutSpec.TEMPLATE_DESIGN_ASPECT,
        tags = listOf("FPS"),
        controls = listOf(
            GamepadControlSpec(
                id = "f-ls", type = GamepadControlType.STICK,
                frame = WidgetFrame(0.04f, 0.35f, 0.22f, 0.42f),
                stickSide = StickSide.LEFT, color = 0xFF2F6BFF, deadZone = 10
            ),
            GamepadControlSpec(
                id = "f-dpad", type = GamepadControlType.DPAD,
                frame = WidgetFrame(0.28f, 0.55f, 0.16f, 0.34f),
                color = 0xFF1A2238, eightWay = false
            ),
            btn("f-a", 0.825f, 0.62f, 0.09f, "A", 0, FacePalette.A),
            btn("f-b", 0.905f, 0.44f, 0.09f, "B", 1, FacePalette.B),
            btn("f-x", 0.745f, 0.44f, 0.09f, "X", 2, FacePalette.X),
            btn("f-y", 0.825f, 0.26f, 0.09f, "Y", 3, FacePalette.Y),
            GamepadControlSpec(
                id = "f-l1", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.03f, 0.05f, 0.16f, 0.14f),
                shape = ControlShape.ROUNDED, label = "L1", buttonIndex = 4, color = 0xFF1A2238
            ),
            GamepadControlSpec(
                id = "f-r1", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.81f, 0.05f, 0.16f, 0.14f),
                shape = ControlShape.ROUNDED, label = "R1", buttonIndex = 5, color = 0xFF1A2238
            ),
            GamepadControlSpec(
                id = "f-start", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.55f, 0.06f, 0.10f, 0.12f),
                shape = ControlShape.ROUNDED, label = "Start", buttonIndex = 9, color = 0xFF1A2238
            ),
            GamepadControlSpec(
                id = "f-select", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.35f, 0.06f, 0.10f, 0.12f),
                shape = ControlShape.ROUNDED, label = "Select", buttonIndex = 8, color = 0xFF1A2238
            )
        )
    )

    /**
     * "GTA Layout": universal controller for all GTA titles (GTA III / Vice City /
     * San Andreas / IV / V) — dual sticks (move/steer + free-aim/camera), full
     * L1/L2/R1/R2 triggers (weapon wheel, aim/brake, cover/handbrake, shoot/gas),
     * action diamond (Run, Melee, Jump, Enter Vehicle), D-pad (phone/radio),
     * Horn/Crouch (L3), Look Behind/Special (R3), View (Select) & Map (Start).
     */
    internal fun gtaLayout() = GamepadLayoutSpec(
        name = "GTA Layout",
        designAspect = GamepadLayoutSpec.TEMPLATE_DESIGN_ASPECT,
        tags = listOf("GTA", "Action"),
        controls = listOf(
            GamepadControlSpec(
                id = "gta-l2", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.02f, 0.03f, 0.13f, 0.13f),
                shape = ControlShape.ROUNDED, label = "L2", buttonIndex = 6, color = 0xFF1A2238
            ),
            GamepadControlSpec(
                id = "gta-l1", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.17f, 0.03f, 0.13f, 0.13f),
                shape = ControlShape.ROUNDED, label = "L1", buttonIndex = 4, color = 0xFF24304D
            ),
            GamepadControlSpec(
                id = "gta-select", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.37f, 0.04f, 0.11f, 0.11f),
                shape = ControlShape.ROUNDED, label = "Select", buttonIndex = 8, color = 0xFF1A2238
            ),
            GamepadControlSpec(
                id = "gta-start", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.52f, 0.04f, 0.11f, 0.11f),
                shape = ControlShape.ROUNDED, label = "Start", buttonIndex = 9, color = 0xFF1A2238
            ),
            GamepadControlSpec(
                id = "gta-r1", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.70f, 0.03f, 0.13f, 0.13f),
                shape = ControlShape.ROUNDED, label = "R1", buttonIndex = 5, color = 0xFF24304D
            ),
            GamepadControlSpec(
                id = "gta-r2", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.85f, 0.03f, 0.13f, 0.13f),
                shape = ControlShape.ROUNDED, label = "R2", buttonIndex = 7, color = 0xFF1A2238
            ),
            GamepadControlSpec(
                id = "gta-ls", type = GamepadControlType.STICK,
                frame = WidgetFrame(0.03f, 0.24f, 0.22f, 0.40f),
                stickSide = StickSide.LEFT, color = 0xFF2F6BFF, deadZone = 8, stickClickIndex = 10
            ),
            GamepadControlSpec(
                id = "gta-dpad", type = GamepadControlType.DPAD,
                frame = WidgetFrame(0.05f, 0.67f, 0.17f, 0.29f),
                color = 0xFF1A2238, eightWay = false
            ),
            GamepadControlSpec(
                id = "gta-l3", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.25f, 0.74f, 0.10f, 0.16f),
                shape = ControlShape.ROUNDED, label = "HORN", buttonIndex = 10, color = 0xFF24304D
            ),
            GamepadControlSpec(
                id = "gta-r3", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.37f, 0.74f, 0.10f, 0.16f),
                shape = ControlShape.ROUNDED, label = "LOOK", buttonIndex = 11, color = 0xFF24304D
            ),
            GamepadControlSpec(
                id = "gta-rs", type = GamepadControlType.STICK,
                frame = WidgetFrame(0.49f, 0.54f, 0.21f, 0.39f),
                stickSide = StickSide.RIGHT, color = 0xFF29C5FF, deadZone = 8, stickClickIndex = 11
            ),
            btn("gta-y", 0.81f, 0.20f, 0.085f, "CAR", 3, FacePalette.Y),
            btn("gta-x", 0.72f, 0.36f, 0.085f, "JUMP", 2, FacePalette.X),
            btn("gta-b", 0.90f, 0.36f, 0.085f, "MELEE", 1, FacePalette.B),
            btn("gta-a", 0.81f, 0.52f, 0.085f, "RUN", 0, FacePalette.A)
        )
    )

    /**
     * "Tekken Fighter": 3D arena/limb fighter layout (Tekken, SoulCalibur, DOA, MK) —
     * large 8-way D-pad for crouch-dash/backdash + angled 4-limb buttons (1 LP, 2 RP,
     * 3 LK, 4 RK) + chord/macro triggers (1+2, 3+4, HEAT, RAGE) + Start.
     */
    internal fun tekkenLayout() = GamepadLayoutSpec(
        name = "Tekken Fighter",
        designAspect = GamepadLayoutSpec.TEMPLATE_DESIGN_ASPECT,
        tags = listOf("Fighting"),
        controls = listOf(
            GamepadControlSpec(
                id = "tk-dpad", type = GamepadControlType.DPAD,
                frame = WidgetFrame(0.04f, 0.26f, 0.26f, 0.58f),
                color = 0xFF1A2238, eightWay = true
            ),
            GamepadControlSpec(
                id = "tk-heat", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.04f, 0.05f, 0.15f, 0.14f),
                shape = ControlShape.ROUNDED, label = "HEAT", buttonIndex = 6, color = 0xFFE67E22
            ),
            GamepadControlSpec(
                id = "tk-rage", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.22f, 0.05f, 0.15f, 0.14f),
                shape = ControlShape.ROUNDED, label = "RAGE", buttonIndex = 7, color = 0xFFE74C3C
            ),
            GamepadControlSpec(
                id = "tk-start", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.42f, 0.06f, 0.12f, 0.12f),
                shape = ControlShape.ROUNDED, label = "Start", buttonIndex = 9, color = 0xFF1A2238
            ),
            GamepadControlSpec(
                id = "tk-12", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.62f, 0.05f, 0.15f, 0.14f),
                shape = ControlShape.ROUNDED, label = "1+2", buttonIndex = 4, color = 0xFF24304D
            ),
            GamepadControlSpec(
                id = "tk-34", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.80f, 0.05f, 0.15f, 0.14f),
                shape = ControlShape.ROUNDED, label = "3+4", buttonIndex = 5, color = 0xFF24304D
            ),
            btn("tk-1", 0.60f, 0.30f, 0.105f, "1 LP", 2, FacePalette.X),
            btn("tk-2", 0.76f, 0.24f, 0.105f, "2 RP", 3, FacePalette.Y),
            btn("tk-3", 0.64f, 0.56f, 0.105f, "3 LK", 0, FacePalette.A),
            btn("tk-4", 0.80f, 0.50f, 0.105f, "4 RK", 1, FacePalette.B)
        )
    )

    /** "Fighting Layout": dpad + 6 attack buttons in arcade arrangement. */
    internal fun fightingLayout() = GamepadLayoutSpec(
        name = "Fighting Layout",
        designAspect = GamepadLayoutSpec.TEMPLATE_DESIGN_ASPECT,
        tags = listOf("Fighting"),
        controls = listOf(
            GamepadControlSpec(
                id = "fg-dpad", type = GamepadControlType.DPAD,
                frame = WidgetFrame(0.04f, 0.30f, 0.24f, 0.55f),
                color = 0xFF1A2238, eightWay = true
            ),
            btn("fg-lp", 0.55f, 0.25f, 0.09f, "LP", 2, 0xFF29C5FF),
            btn("fg-mp", 0.68f, 0.20f, 0.09f, "MP", 3, 0xFFF1C40F),
            btn("fg-hp", 0.81f, 0.20f, 0.09f, "HP", 5, 0xFFE67E22),
            btn("fg-lk", 0.55f, 0.60f, 0.09f, "LK", 0, 0xFF2ECC71),
            btn("fg-mk", 0.68f, 0.65f, 0.09f, "MK", 1, 0xFFE74C3C),
            btn("fg-hk", 0.81f, 0.65f, 0.09f, "HK", 7, 0xFFFF2D95)
        )
    )

    /** "Casual Layout": dpad + 2 big action buttons for browser games. */
    internal fun casualLayout() = GamepadLayoutSpec(
        name = "Casual Layout",
        designAspect = GamepadLayoutSpec.TEMPLATE_DESIGN_ASPECT,
        tags = listOf("Casual", "Platformer"),
        controls = listOf(
            GamepadControlSpec(
                id = "cs-dpad", type = GamepadControlType.DPAD,
                frame = WidgetFrame(0.05f, 0.30f, 0.26f, 0.55f),
                color = 0xFF1A2238, eightWay = false
            ),
            btn("cs-a", 0.72f, 0.55f, 0.13f, "JUMP", 0, 0xFF2ECC71),
            btn("cs-b", 0.86f, 0.35f, 0.11f, "FIRE", 1, 0xFFE74C3C),
            btn("cs-x", 0.60f, 0.30f, 0.09f, "X", 2, FacePalette.X)
        )
    )

    /**
     * "Racing Layout": precision analog stick steering + full pedal box
     * (Gas, Brake, Reverse, Handbrake, Nitro) + paddle shifters.
     */
    internal fun racingLayout() = GamepadLayoutSpec(
        name = "Racing Layout",
        designAspect = GamepadLayoutSpec.TEMPLATE_DESIGN_ASPECT,
        tags = listOf("Racing", "Analog"),
        controls = listOf(
            GamepadControlSpec(
                id = "r-steer", type = GamepadControlType.STICK,
                frame = WidgetFrame(0.04f, 0.28f, 0.25f, 0.48f),
                stickSide = StickSide.LEFT, color = 0xFF29C5FF, deadZone = 5
            ),
            GamepadControlSpec(
                id = "r-gas", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.83f, 0.46f, 0.14f, 0.46f),
                shape = ControlShape.ROUNDED, label = "GAS", buttonIndex = 0, color = 0xFF2ECC71
            ),
            GamepadControlSpec(
                id = "r-brake", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.66f, 0.52f, 0.14f, 0.40f),
                shape = ControlShape.ROUNDED, label = "BRK", buttonIndex = 1, color = 0xFFE74C3C
            ),
            GamepadControlSpec(
                id = "r-rev", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.49f, 0.62f, 0.14f, 0.30f),
                shape = ControlShape.ROUNDED, label = "REV", buttonIndex = 3, color = 0xFFF5A623
            ),
            GamepadControlSpec(
                id = "r-hbrk", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.49f, 0.26f, 0.14f, 0.24f),
                shape = ControlShape.ROUNDED, label = "H-BRK", buttonIndex = 6, color = 0xFFE67E22
            ),
            GamepadControlSpec(
                id = "r-nitro", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.67f, 0.24f, 0.12f, 0.22f),
                label = "N2O", buttonIndex = 2, color = 0xFFF1C40F
            ),
            GamepadControlSpec(
                id = "r-shift-up", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.83f, 0.04f, 0.14f, 0.14f),
                shape = ControlShape.ROUNDED, label = "▲", buttonIndex = 5, color = 0xFF1A2238
            ),
            GamepadControlSpec(
                id = "r-shift-dn", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.03f, 0.04f, 0.14f, 0.14f),
                shape = ControlShape.ROUNDED, label = "▼", buttonIndex = 4, color = 0xFF1A2238
            )
        )
    )

    /**
     * "Racing (Buttons)": tactile Left / Right steering buttons (◀ / ▶) +
     * Gas, Brake, Reverse, Handbrake & paddle shifters — built for players who
     * prefer crisp tap-steering over a virtual analog stick.
     */
    internal fun racingButtonsLayout() = GamepadLayoutSpec(
        name = "Racing (Buttons)",
        designAspect = GamepadLayoutSpec.TEMPLATE_DESIGN_ASPECT,
        tags = listOf("Racing", "Buttons"),
        controls = listOf(
            GamepadControlSpec(
                id = "rb-left", type = GamepadControlType.ARROW,
                frame = WidgetFrame(0.03f, 0.42f, 0.17f, 0.42f),
                shape = ControlShape.ROUNDED, label = "◀", color = 0xFF2F6BFF,
                arrowDirection = ArrowDirection.LEFT, arrowStyle = ArrowStyle.ROUNDED
            ),
            GamepadControlSpec(
                id = "rb-right", type = GamepadControlType.ARROW,
                frame = WidgetFrame(0.23f, 0.42f, 0.17f, 0.42f),
                shape = ControlShape.ROUNDED, label = "▶", color = 0xFF2F6BFF,
                arrowDirection = ArrowDirection.RIGHT, arrowStyle = ArrowStyle.ROUNDED
            ),
            GamepadControlSpec(
                id = "rb-gas", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.83f, 0.46f, 0.14f, 0.46f),
                shape = ControlShape.ROUNDED, label = "GAS", buttonIndex = 0, color = 0xFF2ECC71
            ),
            GamepadControlSpec(
                id = "rb-brake", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.66f, 0.52f, 0.14f, 0.40f),
                shape = ControlShape.ROUNDED, label = "BRK", buttonIndex = 1, color = 0xFFE74C3C
            ),
            GamepadControlSpec(
                id = "rb-rev", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.49f, 0.62f, 0.14f, 0.30f),
                shape = ControlShape.ROUNDED, label = "REV", buttonIndex = 3, color = 0xFFF5A623
            ),
            GamepadControlSpec(
                id = "rb-hbrk", type = GamepadControlType.BUTTON,
                frame = WidgetFrame(0.66f, 0.24f, 0.14f, 0.22f),
                shape = ControlShape.ROUNDED, label = "H-BRK", buttonIndex = 6, color = 0xFFE67E22
            ),
            GamepadControlSpec(
                id = "rb-shift-up", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.83f, 0.04f, 0.14f, 0.14f),
                shape = ControlShape.ROUNDED, label = "▲", buttonIndex = 5, color = 0xFF1A2238
            ),
            GamepadControlSpec(
                id = "rb-shift-dn", type = GamepadControlType.TRIGGER,
                frame = WidgetFrame(0.03f, 0.04f, 0.14f, 0.14f),
                shape = ControlShape.ROUNDED, label = "▼", buttonIndex = 4, color = 0xFF1A2238
            )
        )
    )
}
