package cz.mares.lode

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AXIS_LETTERS = listOf("A", "B", "C", "D", "E", "F", "G", "H", "I", "J")

@Composable
fun PaperGridBoard(
    ships: List<PlacedShip>,
    showAllShips: Boolean,
    marks: List<CellMark>,
    selectedShipId: String? = null,
    conflictingShipIds: Set<String> = emptySet(),
    previewShip: PlacedShip? = null,
    previewValid: Boolean = true,
    lastShotCoord: Coord? = null,
    onCellTap: ((Coord) -> Unit)? = null,
    onGridRectChanged: ((Rect) -> Unit)? = null,
    canvasGestureModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val palette = LocalPaperPalette.current
    val labelColWidth = 26.dp
    val labelRowHeight = 20.dp

    val pulseProgress = if (lastShotCoord != null) {
        val infiniteTransition = rememberInfiniteTransition(label = "shot_pulse")
        val anim by infiniteTransition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "shot_pulse_val"
        )
        anim
    } else {
        0f
    }

    BoxWithConstraints(
        modifier = modifier
            .widthIn(max = 500.dp)
            .fillMaxWidth()
            .shadow(elevation = 3.dp, shape = RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(palette.paperBackground)
            .border(1.5.dp, palette.gridMajorLine, RoundedCornerShape(16.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        val gridSide = (maxWidth - labelColWidth).coerceAtLeast(140.dp)

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(labelRowHeight),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(labelColWidth))
                AXIS_LETTERS.forEachIndexed { colIdx, letter ->
                    val isHighlighted = lastShotCoord?.x == colIdx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 1.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                if (isHighlighted) palette.axisHighlightFill else Color.Transparent
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter,
                            textAlign = TextAlign.Center,
                            fontSize = 11.sp,
                            lineHeight = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            fontWeight = if (isHighlighted) FontWeight.ExtraBold else FontWeight.Bold,
                            color = if (isHighlighted) palette.axisHighlightText else palette.axisText
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(gridSide),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .width(labelColWidth)
                        .height(gridSide)
                ) {
                    for (row in 1..GRID_SIZE) {
                        val isHighlighted = lastShotCoord?.y == (row - 1)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = 1.dp, horizontal = 2.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                if (isHighlighted) palette.axisHighlightFill else Color.Transparent
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$row",
                                textAlign = TextAlign.Center,
                                fontSize = 11.sp,
                                lineHeight = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (isHighlighted) FontWeight.ExtraBold else FontWeight.Bold,
                                color = if (isHighlighted) palette.axisHighlightText else palette.axisText
                            )
                        }
                    }
                }

                val tapMod = if (onCellTap != null) {
                    Modifier.pointerInput(onCellTap) {
                        detectTapGestures { offset ->
                            val cellW = size.width.toFloat() / GRID_SIZE.toFloat()
                            val cellH = size.height.toFloat() / GRID_SIZE.toFloat()
                            if (cellW > 0f && cellH > 0f) {
                                val cx = (offset.x / cellW).toInt().coerceIn(0, GRID_SIZE - 1)
                                val cy = (offset.y / cellH).toInt().coerceIn(0, GRID_SIZE - 1)
                                onCellTap(Coord(cx, cy))
                            }
                        }
                    }
                } else {
                    Modifier
                }

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onGloballyPositioned { coords ->
                            if (onGridRectChanged != null) {
                                val p = coords.positionInRoot()
                                onGridRectChanged(
                                    Rect(
                                        left = p.x,
                                        top = p.y,
                                        right = p.x + coords.size.width.toFloat(),
                                        bottom = p.y + coords.size.height.toFloat()
                                    )
                                )
                            }
                        }
                        .then(canvasGestureModifier)
                        .then(tapMod)
                ) {
                    val cell = size.width / GRID_SIZE.toFloat()

                    // Jemne vodici podbarveni radku a sloupce posledniho vystrelu
                    if (lastShotCoord != null && lastShotCoord.inBounds()) {
                        drawRect(
                            color = palette.selectedOutline.copy(alpha = 0.055f),
                            topLeft = Offset(lastShotCoord.x * cell, 0f),
                            size = Size(cell, size.height)
                        )
                        drawRect(
                            color = palette.selectedOutline.copy(alpha = 0.055f),
                            topLeft = Offset(0f, lastShotCoord.y * cell),
                            size = Size(size.width, cell)
                        )
                    }

                    // Podbarveni vysrafovanych poli okolo potopenych lodi (pod mrizku)
                    for (hy in 0 until GRID_SIZE) {
                        for (hx in 0 until GRID_SIZE) {
                            if (BattleshipEngine.markAt(marks, hx, hy) == CellMark.HALO) {
                                drawRect(
                                    color = palette.haloFill,
                                    topLeft = Offset(hx * cell + 0.8f, hy * cell + 0.8f),
                                    size = Size(cell - 1.6f, cell - 1.6f)
                                )
                            }
                        }
                    }

                    // Dvojity sesitovy okraj na leve strane mrizky
                    drawLine(
                        color = palette.marginLine.copy(alpha = 0.55f),
                        start = Offset(1.5f, 0f),
                        end = Offset(1.5f, size.height),
                        strokeWidth = 1.8f
                    )
                    drawLine(
                        color = palette.marginLine.copy(alpha = 0.28f),
                        start = Offset(4.2f, 0f),
                        end = Offset(4.2f, size.height),
                        strokeWidth = 1.0f
                    )

                    // Ctvereckovana mrizka 10x10 (stredova linka 5 jemne zvyraznena pro orientaci)
                    for (i in 0..GRID_SIZE) {
                        val pos = i * cell
                        val isOuter = (i == 0 || i == GRID_SIZE)
                        val isMid = (i == 5)
                        val lineCol = when {
                            isOuter -> palette.gridMajorLine
                            isMid -> palette.gridMajorLine.copy(alpha = 0.65f)
                            else -> palette.gridLine
                        }
                        val strokeW = when {
                            isOuter -> 2.0f
                            isMid -> 1.45f
                            else -> 1.1f
                        }

                        drawLine(
                            color = lineCol,
                            start = Offset(pos, 0f),
                            end = Offset(pos, size.height),
                            strokeWidth = strokeW
                        )
                        drawLine(
                            color = lineCol,
                            start = Offset(0f, pos),
                            end = Offset(size.width, pos),
                            strokeWidth = strokeW
                        )
                    }

                    // Vykresleni lodi (vlastni flotila nebo potopene lode soupere)
                    for (ship in ships) {
                        val sunk = BattleshipEngine.isShipSunk(ship, marks)
                        if (!showAllShips && !sunk) continue

                        val isConflict = ship.id in conflictingShipIds
                        val isSelected = ship.id == selectedShipId
                        val strokeColor = when {
                            isConflict -> palette.conflictRed
                            sunk -> palette.hitRed
                            isSelected -> palette.selectedOutline
                            else -> palette.penBlue
                        }
                        val fillColor = when {
                            isConflict -> palette.conflictFill
                            sunk -> palette.sunkFill
                            else -> palette.penShipFill
                        }
                        drawPenShip(
                            ship = ship,
                            cell = cell,
                            fillColor = fillColor,
                            strokeColor = strokeColor,
                            isSunk = sunk
                        )
                    }

                    // Nahled pretahovane lodi (Drag & Drop)
                    if (previewShip != null) {
                        drawPenShip(
                            ship = previewShip,
                            cell = cell,
                            fillColor = if (previewValid) palette.validFill else palette.conflictFill,
                            strokeColor = if (previewValid) palette.validGreen else palette.conflictRed,
                            isSunk = false
                        )
                    }

                    // Pulzujici zamerovac posledniho vystrelu
                    if (lastShotCoord != null && lastShotCoord.inBounds()) {
                        val lx = lastShotCoord.x * cell
                        val ly = lastShotCoord.y * cell
                        drawRect(
                            color = palette.selectedOutline.copy(alpha = 0.16f + 0.10f * pulseProgress),
                            topLeft = Offset(lx, ly),
                            size = Size(cell, cell)
                        )
                        val center = Offset(lx + cell * 0.5f, ly + cell * 0.5f)
                        val ringRadius = cell * (0.33f + 0.13f * pulseProgress)
                        drawCircle(
                            color = palette.selectedOutline.copy(alpha = 0.72f - 0.35f * pulseProgress),
                            radius = ringRadius,
                            center = center,
                            style = Stroke(width = (cell * 0.065f).coerceAtLeast(1.8f))
                        )
                    }

                    // Vykresleni zasahu, vody a dvojiteho srafovani okoli
                    for (y in 0 until GRID_SIZE) {
                        for (x in 0 until GRID_SIZE) {
                            val mark = BattleshipEngine.markAt(marks, x, y)
                            val left = x * cell
                            val top = y * cell
                            val center = Offset(left + cell * 0.5f, top + cell * 0.5f)
                            when (mark) {
                                CellMark.EMPTY -> Unit
                                CellMark.MISS -> {
                                    // Kapka / krouzek propiskou na vode
                                    drawCircle(
                                        color = palette.missDot.copy(alpha = 0.25f),
                                        radius = cell * 0.23f,
                                        center = center,
                                        style = Stroke(width = (cell * 0.045f).coerceAtLeast(1.1f))
                                    )
                                    drawCircle(
                                        color = palette.missDot,
                                        radius = cell * 0.135f,
                                        center = center
                                    )
                                }
                                CellMark.HALO -> {
                                    val hatchW = (cell * 0.055f).coerceAtLeast(1.6f)
                                    drawLine(
                                        color = palette.haloTick,
                                        start = Offset(left + cell * 0.18f, top + cell * 0.62f),
                                        end = Offset(left + cell * 0.62f, top + cell * 0.18f),
                                        strokeWidth = hatchW,
                                        cap = StrokeCap.Round
                                    )
                                    drawLine(
                                        color = palette.haloTick,
                                        start = Offset(left + cell * 0.38f, top + cell * 0.82f),
                                        end = Offset(left + cell * 0.82f, top + cell * 0.38f),
                                        strokeWidth = hatchW,
                                        cap = StrokeCap.Round
                                    )
                                }
                                CellMark.HIT, CellMark.SUNK -> {
                                    if (mark == CellMark.HIT) {
                                        drawRect(
                                            color = palette.hitFill,
                                            topLeft = Offset(left + 1.5f, top + 1.5f),
                                            size = Size(cell - 3f, cell - 3f)
                                        )
                                    }
                                    val pad = cell * 0.18f
                                    val strokeW = (cell * 0.115f).coerceAtLeast(2.4f)
                                    drawLine(
                                        color = palette.hitRed,
                                        start = Offset(left + pad, top + pad),
                                        end = Offset(left + cell - pad, top + cell - pad),
                                        strokeWidth = strokeW,
                                        cap = StrokeCap.Round
                                    )
                                    drawLine(
                                        color = palette.hitRed,
                                        start = Offset(left + cell - pad, top + pad),
                                        end = Offset(left + pad, top + cell - pad),
                                        strokeWidth = strokeW,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawPenShip(
    ship: PlacedShip,
    cell: Float,
    fillColor: Color,
    strokeColor: Color,
    isSunk: Boolean
) {
    val cells = ship.cells()
    val borderStroke = (cell * 0.088f).coerceAtLeast(2.3f)
    val hatchStroke = (cell * 0.038f).coerceAtLeast(1.1f)

    fun hasShipCell(tx: Int, ty: Int): Boolean {
        for (item in cells) {
            if (item.x == tx && item.y == ty && item.inBounds()) return true
        }
        return false
    }

    val bridgeCell = if (cells.size >= 3) cells[cells.size / 2] else cells.firstOrNull()

    for (c in cells) {
        if (!c.inBounds()) continue
        val left = c.x * cell
        val top = c.y * cell
        val right = left + cell
        val bottom = top + cell

        drawRect(
            color = fillColor,
            topLeft = Offset(left, top),
            size = Size(cell, cell)
        )

        drawLine(
            color = strokeColor.copy(alpha = 0.40f),
            start = Offset(left + cell * 0.15f, top + cell * 0.55f),
            end = Offset(left + cell * 0.55f, top + cell * 0.15f),
            strokeWidth = hatchStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = strokeColor.copy(alpha = 0.40f),
            start = Offset(left + cell * 0.2f, top + cell * 0.85f),
            end = Offset(left + cell * 0.85f, top + cell * 0.2f),
            strokeWidth = hatchStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = strokeColor.copy(alpha = 0.40f),
            start = Offset(left + cell * 0.48f, top + cell * 0.88f),
            end = Offset(left + cell * 0.88f, top + cell * 0.48f),
            strokeWidth = hatchStroke,
            cap = StrokeCap.Round
        )

        // Malý velitelský průzor propiskou u nepotopené lodi
        if (!isSunk && bridgeCell == c) {
            drawCircle(
                color = strokeColor.copy(alpha = 0.65f),
                radius = cell * 0.14f,
                center = Offset(left + cell * 0.5f, top + cell * 0.5f),
                style = Stroke(width = (cell * 0.05f).coerceAtLeast(1.3f))
            )
        }

        if (!hasShipCell(c.x, c.y - 1)) {
            drawLine(
                color = strokeColor,
                start = Offset(left, top),
                end = Offset(right, top),
                strokeWidth = borderStroke,
                cap = StrokeCap.Round
            )
        }
        if (!hasShipCell(c.x, c.y + 1)) {
            drawLine(
                color = strokeColor,
                start = Offset(left, bottom),
                end = Offset(right, bottom),
                strokeWidth = borderStroke,
                cap = StrokeCap.Round
            )
        }
        if (!hasShipCell(c.x - 1, c.y)) {
            drawLine(
                color = strokeColor,
                start = Offset(left, top),
                end = Offset(left, bottom),
                strokeWidth = borderStroke,
                cap = StrokeCap.Round
            )
        }
        if (!hasShipCell(c.x + 1, c.y)) {
            drawLine(
                color = strokeColor,
                start = Offset(right, top),
                end = Offset(right, bottom),
                strokeWidth = borderStroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun MiniPaperRadar(
    ships: List<PlacedShip>,
    marks: List<CellMark>,
    sizeDp: Dp = 88.dp
) {
    val palette = LocalPaperPalette.current
    Canvas(
        modifier = Modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.paperBackground)
            .border(1.2.dp, palette.gridMajorLine, RoundedCornerShape(10.dp))
    ) {
        val cell = size.width / GRID_SIZE.toFloat()
        for (i in 1 until GRID_SIZE) {
            val p = i * cell
            drawLine(palette.gridLine, Offset(p, 0f), Offset(p, size.height), 0.7f)
            drawLine(palette.gridLine, Offset(0f, p), Offset(size.width, p), 0.7f)
        }
        for (ship in ships) {
            for (c in ship.cells()) {
                if (!c.inBounds()) continue
                drawRect(
                    color = palette.penBlue.copy(alpha = 0.55f),
                    topLeft = Offset(c.x * cell + 0.8f, c.y * cell + 0.8f),
                    size = Size(cell - 1.6f, cell - 1.6f)
                )
            }
        }
        for (y in 0 until GRID_SIZE) {
            for (x in 0 until GRID_SIZE) {
                val m = BattleshipEngine.markAt(marks, x, y)
                val cx = x * cell + cell * 0.5f
                val cy = y * cell + cell * 0.5f
                when (m) {
                    CellMark.HIT, CellMark.SUNK -> {
                        drawCircle(palette.hitRed, radius = cell * 0.34f, center = Offset(cx, cy))
                    }
                    CellMark.MISS -> {
                        drawCircle(palette.missDot, radius = cell * 0.16f, center = Offset(cx, cy))
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
fun ShipSilhouetteMini(
    kind: ShipKind,
    rotation: Int = 0,
    cellDp: Dp = 12.dp,
    tint: Color
) {
    val offsets = kind.offsetsForRotation(rotation)
    val w = kind.spanWidth(rotation)
    val h = kind.spanHeight(rotation)
    Canvas(
        modifier = Modifier.size(width = cellDp * w, height = cellDp * h)
    ) {
        val cw = size.width / w.toFloat()
        val ch = size.height / h.toFloat()
        for (c in offsets) {
            drawRoundRect(
                color = tint.copy(alpha = 0.28f),
                topLeft = Offset(c.x * cw + 1f, c.y * ch + 1f),
                size = Size(cw - 2f, ch - 2f),
                cornerRadius = CornerRadius(3f, 3f)
            )
            drawRoundRect(
                color = tint,
                topLeft = Offset(c.x * cw + 1f, c.y * ch + 1f),
                size = Size(cw - 2f, ch - 2f),
                cornerRadius = CornerRadius(3f, 3f),
                style = Stroke(width = 1.6f)
            )
        }
    }
}

@Composable
fun DiceFaceCanvas(
    value: Int,
    sizeDp: Dp = 66.dp,
    accent: Color,
    isWinner: Boolean = false
) {
    val safeVal = value.coerceIn(1, 6)
    Canvas(modifier = Modifier.size(sizeDp)) {
        val r = size.width * 0.22f
        val box = size.width - 5f

        // 3D stin kostky
        drawRoundRect(
            color = accent.copy(alpha = if (isWinner) 0.38f else 0.22f),
            topLeft = Offset(4f, 5f),
            size = Size(box, box),
            cornerRadius = CornerRadius(r, r)
        )
        // Telo kostky
        drawRoundRect(
            color = Color(0xFFFDFEFF),
            topLeft = Offset(0f, 0f),
            size = Size(box, box),
            cornerRadius = CornerRadius(r, r)
        )
        // Jemny horni 3D odlesk
        drawRoundRect(
            color = Color(0xFFFFFFFF),
            topLeft = Offset(box * 0.08f, box * 0.06f),
            size = Size(box * 0.84f, box * 0.24f),
            cornerRadius = CornerRadius(r * 0.7f, r * 0.7f)
        )
        // Obrys kostky
        drawRoundRect(
            color = if (isWinner) Color(0xFF1B8A4B) else accent,
            topLeft = Offset(0f, 0f),
            size = Size(box, box),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(width = if (isWinner) 3.2f else 2.4f)
        )

        val dotR = box * 0.092f
        val c1 = box * 0.27f
        val c2 = box * 0.50f
        val c3 = box * 0.73f

        val pips = when (safeVal) {
            1 -> listOf(Offset(c2, c2))
            2 -> listOf(Offset(c1, c1), Offset(c3, c3))
            3 -> listOf(Offset(c1, c1), Offset(c2, c2), Offset(c3, c3))
            4 -> listOf(Offset(c1, c1), Offset(c3, c1), Offset(c1, c3), Offset(c3, c3))
            5 -> listOf(Offset(c1, c1), Offset(c3, c1), Offset(c2, c2), Offset(c1, c3), Offset(c3, c3))
            else -> listOf(
                Offset(c1, c1), Offset(c3, c1),
                Offset(c1, c2), Offset(c3, c2),
                Offset(c1, c3), Offset(c3, c3)
            )
        }
        val pipColor = if (safeVal == 1) Color(0xFFC62828) else Color(0xFF102A43)
        for (p in pips) {
            drawCircle(
                color = Color(0x22000000),
                radius = dotR * 1.12f,
                center = Offset(p.x + 0.8f, p.y + 1.0f)
            )
            drawCircle(
                color = pipColor,
                radius = dotR,
                center = p
            )
        }
    }
}
