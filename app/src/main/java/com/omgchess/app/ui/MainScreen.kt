package com.omgchess.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omgchess.app.assets.AssetsUiState
import com.omgchess.app.chess.Color as ChessColor
import com.omgchess.app.chess.Move
import com.omgchess.app.data.AppSettings
import com.omgchess.app.game.GameUiState
import com.omgchess.app.game.TimeControl

@Composable
fun MainScreen(
    gameState: GameUiState,
    assetsState: AssetsUiState,
    settings: AppSettings,
    onHumanMove: (Move) -> Unit,
    onUndo: () -> Unit,
    onMoveNow: () -> Unit,
    onFlipBoard: () -> Unit,
    onResign: () -> Unit,
    onOpenNewGame: () -> Unit,
    onOpenAssets: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectReviewPly: (Int?) -> Unit
) {
    val topColor = if (gameState.flipped) ChessColor.WHITE else ChessColor.BLACK
    val bottomColor = topColor.opposite()

    val materialDiff = gameState.displayedPosition.materialDiffPawns()
    val moveListState = rememberLazyListState()

    LaunchedEffect(gameState.moves.size) {
        if (gameState.moves.isNotEmpty() && gameState.reviewPly == null) {
            moveListState.animateScrollToItem((gameState.moves.size - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OmgColors.BgDark)
            .systemBarsPadding()
    ) {
        // 1. Compact Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "omgchess",
                color = OmgColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(8.dp))
            StatusBadge("SF", assetsState.stockfishInstalled, onOpenAssets)
            Spacer(modifier = Modifier.width(4.dp))
            StatusBadge("Book", assetsState.cerebellumInstalled && settings.bookEnabled, onOpenAssets)
            Spacer(modifier = Modifier.width(4.dp))
            StatusBadge(
                if (assetsState.syzygyFileCount > 0) "TB${assetsState.syzygyFileCount}" else "TB",
                assetsState.syzygyFileCount >= 290 && settings.syzygyEnabled,
                onOpenAssets,
                partial = assetsState.syzygyFileCount in 1..289
            )
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = onOpenNewGame, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Add, contentDescription = "New Game", tint = OmgColors.TextPrimary)
            }
            IconButton(onClick = onOpenAssets, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.CloudDownload, contentDescription = "Assets", tint = OmgColors.TextPrimary)
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = OmgColors.TextPrimary)
            }
        }

        // Inline setup prompt when Stockfish is not installed
        if (!assetsState.stockfishInstalled) {
            Surface(
                color = Color(0xFF2B2314),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .clickable(onClick = onOpenAssets),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "Stockfish Dev not installed · Tap here to download in Assets",
                    color = OmgColors.AccentAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        // 2. Top Player Bar
        PlayerBar(
            color = topColor,
            isHuman = topColor == gameState.humanColor,
            engineName = settings.installedSfName ?: "Stockfish Dev",
            timeMs = if (topColor == ChessColor.WHITE) gameState.whiteTimeMs else gameState.blackTimeMs,
            isActiveTurn = !gameState.status.isOver && gameState.livePosition.sideToMove == topColor,
            isThinking = gameState.engineThinking && topColor != gameState.humanColor,
            isPondering = gameState.enginePondering && topColor != gameState.humanColor,
            ponderSan = gameState.ponderTargetSan,
            materialAdvantage = if (topColor == ChessColor.WHITE) materialDiff else -materialDiff,
            timeControl = gameState.timeControl
        )

        // 3. Chessboard (1:1 full width)
        ChessBoard(
            position = gameState.displayedPosition,
            lastMove = gameState.displayedLastMove,
            flipped = gameState.flipped,
            interactive = gameState.isHumanTurn && !gameState.isReviewingHistory,
            boardTheme = settings.boardTheme,
            onMove = onHumanMove,
            modifier = Modifier.fillMaxWidth()
        )

        // 4. Bottom Player Bar
        PlayerBar(
            color = bottomColor,
            isHuman = bottomColor == gameState.humanColor,
            engineName = settings.installedSfName ?: "Stockfish Dev",
            timeMs = if (bottomColor == ChessColor.WHITE) gameState.whiteTimeMs else gameState.blackTimeMs,
            isActiveTurn = !gameState.status.isOver && gameState.livePosition.sideToMove == bottomColor,
            isThinking = gameState.engineThinking && bottomColor != gameState.humanColor,
            isPondering = gameState.enginePondering && bottomColor != gameState.humanColor,
            ponderSan = gameState.ponderTargetSan,
            materialAdvantage = if (bottomColor == ChessColor.WHITE) materialDiff else -materialDiff,
            timeControl = gameState.timeControl
        )

        // 5. Move List Strip & Game Result Banner
        if (gameState.status.isOver) {
            Surface(
                color = OmgColors.SurfaceAlt,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                shape = RoundedCornerShape(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = gameState.status.label,
                        color = OmgColors.AccentAmber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "New Game",
                        color = OmgColors.AccentGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(onClick = onOpenNewGame)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .background(OmgColors.SurfaceDark)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (gameState.isReviewingHistory) {
                Text(
                    text = "Live",
                    color = OmgColors.AccentAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(OmgColors.SurfaceAlt, RoundedCornerShape(4.dp))
                        .clickable { onSelectReviewPly(null) }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            if (gameState.moves.isEmpty()) {
                Text(
                    text = "Tap or drag a piece to start (${gameState.timeControl.label})",
                    color = OmgColors.TextSecondary,
                    fontSize = 12.sp
                )
            } else {
                LazyRow(
                    state = moveListState,
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(gameState.moves) { idx, rec ->
                        val ply = idx + 1
                        val isSelected = (gameState.reviewPly == ply) ||
                            (gameState.reviewPly == null && ply == gameState.moves.size)
                        val moveNum = if (ply % 2 == 1) "${(ply + 1) / 2}." else ""
                        Text(
                            text = "$moveNum${rec.san}",
                            color = if (isSelected) OmgColors.BgDark else OmgColors.TextPrimary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isSelected) OmgColors.AccentGreen else Color.Transparent)
                                .clickable { onSelectReviewPly(ply) }
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // 6. DroidFish-Style Engine Info Bar
        Surface(
            color = OmgColors.BgDark,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Column(verticalArrangement = Arrangement.Center) {
                if (gameState.engineError != null) {
                    Text(
                        text = gameState.engineError,
                        color = OmgColors.AccentRed,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (settings.showEvalAndPv) {
                    if (gameState.bookInfoText != null) {
                        Text(
                            text = gameState.bookInfoText,
                            color = OmgColors.AccentGreen,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        val info = gameState.thinkingInfo
                        val statsLine = buildString {
                            if (gameState.formattedEval.isNotEmpty()) append(gameState.formattedEval)
                            if (info != null && info.depth > 0) {
                                if (isNotEmpty()) append("  ")
                                append("d${info.depth}/${info.selDepth}")
                            }
                            if (info != null && info.nps > 0L) {
                                if (isNotEmpty()) append("  ")
                                append(formatNps(info.nps))
                            }
                            if (info != null && info.tbHits > 0L) {
                                if (isNotEmpty()) append("  ")
                                append("TB:${info.tbHits}")
                            }
                            if (gameState.enginePondering && gameState.ponderTargetSan != null) {
                                if (isNotEmpty()) append("  ")
                                append("Ponder(${gameState.ponderTargetSan})")
                            }
                        }
                        Text(
                            text = statsLine.ifEmpty { "Ready · ${settings.threads}T / ${settings.hashMb}MB" },
                            color = if (gameState.engineThinking) OmgColors.AccentAmber else OmgColors.TextPrimary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (gameState.formattedPv.isNotEmpty()) {
                            Text(
                                text = gameState.formattedPv,
                                color = OmgColors.TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (gameState.engineThinking) "Engine thinking..." else "Eval hidden · ${settings.threads}T / ${settings.hashMb}MB",
                        color = OmgColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // 7. Tactile DroidFish Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(OmgColors.SurfaceDark)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            ActionBarButton(Icons.Default.Undo, "Undo", enabled = gameState.moves.isNotEmpty(), onClick = onUndo)
            ActionBarButton(Icons.Default.FastForward, "Move", enabled = gameState.engineThinking, onClick = onMoveNow)
            ActionBarButton(Icons.Default.Flip, "Flip", enabled = true, onClick = onFlipBoard)
            if (gameState.status.isOver) {
                ActionBarButton(Icons.Default.Add, "New", enabled = true, onClick = onOpenNewGame)
            } else {
                ActionBarButton(Icons.Default.Flag, "Resign", enabled = gameState.moves.isNotEmpty(), onClick = onResign)
            }
            ActionBarButton(Icons.Default.CloudDownload, "Assets", enabled = true, onClick = onOpenAssets)
        }
    }
}

@Composable
private fun StatusBadge(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    partial: Boolean = false
) {
    val color = when {
        active -> OmgColors.AccentGreen
        partial -> OmgColors.AccentAmber
        else -> OmgColors.TextSecondary
    }
    Text(
        text = label,
        color = color,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    )
}

@Composable
private fun PlayerBar(
    color: ChessColor,
    isHuman: Boolean,
    engineName: String,
    timeMs: Long,
    isActiveTurn: Boolean,
    isThinking: Boolean,
    isPondering: Boolean,
    ponderSan: String?,
    materialAdvantage: Int,
    timeControl: TimeControl
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isActiveTurn) OmgColors.SurfaceAlt else OmgColors.SurfaceDark)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(if (color == ChessColor.WHITE) Color(0xFFF5F5F5) else Color(0xFF1F2227))
                .border(1.dp, OmgColors.TextSecondary, CircleShape)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (isHuman) "You" else engineName,
            color = OmgColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (materialAdvantage > 0) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "+$materialAdvantage",
                color = OmgColors.AccentGreen,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (isThinking) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Thinking",
                color = OmgColors.AccentAmber,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        } else if (isPondering && ponderSan != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Ponder $ponderSan",
                color = OmgColors.TextSecondary,
                fontSize = 11.sp
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        val clockText = if (timeControl is TimeControl.FixedMoveTime && !isHuman && !isThinking) {
            "${timeControl.moveTimeMs / 1000L}s/mv"
        } else {
            formatClock(timeMs)
        }
        Text(
            text = clockText,
            color = when {
                isActiveTurn && timeMs < 20_000L -> OmgColors.AccentRed
                isActiveTurn -> OmgColors.TextPrimary
                else -> OmgColors.TextSecondary
            },
            fontSize = 15.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ActionBarButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val tint = if (enabled) OmgColors.TextPrimary else OmgColors.TextSecondary.copy(alpha = 0.4f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(text = label, color = tint, fontSize = 10.sp)
    }
}

private fun formatClock(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSec = clamped / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return if (clamped < 20_000L) {
        val tenths = (clamped % 1000L) / 100L
        "%d:%02d.%d".format(mins, secs, tenths)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}

private fun formatNps(nps: Long): String = when {
    nps >= 1_000_000L -> "%.2fMn/s".format(nps / 1_000_000.0)
    nps >= 1_000L -> "%dk/s".format(nps / 1_000L)
    else -> "${nps}n/s"
}
