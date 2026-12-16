package com.omgchess.app.chess

import org.junit.Assert.assertEquals
import org.junit.Test

class PerftTest {

    private fun perft(pos: Position, depth: Int): Long {
        if (depth == 0) return 1L
        val moves = pos.generateLegalMoves()
        if (depth == 1) return moves.size.toLong()
        var nodes = 0L
        for (m in moves) {
            nodes += perft(pos.makeMove(m), depth - 1)
        }
        return nodes
    }

    @Test
    fun startposPerft() {
        val pos = Position.STARTPOS
        assertEquals(20L, perft(pos, 1))
        assertEquals(400L, perft(pos, 2))
        assertEquals(8902L, perft(pos, 3))
        assertEquals(197281L, perft(pos, 4))
    }

    @Test
    fun kiwipetePerft() {
        val pos = Position.fromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
        assertEquals(48L, perft(pos, 1))
        assertEquals(2039L, perft(pos, 2))
        assertEquals(97862L, perft(pos, 3))
    }

    @Test
    fun enPassantHorizontalPinPerft() {
        val pos = Position.fromFen("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1")
        assertEquals(14L, perft(pos, 1))
        assertEquals(191L, perft(pos, 2))
        assertEquals(2812L, perft(pos, 3))
        assertEquals(43238L, perft(pos, 4))
    }

    @Test
    fun promotionsAndCastlingEdgeCasePerft() {
        val pos = Position.fromFen("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1")
        assertEquals(6L, perft(pos, 1))
        assertEquals(264L, perft(pos, 2))
        assertEquals(9467L, perft(pos, 3))
    }
}
