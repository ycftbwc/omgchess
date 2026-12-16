package com.omgchess.app.chess

enum class Color {
    WHITE,
    BLACK;

    fun opposite(): Color = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(val fenChar: Char, val sanLetter: String, val valueCp: Int) {
    PAWN('P', "", 100),
    KNIGHT('N', "N", 320),
    BISHOP('B', "B", 330),
    ROOK('R', "R", 500),
    QUEEN('Q', "Q", 900),
    KING('K', "K", 0);

    companion object {
        fun fromUciPromotion(c: Char): PieceType? = when (c.lowercaseChar()) {
            'n' -> KNIGHT
            'b' -> BISHOP
            'r' -> ROOK
            'q' -> QUEEN
            else -> null
        }

        fun toUciChar(type: PieceType): Char = when (type) {
            KNIGHT -> 'n'
            BISHOP -> 'b'
            ROOK -> 'r'
            QUEEN -> 'q'
            PAWN -> 'p'
            KING -> 'k'
        }
    }
}

data class Piece(val color: Color, val type: PieceType) {
    fun toFenChar(): Char {
        val c = type.fenChar
        return if (color == Color.WHITE) c else c.lowercaseChar()
    }

    fun toCode(): Byte {
        val base = when (type) {
            PieceType.PAWN -> 1
            PieceType.KNIGHT -> 2
            PieceType.BISHOP -> 3
            PieceType.ROOK -> 4
            PieceType.QUEEN -> 5
            PieceType.KING -> 6
        }
        return (if (color == Color.WHITE) base else -base).toByte()
    }

    companion object {
        fun fromCode(code: Byte): Piece? {
            if (code.toInt() == 0) return null
            val color = if (code > 0) Color.WHITE else Color.BLACK
            val type = when (kotlin.math.abs(code.toInt())) {
                1 -> PieceType.PAWN
                2 -> PieceType.KNIGHT
                3 -> PieceType.BISHOP
                4 -> PieceType.ROOK
                5 -> PieceType.QUEEN
                6 -> PieceType.KING
                else -> return null
            }
            return Piece(color, type)
        }

        fun fromFenChar(c: Char): Piece? {
            val color = if (c.isUpperCase()) Color.WHITE else Color.BLACK
            val type = when (c.uppercaseChar()) {
                'P' -> PieceType.PAWN
                'N' -> PieceType.KNIGHT
                'B' -> PieceType.BISHOP
                'R' -> PieceType.ROOK
                'Q' -> PieceType.QUEEN
                'K' -> PieceType.KING
                else -> return null
            }
            return Piece(color, type)
        }
    }
}

object Squares {
    const val A1 = 0
    const val B1 = 1
    const val C1 = 2
    const val D1 = 3
    const val E1 = 4
    const val F1 = 5
    const val G1 = 6
    const val H1 = 7

    const val A8 = 56
    const val B8 = 57
    const val C8 = 58
    const val D8 = 59
    const val E8 = 60
    const val F8 = 61
    const val G8 = 62
    const val H8 = 63

    fun of(file: Int, rank: Int): Int = rank * 8 + file
    fun file(sq: Int): Int = sq and 7
    fun rank(sq: Int): Int = sq ushr 3

    fun toAlgebraic(sq: Int): String {
        val f = ('a'.code + file(sq)).toChar()
        val r = ('1'.code + rank(sq)).toChar()
        return "$f$r"
    }

    fun fromAlgebraic(s: String): Int {
        require(s.length == 2) { "Invalid square: $s" }
        val f = s[0] - 'a'
        val r = s[1] - '1'
        require(f in 0..7 && r in 0..7) { "Square out of bounds: $s" }
        return of(f, r)
    }
}

data class Move(
    val from: Int,
    val to: Int,
    val promotion: PieceType? = null
) {
    fun toUci(): String {
        val base = Squares.toAlgebraic(from) + Squares.toAlgebraic(to)
        return if (promotion != null) base + PieceType.toUciChar(promotion) else base
    }

    companion object {
        fun fromUci(uci: String): Move? {
            if (uci.length !in 4..5) return null
            return try {
                val from = Squares.fromAlgebraic(uci.substring(0, 2))
                val to = Squares.fromAlgebraic(uci.substring(2, 4))
                val promo = if (uci.length == 5) {
                    PieceType.fromUciPromotion(uci[4]) ?: return null
                } else null
                Move(from, to, promo)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}

enum class GameStatus(val isOver: Boolean, val label: String) {
    ONGOING(false, "Ongoing"),
    CHECKMATE_WHITE_WINS(true, "Checkmate · White wins (1-0)"),
    CHECKMATE_BLACK_WINS(true, "Checkmate · Black wins (0-1)"),
    STALEMATE(true, "Draw · Stalemate (½-½)"),
    DRAW_FIFTY_MOVE(true, "Draw · 50-move rule (½-½)"),
    DRAW_REPETITION(true, "Draw · Threefold repetition (½-½)"),
    DRAW_INSUFFICIENT_MATERIAL(true, "Draw · Insufficient material (½-½)"),
    WHITE_FLAGGED(true, "Time out · Black wins (0-1)"),
    BLACK_FLAGGED(true, "Time out · White wins (1-0)"),
    WHITE_RESIGNED(true, "White resigned (0-1)"),
    BLACK_RESIGNED(true, "Black resigned (1-0)")
}
