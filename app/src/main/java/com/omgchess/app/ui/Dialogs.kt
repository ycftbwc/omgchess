package com.omgchess.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omgchess.app.book.BookSelectionMode
import com.omgchess.app.data.AppSettings
import com.omgchess.app.data.BoardTheme
import com.omgchess.app.engine.HardwareProfile
import com.omgchess.app.game.SideChoice
import com.omgchess.app.game.TimeControl
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewGameDialog(
    currentTimeControl: TimeControl,
    onDismiss: () -> Unit,
    onStartGame: (SideChoice, TimeControl) -> Unit
) {
    var selectedSide by remember { mutableStateOf(SideChoice.WHITE) }
    var selectedTc by remember { mutableStateOf(currentTimeControl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OmgColors.SurfaceDark,
        title = { Text("New Match vs Stockfish", color = OmgColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Play as", color = OmgColors.TextSecondary, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (side in SideChoice.entries) {
                        val active = selectedSide == side
                        Text(
                            text = side.label,
                            color = if (active) OmgColors.BgDark else OmgColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) OmgColors.AccentGreen else OmgColors.SurfaceAlt)
                                .clickable { selectedSide = side }
                                .padding(vertical = 8.dp)
                                .let { it },
                            fontSize = 13.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }

                Text("Time Control", color = OmgColors.TextSecondary, fontSize = 13.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (tc in TimeControl.PRESETS) {
                        val active = selectedTc == tc
                        Text(
                            text = tc.label,
                            color = if (active) OmgColors.BgDark else OmgColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) OmgColors.AccentGreen else OmgColors.SurfaceAlt)
                                .clickable { selectedTc = tc }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onStartGame(selectedSide, selectedTc) }) {
                Text("Start Match")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SettingsDialog(
    settings: AppSettings,
    hardware: HardwareProfile,
    onDismiss: () -> Unit,
    onSave: (AppSettings) -> Unit
) {
    var threads by remember(settings) { mutableIntStateOf(settings.threads) }
    var hashMb by remember(settings) { mutableIntStateOf(settings.hashMb) }
    var ponder by remember(settings) { mutableStateOf(settings.ponderEnabled) }
    var bookEnabled by remember(settings) { mutableStateOf(settings.bookEnabled) }
    var bookMode by remember(settings) { mutableStateOf(settings.bookMode) }
    var syzygyEnabled by remember(settings) { mutableStateOf(settings.syzygyEnabled) }
    var syzygyDepth by remember(settings) { mutableIntStateOf(settings.syzygyProbeDepth) }
    var moveOverhead by remember(settings) { mutableIntStateOf(settings.moveOverheadMs) }
    var showEval by remember(settings) { mutableStateOf(settings.showEvalAndPv) }
    var keepScreenOn by remember(settings) { mutableStateOf(settings.keepScreenOn) }
    var boardTheme by remember(settings) { mutableStateOf(settings.boardTheme) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OmgColors.SurfaceDark,
        title = { Text("Engine & UI Settings", color = OmgColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Threads: $threads / ${hardware.maxThreads} cores", color = OmgColors.TextPrimary, fontSize = 13.sp)
                if (hardware.maxThreads > 1) {
                    Slider(
                        value = threads.toFloat(),
                        onValueChange = { threads = it.roundToInt().coerceIn(1, hardware.maxThreads) },
                        valueRange = 1f..hardware.maxThreads.toFloat(),
                        steps = (hardware.maxThreads - 2).coerceAtLeast(0)
                    )
                }

                Text("Hash Table: $hashMb MB (RAM ${hardware.totalRamMb} MB)", color = OmgColors.TextPrimary, fontSize = 13.sp)
                Slider(
                    value = hashMb.toFloat(),
                    onValueChange = {
                        val stepped = (it.roundToInt() / 64) * 64
                        hashMb = stepped.coerceIn(64, hardware.maxHashMb)
                    },
                    valueRange = 64f..hardware.maxHashMb.toFloat()
                )

                Text("Move Overhead: ${moveOverhead}ms", color = OmgColors.TextPrimary, fontSize = 13.sp)
                Slider(
                    value = moveOverhead.toFloat(),
                    onValueChange = { moveOverhead = (it.roundToInt() / 5) * 5 },
                    valueRange = 0f..200f
                )

                SwitchRow("Ponder (think on your turn)", ponder) { ponder = it }
                SwitchRow("Use Cerebellum Opening Book", bookEnabled) { bookEnabled = it }

                if (bookEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (mode in BookSelectionMode.entries) {
                            val active = bookMode == mode
                            val label = if (mode == BookSelectionMode.BEST_ONLY) "Best Move (Max Strength)" else "Weighted Top"
                            Text(
                                text = label,
                                color = if (active) OmgColors.BgDark else OmgColors.TextPrimary,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) OmgColors.AccentGreen else OmgColors.SurfaceAlt)
                                    .clickable { bookMode = mode }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                SwitchRow("Use Syzygy 3-5 Tablebases", syzygyEnabled) { syzygyEnabled = it }
                if (syzygyEnabled) {
                    Text("Syzygy Probe Depth: $syzygyDepth", color = OmgColors.TextPrimary, fontSize = 13.sp)
                    Slider(
                        value = syzygyDepth.toFloat(),
                        onValueChange = { syzygyDepth = it.roundToInt().coerceIn(1, 12) },
                        valueRange = 1f..12f,
                        steps = 10
                    )
                }

                SwitchRow("Show Eval & PV Line", showEval) { showEval = it }
                SwitchRow("Keep Screen On", keepScreenOn) { keepScreenOn = it }

                Spacer(modifier = Modifier.height(2.dp))
                Text("Board Theme", color = OmgColors.TextSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (theme in BoardTheme.entries) {
                        val active = boardTheme == theme
                        Text(
                            text = theme.label,
                            color = if (active) OmgColors.BgDark else OmgColors.TextPrimary,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) OmgColors.AccentGreen else OmgColors.SurfaceAlt)
                                .clickable { boardTheme = theme }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        settings.copy(
                            threads = threads,
                            hashMb = hashMb,
                            ponderEnabled = ponder,
                            bookEnabled = bookEnabled,
                            bookMode = bookMode,
                            syzygyEnabled = syzygyEnabled,
                            syzygyProbeDepth = syzygyDepth,
                            moveOverheadMs = moveOverhead,
                            showEvalAndPv = showEval,
                            keepScreenOn = keepScreenOn,
                            boardTheme = boardTheme
                        )
                    )
                }
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = OmgColors.TextPrimary,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
