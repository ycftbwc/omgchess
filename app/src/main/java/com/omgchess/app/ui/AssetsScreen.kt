package com.omgchess.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omgchess.app.assets.AssetsUiState

@Composable
fun AssetsScreen(
    assetsState: AssetsUiState,
    onBack: () -> Unit,
    onDownloadAll: () -> Unit,
    onDownloadStockfish: () -> Unit,
    onDownloadCerebellum: () -> Unit,
    onDownloadSyzygy: () -> Unit,
    onImportLocalBook: (Uri) -> Unit,
    onCancelDownload: () -> Unit
) {
    val bookPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportLocalBook(uri)
    }

    val isDownloading = assetsState.activeDownload != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OmgColors.BgDark)
            .systemBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(OmgColors.SurfaceDark)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = OmgColors.TextPrimary
                )
            }
            Text(
                text = "Engine, Book & Tablebases",
                color = OmgColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onDownloadAll,
                enabled = !isDownloading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OmgColors.AccentGreen,
                    contentColor = Color(0xFF0A140B)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Download All (Stockfish Dev + Cerebellum + Syzygy 3-5)", fontWeight = FontWeight.Bold)
            }

            val dl = assetsState.activeDownload
            if (dl != null) {
                Surface(
                    color = OmgColors.SurfaceAlt,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(dl.title, color = OmgColors.AccentAmber, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        if (dl.bytesTotal > 0L) {
                            val progress = (dl.bytesDone.toFloat() / dl.bytesTotal.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = OmgColors.AccentGreen
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = OmgColors.AccentGreen
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val sizeText = if (dl.bytesTotal > 0L) {
                            "${formatMb(dl.bytesDone)} / ${formatMb(dl.bytesTotal)}"
                        } else {
                            formatMb(dl.bytesDone)
                        }
                        val speedText = if (dl.speedBytesPerSec > 0L) " · ${formatMb(dl.speedBytesPerSec)}/s" else ""
                        Text(
                            text = "${dl.statusText} · $sizeText$speedText",
                            color = OmgColors.TextSecondary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = onCancelDownload) {
                            Text("Cancel Download", color = OmgColors.AccentRed)
                        }
                    }
                }
            }

            if (assetsState.lastError != null) {
                Surface(
                    color = Color(0xFF331B1B),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Error: ${assetsState.lastError}",
                        color = OmgColors.AccentRed,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else if (assetsState.lastMessage != null) {
                Surface(
                    color = Color(0xFF1A2B1D),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = assetsState.lastMessage,
                        color = OmgColors.AccentGreen,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // 1. Stockfish Testing (Dev)
            AssetCard(
                title = "1. Stockfish Testing (Latest Dev)",
                subtitle = "official-stockfish/Stockfish prerelease · Embedded NNUE · Universal ARM64/ARMv7",
                statusLine = if (assetsState.stockfishInstalled) {
                    "Installed: ${assetsState.stockfishName ?: "Stockfish"} (${assetsState.stockfishTag ?: "dev"}) · ${formatMb(assetsState.stockfishSizeBytes)}"
                } else {
                    "Not installed (~95 MB download)"
                },
                installed = assetsState.stockfishInstalled
            ) {
                Button(
                    onClick = onDownloadStockfish,
                    enabled = !isDownloading,
                    colors = ButtonDefaults.buttonColors(containerColor = OmgColors.SurfaceAlt)
                ) {
                    Text(if (assetsState.stockfishInstalled) "Check / Update Dev" else "Download Stockfish Dev")
                }
            }

            // 2. Cerebellum Opening Book
            AssetCard(
                title = "2. Cerebellum Opening Book",
                subtitle = "Cerebellum3Merge.bin (Polyglot) · Verified GM/Engine book graph",
                statusLine = if (assetsState.cerebellumInstalled) {
                    "Installed: ${formatMb(assetsState.cerebellumSizeBytes)} · ${assetsState.cerebellumStartMoves} startpos moves"
                } else {
                    "Not installed"
                },
                installed = assetsState.cerebellumInstalled
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onDownloadCerebellum,
                        enabled = !isDownloading,
                        colors = ButtonDefaults.buttonColors(containerColor = OmgColors.SurfaceAlt)
                    ) {
                        Text(if (assetsState.cerebellumInstalled) "Re-download" else "Download Cerebellum")
                    }
                    OutlinedButton(
                        onClick = { bookPicker.launch(arrayOf("*/*")) },
                        enabled = !isDownloading
                    ) {
                        Text("Import .bin")
                    }
                }
            }

            // 3. Syzygy 3-5 Piece Tablebases
            AssetCard(
                title = "3. Syzygy 3-5 Piece Tablebases",
                subtitle = "tablebase.lichess.ovh · 145 WDL + 145 DTZ (290 files, ~938 MB) · Resumable + SHA-256",
                statusLine = "${assetsState.syzygyFileCount} / ${assetsState.syzygyTotalExpectedCount} files · ${formatMb(assetsState.syzygyBytesOnDisk)} on internal storage",
                installed = assetsState.syzygyFileCount >= assetsState.syzygyTotalExpectedCount
            ) {
                Button(
                    onClick = onDownloadSyzygy,
                    enabled = !isDownloading,
                    colors = ButtonDefaults.buttonColors(containerColor = OmgColors.SurfaceAlt)
                ) {
                    Text(
                        when {
                            assetsState.syzygyFileCount >= assetsState.syzygyTotalExpectedCount -> "Verify / Re-sync"
                            assetsState.syzygyFileCount > 0 -> "Resume Download (4x)"
                            else -> "Download Syzygy 3-5"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AssetCard(
    title: String,
    subtitle: String,
    statusLine: String,
    installed: Boolean,
    actions: @Composable () -> Unit
) {
    Surface(
        color = OmgColors.SurfaceDark,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, color = OmgColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, color = OmgColors.TextSecondary, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = statusLine,
                color = if (installed) OmgColors.AccentGreen else OmgColors.AccentAmber,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(8.dp))
            actions()
        }
    }
}

private fun formatMb(bytes: Long): String = "%.1f MB".format(bytes / (1024.0 * 1024.0))
