package cz.mares.lode

import kotlin.random.Random

object BattleshipEngine {

    fun emptyMarks(): List<CellMark> = List(GRID_SIZE * GRID_SIZE) { CellMark.EMPTY }

    fun markAt(marks: List<CellMark>, x: Int, y: Int): CellMark {
        if (x !in 0 until GRID_SIZE || y !in 0 until GRID_SIZE) return CellMark.EMPTY
        return marks.getOrElse(y * GRID_SIZE + x) { CellMark.EMPTY }
    }

    fun canPlaceShip(
        candidate: PlacedShip,
        existingShips: List<PlacedShip>
    ): Boolean {
        val candidateCells = candidate.cells()
        if (candidateCells.any { !it.inBounds() }) return false
        val others = existingShips.filter { it.id != candidate.id }
        for (other in others) {
            val otherCells = other.cells()
            for (c1 in candidateCells) {
                for (c2 in otherCells) {
                    if (c1.touchesOrEquals(c2)) return false
                }
            }
        }
        return true
    }

    fun findConflictingShipIds(ships: List<PlacedShip>): Set<String> {
        val bad = mutableSetOf<String>()
        for (i in ships.indices) {
            val s1 = ships[i]
            val c1 = s1.cells()
            if (c1.any { !it.inBounds() }) {
                bad.add(s1.id)
            }
            for (j in i + 1 until ships.size) {
                val s2 = ships[j]
                val c2 = s2.cells()
                var touches = false
                for (a in c1) {
                    for (b in c2) {
                        if (a.touchesOrEquals(b)) {
                            touches = true
                            break
                        }
                    }
                    if (touches) break
                }
                if (touches) {
                    bad.add(s1.id)
                    bad.add(s2.id)
                }
            }
        }
        return bad
    }

    fun isCompleteValidFleet(ships: List<PlacedShip>): Boolean {
        val templates = defaultFleetTemplates()
        if (ships.size != templates.size) return false
        val placedIds = ships.map { it.id }.toSet()
        if (placedIds != templates.map { it.id }.toSet()) return false
        for (t in templates) {
            val ship = ships.firstOrNull { it.id == t.id } ?: return false
            if (ship.kind != t.kind || !ship.isInBounds()) return false
        }
        return findConflictingShipIds(ships).isEmpty()
    }

    fun generateRandomFleet(random: Random = Random.Default): List<PlacedShip> {
        val templates = defaultFleetTemplates().sortedByDescending { it.kind.cellCount }
        repeat(200) {
            val placed = mutableListOf<PlacedShip>()
            var allPlaced = true
            for (item in templates) {
                val candidates = mutableListOf<PlacedShip>()
                val rots = if (item.kind.rotatable) listOf(0, 1, 2, 3) else listOf(0)
                for (rot in rots) {
                    val maxX = GRID_SIZE - item.kind.spanWidth(rot)
                    val maxY = GRID_SIZE - item.kind.spanHeight(rot)
                    for (y in 0..maxY) {
                        for (x in 0..maxX) {
                            val ship = PlacedShip(item.id, item.kind, x, y, rot)
                            if (canPlaceShip(ship, placed)) {
                                candidates.add(ship)
                            }
                        }
                    }
                }
                if (candidates.isEmpty()) {
                    allPlaced = false
                    break
                }
                placed.add(candidates[random.nextInt(candidates.size)])
            }
            if (allPlaced && isCompleteValidFleet(placed)) {
                return placed
            }
        }
        return emptyList()
    }

    fun fireShot(
        targetFleet: List<PlacedShip>,
        currentMarks: List<CellMark>,
        x: Int,
        y: Int
    ): ShotResult {
        if (x !in 0 until GRID_SIZE || y !in 0 until GRID_SIZE) {
            return ShotResult(ShotOutcome.ALREADY_SHOT, currentMarks)
        }
        val idx = y * GRID_SIZE + x
        val existing = currentMarks.getOrElse(idx) { CellMark.EMPTY }
        if (existing != CellMark.EMPTY) {
            return ShotResult(ShotOutcome.ALREADY_SHOT, currentMarks)
        }

        val next = currentMarks.toMutableList()
        val hitCoord = Coord(x, y)
        val hitShip = targetFleet.firstOrNull { ship -> ship.cells().contains(hitCoord) }

        if (hitShip == null) {
            next[idx] = CellMark.MISS
            return ShotResult(ShotOutcome.MISS, next, null)
        }

        next[idx] = CellMark.HIT
        val shipCells = hitShip.cells()
        val isNowSunk = shipCells.all { c ->
            val m = next[c.y * GRID_SIZE + c.x]
            m == CellMark.HIT || m == CellMark.SUNK
        }

        if (!isNowSunk) {
            return ShotResult(ShotOutcome.HIT, next, null)
        }

        for (c in shipCells) {
            next[c.y * GRID_SIZE + c.x] = CellMark.SUNK
        }
        for (c in shipCells) {
            for (n in c.neighbors8()) {
                val nIdx = n.y * GRID_SIZE + n.x
                if (next[nIdx] == CellMark.EMPTY) {
                    next[nIdx] = CellMark.HALO
                }
            }
        }

        val allFleetSunk = targetFleet.all { ship ->
            ship.cells().all { c -> next[c.y * GRID_SIZE + c.x] == CellMark.SUNK }
        }

        val outcome = if (allFleetSunk) ShotOutcome.WIN else ShotOutcome.SUNK
        return ShotResult(outcome, next, hitShip)
    }

    fun isShipSunk(ship: PlacedShip, marks: List<CellMark>): Boolean =
        ship.cells().all { c -> markAt(marks, c.x, c.y) == CellMark.SUNK }

    fun chooseBotShot(
        difficulty: BotDifficulty,
        marksOnPlayer: List<CellMark>,
        playerFleetForCountOnly: List<PlacedShip>,
        random: Random = Random.Default
    ): Coord {
        val emptyCells = mutableListOf<Coord>()
        val activeHits = mutableListOf<Coord>()
        for (y in 0 until GRID_SIZE) {
            for (x in 0 until GRID_SIZE) {
                when (markAt(marksOnPlayer, x, y)) {
                    CellMark.EMPTY -> emptyCells.add(Coord(x, y))
                    CellMark.HIT -> activeHits.add(Coord(x, y))
                    else -> Unit
                }
            }
        }
        if (emptyCells.isEmpty()) return Coord(0, 0)

        return when (difficulty) {
            BotDifficulty.NOVACEK -> emptyCells[random.nextInt(emptyCells.size)]
            BotDifficulty.LOVEC -> chooseHunterShot(marksOnPlayer, emptyCells, activeHits, random)
            BotDifficulty.ADMIRAL -> chooseAdmiralShot(
                marksOnPlayer = marksOnPlayer,
                emptyCells = emptyCells,
                activeHits = activeHits,
                remainingKinds = remainingUnsunkKinds(playerFleetForCountOnly, marksOnPlayer),
                random = random
            )
        }
    }

    private fun remainingUnsunkKinds(
        fleet: List<PlacedShip>,
        marks: List<CellMark>
    ): List<ShipKind> {
        if (fleet.isEmpty()) {
            return defaultFleetTemplates().map { it.kind }
        }
        return fleet.filter { !isShipSunk(it, marks) }.map { it.kind }
    }

    private fun chooseHunterShot(
        marks: List<CellMark>,
        emptyCells: List<Coord>,
        activeHits: List<Coord>,
        random: Random
    ): Coord {
        if (activeHits.isEmpty()) {
            return emptyCells[random.nextInt(emptyCells.size)]
        }

        val allNeighborTargets = activeHits
            .flatMap { it.neighbors4() }
            .distinct()
            .filter { markAt(marks, it.x, it.y) == CellMark.EMPTY }

        if (activeHits.size >= 2) {
            val sameRow = activeHits.all { it.y == activeHits.first().y }
            val sameCol = activeHits.all { it.x == activeHits.first().x }
            val linePriority = mutableListOf<Coord>()

            if (sameRow) {
                val y = activeHits.first().y
                val minX = activeHits.minOf { it.x }
                val maxX = activeHits.maxOf { it.x }
                listOf(Coord(minX - 1, y), Coord(maxX + 1, y)).forEach { c ->
                    if (c.inBounds() && markAt(marks, c.x, c.y) == CellMark.EMPTY) {
                        linePriority.add(c)
                    }
                }
                if (activeHits.size == 3 && maxX - minX == 2) {
                    val midX = minX + 1
                    listOf(Coord(midX, y - 1), Coord(midX, y + 1)).forEach { c ->
                        if (c.inBounds() && markAt(marks, c.x, c.y) == CellMark.EMPTY) {
                            linePriority.add(c)
                        }
                    }
                }
            } else if (sameCol) {
                val x = activeHits.first().x
                val minY = activeHits.minOf { it.y }
                val maxY = activeHits.maxOf { it.y }
                listOf(Coord(x, minY - 1), Coord(x, maxY + 1)).forEach { c ->
                    if (c.inBounds() && markAt(marks, c.x, c.y) == CellMark.EMPTY) {
                        linePriority.add(c)
                    }
                }
                if (activeHits.size == 3 && maxY - minY == 2) {
                    val midY = minY + 1
                    listOf(Coord(x - 1, midY), Coord(x + 1, midY)).forEach { c ->
                        if (c.inBounds() && markAt(marks, c.x, c.y) == CellMark.EMPTY) {
                            linePriority.add(c)
                        }
                    }
                }
            }

            if (linePriority.isNotEmpty()) {
                return linePriority[random.nextInt(linePriority.size)]
            }
        }

        if (allNeighborTargets.isNotEmpty()) {
            return allNeighborTargets[random.nextInt(allNeighborTargets.size)]
        }
        return emptyCells[random.nextInt(emptyCells.size)]
    }

    private fun chooseAdmiralShot(
        marks: List<CellMark>,
        emptyCells: List<Coord>,
        activeHits: List<Coord>,
        remainingKinds: List<ShipKind>,
        random: Random
    ): Coord {
        val weights = IntArray(GRID_SIZE * GRID_SIZE)
        val activeHitSet = activeHits.toSet()

        for (kind in remainingKinds) {
            val distinctRotations = if (kind.rotatable) {
                when (kind) {
                    ShipKind.CRUISER_T -> listOf(0, 1, 2, 3)
                    ShipKind.DESTROYER_3, ShipKind.FRIGATE_2 -> listOf(0, 1)
                    ShipKind.SUBMARINE_1 -> listOf(0)
                }
            } else {
                listOf(0)
            }

            for (rot in distinctRotations) {
                val maxX = GRID_SIZE - kind.spanWidth(rot)
                val maxY = GRID_SIZE - kind.spanHeight(rot)
                for (ay in 0..maxY) {
                    for (ax in 0..maxX) {
                        val cells = PlacedShip("sim", kind, ax, ay, rot).cells()
                        var valid = true
                        var coveredHits = 0
                        for (c in cells) {
                            when (markAt(marks, c.x, c.y)) {
                                CellMark.MISS, CellMark.SUNK, CellMark.HALO -> {
                                    valid = false
                                    break
                                }
                                CellMark.HIT -> coveredHits++
                                CellMark.EMPTY -> Unit
                            }
                        }
                        if (!valid) continue

                        if (activeHitSet.isNotEmpty()) {
                            if (coveredHits == 0) continue
                            val cellSet = cells.toSet()
                            val illegalTouchWithOtherHit = activeHitSet.any { h ->
                                h !in cellSet && cells.any { c -> c.touchesOrEquals(h) }
                            }
                            if (illegalTouchWithOtherHit) continue
                            val bonus = coveredHits * coveredHits * 150
                            for (c in cells) {
                                if (markAt(marks, c.x, c.y) == CellMark.EMPTY) {
                                    weights[c.y * GRID_SIZE + c.x] += bonus
                                }
                            }
                        } else {
                            for (c in cells) {
                                if (markAt(marks, c.x, c.y) == CellMark.EMPTY) {
                                    val parityBonus = if ((c.x + c.y) % 2 == 0 && kind.cellCount >= 2) 2 else 0
                                    weights[c.y * GRID_SIZE + c.x] += 10 + parityBonus
                                }
                            }
                        }
                    }
                }
            }
        }

        val maxWeight = emptyCells.maxOf { weights[it.y * GRID_SIZE + it.x] }
        if (maxWeight <= 0) {
            return chooseHunterShot(marks, emptyCells, activeHits, random)
        }
        val best = emptyCells.filter { weights[it.y * GRID_SIZE + it.x] == maxWeight }
        return best[random.nextInt(best.size)]
    }

    fun encodeMarks(marks: List<CellMark>): String =
        buildString(GRID_SIZE * GRID_SIZE) {
            for (i in 0 until GRID_SIZE * GRID_SIZE) {
                append(marks.getOrElse(i) { CellMark.EMPTY }.charCode)
            }
        }

    fun decodeMarks(encoded: String): List<CellMark> =
        List(GRID_SIZE * GRID_SIZE) { idx ->
            if (idx < encoded.length) CellMark.fromChar(encoded[idx]) else CellMark.EMPTY
        }

    fun encodeFleet(ships: List<PlacedShip>): String =
        ships.joinToString(";") { "${it.id},${it.kind.name},${it.anchorX},${it.anchorY},${it.rotation}" }

    fun decodeFleet(encoded: String): List<PlacedShip> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split(";").mapNotNull { part ->
            val tokens = part.split(",")
            if (tokens.size != 5) return@mapNotNull null
            val kind = ShipKind.entries.firstOrNull { it.name == tokens[1] } ?: return@mapNotNull null
            val ax = tokens[2].toIntOrNull() ?: return@mapNotNull null
            val ay = tokens[3].toIntOrNull() ?: return@mapNotNull null
            val rot = tokens[4].toIntOrNull() ?: 0
            PlacedShip(tokens[0], kind, ax, ay, rot)
        }
    }
}
