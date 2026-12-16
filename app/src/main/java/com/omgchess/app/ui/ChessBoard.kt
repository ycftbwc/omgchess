package com.omgchess.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.omgchess.app.R
import com.omgchess.app.chess.Color as ChessColor
import com.omgchess.app.chess.Move
import com.omgchess.app.chess.Piece
import com.omgchess.app.chess.PieceType
import com.omgchess.app.chess.Position
import com.omgchess.app.chess.Squares
import com.omgchess.app.data.BoardTheme
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun ChessBoard(
    position: Position,
    lastMove: Move?,
    flipped: Boolean,
    interactive: Boolean,
    boardTheme: BoardTheme,
    onMove: (Move) -> Unit,
    modifier: Modifier = Modifier
) {
    val legalMoves = remember(position, interactive) {
        if (interactive) position.generateLegalMoves() else emptyList()
    }
    var selectedSq by remember(position) { mutableStateOf<Int?>(null) }
    var draggingSq by remember { mutableStateOf<Int?>(null) }
    var dragPosPx by remember { mutableStateOf(Offset.Zero) }
    var pendingPromo by remember(position) { mutableStateOf<Pair<Int, Int>?>(null) }

    val latestPosition by rememberUpdatedState(position)
    val latestLegal by rememberUpdatedState(legalMoves)
    val latestFlipped by rememberUpdatedState(flipped)
    val latestInteractive by rememberUpdatedState(interactive)
    val latestOnMove by rememberUpdatedState(onMove)

    val (lightColor, darkColor) = remember(boardTheme) {
        when (boardTheme) {
            BoardTheme.GREEN -> Color(0xFFEEEED2) to Color(0xFF769656)
            BoardTheme.BROWN -> Color(0xFFF0D9B5) to Color(0xFFB58863)
            BoardTheme.BLUE -> Color(0xFFDEE3E6) to Color(0xFF8CA2AD)
        }
    }

    val targetsForSelected = remember(selectedSq, legalMoves) {
        val sel = selectedSq ?: return@remember emptySet<Int>()
        legalMoves.filter { it.from == sel }.map { it.to }.toSet()
    }

    val checkKingSq = remember(position) {
        if (position.isInCheck(position.sideToMove)) position.kingSquare(position.sideToMove) else -1
    }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .pointerInput(Unit) {
                val dragThresholdPx = 8.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestInteractive) {
                        selectedSq = null
                        return@awaitEachGesture
                    }

                    val boardSizePx = size.width.toFloat()
                    if (boardSizePx <= 0f) return@awaitEachGesture
                    val sqSize = boardSizePx / 8f

                    fun offsetToSq(pos: Offset): Int? {
                        val col = (pos.x / sqSize).toInt()
                        val row = (pos.y / sqSize).toInt()
                        if (col !in 0..7 || row !in 0..7) return null
                        val file = if (latestFlipped) 7 - col else col
                        val rank = if (latestFlipped) row else 7 - row
                        return Squares.of(file, rank)
                    }

                    val downSq = offsetToSq(down.position) ?: return@awaitEachGesture
                    val curLegal = latestLegal
                    val curPos = latestPosition

                    val pieceAtDown = curPos.pieceAt(downSq)
                    val isOwnPiece = pieceAtDown != null && pieceAtDown.color == curPos.sideToMove
                    val canMoveFromDown = isOwnPiece && curLegal.any { it.from == downSq }

                    val prevSelected = selectedSq
                    val isTapMoveTarget = prevSelected != null && curLegal.any { it.from == prevSelected && it.to == downSq }

                    var isDragging = false
                    if (canMoveFromDown) {
                        selectedSq = downSq
                        dragPosPx = down.position
                    }

                    var lastPos = down.position
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null) break
                        if (!change.pressed) {
                            lastPos = change.position
                            change.consume()
                            break
                        }
                        lastPos = change.position
                        if (canMoveFromDown) {
                            val dist = hypot(
                                (lastPos.x - down.position.x).toDouble(),
                                (lastPos.y - down.position.y).toDouble()
                            ).toFloat()
                            if (dist > dragThresholdPx) {
                                isDragging = true
                                draggingSq = downSq
                            }
                            if (isDragging) {
                                dragPosPx = lastPos
                                change.consume()
                            }
                        }
                    }

                    val upSq = offsetToSq(lastPos)
                    draggingSq = null

                    if (isDragging && canMoveFromDown && upSq != null && upSq != downSq) {
                        val matches = curLegal.filter { it.from == downSq && it.to == upSq }
                        if (matches.isNotEmpty()) {
                            selectedSq = null
                            if (matches.size > 1) {
                                pendingPromo = downSq to upSq
                            } else {
                                latestOnMove(matches.first())
                            }
                        }
                    } else if (isTapMoveTarget && prevSelected != null && (!canMoveFromDown || upSq == downSq)) {
                        val matches = curLegal.filter { it.from == prevSelected && it.to == downSq }
                        if (matches.isNotEmpty()) {
                            selectedSq = null
                            if (matches.size > 1) {
                                pendingPromo = prevSelected to downSq
                            } else {
                                latestOnMove(matches.first())
                            }
                        }
                    } else if (!canMoveFromDown && !isTapMoveTarget) {
                        selectedSq = null
                    }
                }
            }
    ) {
        val boardPx = with(LocalDensity.current) { maxWidth.toPx() }
        val sqPx = boardPx / 8f
        val sqDp = maxWidth / 8f

        // 1. Board squares, highlights, legal dots, coordinates
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellSize = size.width / 8f
            val coordPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textSize = cellSize * 0.22f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }

            for (row in 0..7) {
                for (col in 0..7) {
                    val file = if (flipped) 7 - col else col
                    val rank = if (flipped) row else 7 - row
                    val sq = Squares.of(file, rank)
                    val isLight = ((file + rank) and 1) != 0
                    val topLeft = Offset(col * cellSize, row * cellSize)

                    drawRect(
                        color = if (isLight) lightColor else darkColor,
                        topLeft = topLeft,
                        size = Size(cellSize, cellSize)
                    )

                    if (lastMove != null && (sq == lastMove.from || sq == lastMove.to)) {
                        drawRect(
                            color = Color(0x66F7EC59),
                            topLeft = topLeft,
                            size = Size(cellSize, cellSize)
                        )
                    }

                    if (sq == selectedSq) {
                        drawRect(
                            color = Color(0x7056B847),
                            topLeft = topLeft,
                            size = Size(cellSize, cellSize)
                        )
                    }

                    if (sq == checkKingSq) {
                        drawRect(
                            color = Color(0x99E53935),
                            topLeft = topLeft,
                            size = Size(cellSize, cellSize)
                        )
                    }

                    if (sq in targetsForSelected) {
                        val center = Offset(topLeft.x + cellSize / 2f, topLeft.y + cellSize / 2f)
                        if (position.pieceAt(sq) != null) {
                            drawCircle(
                                color = Color(0x66111417),
                                radius = cellSize * 0.44f,
                                center = center,
                                style = Stroke(width = cellSize * 0.1f)
                            )
                        } else {
                            drawCircle(
                                color = Color(0x55111417),
                                radius = cellSize * 0.16f,
                                center = center
                            )
                        }
                    }

                    // Rank labels along left edge (col == 0)
                    if (col == 0) {
                        coordPaint.color = if (isLight) 0xFF4F6738.toInt() else 0xFFD9DFC6.toInt()
                        drawContext.canvas.nativeCanvas.drawText(
                            ('1'.code + rank).toChar().toString(),
                            topLeft.x + cellSize * 0.07f,
                            topLeft.y + cellSize * 0.25f,
                            coordPaint
                        )
                    }

                    // File labels along bottom edge (row == 7)
                    if (row == 7) {
                        coordPaint.color = if (isLight) 0xFF4F6738.toInt() else 0xFFD9DFC6.toInt()
                        drawContext.canvas.nativeCanvas.drawText(
                            ('a'.code + file).toChar().toString(),
                            topLeft.x + cellSize * 0.77f,
                            topLeft.y + cellSize * 0.92f,
                            coordPaint
                        )
                    }
                }
            }
        }

        // 2. Stationary pieces
        for (sq in 0..63) {
            if (sq == draggingSq) continue
            val piece = position.pieceAt(sq) ?: continue
            val file = Squares.file(sq)
            val rank = Squares.rank(sq)
            val col = if (flipped) 7 - file else file
            val row = if (flipped) rank else 7 - rank

            Image(
                painter = painterResource(pieceDrawableRes(piece)),
                contentDescription = null,
                modifier = Modifier
                    .offset { IntOffset((col * sqPx).roundToInt(), (row * sqPx).roundToInt()) }
                    .size(sqDp)
                    .padding(2.dp)
            )
        }

        // 3. Lifted piece under finger while dragging
        val activeDragSq = draggingSq
        if (activeDragSq != null) {
            val piece = position.pieceAt(activeDragSq)
            if (piece != null) {
                val liftedPx = sqPx * 1.25f
                Image(
                    painter = painterResource(pieceDrawableRes(piece)),
                    contentDescription = null,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (dragPosPx.x - liftedPx / 2f).roundToInt(),
                                (dragPosPx.y - liftedPx / 2f).roundToInt()
                            )
                        }
                        .size(sqDp * 1.25f)
                )
            }
        }

        // 4. Promotion picker overlay
        val promoPair = pendingPromo
        if (promoPair != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
                    .clickable { pendingPromo = null },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OmgColors.SurfaceDark,
                    modifier = Modifier.border(1.dp, OmgColors.BorderSubtle, RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val promoColor = position.sideToMove
                        for (pt in listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(OmgColors.SurfaceAlt, RoundedCornerShape(8.dp))
                                    .clickable {
                                        val move = Move(promoPair.first, promoPair.second, pt)
                                        pendingPromo = null
                                        onMove(move)
                                    }
                                    .padding(6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(pieceDrawableRes(Piece(promoColor, pt))),
                                    contentDescription = pt.name,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@DrawableRes
fun pieceDrawableRes(piece: Piece): Int = when (piece.color) {
    ChessColor.WHITE -> when (piece.type) {
        PieceType.PAWN -> R.drawable.piece_wp
        PieceType.KNIGHT -> R.drawable.piece_wn
        PieceType.BISHOP -> R.drawable.piece_wb
        PieceType.ROOK -> R.drawable.piece_wr
        PieceType.QUEEN -> R.drawable.piece_wq
        PieceType.KING -> R.drawable.piece_wk
    }
    ChessColor.BLACK -> when (piece.type) {
        PieceType.PAWN -> R.drawable.piece_bp
        PieceType.KNIGHT -> R.drawable.piece_bn
        PieceType.BISHOP -> R.drawable.piece_bb
        PieceType.ROOK -> R.drawable.piece_br
        PieceType.QUEEN -> R.drawable.piece_bq
        PieceType.KING -> R.drawable.piece_bk
    }
}
