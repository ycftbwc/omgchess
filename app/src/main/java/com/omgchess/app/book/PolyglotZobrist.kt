package com.omgchess.app.book

import com.omgchess.app.chess.Color
import com.omgchess.app.chess.Position
import com.omgchess.app.chess.Squares
import kotlin.math.abs

object PolyglotZobrist {
    fun hash(pos: Position): Long {
        val keys = PolyglotZobristTable.KEYS
        var key = 0L

        for (sq in 0..63) {
            val code = pos.pieceCodeAt(sq)
            if (code != 0) {
                val kind = (abs(code) - 1) * 2 + if (code > 0) 1 else 0
                key = key xor keys[64 * kind + sq]
            }
        }

        val castle = pos.castlingRights
        if ((castle and Position.CASTLE_WK) != 0) key = key xor keys[768]
        if ((castle and Position.CASTLE_WQ) != 0) key = key xor keys[769]
        if ((castle and Position.CASTLE_BK) != 0) key = key xor keys[770]
        if ((castle and Position.CASTLE_BQ) != 0) key = key xor keys[771]

        val ep = pos.enPassantSquare
        if (ep != -1) {
            val epFile = Squares.file(ep)
            val pawnRank = if (pos.sideToMove == Color.WHITE) 4 else 3
            val myPawnCode = if (pos.sideToMove == Color.WHITE) 1 else -1
            val hasLeft = epFile > 0 && pos.pieceCodeAt(Squares.of(epFile - 1, pawnRank)) == myPawnCode
            val hasRight = epFile < 7 && pos.pieceCodeAt(Squares.of(epFile + 1, pawnRank)) == myPawnCode
            if (hasLeft || hasRight) {
                key = key xor keys[772 + epFile]
            }
        }

        if (pos.sideToMove == Color.WHITE) {
            key = key xor keys[780]
        }

        return key
    }
}
