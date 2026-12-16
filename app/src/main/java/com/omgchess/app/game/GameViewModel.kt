package com.omgchess.app.game

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.omgchess.app.assets.AssetPaths
import com.omgchess.app.assets.AssetRepository
import com.omgchess.app.assets.AssetsUiState
import com.omgchess.app.book.PolyglotBook
import com.omgchess.app.chess.Color
import com.omgchess.app.chess.GameStatus
import com.omgchess.app.chess.Move
import com.omgchess.app.chess.Position
import com.omgchess.app.data.AppSettings
import com.omgchess.app.data.SettingsRepository
import com.omgchess.app.engine.EngineConfig
import com.omgchess.app.engine.EngineForegroundService
import com.omgchess.app.engine.EngineState
import com.omgchess.app.engine.GoParams
import com.omgchess.app.engine.HardwareProfile
import com.omgchess.app.engine.HardwareProfiler
import com.omgchess.app.engine.StockfishEngine
import com.omgchess.app.engine.ThinkingInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

class GameViewModel(application: Application) : AndroidViewModel(application) {

    val hardware: HardwareProfile = HardwareProfiler.detect(application)
    private val settingsRepo = SettingsRepository(application, hardware)
    private val assetPaths = AssetPaths(application)
    val assetRepo = AssetRepository(application, assetPaths, settingsRepo)
    private val engine = StockfishEngine()

    val settingsState: StateFlow<AppSettings> = settingsRepo.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings(
            threads = hardware.defaultThreads,
            hashMb = hardware.defaultHashMb
        )
    )

    val assetsState: StateFlow<AssetsUiState> = assetRepo.state

    private val _gameState = MutableStateFlow(GameUiState())
    val gameState: StateFlow<GameUiState> = _gameState.asStateFlow()

    private var engineJob: Job? = null
    private var clockJob: Job? = null
    private var ponderedMoveUci: String? = null
    private var ponderedStartPosition: Position? = null
    private val repetitionCounts = HashMap<String, Int>()
    private var activeTurnClockMarkMs: Long = 0L

    init {
        repetitionCounts[Position.STARTPOS.repetitionKey()] = 1
        startClockLoop()
        viewModelScope.launch {
            assetRepo.refreshInventory()
            warmupEngineIfInstalled()
        }
    }

    fun warmupEngineIfInstalled() {
        viewModelScope.launch {
            val bin = assetPaths.engineBinary
            if (!bin.isFile || bin.length() < 100_000L) return@launch
            val cfg = buildEngineConfig(settingsState.value)
            runCatching {
                engine.start(bin.absolutePath, cfg)
            }.onFailure { err ->
                _gameState.update { it.copy(engineError = err.message) }
            }
        }
    }

    fun newGame(sideChoice: SideChoice, timeControl: TimeControl) {
        viewModelScope.launch {
            cancelEngineWork()
            val humanColor = when (sideChoice) {
                SideChoice.WHITE -> Color.WHITE
                SideChoice.BLACK -> Color.BLACK
                SideChoice.RANDOM -> if (Random.nextBoolean()) Color.WHITE else Color.BLACK
            }
            val initialClockMs = when (timeControl) {
                is TimeControl.Fischer -> timeControl.initialMs
                is TimeControl.FixedMoveTime -> timeControl.moveTimeMs
            }

            repetitionCounts.clear()
            repetitionCounts[Position.STARTPOS.repetitionKey()] = 1
            activeTurnClockMarkMs = SystemClock.elapsedRealtime()

            _gameState.value = GameUiState(
                livePosition = Position.STARTPOS,
                humanColor = humanColor,
                flipped = humanColor == Color.BLACK,
                timeControl = timeControl,
                whiteTimeMs = initialClockMs,
                blackTimeMs = initialClockMs,
                status = GameStatus.ONGOING,
                moves = emptyList(),
                reviewPly = null
            )

            val bin = assetPaths.engineBinary
            if (bin.isFile) {
                runCatching { engine.newGame(bin.absolutePath, buildEngineConfig(settingsState.value)) }
            }

            if (humanColor == Color.BLACK) {
                triggerEngineTurn()
            }
        }
    }

    fun onHumanMove(move: Move) {
        val current = _gameState.value
        if (current.status.isOver) return
        if (current.livePosition.sideToMove != current.humanColor) return

        val legalMoves = current.livePosition.generateLegalMoves()
        if (move !in legalMoves) return

        applyMoveToLiveGame(move, fromHuman = true)

        val updated = _gameState.value
        if (!updated.status.isOver) {
            triggerEngineTurn()
        } else {
            viewModelScope.launch { cancelEngineWork() }
        }
    }

    fun moveNow() {
        if (_gameState.value.engineThinking) {
            engine.moveNow()
        }
    }

    fun undoMovePair() {
        viewModelScope.launch {
            cancelEngineWork()
            val current = _gameState.value
            if (current.moves.isEmpty()) return@launch

            val targetSize = if (current.livePosition.sideToMove == current.humanColor) {
                (current.moves.size - 2).coerceAtLeast(0)
            } else {
                (current.moves.size - 1).coerceAtLeast(0)
            }

            val trimmed = current.moves.take(targetSize)
            val restoredPos = trimmed.lastOrNull()?.positionAfter ?: Position.STARTPOS

            repetitionCounts.clear()
            repetitionCounts[Position.STARTPOS.repetitionKey()] = 1
            for (rec in trimmed) {
                val rk = rec.positionAfter.repetitionKey()
                repetitionCounts[rk] = (repetitionCounts[rk] ?: 0) + 1
            }

            activeTurnClockMarkMs = SystemClock.elapsedRealtime()
            _gameState.update {
                it.copy(
                    livePosition = restoredPos,
                    moves = trimmed,
                    reviewPly = null,
                    status = GameStatus.ONGOING,
                    engineThinking = false,
                    enginePondering = false,
                    ponderTargetSan = null,
                    thinkingInfo = null,
                    formattedEval = "",
                    formattedPv = "",
                    bookInfoText = null,
                    engineError = null
                )
            }

            if (restoredPos.sideToMove != current.humanColor) {
                triggerEngineTurn()
            }
        }
    }

    fun resign() {
        val current = _gameState.value
        if (current.status.isOver) return
        viewModelScope.launch {
            cancelEngineWork()
            val status = if (current.humanColor == Color.WHITE) {
                GameStatus.WHITE_RESIGNED
            } else {
                GameStatus.BLACK_RESIGNED
            }
            _gameState.update { it.copy(status = status, engineThinking = false, enginePondering = false) }
        }
    }

    fun flipBoard() {
        _gameState.update { it.copy(flipped = !it.flipped) }
    }

    fun selectReviewPly(ply: Int?) {
        _gameState.update { state ->
            val clamped = ply?.coerceIn(0, state.moves.size)
            state.copy(reviewPly = if (clamped == state.moves.size) null else clamped)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepo.update(transform)
            val newSettings = settingsRepo.settings.first()
            val bin = assetPaths.engineBinary
            if (bin.isFile && !_gameState.value.engineThinking) {
                val wasPondering = engine.state == EngineState.PONDERING
                if (wasPondering) cancelEngineWork()
                runCatching { engine.applyConfig(buildEngineConfig(newSettings)) }
            }
        }
    }

    fun downloadStockfish() = assetRepo.startDownloadStockfishDev { warmupEngineIfInstalled() }
    fun downloadCerebellum() = assetRepo.startDownloadCerebellum()
    fun downloadSyzygy() = assetRepo.startDownloadSyzygy35()
    fun downloadAllAssets() = assetRepo.startDownloadAll { warmupEngineIfInstalled() }
    fun cancelAssetDownload() = assetRepo.cancelDownload()
    fun importLocalBook(uri: Uri) = assetRepo.importLocalBook(uri)

    private fun applyMoveToLiveGame(move: Move, fromHuman: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val elapsed = if (activeTurnClockMarkMs > 0L) (now - activeTurnClockMarkMs).coerceAtLeast(0L) else 0L

        _gameState.update { state ->
            val pos = state.livePosition
            val san = pos.moveToSan(move)
            val nextPos = pos.makeMove(move)
            val rk = nextPos.repetitionKey()
            val repCount = (repetitionCounts[rk] ?: 0) + 1
            repetitionCounts[rk] = repCount

            val nextStatus = nextPos.evaluateGameStatus(repCount)

            var nextW = state.whiteTimeMs
            var nextB = state.blackTimeMs
            if (state.moves.isNotEmpty() || !fromHuman || state.humanColor == Color.BLACK) {
                // Deduct elapsed time once game clock is running
                when (val tc = state.timeControl) {
                    is TimeControl.Fischer -> {
                        if (pos.sideToMove == Color.WHITE) {
                            nextW = (nextW - elapsed).coerceAtLeast(0L) + tc.incrementMs
                        } else {
                            nextB = (nextB - elapsed).coerceAtLeast(0L) + tc.incrementMs
                        }
                    }
                    is TimeControl.FixedMoveTime -> {
                        nextW = tc.moveTimeMs
                        nextB = tc.moveTimeMs
                    }
                }
            } else if (state.timeControl is TimeControl.Fischer) {
                // First move of the game from White: grant increment cleanly
                nextW += state.timeControl.incrementMs
            }

            activeTurnClockMarkMs = now
            val newRecord = MoveRecord(
                ply = state.moves.size + 1,
                move = move,
                san = san,
                positionAfter = nextPos,
                evalSummary = if (!fromHuman) state.formattedEval.ifBlank { null } else null
            )

            state.copy(
                livePosition = nextPos,
                moves = state.moves + newRecord,
                reviewPly = null,
                whiteTimeMs = nextW,
                blackTimeMs = nextB,
                status = nextStatus,
                engineError = null
            )
        }
    }

    private fun triggerEngineTurn() {
        engineJob?.cancel()
        engineJob = viewModelScope.launch {
            val snap = _gameState.value
            if (snap.status.isOver || snap.livePosition.sideToMove == snap.humanColor) return@launch
            val prefs = settingsState.value

            // 1. Probe Cerebellum Polyglot opening book first (0ms instant strength)
            if (prefs.bookEnabled && PolyglotBook(assetPaths.cerebellumBook).isValidFile()) {
                val bookResult = withContext(Dispatchers.IO) {
                    val book = PolyglotBook(assetPaths.cerebellumBook)
                    val all = book.probe(snap.livePosition)
                    val chosen = book.selectMove(snap.livePosition, prefs.bookMode)
                    chosen to all
                }
                val chosen = bookResult.first
                val allEntries = bookResult.second
                if (chosen != null) {
                    cancelPonderIfNeeded()
                    val totalW = allEntries.sumOf { it.weight.coerceAtLeast(0) }.coerceAtLeast(1)
                    val topSummary = allEntries.take(3).joinToString(" · ") { e ->
                        val san = snap.livePosition.moveToSan(e.move)
                        val pct = (e.weight * 100) / totalW
                        "$san ($pct%)"
                    }
                    _gameState.update {
                        it.copy(
                            engineThinking = false,
                            enginePondering = false,
                            ponderTargetSan = null,
                            bookInfoText = "Cerebellum: $topSummary",
                            formattedEval = "Book",
                            formattedPv = ""
                        )
                    }
                    applyMoveToLiveGame(chosen.move, fromHuman = false)
                    return@launch
                }
            }

            // 2. Ensure Stockfish binary is installed
            val bin = assetPaths.engineBinary
            if (!bin.isFile || bin.length() < 100_000L) {
                _gameState.update {
                    it.copy(
                        engineThinking = false,
                        enginePondering = false,
                        engineError = "Stockfish not installed. Tap Assets to download."
                    )
                }
                return@launch
            }

            _gameState.update {
                it.copy(
                    engineThinking = true,
                    enginePondering = false,
                    ponderTargetSan = null,
                    bookInfoText = null,
                    engineError = null
                )
            }
            EngineForegroundService.start(getApplication())

            try {
                val cfg = buildEngineConfig(prefs)
                val goParams = buildGoParams(snap)
                val uciMoves = snap.moves.map { it.move.toUci() }
                val lastHumanMove = snap.moves.lastOrNull()?.move?.toUci()

                val hitPonder = engine.state == EngineState.PONDERING &&
                    lastHumanMove != null &&
                    lastHumanMove == ponderedMoveUci

                ponderedMoveUci = null
                ponderedStartPosition = null

                val result = if (hitPonder) {
                    engine.ponderHit { info -> publishThinkingInfo(snap.livePosition, info) }
                        ?: engine.search(bin.absolutePath, cfg, uciMoves, goParams) { info ->
                            publishThinkingInfo(snap.livePosition, info)
                        }
                } else {
                    engine.search(bin.absolutePath, cfg, uciMoves, goParams) { info ->
                        publishThinkingInfo(snap.livePosition, info)
                    }
                }

                if (result == null) {
                    _gameState.update { it.copy(engineThinking = false) }
                    EngineForegroundService.stop(getApplication())
                    return@launch
                }

                val bestMove = Move.fromUci(result.bestMove)
                val currentLive = _gameState.value
                if (bestMove == null || currentLive.status.isOver || bestMove !in currentLive.livePosition.generateLegalMoves()) {
                    _gameState.update { it.copy(engineThinking = false) }
                    EngineForegroundService.stop(getApplication())
                    return@launch
                }

                _gameState.update { it.copy(engineThinking = false) }
                applyMoveToLiveGame(bestMove, fromHuman = false)

                val afterEngine = _gameState.value
                if (!afterEngine.status.isOver && prefs.ponderEnabled && result.ponderMove != null) {
                    val pMove = Move.fromUci(result.ponderMove)
                    if (pMove != null && pMove in afterEngine.livePosition.generateLegalMoves()) {
                        val ponderPos = afterEngine.livePosition
                        val ponderSan = ponderPos.moveToSan(pMove)
                        val ponderUciMoves = afterEngine.moves.map { it.move.toUci() } + result.ponderMove
                        ponderedMoveUci = result.ponderMove
                        ponderedStartPosition = ponderPos.makeMove(pMove)
                        _gameState.update {
                            it.copy(
                                enginePondering = true,
                                ponderTargetSan = ponderSan
                            )
                        }
                        engine.startPonder(
                            uciMovesWithPonder = ponderUciMoves,
                            goParams = buildGoParams(afterEngine)
                        ) { info ->
                            ponderedStartPosition?.let { pPos -> publishThinkingInfo(pPos, info) }
                        }
                    } else {
                        EngineForegroundService.stop(getApplication())
                    }
                } else {
                    EngineForegroundService.stop(getApplication())
                }
            } catch (t: Throwable) {
                _gameState.update {
                    it.copy(
                        engineThinking = false,
                        enginePondering = false,
                        engineError = t.message ?: "Engine error"
                    )
                }
                EngineForegroundService.stop(getApplication())
            }
        }
    }

    private fun publishThinkingInfo(rootPos: Position, info: ThinkingInfo) {
        val whiteMultiplier = if (rootPos.sideToMove == Color.WHITE) 1 else -1
        val evalStr = when {
            info.mateIn != null -> {
                val m = info.mateIn * whiteMultiplier
                if (m > 0) "+M$m" else "-M${kotlin.math.abs(m)}"
            }
            info.scoreCp != null -> {
                val cp = info.scoreCp * whiteMultiplier
                val pawns = cp / 100.0
                if (cp >= 0) "+%.2f".format(pawns) else "%.2f".format(pawns)
            }
            else -> ""
        }

        val pvSan = buildString {
            var pos = rootPos
            val maxMoves = minOf(info.pvUci.size, 6)
            for (i in 0 until maxMoves) {
                val m = Move.fromUci(info.pvUci[i]) ?: break
                if (m !in pos.generateLegalMoves()) break
                if (i > 0) append(' ')
                if (pos.sideToMove == Color.WHITE) {
                    append(pos.fullMoveNumber).append('.')
                } else if (i == 0) {
                    append(pos.fullMoveNumber).append("...")
                }
                append(pos.moveToSan(m))
                pos = pos.makeMove(m)
            }
        }

        _gameState.update {
            it.copy(
                thinkingInfo = info,
                formattedEval = evalStr.ifEmpty { it.formattedEval },
                formattedPv = pvSan.ifEmpty { it.formattedPv }
            )
        }
    }

    private suspend fun cancelPonderIfNeeded() {
        ponderedMoveUci = null
        ponderedStartPosition = null
        if (engine.state == EngineState.PONDERING) {
            engine.stopSearch()
        }
        _gameState.update { it.copy(enginePondering = false, ponderTargetSan = null) }
        EngineForegroundService.stop(getApplication())
    }

    private suspend fun cancelEngineWork() {
        engineJob?.cancel()
        engineJob = null
        ponderedMoveUci = null
        ponderedStartPosition = null
        engine.stopSearch()
        _gameState.update {
            it.copy(
                engineThinking = false,
                enginePondering = false,
                ponderTargetSan = null
            )
        }
        EngineForegroundService.stop(getApplication())
    }

    private fun buildEngineConfig(prefs: AppSettings): EngineConfig {
        val tbReady = prefs.syzygyEnabled &&
            (assetPaths.syzygyDir.listFiles { f -> f.name.endsWith(".rtbw") }?.isNotEmpty() == true)
        return EngineConfig(
            threads = prefs.threads,
            hashMb = prefs.hashMb,
            ponder = prefs.ponderEnabled,
            syzygyPath = if (tbReady) assetPaths.syzygyDir.absolutePath else "",
            syzygyProbeDepth = prefs.syzygyProbeDepth,
            syzygyProbeLimit = 5,
            syzygy50MoveRule = true,
            moveOverheadMs = prefs.moveOverheadMs
        )
    }

    private fun buildGoParams(state: GameUiState): GoParams {
        return when (val tc = state.timeControl) {
            is TimeControl.Fischer -> GoParams.Clock(
                wTimeMs = state.whiteTimeMs,
                bTimeMs = state.blackTimeMs,
                wIncMs = tc.incrementMs,
                bIncMs = tc.incrementMs
            )
            is TimeControl.FixedMoveTime -> GoParams.MoveTime(tc.moveTimeMs)
        }
    }

    private fun startClockLoop() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            while (isActive) {
                delay(100L)
                val state = _gameState.value
                if (state.status.isOver) continue
                if (state.timeControl !is TimeControl.Fischer) continue
                if (state.moves.isEmpty() && state.livePosition.sideToMove == state.humanColor && state.humanColor == Color.WHITE) {
                    // Don't tick clock before White's first move
                    activeTurnClockMarkMs = SystemClock.elapsedRealtime()
                    continue
                }

                val now = SystemClock.elapsedRealtime()
                val elapsed = (now - activeTurnClockMarkMs).coerceAtLeast(0L)
                if (elapsed <= 0L) continue

                val activeSide = state.livePosition.sideToMove
                val remaining = if (activeSide == Color.WHITE) {
                    state.whiteTimeMs - elapsed
                } else {
                    state.blackTimeMs - elapsed
                }

                if (remaining <= 0L) {
                    activeTurnClockMarkMs = now
                    val flagStatus = if (activeSide == Color.WHITE) {
                        GameStatus.WHITE_FLAGGED
                    } else {
                        GameStatus.BLACK_FLAGGED
                    }
                    _gameState.update {
                        it.copy(
                            whiteTimeMs = if (activeSide == Color.WHITE) 0L else it.whiteTimeMs,
                            blackTimeMs = if (activeSide == Color.BLACK) 0L else it.blackTimeMs,
                            status = flagStatus,
                            engineThinking = false,
                            enginePondering = false
                        )
                    }
                    cancelEngineWork()
                } else {
                    activeTurnClockMarkMs = now
                    _gameState.update {
                        if (activeSide == Color.WHITE) {
                            it.copy(whiteTimeMs = remaining)
                        } else {
                            it.copy(blackTimeMs = remaining)
                        }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        clockJob?.cancel()
        engineJob?.cancel()
        EngineForegroundService.stop(getApplication())
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            engine.shutdown()
        }
        super.onCleared()
    }
}
