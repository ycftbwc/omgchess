package com.omgchess.app.assets

import java.io.BufferedInputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream

object TarExtractor {

    data class ExtractedBinary(val archivePath: String, val byteCount: Long)

    fun extractStockfishElf(
        archiveFile: File,
        destFile: File,
        isGzip: Boolean = archiveFile.name.endsWith(".gz", ignoreCase = true) ||
            archiveFile.name.endsWith(".tgz", ignoreCase = true),
        onBytesWritten: (Long) -> Unit = {}
    ): ExtractedBinary {
        archiveFile.inputStream().use { raw ->
            val buffered = BufferedInputStream(raw, 64 * 1024)
            val stream: InputStream = if (isGzip) GZIPInputStream(buffered, 64 * 1024) else buffered
            return extractFromTarStream(stream, destFile, onBytesWritten)
        }
    }

    internal fun extractFromTarStream(
        tarStream: InputStream,
        destFile: File,
        onBytesWritten: (Long) -> Unit = {}
    ): ExtractedBinary {
        val header = ByteArray(512)
        var pendingLongName: String? = null
        var paxPath: String? = null
        var paxSize: Long? = null

        while (true) {
            val read = readFullOrEof(tarStream, header)
            if (read == 0) break
            if (read < 512) throw EOFException("Truncated tar header")
            if (isAllZero(header)) break

            var name = parseString(header, 0, 100)
            val prefix = parseString(header, 345, 155)
            if (prefix.isNotEmpty()) {
                name = "$prefix/$name"
            }

            val typeFlag = header[156].toInt().toChar()
            var size = parseSize(header, 124, 12)

            if (pendingLongName != null) {
                name = pendingLongName
                pendingLongName = null
            }
            if (paxPath != null) {
                name = paxPath
                paxPath = null
            }
            if (paxSize != null) {
                size = paxSize
                paxSize = null
            }

            when (typeFlag) {
                'L' -> {
                    val data = readExactBytes(tarStream, size.toInt())
                    skipPadding(tarStream, size)
                    pendingLongName = data.toString(StandardCharsets.UTF_8).trimEnd('\u0000', '\n')
                    continue
                }
                'x' -> {
                    val data = readExactBytes(tarStream, size.toInt())
                    skipPadding(tarStream, size)
                    val attrs = parsePaxAttributes(data.toString(StandardCharsets.UTF_8))
                    paxPath = attrs["path"]
                    paxSize = attrs["size"]?.toLongOrNull()
                    continue
                }
                'g' -> {
                    skipExact(tarStream, size)
                    skipPadding(tarStream, size)
                    continue
                }
            }

            val isRegularFile = typeFlag == '0' || typeFlag == '\u0000'
            val baseName = name.substringAfterLast('/')
            val looksEligible = isRegularFile &&
                size >= 4L &&
                !baseName.endsWith(".txt", ignoreCase = true) &&
                !baseName.endsWith(".md", ignoreCase = true) &&
                !baseName.endsWith(".sh", ignoreCase = true) &&
                !baseName.endsWith(".cpp", ignoreCase = true) &&
                !baseName.endsWith(".h", ignoreCase = true)

            if (looksEligible) {
                val magic = ByteArray(4)
                readExactInto(tarStream, magic, 4)
                val isElf = magic[0] == 0x7F.toByte() &&
                    magic[1] == 'E'.code.toByte() &&
                    magic[2] == 'L'.code.toByte() &&
                    magic[3] == 'F'.code.toByte()

                if (isElf) {
                    destFile.parentFile?.mkdirs()
                    FileOutputStream(destFile).use { out ->
                        out.write(magic)
                        var remaining = size - 4L
                        var totalWritten = 4L
                        val buf = ByteArray(64 * 1024)
                        while (remaining > 0L) {
                            val toRead = minOf(remaining, buf.size.toLong()).toInt()
                            val n = tarStream.read(buf, 0, toRead)
                            if (n < 0) throw EOFException("Unexpected EOF inside ELF tar entry")
                            out.write(buf, 0, n)
                            remaining -= n
                            totalWritten += n
                            onBytesWritten(totalWritten)
                        }
                        out.fd.sync()
                    }
                    skipPadding(tarStream, size)
                    return ExtractedBinary(archivePath = name, byteCount = size)
                } else {
                    skipExact(tarStream, size - 4L)
                    skipPadding(tarStream, size)
                }
            } else {
                skipExact(tarStream, size)
                skipPadding(tarStream, size)
            }
        }

        throw IllegalStateException("No Stockfish ELF executable found inside archive")
    }

    private fun parsePaxAttributes(text: String): Map<String, String> {
        val map = HashMap<String, String>()
        var idx = 0
        while (idx < text.length) {
            val space = text.indexOf(' ', idx)
            if (space <= idx) break
            val len = text.substring(idx, space).toIntOrNull() ?: break
            val end = (idx + len).coerceAtMost(text.length)
            val record = text.substring(space + 1, end).trimEnd('\n')
            val eq = record.indexOf('=')
            if (eq > 0) {
                map[record.substring(0, eq)] = record.substring(eq + 1)
            }
            idx += len
        }
        return map
    }

    private fun isAllZero(buf: ByteArray): Boolean {
        for (b in buf) {
            if (b.toInt() != 0) return false
        }
        return true
    }

    private fun parseString(buf: ByteArray, off: Int, len: Int): String {
        var end = off
        val max = off + len
        while (end < max && buf[end].toInt() != 0) end++
        return String(buf, off, end - off, StandardCharsets.UTF_8)
    }

    private fun parseSize(buf: ByteArray, off: Int, len: Int): Long {
        if ((buf[off].toInt() and 0x80) != 0) {
            var value = (buf[off].toInt() and 0x7F).toLong()
            for (i in 1 until len) {
                value = (value shl 8) or (buf[off + i].toLong() and 0xFFL)
            }
            return value
        }
        val str = parseString(buf, off, len).trim()
        if (str.isEmpty()) return 0L
        return str.toLong(8)
    }

    private fun readFullOrEof(stream: InputStream, buf: ByteArray): Int {
        var off = 0
        while (off < buf.size) {
            val n = stream.read(buf, off, buf.size - off)
            if (n < 0) return off
            off += n
        }
        return off
    }

    private fun readExactInto(stream: InputStream, buf: ByteArray, count: Int) {
        var off = 0
        while (off < count) {
            val n = stream.read(buf, off, count - off)
            if (n < 0) throw EOFException("Unexpected EOF")
            off += n
        }
    }

    private fun readExactBytes(stream: InputStream, count: Int): ByteArray {
        val out = ByteArray(count)
        readExactInto(stream, out, count)
        return out
    }

    private fun skipExact(stream: InputStream, count: Long) {
        if (count <= 0L) return
        val buf = ByteArray(16 * 1024)
        var remaining = count
        while (remaining > 0L) {
            val toRead = minOf(remaining, buf.size.toLong()).toInt()
            val n = stream.read(buf, 0, toRead)
            if (n < 0) throw EOFException("Unexpected EOF while skipping $remaining bytes")
            remaining -= n
        }
    }

    private fun skipPadding(stream: InputStream, size: Long) {
        val rem = (512L - (size % 512L)) % 512L
        if (rem > 0L) skipExact(stream, rem)
    }
}
