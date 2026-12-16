package com.omgchess.app.assets

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPOutputStream

class TarExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun writeOctal(buf: ByteArray, off: Int, len: Int, value: Long) {
        val s = value.toString(8).padStart(len - 1, '0')
        val bytes = s.toByteArray(StandardCharsets.US_ASCII)
        System.arraycopy(bytes, 0, buf, off, bytes.size)
        buf[off + len - 1] = 0
    }

    private fun addTarEntry(out: ByteArrayOutputStream, name: String, typeFlag: Byte, content: ByteArray) {
        val header = ByteArray(512)
        val nameBytes = name.toByteArray(StandardCharsets.UTF_8)
        System.arraycopy(nameBytes, 0, header, 0, minOf(nameBytes.size, 100))
        writeOctal(header, 100, 8, 493L) // 0755
        writeOctal(header, 108, 8, 0L)
        writeOctal(header, 116, 8, 0L)
        writeOctal(header, 124, 12, content.size.toLong())
        writeOctal(header, 136, 12, 1700000000L)
        for (i in 148 until 156) header[i] = ' '.code.toByte()
        header[156] = typeFlag
        System.arraycopy("ustar".toByteArray(StandardCharsets.US_ASCII), 0, header, 257, 5)
        var sum = 0
        for (b in header) sum += (b.toInt() and 0xFF)
        writeOctal(header, 148, 7, sum.toLong())
        header[155] = ' '.code.toByte()

        out.write(header)
        out.write(content)
        val pad = (512 - (content.size % 512)) % 512
        if (pad > 0) out.write(ByteArray(pad))
    }

    @Test
    fun extractsElfBinaryFromTarGzWithLongNameAndDocs() {
        val rawTar = ByteArrayOutputStream()
        addTarEntry(rawTar, "stockfish/README.md", '0'.code.toByte(), "# Stockfish\n".toByteArray())

        val longPath = "stockfish/android_builds/universal_arm64_very_long_directory_path_for_gnu_longname_test/stockfish-android-arm64-universal"
        val longNamePayload = (longPath + "\u0000").toByteArray(StandardCharsets.UTF_8)
        addTarEntry(rawTar, "././@LongLink", 'L'.code.toByte(), longNamePayload)

        val fakeElf = byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte()) +
            ByteArray(2048) { (it % 127).toByte() }
        addTarEntry(rawTar, longPath.take(99), '0'.code.toByte(), fakeElf)

        // End of archive (two zero blocks)
        rawTar.write(ByteArray(1024))

        val gzFile = tempFolder.newFile("stockfish.tar.gz")
        GZIPOutputStream(FileOutputStream(gzFile)).use { it.write(rawTar.toByteArray()) }

        val dest = tempFolder.newFile("stockfish_out")
        val extracted = TarExtractor.extractStockfishElf(gzFile, dest)

        assertEquals(longPath, extracted.archivePath)
        assertEquals(fakeElf.size.toLong(), extracted.byteCount)
        assertArrayEquals(fakeElf, dest.readBytes())
    }
}
