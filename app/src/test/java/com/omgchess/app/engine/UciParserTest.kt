package com.omgchess.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UciParserTest {

    @Test
    fun parsesStandardInfoLine() {
        val info = UciParser.parseInfoLine(
            "info depth 28 seldepth 41 multipv 1 score cp 34 nodes 12345678 nps 2345678 tbhits 42 time 5263 pv e2e4 e7e5 g1f3"
        )
        assertNotNull(info)
        assertEquals(28, info!!.depth)
        assertEquals(41, info.selDepth)
        assertEquals(34, info.scoreCp)
        assertNull(info.mateIn)
        assertEquals(12345678L, info.nodes)
        assertEquals(2345678L, info.nps)
        assertEquals(42L, info.tbHits)
        assertEquals(5263L, info.timeMs)
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), info.pvUci)
    }

    @Test
    fun parsesMateScoreAndBestMove() {
        val mateInfo = UciParser.parseInfoLine("info depth 18 seldepth 24 score mate -3 nodes 50000 nps 1000000 time 50 pv a1a8")
        assertNotNull(mateInfo)
        assertEquals(-3, mateInfo!!.mateIn)
        assertNull(mateInfo.scoreCp)

        val bm1 = UciParser.parseBestMoveLine("bestmove e2e4 ponder e7e5")
        assertEquals(BestMoveResult("e2e4", "e7e5"), bm1)

        val bm2 = UciParser.parseBestMoveLine("bestmove g1f3")
        assertEquals(BestMoveResult("g1f3", null), bm2)

        assertNull(UciParser.parseBestMoveLine("bestmove (none)"))
    }

    @Test
    fun parsesOptionNamesAndIdName() {
        assertEquals("SyzygyPath", UciParser.parseOptionName("option name SyzygyPath type string default <empty>"))
        assertEquals("Threads", UciParser.parseOptionName("option name Threads type spin default 1 min 1 max 1024"))
        assertEquals("Stockfish dev-20261213", UciParser.parseIdName("id name Stockfish dev-20261213"))
    }
}
