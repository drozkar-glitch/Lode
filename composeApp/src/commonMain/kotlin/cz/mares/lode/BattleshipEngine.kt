package cz.mares.lode

import kotlin.math.abs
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

    fun generateBotFleet(
        difficulty: BotDifficulty,
        random: Random = Random.Default
    ): List<PlacedShip> {
        return when (difficulty) {
            BotDifficulty.NOVACEK -> generateRandomFleet(random)
            BotDifficulty.LOVEC -> {
                val candidates = mutableListOf<Pair<List<PlacedShip>, Int>>()
                repeat(12) {
                    val f = generateRandomFleet(random)
                    if (f.isNotEmpty()) {
                        candidates.add(f to scoreFleetForBot(f, admiralLevel = false))
                    }
                }
                if (candidates.isEmpty()) {
                    generateRandomFleet(random)
                } else {
                    val top = candidates.sortedByDescending { it.second }.take(4)
                    top[random.nextInt(top.size)].first
                }
            }
            BotDifficulty.ADMIRAL -> {
                val candidates = mutableListOf<Pair<List<PlacedShip>, Int>>()
                repeat(36) {
                    val f = generateRandomFleet(random)
                    if (f.isNotEmpty()) {
                        candidates.add(f to scoreFleetForBot(f, admiralLevel = true))
                    }
                }
                if (candidates.isEmpty()) {
                    generateRandomFleet(random)
                } else {
                    val top = candidates.sortedByDescending { it.second }.take(4)
                    top[random.nextInt(top.size)].first
                }
            }
        }
    }

    private fun scoreFleetForBot(fleet: List<PlacedShip>, admiralLevel: Boolean): Int {
        var score = 0
        val multiShips = fleet.filter { it.kind.cellCount >= 2 }
        val subs = fleet.filter { it.kind == ShipKind.SUBMARINE_1 }

        // Rozptyl jednomistnych ponorek po ruznych castech papiru
        if (subs.size >= 2) {
            var minSubDist = 99
            var sumSubDist = 0
            for (i in subs.indices) {
                val c1 = subs[i].cells().first()
                for (j in i + 1 until subs.size) {
                    val c2 = subs[j].cells().first()
                    val dist = abs(c1.x - c2.x) + abs(c1.y - c2.y)
                    if (dist < minSubDist) minSubDist = dist
                    sumSubDist += dist
                }
            }
            score += minSubDist * 10 + sumSubDist * 2
        }

        // Rovnovaha vodorovnych a svislych lodi
        val lineShips = fleet.filter {
            it.kind == ShipKind.DESTROYER_3 || it.kind == ShipKind.FRIGATE_2
        }
        val horizCount = lineShips.count { it.rotation % 2 == 0 }
        val vertCount = lineShips.size - horizCount
        if (horizCount >= 2 && vertCount >= 2) {
            score += 25
        }

        if (admiralLevel) {
            // Vyuziti sten papiru (potopena lod u kraje odhali mene okolnich poli)
            val borderMultiCount = multiShips.count { ship ->
                ship.cells().any { c ->
                    c.x == 0 || c.x == GRID_SIZE - 1 || c.y == 0 || c.y == GRID_SIZE - 1
                }
            }
            score += when (borderMultiCount) {
                3 -> 55
                2, 4 -> 42
                1 -> 15
                0 -> -30
                else -> -20
            }

            // Ochrana 4mistneho krizniku T pred prvnimi ranami do uplneho stredu
            val cruiserT = fleet.firstOrNull { it.kind == ShipKind.CRUISER_T }
            if (cruiserT != null) {
                val centerCells = cruiserT.cells().count { it.x in 3..6 && it.y in 3..6 }
                if (centerCells <= 1) score += 38 else if (centerCells >= 3) score -= 24
            }

            // Odstup ponorek od velkych lodi (mimo tesnou hranici vysrafovani)
            val multiCells = multiShips.flatMap { it.cells() }
            for (sub in subs) {
                val sc = sub.cells().first()
                val nearestMulti = multiCells.minOfOrNull { mc ->
                    abs(sc.x - mc.x) + abs(sc.y - mc.y)
                } ?: 5
                if (nearestMulti >= 3) score += 9
            }
        }

        return score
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

        val remainingKinds = remainingUnsunkKinds(playerFleetForCountOnly, marksOnPlayer)

        return when (difficulty) {
            BotDifficulty.NOVACEK -> chooseNovacekShot(marksOnPlayer, emptyCells, activeHits, random)
            BotDifficulty.LOVEC -> chooseHunterShot(marksOnPlayer, emptyCells, activeHits, remainingKinds, random)
            BotDifficulty.ADMIRAL -> chooseAdmiralShot(marksOnPlayer, emptyCells, activeHits, remainingKinds, random)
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

    private fun chooseNovacekShot(
        marks: List<CellMark>,
        emptyCells: List<Coord>,
        activeHits: List<Coord>,
        random: Random
    ): Coord {
        if (activeHits.isNotEmpty() && random.nextInt(100) < 65) {
            val neighbors = activeHits
                .flatMap { it.neighbors4() }
                .distinct()
                .filter { markAt(marks, it.x, it.y) == CellMark.EMPTY }
            if (neighbors.isNotEmpty()) {
                return neighbors[random.nextInt(neighbors.size)]
            }
        }
        return emptyCells[random.nextInt(emptyCells.size)]
    }

    private fun primaryHitCluster(activeHits: List<Coord>): List<Coord> {
        if (activeHits.size <= 1) return activeHits
        val visited = BooleanArray(activeHits.size)
        var bestCluster = emptyList<Coord>()
        for (i in activeHits.indices) {
            if (visited[i]) continue
            val comp = mutableListOf<Coord>()
            val queue = ArrayDeque<Int>()
            visited[i] = true
            queue.addLast(i)
            while (queue.isNotEmpty()) {
                val curIdx = queue.removeFirst()
                val cur = activeHits[curIdx]
                comp.add(cur)
                for (j in activeHits.indices) {
                    if (!visited[j] && cur.touchesOrEquals(activeHits[j])) {
                        visited[j] = true
                        queue.addLast(j)
                    }
                }
            }
            if (comp.size > bestCluster.size) {
                bestCluster = comp
            }
        }
        return bestCluster
    }

    private fun distinctRotationsForKind(kind: ShipKind): List<Int> = when (kind) {
        ShipKind.CRUISER_T -> listOf(0, 1, 2, 3)
        ShipKind.DESTROYER_3, ShipKind.FRIGATE_2 -> listOf(0, 1)
        ShipKind.SUBMARINE_1 -> listOf(0)
    }

    private fun scoreTargetFinishCells(
        marks: List<CellMark>,
        activeHits: List<Coord>,
        remainingKinds: List<ShipKind>
    ): LongArray {
        val scores = LongArray(GRID_SIZE * GRID_SIZE)
        val cluster = primaryHitCluster(activeHits)
        if (cluster.isEmpty()) return scores

        val allHitsSet = activeHits.toSet()
        val adjacentTargetSet = cluster
            .flatMap { it.neighbors4() }
            .filter { markAt(marks, it.x, it.y) == CellMark.EMPTY }
            .toSet()
        if (adjacentTargetSet.isEmpty()) return scores

        for (kind in ShipKind.entries) {
            if (kind.cellCount < 2) continue
            val count = remainingKinds.count { it == kind }
            if (count <= 0) continue

            for (rot in distinctRotationsForKind(kind)) {
                val maxX = GRID_SIZE - kind.spanWidth(rot)
                val maxY = GRID_SIZE - kind.spanHeight(rot)
                for (ay in 0..maxY) {
                    for (ax in 0..maxX) {
                        val cells = PlacedShip("tgt", kind, ax, ay, rot).cells()
                        if (cells.any { c ->
                                val m = markAt(marks, c.x, c.y)
                                m == CellMark.MISS || m == CellMark.SUNK || m == CellMark.HALO
                            }
                        ) {
                            continue
                        }
                        val cellSet = cells.toSet()
                        if (!cluster.all { it in cellSet }) continue

                        val touchesOtherHit = allHitsSet.any { h ->
                            h !in cellSet && cells.any { c -> c.touchesOrEquals(h) }
                        }
                        if (touchesOtherHit) continue

                        val weight = count.toLong() * 100L
                        for (c in cells) {
                            if (c in adjacentTargetSet) {
                                scores[c.y * GRID_SIZE + c.x] += weight
                            }
                        }
                    }
                }
            }
        }
        return scores
    }

    private fun detectLockedParity(marks: List<CellMark>): Int? {
        var evenMiss = 0
        var oddMiss = 0
        for (y in 0 until GRID_SIZE) {
            for (x in 0 until GRID_SIZE) {
                if (markAt(marks, x, y) == CellMark.MISS) {
                    if ((x + y) % 2 == 0) evenMiss++ else oddMiss++
                }
            }
        }
        return when {
            evenMiss > oddMiss -> 0
            oddMiss > evenMiss -> 1
            else -> null
        }
    }

    private fun chooseHunterShot(
        marks: List<CellMark>,
        emptyCells: List<Coord>,
        activeHits: List<Coord>,
        remainingKinds: List<ShipKind>,
        random: Random
    ): Coord {
        if (activeHits.isNotEmpty()) {
            val finishScores = scoreTargetFinishCells(marks, activeHits, remainingKinds)
            val maxFinish = emptyCells.maxOf { finishScores[it.y * GRID_SIZE + it.x] }
            if (maxFinish > 0L) {
                val best = emptyCells.filter { finishScores[it.y * GRID_SIZE + it.x] == maxFinish }
                return best[random.nextInt(best.size)]
            }
            val fallbackNeighbors = activeHits
                .flatMap { it.neighbors4() }
                .distinct()
                .filter { markAt(marks, it.x, it.y) == CellMark.EMPTY }
            if (fallbackNeighbors.isNotEmpty()) {
                return fallbackNeighbors[random.nextInt(fallbackNeighbors.size)]
            }
        }

        val hasMultiShips = remainingKinds.any { it.cellCount >= 2 }
        if (hasMultiShips) {
            val parity = detectLockedParity(marks) ?: random.nextInt(2)
            val parityPool = emptyCells.filter { (it.x + it.y) % 2 == parity }
            val pool = parityPool.ifEmpty { emptyCells }
            val scores = pool.associateWith { c ->
                val openN4 = c.neighbors4().count { markAt(marks, it.x, it.y) == CellMark.EMPTY }
                10 + openN4 * 6
            }
            val maxS = scores.values.maxOrNull() ?: 10
            val threshold = (maxS * 85) / 100
            val candidates = pool.filter { (scores[it] ?: 0) >= threshold }
            return candidates[random.nextInt(candidates.size)]
        }

        val subScores = emptyCells.associateWith { c ->
            10 + c.neighbors8().count { markAt(marks, it.x, it.y) == CellMark.EMPTY } * 4
        }
        val maxSub = subScores.values.maxOrNull() ?: 10
        val bestSubs = emptyCells.filter { (subScores[it] ?: 0) >= (maxSub * 85) / 100 }
        return bestSubs[random.nextInt(bestSubs.size)]
    }

    private fun chooseAdmiralShot(
        marks: List<CellMark>,
        emptyCells: List<Coord>,
        activeHits: List<Coord>,
        remainingKinds: List<ShipKind>,
        random: Random
    ): Coord {
        // 1. Rezim dorazeni zasazene lodi (vcetne vsech rotaci T-krizniku)
        if (activeHits.isNotEmpty()) {
            val finishScores = scoreTargetFinishCells(marks, activeHits, remainingKinds)
            val maxFinish = emptyCells.maxOf { finishScores[it.y * GRID_SIZE + it.x] }
            if (maxFinish > 0L) {
                val topFinish = emptyCells.filter { finishScores[it.y * GRID_SIZE + it.x] == maxFinish }
                val best = topFinish.maxByOrNull { c ->
                    c.neighbors4().count { markAt(marks, it.x, it.y) == CellMark.EMPTY } * 10 + random.nextInt(5)
                }
                if (best != null) return best
            }
            val fallbackNeighbors = activeHits
                .flatMap { it.neighbors4() }
                .distinct()
                .filter { markAt(marks, it.x, it.y) == CellMark.EMPTY }
            if (fallbackNeighbors.isNotEmpty()) {
                return fallbackNeighbors[random.nextInt(fallbackNeighbors.size)]
            }
        }

        val hasMultiShips = remainingKinds.any { it.cellCount >= 2 }

        // 2. Koncovka jednomistnych ponorek (kdyz uz jsou vsechny vetsi lode potopene)
        if (!hasMultiShips) {
            val subScores = LongArray(GRID_SIZE * GRID_SIZE)
            for (c in emptyCells) {
                val emptyN8 = c.neighbors8().count { markAt(marks, it.x, it.y) == CellMark.EMPTY }
                val isCorner = (c.x == 0 || c.x == GRID_SIZE - 1) && (c.y == 0 || c.y == GRID_SIZE - 1)
                val isEdge = c.x == 0 || c.x == GRID_SIZE - 1 || c.y == 0 || c.y == GRID_SIZE - 1
                val posBonus = when {
                    isCorner -> 38L
                    isEdge -> 20L
                    else -> 0L
                }
                subScores[c.y * GRID_SIZE + c.x] = 100L + emptyN8 * 20L + posBonus
            }
            val maxSub = emptyCells.maxOf { subScores[it.y * GRID_SIZE + it.x] }
            val threshold = (maxSub * 93L) / 100L
            val elite = emptyCells.filter { subScores[it.y * GRID_SIZE + it.x] >= threshold }
            return elite[random.nextInt(elite.size)]
        }

        // 3. Plna vazena pravdepodobnostni mapa + kompenzace okrajovych pasti + sachovnice
        val rawWeights = LongArray(GRID_SIZE * GRID_SIZE)
        for (kind in ShipKind.entries) {
            val count = remainingKinds.count { it == kind }
            if (count <= 0) continue

            val perCopyWeight = when (kind) {
                ShipKind.CRUISER_T -> 38L
                ShipKind.DESTROYER_3 -> 24L
                ShipKind.FRIGATE_2 -> 14L
                ShipKind.SUBMARINE_1 -> 3L
            }
            val placementWeight = count.toLong() * perCopyWeight

            for (rot in distinctRotationsForKind(kind)) {
                val maxX = GRID_SIZE - kind.spanWidth(rot)
                val maxY = GRID_SIZE - kind.spanHeight(rot)
                for (ay in 0..maxY) {
                    for (ax in 0..maxX) {
                        val cells = PlacedShip("sim", kind, ax, ay, rot).cells()
                        var valid = true
                        for (c in cells) {
                            if (markAt(marks, c.x, c.y) != CellMark.EMPTY) {
                                valid = false
                                break
                            }
                        }
                        if (!valid) continue

                        for (c in cells) {
                            rawWeights[c.y * GRID_SIZE + c.x] += placementWeight
                        }
                    }
                }
            }
        }

        val lockedParity = detectLockedParity(marks)
        val finalScores = LongArray(GRID_SIZE * GRID_SIZE)

        for (c in emptyCells) {
            val base = rawWeights[c.y * GRID_SIZE + c.x]
            if (base <= 0L) continue

            val isOuterEdge = c.x == 0 || c.x == GRID_SIZE - 1 || c.y == 0 || c.y == GRID_SIZE - 1
            val isSecondRing = !isOuterEdge &&
                (c.x == 1 || c.x == GRID_SIZE - 2 || c.y == 1 || c.y == GRID_SIZE - 2)
            val edgeFactor = when {
                isOuterEdge -> 132L
                isSecondRing -> 112L
                else -> 100L
            }

            val n4 = c.neighbors4()
            val emptyN4 = n4.count { markAt(marks, it.x, it.y) == CellMark.EMPTY }
            val clearBonus4 = (emptyN4 * 24L) / n4.size.coerceAtLeast(1)

            val n8 = c.neighbors8()
            val emptyN8 = n8.count { markAt(marks, it.x, it.y) == CellMark.EMPTY }
            val clearBonus8 = (emptyN8 * 12L) / n8.size.coerceAtLeast(1)

            val parityBonus = if (lockedParity != null && (c.x + c.y) % 2 == lockedParity) 16L else 0L
            val totalMultiplier = edgeFactor + clearBonus4 + clearBonus8 + parityBonus

            finalScores[c.y * GRID_SIZE + c.x] = base * totalMultiplier
        }

        val maxScore = emptyCells.maxOf { finalScores[it.y * GRID_SIZE + it.x] }
        if (maxScore <= 0L) {
            return chooseHunterShot(marks, emptyCells, activeHits, remainingKinds, random)
        }
        val threshold = (maxScore * 95L) / 100L
        val elite = emptyCells.filter { finalScores[it.y * GRID_SIZE + it.x] >= threshold }
        return elite[random.nextInt(elite.size)]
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
