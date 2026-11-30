package cz.mares.lode

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    val letters = listOf("A", "B", "C", "D", "E", "F", "G", "H", "I", "J")
    val labelColWidth = 24.dp
    val labelRowHeight = 18.dp

    BoxWithConstraints(
        modifier = modifier
            .widthIn(max = 500.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.paperBackground)
            .border(1.5.dp, palette.gridMajorLine, RoundedCornerShape(16.dp))
            .padding(6.dp)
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
                letters.forEach { letter ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter,
                            textAlign = TextAlign.Center,
                            fontSize = 11.sp,
                            lineHeight = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            fontWeight = FontWeight.Bold,
                            color = palette.axisText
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
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$row",
                                textAlign = TextAlign.Center,
                                fontSize = 11.sp,
                                lineHeight = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = FontWeight.Bold,
                                color = palette.axisText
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

                    // Podbarveni vysrafovanych poli okolo potopenych lodi (nejprve pod mrizku)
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

                    // Sesitovy okraj
                    drawLine(
                        color = palette.marginLine.copy(alpha = 0.5f),
                        start = Offset(1.5f, 0f),
                        end = Offset(1.5f, size.height),
                        strokeWidth = 2f
                    )

                    // Ctvereckovana mrizka 10x10
                    for (i in 0..GRID_SIZE) {
                        val pos = i * cell
                        val isMajor = (i == 0 || i == 5 || i == GRID_SIZE)
                        val lineCol = if (isMajor) palette.gridMajorLine else palette.gridLine
                        val strokeW = if (isMajor) 1.9f else 1.15f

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
                            strokeColor = strokeColor
                        )
                    }

                    // Nahled pretahovane lodi (Drag & Drop)
                    if (previewShip != null) {
                        drawPenShip(
                            ship = previewShip,
                            cell = cell,
                            fillColor = if (previewValid) palette.validFill else palette.conflictFill,
                            strokeColor = if (previewValid) palette.validGreen else palette.conflictRed
                        )
                    }

                    // Zvyrazneni posledniho vystrelu (pouze behem probihajici bitvy)
                    if (lastShotCoord != null && lastShotCoord.inBounds()) {
                        drawRect(
                            color = palette.selectedOutline.copy(alpha = 0.24f),
                            topLeft = Offset(lastShotCoord.x * cell, lastShotCoord.y * cell),
                            size = Size(cell, cell)
                        )
                    }

                    // Vykresleni zasahu, vody a dvojiteho srafovani okoli
                    for (y in 0 until GRID_SIZE) {
                        for (x in 0 until GRID_SIZE) {
                            val mark = BattleshipEngine.markAt(marks, x, y)
                            val left = x * cell
                            val top = y * cell
                            when (mark) {
                                CellMark.EMPTY -> Unit
                                CellMark.MISS -> {
                                    drawCircle(
                                        color = palette.missDot,
                                        radius = cell * 0.14f,
                                        center = Offset(left + cell * 0.5f, top + cell * 0.5f)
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
                                    val strokeW = (cell * 0.11f).coerceAtLeast(2.4f)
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
    strokeColor: Color
) {
    val cells = ship.cells().filter { it.inBounds() }
    val cellSet = cells.toSet()
    val borderStroke = (cell * 0.085f).coerceAtLeast(2.2f)
    val hatchStroke = (cell * 0.038f).coerceAtLeast(1.1f)

    for (c in cells) {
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
            color = strokeColor.copy(alpha = 0.42f),
            start = Offset(left + cell * 0.15f, top + cell * 0.55f),
            end = Offset(left + cell * 0.55f, top + cell * 0.15f),
            strokeWidth = hatchStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = strokeColor.copy(alpha = 0.42f),
            start = Offset(left + cell * 0.2f, top + cell * 0.85f),
            end = Offset(left + cell * 0.85f, top + cell * 0.2f),
            strokeWidth = hatchStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = strokeColor.copy(alpha = 0.42f),
            start = Offset(left + cell * 0.48f, top + cell * 0.88f),
            end = Offset(left + cell * 0.88f, top + cell * 0.48f),
            strokeWidth = hatchStroke,
            cap = StrokeCap.Round
        )

        if (Coord(c.x, c.y - 1) !in cellSet) {
            drawLine(
                color = strokeColor,
                start = Offset(left, top),
                end = Offset(right, top),
                strokeWidth = borderStroke,
                cap = StrokeCap.Round
            )
        }
        if (Coord(c.x, c.y + 1) !in cellSet) {
            drawLine(
                color = strokeColor,
                start = Offset(left, bottom),
                end = Offset(right, bottom),
                strokeWidth = borderStroke,
                cap = StrokeCap.Round
            )
        }
        if (Coord(c.x - 1, c.y) !in cellSet) {
            drawLine(
                color = strokeColor,
                start = Offset(left, top),
                end = Offset(left, bottom),
                strokeWidth = borderStroke,
                cap = StrokeCap.Round
            )
        }
        if (Coord(c.x + 1, c.y) !in cellSet) {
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
            .border(1.dp, palette.gridMajorLine, RoundedCornerShape(10.dp))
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
    sizeDp: Dp = 64.dp,
    accent: Color
) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val r = size.width * 0.2f
        drawRoundRect(
            color = accent.copy(alpha = 0.25f),
            topLeft = Offset(3f, 5f),
            size = Size(size.width - 4f, size.height - 4f),
            cornerRadius = CornerRadius(r, r)
        )
        drawRoundRect(
            color = Color(0xFFFDFEFF),
            topLeft = Offset(0f, 0f),
            size = Size(size.width - 4f, size.height - 4f),
            cornerRadius = CornerRadius(r, r)
        )
        drawRoundRect(
            color = accent,
            topLeft = Offset(0f, 0f),
            size = Size(size.width - 4f, size.height - 4f),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(width = 2.4f)
        )

        val box = size.width - 4f
        val dotR = box * 0.088f
        val c1 = box * 0.27f
        val c2 = box * 0.50f
        val c3 = box * 0.73f

        val pips = when (value.coerceIn(1, 6)) {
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
        for (p in pips) {
            drawCircle(color = Color(0xFF102A43), radius = dotR, center = p)
        }
    }
}
