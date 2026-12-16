package com.omgchess.app.book

import com.omgchess.app.chess.Move
import com.omgchess.app.chess.PieceType
import com.omgchess.app.chess.Position
import com.omgchess.app.chess.Squares
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File

class PolyglotBookTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private data class RawRecord(val key: Long, val move: Int, val weight: Int, val learn: Int)

    private fun encodeMove(fromFile: Int, fromRank: Int, toFile: Int, toRank: Int, promo: Int = 0): Int {
        return toFile or (toRank shl 3) or (fromFile shl 6) or (fromRank shl 9) or (promo shl 12)
    }

    private fun writeBook(records: List<RawRecord>): File {
        val sorted = records.sortedWith { a, b -> java.lang.Long.compareUnsigned(a.key, b.key) }
        val file = tempFolder.newFile("test_book.bin")
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { dos ->
            for (r in sorted) {
                dos.writeLong(r.key)
                dos.writeShort(r.move)
                dos.writeShort(r.weight)
                dos.writeInt(r.learn)
            }
        }
        file.writeBytes(baos.toByteArray())
        return file
    }

    @Test
    fun probeAndBestOnlySelectionWorkWithUnsignedKeys() {
        val startKey = PolyglotZobrist.hash(Position.STARTPOS)
        // Also test a castling-ready position where Polyglot stores e1h1 for O-O
        val castlePos = Position.fromFen("r3k2r/pppppppp/8/8/8/8/PPPPPPPP/R3K2R w KQkq - 0 1")
        val castleKey = PolyglotZobrist.hash(castlePos)

        // Include @PG@ key=0 header + high-bit unsigned key to verify unsigned sort/search
        val records = listOf(
            RawRecord(0L, 0x4050, 0x4740, 0),
            RawRecord(startKey, encodeMove(4, 1, 4, 3), weight = 100, learn = 0), // e2e4
            RawRecord(startKey, encodeMove(3, 1, 3, 3), weight = 40, learn = 0),  // d2d4
            RawRecord(castleKey, encodeMove(4, 0, 7, 0), weight = 90, learn = 0), // e1h1 -> O-O
            RawRecord(0xF000000000000001uL.toLong(), encodeMove(0, 1, 0, 2), weight = 1, learn = 0)
        )

        val book = PolyglotBook(writeBook(records))
        assertTrue(book.isValidFile())

        val startEntries = book.probe(Position.STARTPOS)
        assertEquals(2, startEntries.size)
        assertEquals("e2e4", startEntries[0].move.toUci())
        assertEquals(100, startEntries[0].weight)
        assertEquals("d2d4", startEntries[1].move.toUci())

        val best = book.selectMove(Position.STARTPOS, BookSelectionMode.BEST_ONLY)
        assertNotNull(best)
        assertEquals("e2e4", best!!.move.toUci())

        val castleBest = book.selectMove(castlePos, BookSelectionMode.BEST_ONLY)
        assertNotNull(castleBest)
        assertEquals(Move(Squares.E1, Squares.G1), castleBest!!.move)
    }

    @Test
    fun decodePromotionMove() {
        val promoPos = Position.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val key = PolyglotZobrist.hash(promoPos)
        val raw = encodeMove(0, 6, 0, 7, promo = 4) // a7a8q
        val book = PolyglotBook(writeBook(listOf(RawRecord(key, raw, 50, 0))))
        val entries = book.probe(promoPos)
        assertEquals(1, entries.size)
        assertEquals(PieceType.QUEEN, entries[0].move.promotion)
    }
}
