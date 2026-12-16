package com.omgchess.app.book

import com.omgchess.app.chess.Color
import com.omgchess.app.chess.Move
import com.omgchess.app.chess.PieceType
import com.omgchess.app.chess.Position
import com.omgchess.app.chess.Squares
import java.io.File
import java.io.RandomAccessFile
import kotlin.random.Random

data class BookEntry(
    val move: Move,
    val weight: Int,
    val learn: Int
)

enum class BookSelectionMode {
    BEST_ONLY,
    WEIGHTED_TOP
}

class PolyglotBook(private val file: File) {

    fun isValidFile(): Boolean {
        if (!file.isFile) return false
        val len = file.length()
        return len >= ENTRY_SIZE && (len % ENTRY_SIZE == 0L)
    }

    fun probe(pos: Position): List<BookEntry> {
        if (!isValidFile()) return emptyList()
        val targetKey = PolyglotZobrist.hash(pos)
        val legalMoves = pos.generateLegalMoves().toHashSet()
        if (legalMoves.isEmpty()) return emptyList()

        val results = ArrayList<BookEntry>()
        RandomAccessFile(file, "r").use { raf ->
            val count = raf.length() / ENTRY_SIZE
            if (count <= 0L) return emptyList()

            var low = 0L
            var high = count - 1L
            var firstHit = -1L

            while (low <= high) {
                val mid = (low + high) ushr 1
                raf.seek(mid * ENTRY_SIZE)
                val midKey = raf.readLong()
                val cmp = java.lang.Long.compareUnsigned(midKey, targetKey)
                when {
                    cmp < 0 -> low = mid + 1L
                    cmp > 0 -> high = mid - 1L
                    else -> {
                        firstHit = mid
                        high = mid - 1L
                    }
                }
            }

            if (firstHit < 0L) return emptyList()

            var idx = firstHit
            val buf = ByteArray(16)
            while (idx < count) {
                raf.seek(idx * ENTRY_SIZE)
                val read = raf.read(buf)
                if (read < 16) break
                val entryKey = readLongBigEndian(buf, 0)
                if (entryKey != targetKey) break

                val rawMove = readUShortBigEndian(buf, 8)
                val weight = readUShortBigEndian(buf, 10)
                val learn = readIntBigEndian(buf, 12)
                val decoded = decodePolyglotMove(rawMove, pos)
                if (decoded != null && decoded in legalMoves) {
                    results.add(BookEntry(decoded, weight, learn))
                }
                idx++
            }
        }

        results.sortByDescending { it.weight }
        return results
    }

    fun selectMove(
        pos: Position,
        mode: BookSelectionMode = BookSelectionMode.BEST_ONLY,
        random: Random = Random.Default
    ): BookEntry? {
        val entries = probe(pos)
        if (entries.isEmpty()) return null

        return when (mode) {
            BookSelectionMode.BEST_ONLY -> entries.first()
            BookSelectionMode.WEIGHTED_TOP -> {
                val topWeight = entries.first().weight
                if (topWeight <= 0) return entries.first()
                val totalWeight = entries.sumOf { it.weight.toLong().coerceAtLeast(0L) }
                if (totalWeight <= 0L) return entries.first()
                var roll = random.nextLong(totalWeight)
                for (e in entries) {
                    val w = e.weight.toLong().coerceAtLeast(0L)
                    if (roll < w) return e
                    roll -= w
                }
                entries.first()
            }
        }
    }

    companion object {
        private const val ENTRY_SIZE = 16L

        fun decodePolyglotMove(rawMove: Int, pos: Position): Move? {
            if (rawMove == 0) return null
            val toFile = rawMove and 7
            val toRank = (rawMove ushr 3) and 7
            val fromFile = (rawMove ushr 6) and 7
            val fromRank = (rawMove ushr 9) and 7
            val promoCode = (rawMove ushr 12) and 7

            val from = Squares.of(fromFile, fromRank)
            var to = Squares.of(toFile, toRank)
            val promo = when (promoCode) {
                0 -> null
                1 -> PieceType.KNIGHT
                2 -> PieceType.BISHOP
                3 -> PieceType.ROOK
                4 -> PieceType.QUEEN
                else -> return null
            }

            // Polyglot encodes castling as king-captures-rook
            val moving = pos.pieceAt(from)
            if (moving != null && moving.type == com.omgchess.app.chess.PieceType.KING) {
                if (moving.color == Color.WHITE && from == Squares.E1) {
                    if (to == Squares.H1) to = Squares.G1
                    else if (to == Squares.A1) to = Squares.C1
                } else if (moving.color == Color.BLACK && from == Squares.E8) {
                    if (to == Squares.H8) to = Squares.G8
                    else if (to == Squares.A8) to = Squares.C8
                }
            }

            return Move(from, to, promo)
        }

        private fun readLongBigEndian(b: ByteArray, off: Int): Long {
            return ((b[off].toLong() and 0xFFL) shl 56) or
                ((b[off + 1].toLong() and 0xFFL) shl 48) or
                ((b[off + 2].toLong() and 0xFFL) shl 40) or
                ((b[off + 3].toLong() and 0xFFL) shl 32) or
                ((b[off + 4].toLong() and 0xFFL) shl 24) or
                ((b[off + 5].toLong() and 0xFFL) shl 16) or
                ((b[off + 6].toLong() and 0xFFL) shl 8) or
                (b[off + 7].toLong() and 0xFFL)
        }

        private fun readUShortBigEndian(b: ByteArray, off: Int): Int {
            return ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)
        }

        private fun readIntBigEndian(b: ByteArray, off: Int): Int {
            return ((b[off].toInt() and 0xFF) shl 24) or
                ((b[off + 1].toInt() and 0xFF) shl 16) or
                ((b[off + 2].toInt() and 0xFF) shl 8) or
                (b[off + 3].toInt() and 0xFF)
        }
    }
}
