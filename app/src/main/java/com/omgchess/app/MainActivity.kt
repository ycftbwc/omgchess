package com.omgchess.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omgchess.app.game.GameViewModel
import com.omgchess.app.ui.AssetsScreen
import com.omgchess.app.ui.MainScreen
import com.omgchess.app.ui.NewGameDialog
import com.omgchess.app.ui.OmgChessTheme
import com.omgchess.app.ui.SettingsDialog

class MainActivity : ComponentActivity() {

    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OmgChessTheme {
                val gameState by viewModel.gameState.collectAsStateWithLifecycle()
                val assetsState by viewModel.assetsState.collectAsStateWithLifecycle()
                val settings by viewModel.settingsState.collectAsStateWithLifecycle()

                var showAssets by rememberSaveable { mutableStateOf(false) }
                var showNewGame by rememberSaveable { mutableStateOf(false) }
                var showSettings by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(settings.keepScreenOn) {
                    if (settings.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                if (showAssets) {
                    BackHandler { showAssets = false }
                    AssetsScreen(
                        assetsState = assetsState,
                        onBack = { showAssets = false },
                        onDownloadAll = viewModel::downloadAllAssets,
                        onDownloadStockfish = viewModel::downloadStockfish,
                        onDownloadCerebellum = viewModel::downloadCerebellum,
                        onDownloadSyzygy = viewModel::downloadSyzygy,
                        onImportLocalBook = viewModel::importLocalBook,
                        onCancelDownload = viewModel::cancelAssetDownload
                    )
                } else {
                    MainScreen(
                        gameState = gameState,
                        assetsState = assetsState,
                        settings = settings,
                        onHumanMove = viewModel::onHumanMove,
                        onUndo = viewModel::undoMovePair,
                        onMoveNow = viewModel::moveNow,
                        onFlipBoard = viewModel::flipBoard,
                        onResign = viewModel::resign,
                        onOpenNewGame = { showNewGame = true },
                        onOpenAssets = { showAssets = true },
                        onOpenSettings = { showSettings = true },
                        onSelectReviewPly = viewModel::selectReviewPly
                    )
                }

                if (showNewGame) {
                    NewGameDialog(
                        currentTimeControl = gameState.timeControl,
                        onDismiss = { showNewGame = false },
                        onStartGame = { side, tc ->
                            showNewGame = false
                            viewModel.newGame(side, tc)
                        }
                    )
                }

                if (showSettings) {
                    SettingsDialog(
                        settings = settings,
                        hardware = viewModel.hardware,
                        onDismiss = { showSettings = false },
                        onSave = { updated ->
                            showSettings = false
                            viewModel.updateSettings { updated }
                        }
                    )
                }
            }
        }
    }
}
