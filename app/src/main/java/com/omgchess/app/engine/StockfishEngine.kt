package com.omgchess.app.engine

import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter

enum class EngineState {
    STOPPED,
    IDLE,
    THINKING,
    PONDERING,
    STOPPING
}

class StockfishEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleMutex = Mutex()
    private val ioLock = Any()

    @Volatile
    var state: EngineState = EngineState.STOPPED
        private set

    @Volatile
    var engineName: String = "Stockfish"
        private set

    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var advertisedOptions: MutableSet<String> = HashSet()

    private var uciOkWaiter: CompletableDeferred<Unit>? = null
    private var readyOkWaiter: CompletableDeferred<Unit>? = null
    private var searchWaiter: CompletableDeferred<BestMoveResult?>? = null
    private var activeInfoCallback: ((ThinkingInfo) -> Unit)? = null
    private var lastInfoEmitMs: Long = 0L
    private var currentBinaryPath: String? = null

    suspend fun start(binaryPath: String, config: EngineConfig) = lifecycleMutex.withLock {
        if (process?.isAlive == true && currentBinaryPath == binaryPath && state != EngineState.STOPPED) {
            applyConfigLocked(config)
            return@withLock
        }
        shutdownLocked()
        startLocked(binaryPath, config)
    }

    suspend fun applyConfig(config: EngineConfig) = lifecycleMutex.withLock {
        val bin = currentBinaryPath ?: return@withLock
        if (process?.isAlive != true) {
            startLocked(bin, config)
            return@withLock
        }
        if (state == EngineState.THINKING || state == EngineState.PONDERING) {
            stopAndAwaitLocked()
        }
        applyConfigLocked(config)
    }

    suspend fun newGame(binaryPath: String? = null, config: EngineConfig? = null) = lifecycleMutex.withLock {
        if (binaryPath != null && config != null && (process?.isAlive != true || currentBinaryPath != binaryPath)) {
            shutdownLocked()
            startLocked(binaryPath, config)
        }
        if (process?.isAlive != true) return@withLock
        if (state == EngineState.THINKING || state == EngineState.PONDERING) {
            stopAndAwaitLocked()
        }
        sendLine("ucinewgame")
        awaitReadyLocked()
    }

    suspend fun search(
        binaryPath: String,
        config: EngineConfig,
        uciMoves: List<String>,
        goParams: GoParams,
        onInfo: (ThinkingInfo) -> Unit
    ): BestMoveResult? {
        val waiter: CompletableDeferred<BestMoveResult?> = lifecycleMutex.withLock {
            if (process?.isAlive != true || currentBinaryPath != binaryPath) {
                shutdownLocked()
                startLocked(binaryPath, config)
            } else if (state == EngineState.THINKING || state == EngineState.PONDERING) {
                stopAndAwaitLocked()
            }

            val newWaiter = CompletableDeferred<BestMoveResult?>()
            synchronized(ioLock) {
                activeInfoCallback = onInfo
                lastInfoEmitMs = 0L
                searchWaiter = newWaiter
                state = EngineState.THINKING
            }

            sendPositionAndGo(uciMoves, goParams, ponder = false)
            newWaiter
        }

        return waiter.await()
    }

    suspend fun startPonder(
        uciMovesWithPonder: List<String>,
        goParams: GoParams,
        onInfo: (ThinkingInfo) -> Unit
    ) {
        lifecycleMutex.withLock {
            if (process?.isAlive != true || state != EngineState.IDLE) return@withLock
            synchronized(ioLock) {
                activeInfoCallback = onInfo
                lastInfoEmitMs = 0L
                searchWaiter = CompletableDeferred()
                state = EngineState.PONDERING
            }
            sendPositionAndGo(uciMovesWithPonder, goParams, ponder = true)
        }
    }

    suspend fun ponderHit(onInfo: (ThinkingInfo) -> Unit): BestMoveResult? {
        val waiter: CompletableDeferred<BestMoveResult?> = lifecycleMutex.withLock {
            if (process?.isAlive != true || state != EngineState.PONDERING) {
                return@withLock null
            }
            val existing = synchronized(ioLock) {
                val w = searchWaiter ?: return@synchronized null
                activeInfoCallback = onInfo
                lastInfoEmitMs = 0L
                state = EngineState.THINKING
                w
            } ?: return@withLock null
            sendLine("ponderhit")
            existing
        } ?: return null
        return waiter.await()
    }

    fun moveNow() {
        synchronized(ioLock) {
            if (state == EngineState.THINKING) {
                sendLineUnsafe("stop")
            }
        }
    }

    suspend fun stopSearch() = lifecycleMutex.withLock {
        if (process?.isAlive != true) return@withLock
        if (state == EngineState.THINKING || state == EngineState.PONDERING) {
            stopAndAwaitLocked()
        }
    }

    suspend fun shutdown() = lifecycleMutex.withLock {
        shutdownLocked()
    }

    private suspend fun startLocked(binaryPath: String, config: EngineConfig) {
        val binFile = File(binaryPath)
        if (!binFile.isFile) throw IOException("Stockfish binary missing at $binaryPath")
        binFile.setReadable(true, false)
        binFile.setExecutable(true, false)

        val proc = launchProcessWithLinkerFallback(binFile)
        process = proc
        currentBinaryPath = binaryPath
        writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
        advertisedOptions = HashSet()
        engineName = "Stockfish"

        val uciWaiter = CompletableDeferred<Unit>()
        synchronized(ioLock) {
            uciOkWaiter = uciWaiter
            state = EngineState.IDLE
        }

        startReaderLoop(proc)
        sendLine("uci")

        withTimeout(6000L) { uciWaiter.await() }
        applyConfigLocked(config)
    }

    private suspend fun applyConfigLocked(config: EngineConfig) {
        setOptionIfPresent("Threads", config.threads.coerceAtLeast(1).toString())
        setOptionIfPresent("Hash", config.hashMb.coerceAtLeast(16).toString())
        setOptionIfPresent("Ponder", config.ponder.toString())
        setOptionIfPresent("MultiPV", "1")
        setOptionIfPresent("Skill Level", "20")
        setOptionIfPresent("UCI_LimitStrength", "false")
        setOptionIfPresent("Move Overhead", config.moveOverheadMs.coerceIn(0, 5000).toString())

        if (config.syzygyPath.isNotBlank()) {
            setOptionIfPresent("SyzygyPath", config.syzygyPath)
            setOptionIfPresent("SyzygyProbeDepth", config.syzygyProbeDepth.coerceIn(1, 100).toString())
            setOptionIfPresent("SyzygyProbeLimit", config.syzygyProbeLimit.coerceIn(0, 7).toString())
            setOptionIfPresent("Syzygy50MoveRule", config.syzygy50MoveRule.toString())
        } else {
            setOptionIfPresent("SyzygyPath", "<empty>")
        }

        awaitReadyLocked()
    }

    private fun setOptionIfPresent(name: String, value: String) {
        if (name in advertisedOptions) {
            sendLine("setoption name $name value $value")
        }
    }

    private suspend fun awaitReadyLocked() {
        val ready = CompletableDeferred<Unit>()
        synchronized(ioLock) { readyOkWaiter = ready }
        sendLine("isready")
        withTimeout(5000L) { ready.await() }
    }

    private suspend fun stopAndAwaitLocked() {
        val waiter = synchronized(ioLock) {
            if (state != EngineState.THINKING && state != EngineState.PONDERING) return
            state = EngineState.STOPPING
            searchWaiter
        }
        sendLine("stop")
        if (waiter != null) {
            val done = withTimeoutOrNull(2500L) { waiter.await() }
            if (done == null && state == EngineState.STOPPING) {
                shutdownLocked()
            }
        }
    }

    private fun shutdownLocked() {
        synchronized(ioLock) {
            state = EngineState.STOPPED
            uciOkWaiter?.cancel()
            uciOkWaiter = null
            readyOkWaiter?.cancel()
            readyOkWaiter = null
            searchWaiter?.complete(null)
            searchWaiter = null
            activeInfoCallback = null
        }
        runCatching { sendLineUnsafe("quit") }
        runCatching { writer?.close() }
        writer = null
        runCatching { process?.destroyForcibly() }
        process = null
    }

    private fun sendPositionAndGo(uciMoves: List<String>, goParams: GoParams, ponder: Boolean) {
        val posCmd = if (uciMoves.isEmpty()) {
            "position startpos"
        } else {
            "position startpos moves ${uciMoves.joinToString(" ")}"
        }
        val goCmd = buildString {
            append("go")
            if (ponder) append(" ponder")
            when (goParams) {
                is GoParams.Clock -> {
                    append(" wtime ").append(goParams.wTimeMs.coerceAtLeast(1L))
                    append(" btime ").append(goParams.bTimeMs.coerceAtLeast(1L))
                    append(" winc ").append(goParams.wIncMs.coerceAtLeast(0L))
                    append(" binc ").append(goParams.bIncMs.coerceAtLeast(0L))
                }
                is GoParams.MoveTime -> {
                    append(" movetime ").append(goParams.moveTimeMs.coerceAtLeast(50L))
                }
                is GoParams.Infinite -> {
                    append(" infinite")
                }
            }
        }
        sendLine(posCmd)
        sendLine(goCmd)
    }

    private fun sendLine(line: String) {
        synchronized(ioLock) {
            sendLineUnsafe(line)
        }
    }

    private fun sendLineUnsafe(line: String) {
        val w = writer ?: return
        try {
            w.write(line)
            w.newLine()
            w.flush()
        } catch (_: IOException) {
            // Process exited; reader loop cleans up waiters
        }
    }

    private fun startReaderLoop(proc: Process) {
        scope.launch {
            try {
                BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        handleEngineLine(line)
                    }
                }
            } catch (_: IOException) {
                // Process stream closed
            } finally {
                synchronized(ioLock) {
                    if (process === proc) {
                        state = EngineState.STOPPED
                        uciOkWaiter?.completeExceptionally(IOException("Engine terminated"))
                        uciOkWaiter = null
                        readyOkWaiter?.completeExceptionally(IOException("Engine terminated"))
                        readyOkWaiter = null
                        searchWaiter?.complete(null)
                        searchWaiter = null
                        activeInfoCallback = null
                    }
                }
            }
        }
    }

    private fun handleEngineLine(line: String) {
        when {
            line.startsWith("id name ") -> {
                UciParser.parseIdName(line)?.let { engineName = it }
            }
            line.startsWith("option name ") -> {
                UciParser.parseOptionName(line)?.let { advertisedOptions.add(it) }
            }
            line == "uciok" -> {
                synchronized(ioLock) {
                    uciOkWaiter?.complete(Unit)
                    uciOkWaiter = null
                }
            }
            line == "readyok" -> {
                synchronized(ioLock) {
                    readyOkWaiter?.complete(Unit)
                    readyOkWaiter = null
                }
            }
            line.startsWith("info ") -> {
                val cb = activeInfoCallback ?: return
                val now = System.currentTimeMillis()
                val info = UciParser.parseInfoLine(line) ?: return
                if (now - lastInfoEmitMs >= 100L || info.mateIn != null) {
                    lastInfoEmitMs = now
                    cb(info)
                }
            }
            line.startsWith("bestmove ") -> {
                val res = UciParser.parseBestMoveLine(line)
                val waiter: CompletableDeferred<BestMoveResult?>?
                synchronized(ioLock) {
                    waiter = searchWaiter
                    searchWaiter = null
                    activeInfoCallback = null
                    if (state != EngineState.STOPPED) {
                        state = EngineState.IDLE
                    }
                }
                waiter?.complete(res)
            }
        }
    }

    companion object {
        private fun launchProcessWithLinkerFallback(binFile: File): Process {
            val pb = ProcessBuilder(binFile.absolutePath)
                .directory(binFile.parentFile)
                .redirectErrorStream(true)
            return try {
                pb.start()
            } catch (e: IOException) {
                val msg = e.message.orEmpty()
                if (msg.contains("Permission denied", ignoreCase = true) ||
                    msg.contains("error=13", ignoreCase = true)
                ) {
                    val is64 = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
                    val linker = if (is64) "/system/bin/linker64" else "/system/bin/linker"
                    ProcessBuilder(linker, binFile.absolutePath)
                        .directory(binFile.parentFile)
                        .redirectErrorStream(true)
                        .start()
                } else {
                    throw e
                }
            }
        }

        suspend fun probeBinary(binaryPath: String): String = withContext(Dispatchers.IO) {
            val file = File(binaryPath)
            if (!file.isFile) throw IOException("Binary not found: $binaryPath")
            file.setReadable(true, false)
            file.setExecutable(true, false)

            val proc = launchProcessWithLinkerFallback(file)
            var name = "Stockfish Dev"
            try {
                BufferedWriter(OutputStreamWriter(proc.outputStream)).use { w ->
                    BufferedReader(InputStreamReader(proc.inputStream)).use { r ->
                        w.write("uci\n")
                        w.flush()
                        var gotUciOk = false
                        withTimeout(5000L) {
                            while (true) {
                                val line = r.readLine() ?: break
                                UciParser.parseIdName(line)?.let { name = it }
                                if (line == "uciok") {
                                    gotUciOk = true
                                    break
                                }
                            }
                        }
                        if (!gotUciOk) throw IOException("Binary did not respond with uciok")

                        w.write("isready\n")
                        w.flush()
                        var gotReady = false
                        withTimeout(4000L) {
                            while (true) {
                                val line = r.readLine() ?: break
                                if (line == "readyok") {
                                    gotReady = true
                                    break
                                }
                            }
                        }
                        if (!gotReady) throw IOException("Binary did not respond with readyok")

                        w.write("quit\n")
                        w.flush()
                    }
                }
            } finally {
                runCatching { proc.destroyForcibly() }
            }
            name
        }
    }
}
