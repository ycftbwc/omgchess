package com.omgchess.app.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PositionRulesTest {

    @Test
    fun fenRoundTrip() {
        val fens = listOf(
            Position.STARTPOS_FEN,
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 12 34"
        )
        for (fen in fens) {
            assertEquals(fen, Position.fromFen(fen).toFen())
        }
    }

    @Test
    fun sanDisambiguationAndCheckMate() {
        // Two rooks on a1 and h1 can both reach d1; file disambiguation Rad1
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/R3K2R w - - 0 1")
        val move = Move(Squares.A1, Squares.D1)
        assertEquals("Rad1", pos.moveToSan(move))

        // Two rooks on a1 and a8 can both reach a4; rank disambiguation R1a4
        val rankPos = Position.fromFen("R3k3/8/8/8/8/8/8/R3K3 w - - 0 1")
        assertEquals("R1a4", rankPos.moveToSan(Move(Squares.A1, Squares.fromAlgebraic("a4"))))

        // Fool's mate produces '#'
        var game = Position.STARTPOS
        for (uci in listOf("f2f3", "e7e5", "g2g4")) {
            game = game.makeMove(Move.fromUci(uci)!!)
        }
        val mateMove = Move.fromUci("d8h4")!!
        assertEquals("Qh4#", game.moveToSan(mateMove))
        val afterMate = game.makeMove(mateMove)
        assertEquals(GameStatus.CHECKMATE_BLACK_WINS, afterMate.evaluateGameStatus())
    }

    @Test
    fun stalemateFiftyMoveAndInsufficientMaterial() {
        val stalematePos = Position.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertEquals(GameStatus.STALEMATE, stalematePos.evaluateGameStatus())

        val fiftyMovePos = Position.fromFen("4k3/8/8/8/8/8/R7/4K3 w - - 100 80")
        assertEquals(GameStatus.DRAW_FIFTY_MOVE, fiftyMovePos.evaluateGameStatus())

        val kbnSame = Position.fromFen("4k3/8/8/8/8/8/2B5/3bK3 w - - 0 1")
        // c2 is light? (2+1=3 odd=light), d1 is (3+0=3 odd=light) -> same color bishops
        assertTrue(kbnSame.isInsufficientMaterial())
        assertEquals(GameStatus.DRAW_INSUFFICIENT_MATERIAL, kbnSame.evaluateGameStatus())
    }

    @Test
    fun threefoldRepetitionDetected() {
        val pos = Position.STARTPOS
        assertEquals(GameStatus.DRAW_REPETITION, pos.evaluateGameStatus(repetitionCount = 3))
    }
}
