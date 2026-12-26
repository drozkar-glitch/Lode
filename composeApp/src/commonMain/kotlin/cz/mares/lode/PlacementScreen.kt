package cz.mares.lode

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun dockShortLabel(kind: ShipKind): String = when (kind) {
    ShipKind.CRUISER_T -> "Tvar T"
    ShipKind.DESTROYER_3 -> "3 pole"
    ShipKind.FRIGATE_2 -> "2 pole"
    ShipKind.SUBMARINE_1 -> "1 pole"
}

@Composable
fun PlacementScreen(
    modeSubtitle: String,
    feedback: FeedbackController,
    onBack: () -> Unit,
    onFleetLocked: (List<PlacedShip>) -> Unit
) {
    val palette = LocalPaperPalette.current
    val templates = remember { defaultFleetTemplates() }
    val scrollState = rememberScrollState()

    var placedShips by remember { mutableStateOf<List<PlacedShip>>(emptyList()) }
    var selectedItemId by remember { mutableStateOf<String?>(templates.first().id) }
    var dockRotation by remember { mutableStateOf(0) }
    var statusMessage by remember {
        mutableStateOf("Přetáhni loď z doku na papír nebo klepni na loď a na cílové pole.")
    }
    var statusIsError by remember { mutableStateOf(false) }

    var gridRectInRoot by remember { mutableStateOf(Rect.Zero) }
    var draggingShip by remember { mutableStateOf<PlacedShip?>(null) }

    val latestPlacedShips by rememberUpdatedState(placedShips)
    val latestGridRect by rememberUpdatedState(gridRectInRoot)

    val conflictingIds = remember(placedShips) {
        BattleshipEngine.findConflictingShipIds(placedShips)
    }

    val isFleetReady = placedShips.size == templates.size && conflictingIds.isEmpty()

    val previewValid = remember(draggingShip, placedShips) {
        val candidate = draggingShip
        if (candidate == null) true else BattleshipEngine.canPlaceShip(candidate, placedShips)
    }

    fun computeSnappedShip(
        item: FleetTemplateItem,
        rotation: Int,
        fingerRoot: Offset
    ): PlacedShip? {
        val rect = latestGridRect
        if (rect.width <= 0f || rect.height <= 0f) return null
        val cellW = rect.width / GRID_SIZE.toFloat()
        val cellH = rect.height / GRID_SIZE.toFloat()
        val marginX = cellW * 0.7f
        val marginY = cellH * 0.7f
        if (
            fingerRoot.x < rect.left - marginX ||
            fingerRoot.x > rect.right + marginX ||
            fingerRoot.y < rect.top - marginY ||
            fingerRoot.y > rect.bottom + marginY
        ) {
            return null
        }
        val relX = fingerRoot.x - rect.left
        val relY = fingerRoot.y - rect.top
        val hoverX = (relX / cellW).toInt().coerceIn(0, GRID_SIZE - 1)
        val hoverY = (relY / cellH).toInt().coerceIn(0, GRID_SIZE - 1)
        val spanW = item.kind.spanWidth(rotation)
        val spanH = item.kind.spanHeight(rotation)
        val ax = (hoverX - spanW / 2).coerceIn(0, GRID_SIZE - spanW)
        val ay = (hoverY - spanH / 2).coerceIn(0, GRID_SIZE - spanH)
        return PlacedShip(item.id, item.kind, ax, ay, rotation)
    }

    fun rotateSelected90() {
        val targetId = selectedItemId ?: return
        val existing = placedShips.firstOrNull { it.id == targetId }
        if (existing != null) {
            if (!existing.kind.rotatable) {
                feedback.onInvalid()
                statusMessage = "Jednomístná ponorka má stejný tvar ve všech směrech."
                statusIsError = false
                return
            }
            val nextRot = (existing.rotation + 1) % 4
            val maxX = GRID_SIZE - existing.kind.spanWidth(nextRot)
            val maxY = GRID_SIZE - existing.kind.spanHeight(nextRot)
            val rotated = existing.copy(
                anchorX = existing.anchorX.coerceIn(0, maxX),
                anchorY = existing.anchorY.coerceIn(0, maxY),
                rotation = nextRot
            )
            val nextList = placedShips.map { if (it.id == targetId) rotated else it }
            placedShips = nextList
            val conflicts = BattleshipEngine.findConflictingShipIds(nextList)
            if (conflicts.isNotEmpty()) {
                feedback.onInvalid()
                statusMessage = "Loď otočena o 90°, ale dotýká se jiné lodi — posuň ji nebo otoč znovu."
                statusIsError = true
            } else {
                feedback.onTap()
                statusMessage = "${existing.kind.title} otočena o 90°."
                statusIsError = false
            }
        } else {
            dockRotation = (dockRotation + 1) % 4
            feedback.onTap()
            statusMessage = "Natočení v doku: ${dockRotation * 90}°."
            statusIsError = false
        }
    }

    fun selectNextUnplaced(afterList: List<PlacedShip>) {
        val placedIds = afterList.map { it.id }.toSet()
        val nextUnplaced = templates.firstOrNull { it.id !in placedIds }
        if (nextUnplaced != null) {
            selectedItemId = nextUnplaced.id
        }
    }

    val boardDragModifier = Modifier.pointerInput(Unit) {
        var draggedOrigin: PlacedShip? = null
        var fingerInRoot = Offset.Zero
        detectDragGestures(
            onDragStart = { localOffset ->
                val rect = latestGridRect
                if (rect.width <= 0f) return@detectDragGestures
                val cellW = size.width.toFloat() / GRID_SIZE.toFloat()
                val cellH = size.height.toFloat() / GRID_SIZE.toFloat()
                val cx = (localOffset.x / cellW).toInt().coerceIn(0, GRID_SIZE - 1)
                val cy = (localOffset.y / cellH).toInt().coerceIn(0, GRID_SIZE - 1)
                val hit = latestPlacedShips.firstOrNull { it.cells().contains(Coord(cx, cy)) }
                if (hit != null) {
                    draggedOrigin = hit
                    selectedItemId = hit.id
                    fingerInRoot = Offset(
                        rect.left + localOffset.x,
                        rect.top + localOffset.y
                    )
                    draggingShip = hit
                }
            },
            onDrag = { change, dragAmount ->
                val origin = draggedOrigin ?: return@detectDragGestures
                change.consume()
                fingerInRoot += dragAmount
                val tmpl = FleetTemplateItem(origin.id, origin.kind)
                draggingShip = computeSnappedShip(tmpl, origin.rotation, fingerInRoot)
            },
            onDragEnd = {
                val origin = draggedOrigin
                val preview = draggingShip
                draggedOrigin = null
                draggingShip = null
                if (origin != null) {
                    val current = latestPlacedShips
                    if (preview != null) {
                        val updated = current.filter { it.id != origin.id } + preview
                        placedShips = updated
                        val conflicts = BattleshipEngine.findConflictingShipIds(updated)
                        if (conflicts.isNotEmpty()) {
                            feedback.onInvalid()
                            statusMessage = "Pozor: lodě se dotýkají! Uprav pozici před uzamčením."
                            statusIsError = true
                        } else {
                            feedback.onTap()
                            statusMessage = "${origin.kind.title} přesunuta na ${Coord(preview.anchorX, preview.anchorY).label()}."
                            statusIsError = false
                        }
                    } else {
                        placedShips = current.filter { it.id != origin.id }
                        feedback.onTap()
                        statusMessage = "${origin.kind.title} vrácena zpět do přístavního doku."
                        statusIsError = false
                    }
                }
            },
            onDragCancel = {
                draggedOrigin = null
                draggingShip = null
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isPortrait = maxHeight >= maxWidth
        val boardMaxWidth = if (isPortrait) {
            val availableForBoard = (maxHeight - 336.dp).coerceAtLeast(256.dp)
            minOf(maxWidth, availableForBoard)
        } else {
            minOf(maxWidth, 420.dp)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState, enabled = draggingShip == null)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            feedback.onTap()
                            onBack()
                        },
                        modifier = Modifier.heightIn(min = 42.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("← Zpět", fontSize = 13.sp, maxLines = 1, softWrap = false)
                    }
                    SoundToggleButton(feedback = feedback)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = if (isFleetReady) "Flotila připravena (10/10 ✓)" else "Flotila (${placedShips.size}/10)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isFleetReady) palette.validGreen else MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = modeSubtitle,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            PaperGridBoard(
                modifier = Modifier.widthIn(max = boardMaxWidth),
                ships = if (draggingShip != null) {
                    placedShips.filter { it.id != draggingShip?.id }
                } else {
                    placedShips
                },
                showAllShips = true,
                marks = BattleshipEngine.emptyMarks(),
                selectedShipId = selectedItemId,
                conflictingShipIds = conflictingIds,
                previewShip = draggingShip,
                previewValid = previewValid,
                onGridRectChanged = { gridRectInRoot = it },
                canvasGestureModifier = boardDragModifier,
                onCellTap = { tapped ->
                    val clickedExisting = placedShips.firstOrNull { it.cells().contains(tapped) }
                    if (clickedExisting != null) {
                        if (selectedItemId == clickedExisting.id && clickedExisting.kind.rotatable) {
                            rotateSelected90()
                        } else {
                            selectedItemId = clickedExisting.id
                            feedback.onTap()
                            statusMessage = "Vybrána ${clickedExisting.kind.title} — klepni znovu pro otočení o 90° nebo přetáhni."
                            statusIsError = false
                        }
                    } else {
                        val selId = selectedItemId
                        val tmpl = templates.firstOrNull { it.id == selId }
                        if (tmpl != null) {
                            val existing = placedShips.firstOrNull { it.id == tmpl.id }
                            val rot = existing?.rotation ?: if (tmpl.kind.rotatable) dockRotation else 0
                            val spanW = tmpl.kind.spanWidth(rot)
                            val spanH = tmpl.kind.spanHeight(rot)
                            val ax = (tapped.x - spanW / 2).coerceIn(0, GRID_SIZE - spanW)
                            val ay = (tapped.y - spanH / 2).coerceIn(0, GRID_SIZE - spanH)
                            val newShip = PlacedShip(tmpl.id, tmpl.kind, ax, ay, rot)
                            val updated = placedShips.filter { it.id != tmpl.id } + newShip
                            placedShips = updated
                            val conflicts = BattleshipEngine.findConflictingShipIds(updated)
                            if (conflicts.isNotEmpty()) {
                                feedback.onInvalid()
                                statusMessage = "Pozor kolize! Lodě se nesmí dotýkat stranou ani rohem."
                                statusIsError = true
                            } else {
                                feedback.onTap()
                                statusMessage = "${tmpl.kind.title} umístěna (${Coord(ax, ay).label()})."
                                statusIsError = false
                                if (existing == null) {
                                    selectNextUnplaced(updated)
                                }
                            }
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = if (statusIsError || conflictingIds.isNotEmpty()) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = statusMessage,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (statusIsError || conflictingIds.isNotEmpty()) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { rotateSelected90() },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = "↻ Otočit 90°",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                OutlinedButton(
                    onClick = {
                        val randomFleet = BattleshipEngine.generateRandomFleet()
                        if (randomFleet.isNotEmpty()) {
                            placedShips = randomFleet
                            selectedItemId = randomFleet.first().id
                            feedback.onDiceRoll()
                            statusMessage = "Flotila 10 lodí rozmístěna. Zkontroluj pozice a uzamkni flotilu."
                            statusIsError = false
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = "🎲 Náhodně",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                OutlinedButton(
                    onClick = {
                        placedShips = emptyList()
                        selectedItemId = templates.first().id
                        dockRotation = 0
                        feedback.onTap()
                        statusMessage = "Papír vyčištěn. Všech 10 lodí čeká v doku."
                        statusIsError = false
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = "🧹 Vyčistit",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(
                        text = "Přístavní dok (přetáhni loď na papír):",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val rows = templates.chunked(5)
                    rows.forEachIndexed { rIdx, rowItems ->
                        if (rIdx > 0) Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { item ->
                                val placed = placedShips.firstOrNull { it.id == item.id }
                                val isSelected = selectedItemId == item.id
                                val inConflict = item.id in conflictingIds
                                val chipRot = placed?.rotation ?: if (item.kind.rotatable) dockRotation else 0
                                val latestChipRot by rememberUpdatedState(chipRot)
                                var chipRootPos by remember { mutableStateOf(Offset.Zero) }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(
                                            when {
                                                inConflict -> palette.conflictFill
                                                placed != null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                                else -> MaterialTheme.colorScheme.surfaceVariant
                                            }
                                        )
                                        .border(
                                            width = if (isSelected || inConflict) 2.dp else 1.dp,
                                            color = when {
                                                inConflict -> palette.conflictRed
                                                isSelected -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                            },
                                            shape = RoundedCornerShape(11.dp)
                                        )
                                        .onGloballyPositioned { chipRootPos = it.positionInRoot() }
                                        .pointerInput(item.id) {
                                            var fingerInRoot = Offset.Zero
                                            var activeRot = 0
                                            detectDragGestures(
                                                onDragStart = { startOffset ->
                                                    selectedItemId = item.id
                                                    activeRot = latestChipRot
                                                    fingerInRoot = chipRootPos + startOffset
                                                    draggingShip = computeSnappedShip(item, activeRot, fingerInRoot)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    fingerInRoot += dragAmount
                                                    draggingShip = computeSnappedShip(item, activeRot, fingerInRoot)
                                                },
                                                onDragEnd = {
                                                    val preview = draggingShip
                                                    draggingShip = null
                                                    if (preview != null) {
                                                        val updated = latestPlacedShips.filter { it.id != item.id } + preview
                                                        placedShips = updated
                                                        val conflicts = BattleshipEngine.findConflictingShipIds(updated)
                                                        if (conflicts.isNotEmpty()) {
                                                            feedback.onInvalid()
                                                            statusMessage = "Pozor kolize! Lodě se nesmí dotýkat stranou ani rohem."
                                                            statusIsError = true
                                                        } else {
                                                            feedback.onTap()
                                                            statusMessage = "${item.kind.title} zakotvena na ${Coord(preview.anchorX, preview.anchorY).label()}."
                                                            statusIsError = false
                                                            selectNextUnplaced(updated)
                                                        }
                                                    }
                                                },
                                                onDragCancel = {
                                                    draggingShip = null
                                                }
                                            )
                                        }
                                        .clickable {
                                            selectedItemId = item.id
                                            feedback.onTap()
                                            statusMessage = if (placed != null) {
                                                "${item.kind.title} je na ${Coord(placed.anchorX, placed.anchorY).label()}. Klepni na Otočit 90° nebo ji přetáhni."
                                            } else {
                                                "Vybrána ${item.kind.title} — přetáhni ji na papír nebo klepni na cílové pole."
                                            }
                                            statusIsError = false
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        ShipSilhouetteMini(
                                            kind = item.kind,
                                            rotation = chipRot,
                                            cellDp = 9.5.dp,
                                            tint = when {
                                                inConflict -> palette.conflictRed
                                                placed != null -> palette.penBlue.copy(alpha = 0.45f)
                                                else -> palette.penBlue
                                            }
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (placed != null) {
                                                "✓ ${Coord(placed.anchorX, placed.anchorY).label()}"
                                            } else {
                                                dockShortLabel(item.kind)
                                            },
                                            fontSize = 10.sp,
                                            lineHeight = 11.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    if (placedShips.size < templates.size) {
                        val missing = templates.size - placedShips.size
                        feedback.onInvalid()
                        statusMessage = "V doku ještě zbývá umístit $missing lodí!"
                        statusIsError = true
                        return@Button
                    }
                    val conflicts = BattleshipEngine.findConflictingShipIds(placedShips)
                    if (conflicts.isNotEmpty()) {
                        feedback.onInvalid()
                        statusMessage = "Kontrola kolizí neprošla: červeně označené lodě se dotýkají stranou nebo rohem!"
                        statusIsError = true
                        return@Button
                    }
                    if (!BattleshipEngine.isCompleteValidFleet(placedShips)) {
                        feedback.onInvalid()
                        statusMessage = "Některá loď přesahuje mimo čtverečkovaný papír."
                        statusIsError = true
                        return@Button
                    }
                    feedback.onTap()
                    onFleetLocked(placedShips)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) {
                Text(
                    text = if (isFleetReady) "✓ Uzamknout flotilu a vyplout do bitvy" else "✓ Zkontrolovat kolize a uzamknout flotilu",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
