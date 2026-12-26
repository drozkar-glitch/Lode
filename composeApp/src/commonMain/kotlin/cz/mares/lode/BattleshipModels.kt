package cz.mares.lode

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlin.math.abs

const val GRID_SIZE = 10

enum class ThemeMode(val key: String, val badge: String, val label: String) {
    AUTO("auto", "🌗 Auto", "Podle systému"),
    LIGHT("light", "☀️ Den", "Světlý sešit"),
    DARK("dark", "🌙 Noc", "Noční radar");

    fun next(): ThemeMode = when (this) {
        AUTO -> LIGHT
        LIGHT -> DARK
        DARK -> AUTO
    }

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

@Serializable
data class LocalCategoryStats(
    val wins: Int = 0,
    val losses: Int = 0,
    val bestShots: Int = 999
)

@Serializable
data class Coord(val x: Int, val y: Int) {
    fun inBounds(): Boolean = x in 0 until GRID_SIZE && y in 0 until GRID_SIZE

    fun neighbors4(): List<Coord> = listOf(
        Coord(x, y - 1),
        Coord(x + 1, y),
        Coord(x, y + 1),
        Coord(x - 1, y)
    ).filter { it.inBounds() }

    fun neighbors8(): List<Coord> {
        val result = ArrayList<Coord>(8)
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx
                val ny = y + dy
                if (nx in 0 until GRID_SIZE && ny in 0 until GRID_SIZE) {
                    result.add(Coord(nx, ny))
                }
            }
        }
        return result
    }

    fun touchesOrEquals(other: Coord): Boolean =
        abs(x - other.x) <= 1 && abs(y - other.y) <= 1

    fun label(): String {
        val col = ('A'.code + x.coerceIn(0, 9)).toChar()
        return "$col${y + 1}"
    }
}

@Serializable
enum class ShipKind(
    val code: String,
    val title: String,
    val cellCount: Int,
    val rotatable: Boolean
) {
    CRUISER_T("T4", "Křižník T (4)", 4, true),
    DESTROYER_3("L3", "Křižník (3)", 3, true),
    FRIGATE_2("L2", "Torpédoborec (2)", 2, true),
    SUBMARINE_1("S1", "Ponorka (1)", 1, false);

    private val cachedOffsets: Array<List<Coord>>
    private val cachedWidths: IntArray
    private val cachedHeights: IntArray

    init {
        val base = when (name) {
            "CRUISER_T" -> listOf(Coord(0, 0), Coord(1, 0), Coord(2, 0), Coord(1, 1))
            "DESTROYER_3" -> listOf(Coord(0, 0), Coord(1, 0), Coord(2, 0))
            "FRIGATE_2" -> listOf(Coord(0, 0), Coord(1, 0))
            else -> listOf(Coord(0, 0))
        }
        cachedOffsets = Array(4) { rot ->
            var pts = base
            repeat(rot) {
                pts = pts.map { c -> Coord(-c.y, c.x) }
            }
            val minX = pts.minOf { it.x }
            val minY = pts.minOf { it.y }
            pts.map { Coord(it.x - minX, it.y - minY) }
                .sortedWith(compareBy<Coord> { it.y }.thenBy { it.x })
        }
        cachedWidths = IntArray(4) { rot ->
            (cachedOffsets[rot].maxOfOrNull { it.x } ?: 0) + 1
        }
        cachedHeights = IntArray(4) { rot ->
            (cachedOffsets[rot].maxOfOrNull { it.y } ?: 0) + 1
        }
    }

    fun offsetsForRotation(rotation: Int): List<Coord> {
        val steps = ((rotation % 4) + 4) % 4
        return cachedOffsets[steps]
    }

    fun spanWidth(rotation: Int): Int {
        val steps = ((rotation % 4) + 4) % 4
        return cachedWidths[steps]
    }

    fun spanHeight(rotation: Int): Int {
        val steps = ((rotation % 4) + 4) % 4
        return cachedHeights[steps]
    }
}

data class FleetTemplateItem(
    val id: String,
    val kind: ShipKind
)

private val DEFAULT_FLEET_TEMPLATES: List<FleetTemplateItem> = listOf(
    FleetTemplateItem("t1", ShipKind.CRUISER_T),
    FleetTemplateItem("d1", ShipKind.DESTROYER_3),
    FleetTemplateItem("d2", ShipKind.DESTROYER_3),
    FleetTemplateItem("f1", ShipKind.FRIGATE_2),
    FleetTemplateItem("f2", ShipKind.FRIGATE_2),
    FleetTemplateItem("f3", ShipKind.FRIGATE_2),
    FleetTemplateItem("s1", ShipKind.SUBMARINE_1),
    FleetTemplateItem("s2", ShipKind.SUBMARINE_1),
    FleetTemplateItem("s3", ShipKind.SUBMARINE_1),
    FleetTemplateItem("s4", ShipKind.SUBMARINE_1)
)

fun defaultFleetTemplates(): List<FleetTemplateItem> = DEFAULT_FLEET_TEMPLATES

@Serializable
data class PlacedShip(
    val id: String,
    val kind: ShipKind,
    val anchorX: Int,
    val anchorY: Int,
    val rotation: Int = 0
) {
    @Transient
    private val cachedCells: List<Coord> = kind.offsetsForRotation(rotation).map { offset ->
        Coord(anchorX + offset.x, anchorY + offset.y)
    }

    fun cells(): List<Coord> = cachedCells

    fun isInBounds(): Boolean = cachedCells.all { it.inBounds() }
}

@Serializable
enum class CellMark(val charCode: Char) {
    EMPTY('.'),
    MISS('o'),
    HIT('x'),
    SUNK('#'),
    HALO('~');

    companion object {
        fun fromChar(c: Char): CellMark = entries.firstOrNull { it.charCode == c } ?: EMPTY
    }
}

@Serializable
enum class BotDifficulty(
    val key: String,
    val title: String,
    val subtitle: String
) {
    NOVACEK("novacek", "Nováček", "Náhodné hledání s občasným dohledáním zásahu"),
    LOVEC("lovec", "Lovec", "Šachovnicový lov a přesné dorážení tvaru T"),
    ADMIRAL("admiral", "Admirál", "Taktická flotila, pravděpodobnostní mapa a kraje")
}

enum class ShotOutcome {
    ALREADY_SHOT,
    MISS,
    HIT,
    SUNK,
    WIN
}

data class ShotResult(
    val outcome: ShotOutcome,
    val updatedMarks: List<CellMark>,
    val sunkShip: PlacedShip? = null
)
