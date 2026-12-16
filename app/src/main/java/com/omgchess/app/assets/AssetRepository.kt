package com.omgchess.app.assets

import android.content.Context
import android.net.Uri
import android.os.Build
import com.omgchess.app.book.PolyglotBook
import com.omgchess.app.chess.Position
import com.omgchess.app.data.SettingsRepository
import com.omgchess.app.engine.StockfishEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class AssetKind {
    STOCKFISH,
    CEREBELLUM,
    SYZYGY,
    ALL
}

data class DownloadProgress(
    val asset: AssetKind,
    val title: String,
    val bytesDone: Long,
    val bytesTotal: Long,
    val filesDone: Int = 0,
    val filesTotal: Int = 0,
    val speedBytesPerSec: Long = 0L,
    val statusText: String = ""
)

data class AssetsUiState(
    val stockfishInstalled: Boolean = false,
    val stockfishTag: String? = null,
    val stockfishName: String? = null,
    val stockfishSizeBytes: Long = 0L,
    val cerebellumInstalled: Boolean = false,
    val cerebellumSizeBytes: Long = 0L,
    val cerebellumStartMoves: Int = 0,
    val syzygyFileCount: Int = 0,
    val syzygyTotalExpectedCount: Int = 290,
    val syzygyBytesOnDisk: Long = 0L,
    val activeDownload: DownloadProgress? = null,
    val lastError: String? = null,
    val lastMessage: String? = null
)

class AssetRepository(
    private val context: Context,
    val paths: AssetPaths,
    private val settings: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _state = MutableStateFlow(AssetsUiState())
    val state: StateFlow<AssetsUiState> = _state.asStateFlow()

    private var activeJob: Job? = null

    init {
        paths.ensureDirs()
        scope.launch { refreshInventory() }
    }

    suspend fun refreshInventory() = withContext(Dispatchers.IO) {
        val prefs = settings.settings.first()
        val sfFile = paths.engineBinary
        val sfOk = sfFile.isFile && sfFile.length() > 100_000L

        val bookFile = paths.cerebellumBook
        val bookOk = PolyglotBook(bookFile).isValidFile()
        val startMoves = if (bookOk) {
            runCatching { PolyglotBook(bookFile).probe(Position.STARTPOS).size }.getOrDefault(0)
        } else 0

        val tbFiles = paths.syzygyDir.listFiles { f ->
            f.isFile && (f.name.endsWith(".rtbw") || f.name.endsWith(".rtbz")) && f.length() > 0L
        } ?: emptyArray()
        val tbBytes = tbFiles.sumOf { it.length() }

        _state.update {
            it.copy(
                stockfishInstalled = sfOk,
                stockfishTag = if (sfOk) prefs.installedSfTag else null,
                stockfishName = if (sfOk) prefs.installedSfName else null,
                stockfishSizeBytes = if (sfOk) sfFile.length() else 0L,
                cerebellumInstalled = bookOk,
                cerebellumSizeBytes = if (bookOk) bookFile.length() else 0L,
                cerebellumStartMoves = startMoves,
                syzygyFileCount = tbFiles.size,
                syzygyBytesOnDisk = tbBytes
            )
        }
    }

    fun cancelDownload() {
        activeJob?.cancel()
        activeJob = null
        _state.update {
            it.copy(
                activeDownload = null,
                lastMessage = "Download cancelled"
            )
        }
    }

    fun startDownloadStockfishDev(onInstalled: () -> Unit = {}) {
        launchExclusive {
            downloadLatestStockfishDev()
            refreshInventory()
            onInstalled()
        }
    }

    fun startDownloadCerebellum(onInstalled: () -> Unit = {}) {
        launchExclusive {
            downloadCerebellum()
            refreshInventory()
            onInstalled()
        }
    }

    fun startDownloadSyzygy35(onInstalled: () -> Unit = {}) {
        launchExclusive {
            downloadSyzygy35()
            refreshInventory()
            onInstalled()
        }
    }

    fun startDownloadAll(onStepComplete: () -> Unit = {}) {
        launchExclusive {
            downloadLatestStockfishDev()
            refreshInventory()
            onStepComplete()

            downloadCerebellum()
            refreshInventory()
            onStepComplete()

            downloadSyzygy35()
            refreshInventory()
            onStepComplete()
        }
    }

    fun importLocalBook(uri: Uri, onInstalled: () -> Unit = {}) {
        launchExclusive {
            _state.update {
                it.copy(
                    lastError = null,
                    lastMessage = null,
                    activeDownload = DownloadProgress(
                        asset = AssetKind.CEREBELLUM,
                        title = "Importing local opening book...",
                        bytesDone = 0L,
                        bytesTotal = -1L,
                        statusText = "Reading file"
                    )
                )
            }
            paths.ensureDirs()
            val partFile = File(paths.bookDir, "Cerebellum3Merge.bin.import")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(partFile).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                    }
                    out.fd.sync()
                }
            } ?: throw IOException("Unable to open selected file")

            if (!PolyglotBook(partFile).isValidFile()) {
                partFile.delete()
                throw IllegalArgumentException("Invalid Polyglot .bin file (size must be a positive multiple of 16 bytes)")
            }
            if (paths.cerebellumBook.exists()) paths.cerebellumBook.delete()
            if (!partFile.renameTo(paths.cerebellumBook)) {
                throw IOException("Failed to move imported book into place")
            }
            refreshInventory()
            _state.update { it.copy(activeDownload = null, lastMessage = "Imported opening book") }
            onInstalled()
        }
    }

    private fun launchExclusive(block: suspend () -> Unit) {
        if (activeJob?.isActive == true) return
        activeJob = scope.launch {
            try {
                _state.update { it.copy(lastError = null, lastMessage = null) }
                block()
            } catch (_: CancellationException) {
                // Handled by cancelDownload()
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        activeDownload = null,
                        lastError = t.message ?: t.javaClass.simpleName
                    )
                }
            }
        }
    }

    private suspend fun downloadLatestStockfishDev() {
        paths.ensureDirs()
        _state.update {
            it.copy(
                activeDownload = DownloadProgress(
                    asset = AssetKind.STOCKFISH,
                    title = "Checking latest Stockfish Dev release...",
                    bytesDone = 0L,
                    bytesTotal = -1L,
                    statusText = "Querying GitHub API"
                )
            )
        }

        val releasesBody = fetchText(STOCKFISH_RELEASES_API)
        val releases = json.decodeFromString<List<GithubRelease>>(releasesBody)
        val release = releases.firstOrNull { it.prerelease }
            ?: releases.firstOrNull()
            ?: throw IOException("No Stockfish releases returned from GitHub")

        val asset = selectStockfishAsset(release.assets)
            ?: throw IOException("No compatible Android ARM asset found in ${release.tag_name}")

        val archiveTmp = File(context.cacheDir, asset.name)
        downloadFileWithProgress(
            url = asset.browser_download_url,
            destFile = archiveTmp,
            expectedSize = asset.size,
            allowResume = false
        ) { done, total, speed ->
            _state.update {
                it.copy(
                    activeDownload = DownloadProgress(
                        asset = AssetKind.STOCKFISH,
                        title = "Downloading ${release.tag_name}",
                        bytesDone = done,
                        bytesTotal = total,
                        speedBytesPerSec = speed,
                        statusText = asset.name
                    )
                )
            }
        }

        _state.update {
            it.copy(
                activeDownload = DownloadProgress(
                    asset = AssetKind.STOCKFISH,
                    title = "Extracting Stockfish ELF binary...",
                    bytesDone = 0L,
                    bytesTotal = -1L,
                    statusText = "Unpacking ${asset.name}"
                )
            )
        }

        val stagedBinary = File(paths.engineDir, "stockfish.new")
        stagedBinary.delete()
        TarExtractor.extractStockfishElf(archiveTmp, stagedBinary)
        archiveTmp.delete()

        stagedBinary.setReadable(true, false)
        stagedBinary.setExecutable(true, false)

        _state.update {
            it.copy(
                activeDownload = DownloadProgress(
                    asset = AssetKind.STOCKFISH,
                    title = "Verifying UCI engine...",
                    bytesDone = 0L,
                    bytesTotal = -1L,
                    statusText = "Testing uci / isready"
                )
            )
        }

        val engineName = StockfishEngine.probeBinary(stagedBinary.absolutePath)
        if (paths.engineBinary.exists()) paths.engineBinary.delete()
        if (!stagedBinary.renameTo(paths.engineBinary)) {
            throw IOException("Failed to activate extracted Stockfish binary")
        }
        paths.engineBinary.setReadable(true, false)
        paths.engineBinary.setExecutable(true, false)

        settings.setInstalledStockfish(release.tag_name, engineName)
        _state.update {
            it.copy(
                activeDownload = null,
                lastMessage = "Installed $engineName (${release.tag_name})"
            )
        }
    }

    private suspend fun downloadCerebellum() {
        paths.ensureDirs()
        val partFile = File(paths.bookDir, "Cerebellum3Merge.bin.part")
        _state.update {
            it.copy(
                activeDownload = DownloadProgress(
                    asset = AssetKind.CEREBELLUM,
                    title = "Downloading Cerebellum Opening Book...",
                    bytesDone = 0L,
                    bytesTotal = -1L,
                    statusText = "Connecting to Archive.org"
                )
            )
        }

        downloadFileWithProgress(
            url = CEREBELLUM_URL,
            destFile = partFile,
            expectedSize = -1L,
            allowResume = true
        ) { done, total, speed ->
            _state.update {
                it.copy(
                    activeDownload = DownloadProgress(
                        asset = AssetKind.CEREBELLUM,
                        title = "Downloading Cerebellum3Merge.bin",
                        bytesDone = done,
                        bytesTotal = total,
                        speedBytesPerSec = speed,
                        statusText = "Polyglot opening book"
                    )
                )
            }
        }

        _state.update {
            it.copy(
                activeDownload = DownloadProgress(
                    asset = AssetKind.CEREBELLUM,
                    title = "Verifying Cerebellum Polyglot index...",
                    bytesDone = partFile.length(),
                    bytesTotal = partFile.length(),
                    statusText = "Probing startpos"
                )
            )
        }

        val book = PolyglotBook(partFile)
        if (!book.isValidFile() || book.probe(Position.STARTPOS).isEmpty()) {
            partFile.delete()
            throw IOException("Downloaded Cerebellum book failed Polyglot validation")
        }

        if (paths.cerebellumBook.exists()) paths.cerebellumBook.delete()
        if (!partFile.renameTo(paths.cerebellumBook)) {
            throw IOException("Failed to save Cerebellum3Merge.bin")
        }
        _state.update {
            it.copy(
                activeDownload = null,
                lastMessage = "Installed Cerebellum3Merge.bin"
            )
        }
    }

    private suspend fun downloadSyzygy35() = coroutineScope {
        paths.ensureDirs()
        _state.update {
            it.copy(
                activeDownload = DownloadProgress(
                    asset = AssetKind.SYZYGY,
                    title = "Fetching Syzygy 3-5 piece manifest...",
                    bytesDone = 0L,
                    bytesTotal = -1L,
                    statusText = "tablebase.lichess.ovh"
                )
            )
        }

        val wdlHtml = fetchText(SYZYGY_WDL_INDEX)
        val dtzHtml = fetchText(SYZYGY_DTZ_INDEX)
        val shaMap = runCatching {
            SyzygyListingParser.parseSha256Manifest(fetchText(SYZYGY_SHA256_URL))
        }.getOrDefault(emptyMap())

        val remoteFiles = SyzygyListingParser.parseDirectoryHtml(SYZYGY_WDL_INDEX, wdlHtml) +
            SyzygyListingParser.parseDirectoryHtml(SYZYGY_DTZ_INDEX, dtzHtml)

        if (remoteFiles.isEmpty()) {
            throw IOException("Syzygy mirror returned empty directory listing")
        }

        val totalFiles = remoteFiles.size
        val totalBytesExpected = remoteFiles.sumOf { it.expectedSizeBytes.coerceAtLeast(0L) }

        val pending = ArrayList<SyzygyRemoteFile>()
        val completedBytes = AtomicLong(0L)
        val completedFiles = AtomicInteger(0)

        for (rf in remoteFiles) {
            val existing = File(paths.syzygyDir, rf.name)
            val alreadyValid = existing.isFile &&
                existing.length() > 0L &&
                (rf.expectedSizeBytes <= 0L || existing.length() == rf.expectedSizeBytes)
            if (alreadyValid) {
                completedFiles.incrementAndGet()
                completedBytes.addAndGet(existing.length())
            } else {
                pending.add(rf)
            }
        }

        val sem = Semaphore(4)
        val startMs = System.currentTimeMillis()
        val initialBytes = completedBytes.get()
        val inFlightMap = java.util.concurrent.ConcurrentHashMap<String, Long>()

        fun emitProgress(currentName: String) {
            val inFlightSum = inFlightMap.values.sum()
            val doneBytes = completedBytes.get() + inFlightSum
            val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000.0).coerceAtLeast(0.25)
            val speed = ((doneBytes - initialBytes).coerceAtLeast(0L) / elapsedSec).toLong()
            _state.update {
                it.copy(
                    activeDownload = DownloadProgress(
                        asset = AssetKind.SYZYGY,
                        title = "Downloading Syzygy 3-5 piece tablebases",
                        bytesDone = doneBytes,
                        bytesTotal = if (totalBytesExpected > 0L) totalBytesExpected else -1L,
                        filesDone = completedFiles.get(),
                        filesTotal = totalFiles,
                        speedBytesPerSec = speed,
                        statusText = "$currentName (${completedFiles.get()}/$totalFiles)"
                    )
                )
            }
        }

        emitProgress(pending.firstOrNull()?.name ?: "Verifying")

        pending.map { rf ->
            async(Dispatchers.IO) {
                sem.withPermit {
                    val dest = File(paths.syzygyDir, rf.name)
                    val part = File(paths.syzygyDir, "${rf.name}.part")
                    val expectedSha = shaMap[rf.name]

                    var lastErr: Throwable? = null
                    for (attempt in 1..3) {
                        try {
                            downloadFileWithProgress(
                                url = rf.url,
                                destFile = part,
                                expectedSize = rf.expectedSizeBytes,
                                allowResume = true
                            ) { bytesSoFar, _, _ ->
                                inFlightMap[rf.name] = bytesSoFar
                                emitProgress(rf.name)
                            }
                            if (expectedSha != null && !verifySha256(part, expectedSha)) {
                                part.delete()
                                throw IOException("SHA-256 mismatch on ${rf.name}")
                            }
                            if (dest.exists()) dest.delete()
                            if (!part.renameTo(dest)) {
                                throw IOException("Failed to finalize ${rf.name}")
                            }
                            inFlightMap.remove(rf.name)
                            completedBytes.addAndGet(dest.length())
                            completedFiles.incrementAndGet()
                            emitProgress(rf.name)
                            lastErr = null
                            break
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            lastErr = t
                            inFlightMap.remove(rf.name)
                            if (attempt < 3) delay(attempt * 1000L)
                        }
                    }
                    if (lastErr != null) throw lastErr
                }
            }
        }.awaitAll()

        _state.update {
            it.copy(
                activeDownload = null,
                lastMessage = "Syzygy 3-5 ready (${completedFiles.get()} files)"
            )
        }
    }

    private fun selectStockfishAsset(assets: List<GithubAsset>): GithubAsset? {
        val abis = Build.SUPPORTED_ABIS.map { it.lowercase() }
        val isArm64 = abis.any { it.contains("arm64") }
        val isArm32 = abis.any { it.contains("armeabi") }

        val patterns = when {
            isArm64 -> listOf(
                "stockfish-android-arm64-universal.tar.gz",
                "android-arm64-universal",
                "android-armv8-dotprod",
                "android-armv8"
            )
            isArm32 -> listOf(
                "stockfish-android-armv7-neon.tar.gz",
                "android-armv7-neon",
                "android-armv7"
            )
            else -> listOf(
                "stockfish-android-arm64-universal.tar.gz",
                "android-arm64-universal",
                "android-armv8"
            )
        }

        for (pat in patterns) {
            val found = assets.firstOrNull {
                it.name.equals(pat, ignoreCase = true) ||
                    (it.name.contains(pat, ignoreCase = true) && !it.name.endsWith(".zip", ignoreCase = true))
            }
            if (found != null) return found
        }
        return assets.firstOrNull { it.name.contains("android", ignoreCase = true) }
    }

    private fun fetchText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code} fetching $url")
            }
            return resp.body?.string() ?: throw IOException("Empty response from $url")
        }
    }

    private suspend fun downloadFileWithProgress(
        url: String,
        destFile: File,
        expectedSize: Long,
        allowResume: Boolean,
        onProgress: (bytesDone: Long, bytesTotal: Long, speedBps: Long) -> Unit
    ) {
        destFile.parentFile?.mkdirs()
        val existingBytes = if (allowResume && destFile.isFile) destFile.length() else 0L
        if (expectedSize > 0L && existingBytes == expectedSize) {
            onProgress(existingBytes, expectedSize, 0L)
            return
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (resp.code == 416) {
                destFile.delete()
                throw IOException("Range mismatch on ${destFile.name}, retrying")
            }
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code} downloading $url")
            }

            val append = resp.code == 206 && existingBytes > 0L
            val baseOffset = if (append) existingBytes else 0L
            val body = resp.body ?: throw IOException("Empty body from $url")
            val contentLen = body.contentLength()
            val totalBytes = when {
                expectedSize > 0L -> expectedSize
                contentLen > 0L -> baseOffset + contentLen
                else -> -1L
            }

            val startNs = System.nanoTime()
            var lastEmitMs = 0L
            var sessionBytes = 0L

            body.byteStream().use { input ->
                FileOutputStream(destFile, append).use { out ->
                    val buf = ByteArray(64 * 1024)
                    val ctx = currentCoroutineContext()
                    while (true) {
                        ctx.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        sessionBytes += n
                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastEmitMs >= 150L) {
                            lastEmitMs = nowMs
                            val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                            onProgress(baseOffset + sessionBytes, totalBytes, (sessionBytes / elapsedSec).toLong())
                        }
                    }
                    out.fd.sync()
                }
            }
            val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.1)
            onProgress(baseOffset + sessionBytes, totalBytes, (sessionBytes / elapsedSec).toLong())
        }
    }

    private fun verifySha256(file: File, expectedHex: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        return actual.equals(expectedHex, ignoreCase = true)
    }

    companion object {
        private const val USER_AGENT = "omgchess/1.0"
        const val STOCKFISH_RELEASES_API =
            "https://api.github.com/repos/official-stockfish/Stockfish/releases?per_page=10"
        const val SYZYGY_WDL_INDEX =
            "https://tablebase.lichess.ovh/tables/standard/3-4-5-wdl/"
        const val SYZYGY_DTZ_INDEX =
            "https://tablebase.lichess.ovh/tables/standard/3-4-5-dtz/"
        const val SYZYGY_SHA256_URL =
            "https://tablebase.lichess.ovh/tables/standard/sha256"
        const val CEREBELLUM_URL =
            "https://archive.org/download/polyglot-opening-books-2026/polyglot-opening-books.zip/opening-books%2Fbooks%2FCerebellum_Light_3Merge_200916%2FCerebellum_Light_3Merge_200916%2FCerebellum3Merge.bin"
    }
}
