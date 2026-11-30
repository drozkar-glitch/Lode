package cz.mares.lode

import kotlinx.serialization.Serializable
import kotlin.math.abs

const val GRID_SIZE = 10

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
        val result = mutableListOf<Coord>()
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val c = Coord(x + dx, y + dy)
                if (c.inBounds()) result.add(c)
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

    private fun baseOffsets(): List<Coord> = when (this) {
        CRUISER_T -> listOf(Coord(0, 0), Coord(1, 0), Coord(2, 0), Coord(1, 1))
        DESTROYER_3 -> listOf(Coord(0, 0), Coord(1, 0), Coord(2, 0))
        FRIGATE_2 -> listOf(Coord(0, 0), Coord(1, 0))
        SUBMARINE_1 -> listOf(Coord(0, 0))
    }

    fun offsetsForRotation(rotation: Int): List<Coord> {
        val steps = ((rotation % 4) + 4) % 4
        var pts = baseOffsets()
        repeat(steps) {
            pts = pts.map { c -> Coord(-c.y, c.x) }
        }
        val minX = pts.minOf { it.x }
        val minY = pts.minOf { it.y }
        return pts
            .map { Coord(it.x - minX, it.y - minY) }
            .sortedWith(compareBy<Coord> { it.y }.thenBy { it.x })
    }

    fun spanWidth(rotation: Int): Int =
        (offsetsForRotation(rotation).maxOfOrNull { it.x } ?: 0) + 1

    fun spanHeight(rotation: Int): Int =
        (offsetsForRotation(rotation).maxOfOrNull { it.y } ?: 0) + 1
}

data class FleetTemplateItem(
    val id: String,
    val kind: ShipKind
)

fun defaultFleetTemplates(): List<FleetTemplateItem> = listOf(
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

@Serializable
data class PlacedShip(
    val id: String,
    val kind: ShipKind,
    val anchorX: Int,
    val anchorY: Int,
    val rotation: Int = 0
) {
    fun cells(): List<Coord> = kind.offsetsForRotation(rotation).map { offset ->
        Coord(anchorX + offset.x, anchorY + offset.y)
    }

    fun isInBounds(): Boolean = cells().all { it.inBounds() }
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
