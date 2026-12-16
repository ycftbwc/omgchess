package com.omgchess.app.book

import com.omgchess.app.chess.Move
import com.omgchess.app.chess.Position
import org.junit.Assert.assertEquals
import org.junit.Test

class PolyglotZobristTest {

    private fun hashAfter(vararg moves: String): Long {
        var pos = Position.STARTPOS
        for (uci in moves) {
            pos = pos.makeMove(Move.fromUci(uci)!!)
        }
        return PolyglotZobrist.hash(pos)
    }

    @Test
    fun officialPolyglotTestVectors() {
        assertEquals(0x463b96181691fc9cuL.toLong(), hashAfter())
        assertEquals(0x823c9b50fd114196uL.toLong(), hashAfter("e2e4"))
        assertEquals(0x0756b94461c50fb0uL.toLong(), hashAfter("e2e4", "d7d5"))
        assertEquals(0x662fafb965db29d4uL.toLong(), hashAfter("e2e4", "d7d5", "e4e5"))
        assertEquals(0x22a48b5a8e47ff78uL.toLong(), hashAfter("e2e4", "d7d5", "e4e5", "f7f5"))
        assertEquals(0x652a607ca3f242c1uL.toLong(), hashAfter("e2e4", "d7d5", "e4e5", "f7f5", "e1e2"))
        assertEquals(0x00fdd303c946bdd9uL.toLong(), hashAfter("e2e4", "d7d5", "e4e5", "f7f5", "e1e2", "e8f7"))
        assertEquals(0x3c8123ea7b067637uL.toLong(), hashAfter("a2a4", "b7b5", "h2h4", "b5b4", "c2c4"))
        assertEquals(0x5c3f9b829b279560uL.toLong(), hashAfter("a2a4", "b7b5", "h2h4", "b5b4", "c2c4", "b4c3", "a1a3"))
    }
}
