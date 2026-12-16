package com.omgchess.app.chess

import kotlin.math.abs

class Position private constructor(
    private val board: ByteArray,
    val sideToMove: Color,
    val castlingRights: Int,
    val enPassantSquare: Int,
    val halfMoveClock: Int,
    val fullMoveNumber: Int
) {
    fun pieceAt(sq: Int): Piece? = Piece.fromCode(board[sq])

    fun pieceCodeAt(sq: Int): Int = board[sq].toInt()

    fun kingSquare(color: Color): Int {
        val target = if (color == Color.WHITE) 6 else -6
        for (sq in 0..63) {
            if (board[sq].toInt() == target) return sq
        }
        return -1
    }

    fun isInCheck(color: Color = sideToMove): Boolean {
        val kSq = kingSquare(color)
        if (kSq < 0) return false
        return isSquareAttacked(kSq, color.opposite())
    }

    fun isSquareAttacked(sq: Int, byColor: Color): Boolean {
        val sqF = Squares.file(sq)
        val sqR = Squares.rank(sq)
        val enemySign = if (byColor == Color.WHITE) 1 else -1

        // Pawn attacks
        val pawnDir = if (byColor == Color.WHITE) -1 else 1
        val pawnRank = sqR + pawnDir
        if (pawnRank in 0..7) {
            val pawnCode = 1 * enemySign
            if (sqF > 0 && board[Squares.of(sqF - 1, pawnRank)].toInt() == pawnCode) return true
            if (sqF < 7 && board[Squares.of(sqF + 1, pawnRank)].toInt() == pawnCode) return true
        }

        // Knight attacks
        val knightCode = 2 * enemySign
        for (i in KNIGHT_DF.indices) {
            val nf = sqF + KNIGHT_DF[i]
            val nr = sqR + KNIGHT_DR[i]
            if (nf in 0..7 && nr in 0..7) {
                if (board[Squares.of(nf, nr)].toInt() == knightCode) return true
            }
        }

        // King attacks
        val kingCode = 6 * enemySign
        for (dr in -1..1) {
            for (df in -1..1) {
                if (dr == 0 && df == 0) continue
                val kf = sqF + df
                val kr = sqR + dr
                if (kf in 0..7 && kr in 0..7) {
                    if (board[Squares.of(kf, kr)].toInt() == kingCode) return true
                }
            }
        }

        // Orthogonal rays (Rook / Queen)
        val rookCode = 4 * enemySign
        val queenCode = 5 * enemySign
        for (d in ORTHO_DIRS) {
            var f = sqF + d[0]
            var r = sqR + d[1]
            while (f in 0..7 && r in 0..7) {
                val c = board[Squares.of(f, r)].toInt()
                if (c != 0) {
                    if (c == rookCode || c == queenCode) return true
                    break
                }
                f += d[0]
                r += d[1]
            }
        }

        // Diagonal rays (Bishop / Queen)
        val bishopCode = 3 * enemySign
        for (d in DIAG_DIRS) {
            var f = sqF + d[0]
            var r = sqR + d[1]
            while (f in 0..7 && r in 0..7) {
                val c = board[Squares.of(f, r)].toInt()
                if (c != 0) {
                    if (c == bishopCode || c == queenCode) return true
                    break
                }
                f += d[0]
                r += d[1]
            }
        }

        return false
    }

    fun generateLegalMoves(): List<Move> {
        val pseudo = ArrayList<Move>(48)
        val mySign = if (sideToMove == Color.WHITE) 1 else -1

        for (sq in 0..63) {
            val code = board[sq].toInt()
            if (code == 0 || (code > 0) != (mySign > 0)) continue
            val type = abs(code)
            val f = Squares.file(sq)
            val r = Squares.rank(sq)

            when (type) {
                1 -> genPawnMoves(sq, f, r, sideToMove, pseudo)
                2 -> genStepMoves(sq, f, r, KNIGHT_DF, KNIGHT_DR, mySign, pseudo)
                3 -> genSlideMoves(sq, f, r, DIAG_DIRS, mySign, pseudo)
                4 -> genSlideMoves(sq, f, r, ORTHO_DIRS, mySign, pseudo)
                5 -> {
                    genSlideMoves(sq, f, r, DIAG_DIRS, mySign, pseudo)
                    genSlideMoves(sq, f, r, ORTHO_DIRS, mySign, pseudo)
                }
                6 -> genKingMoves(sq, f, r, sideToMove, mySign, pseudo)
            }
        }

        val legal = ArrayList<Move>(pseudo.size)
        for (m in pseudo) {
            if (isMoveLegal(m)) {
                legal.add(m)
            }
        }
        return legal
    }

    private fun genPawnMoves(sq: Int, f: Int, r: Int, color: Color, out: MutableList<Move>) {
        val dir = if (color == Color.WHITE) 1 else -1
        val startRank = if (color == Color.WHITE) 1 else 6
        val promoRank = if (color == Color.WHITE) 7 else 0
        val nextR = r + dir
        if (nextR !in 0..7) return

        // Single push
        val fwd = Squares.of(f, nextR)
        if (board[fwd].toInt() == 0) {
            if (nextR == promoRank) {
                addPromotions(sq, fwd, out)
            } else {
                out.add(Move(sq, fwd))
                // Double push
                if (r == startRank) {
                    val dbl = Squares.of(f, r + 2 * dir)
                    if (board[dbl].toInt() == 0) {
                        out.add(Move(sq, dbl))
                    }
                }
            }
        }

        // Captures + En passant
        val mySign = if (color == Color.WHITE) 1 else -1
        for (df in intArrayOf(-1, 1)) {
            val nf = f + df
            if (nf !in 0..7) continue
            val capSq = Squares.of(nf, nextR)
            val target = board[capSq].toInt()
            if (target != 0 && (target > 0) != (mySign > 0)) {
                if (nextR == promoRank) {
                    addPromotions(sq, capSq, out)
                } else {
                    out.add(Move(sq, capSq))
                }
            } else if (capSq == enPassantSquare && target == 0) {
                out.add(Move(sq, capSq))
            }
        }
    }

    private fun addPromotions(from: Int, to: Int, out: MutableList<Move>) {
        out.add(Move(from, to, PieceType.QUEEN))
        out.add(Move(from, to, PieceType.ROOK))
        out.add(Move(from, to, PieceType.BISHOP))
        out.add(Move(from, to, PieceType.KNIGHT))
    }

    private fun genStepMoves(
        sq: Int,
        f: Int,
        r: Int,
        dfs: IntArray,
        drs: IntArray,
        mySign: Int,
        out: MutableList<Move>
    ) {
        for (i in dfs.indices) {
            val nf = f + dfs[i]
            val nr = r + drs[i]
            if (nf in 0..7 && nr in 0..7) {
                val targetSq = Squares.of(nf, nr)
                val target = board[targetSq].toInt()
                if (target == 0 || (target > 0) != (mySign > 0)) {
                    out.add(Move(sq, targetSq))
                }
            }
        }
    }

    private fun genSlideMoves(
        sq: Int,
        f: Int,
        r: Int,
        dirs: Array<IntArray>,
        mySign: Int,
        out: MutableList<Move>
    ) {
        for (d in dirs) {
            var nf = f + d[0]
            var nr = r + d[1]
            while (nf in 0..7 && nr in 0..7) {
                val targetSq = Squares.of(nf, nr)
                val target = board[targetSq].toInt()
                if (target == 0) {
                    out.add(Move(sq, targetSq))
                } else {
                    if ((target > 0) != (mySign > 0)) {
                        out.add(Move(sq, targetSq))
                    }
                    break
                }
                nf += d[0]
                nr += d[1]
            }
        }
    }

    private fun genKingMoves(sq: Int, f: Int, r: Int, color: Color, mySign: Int, out: MutableList<Move>) {
        for (dr in -1..1) {
            for (df in -1..1) {
                if (dr == 0 && df == 0) continue
                val nf = f + df
                val nr = r + dr
                if (nf in 0..7 && nr in 0..7) {
                    val targetSq = Squares.of(nf, nr)
                    val target = board[targetSq].toInt()
                    if (target == 0 || (target > 0) != (mySign > 0)) {
                        out.add(Move(sq, targetSq))
                    }
                }
            }
        }

        val enemy = color.opposite()
        if (color == Color.WHITE && sq == Squares.E1) {
            if ((castlingRights and CASTLE_WK) != 0 &&
                board[Squares.H1].toInt() == 4 &&
                board[Squares.F1].toInt() == 0 &&
                board[Squares.G1].toInt() == 0 &&
                !isSquareAttacked(Squares.E1, enemy) &&
                !isSquareAttacked(Squares.F1, enemy) &&
                !isSquareAttacked(Squares.G1, enemy)
            ) {
                out.add(Move(Squares.E1, Squares.G1))
            }
            if ((castlingRights and CASTLE_WQ) != 0 &&
                board[Squares.A1].toInt() == 4 &&
                board[Squares.D1].toInt() == 0 &&
                board[Squares.C1].toInt() == 0 &&
                board[Squares.B1].toInt() == 0 &&
                !isSquareAttacked(Squares.E1, enemy) &&
                !isSquareAttacked(Squares.D1, enemy) &&
                !isSquareAttacked(Squares.C1, enemy)
            ) {
                out.add(Move(Squares.E1, Squares.C1))
            }
        } else if (color == Color.BLACK && sq == Squares.E8) {
            if ((castlingRights and CASTLE_BK) != 0 &&
                board[Squares.H8].toInt() == -4 &&
                board[Squares.F8].toInt() == 0 &&
                board[Squares.G8].toInt() == 0 &&
                !isSquareAttacked(Squares.E8, enemy) &&
                !isSquareAttacked(Squares.F8, enemy) &&
                !isSquareAttacked(Squares.G8, enemy)
            ) {
                out.add(Move(Squares.E8, Squares.G8))
            }
            if ((castlingRights and CASTLE_BQ) != 0 &&
                board[Squares.A8].toInt() == -4 &&
                board[Squares.D8].toInt() == 0 &&
                board[Squares.C8].toInt() == 0 &&
                board[Squares.B8].toInt() == 0 &&
                !isSquareAttacked(Squares.E8, enemy) &&
                !isSquareAttacked(Squares.D8, enemy) &&
                !isSquareAttacked(Squares.C8, enemy)
            ) {
                out.add(Move(Squares.E8, Squares.C8))
            }
        }
    }

    private fun isMoveLegal(move: Move): Boolean {
        val movingCode = board[move.from].toInt()
        val movingType = abs(movingCode)
        // Castling already validated non-check on origin, transit, and dest
        if (movingType == 6 && abs(Squares.file(move.to) - Squares.file(move.from)) == 2) {
            return true
        }

        val savedFrom = board[move.from]
        val savedTo = board[move.to]
        var epCapturedSq = -1
        var savedEp: Byte = 0

        if (movingType == 1 && move.to == enPassantSquare && savedTo.toInt() == 0) {
            val capRank = Squares.rank(move.from)
            val capFile = Squares.file(move.to)
            epCapturedSq = Squares.of(capFile, capRank)
            savedEp = board[epCapturedSq]
            board[epCapturedSq] = 0
        }

        board[move.from] = 0
        board[move.to] = savedFrom
        val inCheck = isInCheck(sideToMove)

        board[move.from] = savedFrom
        board[move.to] = savedTo
        if (epCapturedSq >= 0) {
            board[epCapturedSq] = savedEp
        }
        return !inCheck
    }

    fun makeMove(move: Move): Position {
        val nextBoard = board.copyOf()
        val moving = pieceAt(move.from) ?: error("No piece at ${Squares.toAlgebraic(move.from)}")
        val target = pieceAt(move.to)
        var isCapture = target != null

        // Handle en passant capture
        if (moving.type == PieceType.PAWN && move.to == enPassantSquare && target == null) {
            val capSq = Squares.of(Squares.file(move.to), Squares.rank(move.from))
            nextBoard[capSq] = 0
            isCapture = true
        }

        // Move piece (with optional promotion)
        nextBoard[move.from] = 0
        nextBoard[move.to] = if (move.promotion != null) {
            Piece(moving.color, move.promotion).toCode()
        } else {
            moving.toCode()
        }

        // Handle castling rook move
        if (moving.type == PieceType.KING && abs(Squares.file(move.to) - Squares.file(move.from)) == 2) {
            when (move.to) {
                Squares.G1 -> {
                    nextBoard[Squares.F1] = nextBoard[Squares.H1]
                    nextBoard[Squares.H1] = 0
                }
                Squares.C1 -> {
                    nextBoard[Squares.D1] = nextBoard[Squares.A1]
                    nextBoard[Squares.A1] = 0
                }
                Squares.G8 -> {
                    nextBoard[Squares.F8] = nextBoard[Squares.H8]
                    nextBoard[Squares.H8] = 0
                }
                Squares.C8 -> {
                    nextBoard[Squares.D8] = nextBoard[Squares.A8]
                    nextBoard[Squares.A8] = 0
                }
            }
        }

        // Update en passant square
        val nextEp = if (moving.type == PieceType.PAWN &&
            abs(Squares.rank(move.to) - Squares.rank(move.from)) == 2
        ) {
            (move.from + move.to) / 2
        } else {
            -1
        }

        // Update castling rights
        var nextCastle = castlingRights
        if (moving.type == PieceType.KING) {
            nextCastle = if (moving.color == Color.WHITE) {
                nextCastle and (CASTLE_WK or CASTLE_WQ).inv()
            } else {
                nextCastle and (CASTLE_BK or CASTLE_BQ).inv()
            }
        }
        if (move.from == Squares.H1 || move.to == Squares.H1) nextCastle = nextCastle and CASTLE_WK.inv()
        if (move.from == Squares.A1 || move.to == Squares.A1) nextCastle = nextCastle and CASTLE_WQ.inv()
        if (move.from == Squares.H8 || move.to == Squares.H8) nextCastle = nextCastle and CASTLE_BK.inv()
        if (move.from == Squares.A8 || move.to == Squares.A8) nextCastle = nextCastle and CASTLE_BQ.inv()

        val nextHalfMove = if (moving.type == PieceType.PAWN || isCapture) 0 else halfMoveClock + 1
        val nextFullMove = if (sideToMove == Color.BLACK) fullMoveNumber + 1 else fullMoveNumber

        return Position(
            board = nextBoard,
            sideToMove = sideToMove.opposite(),
            castlingRights = nextCastle,
            enPassantSquare = nextEp,
            halfMoveClock = nextHalfMove,
            fullMoveNumber = nextFullMove
        )
    }

    fun moveToSan(move: Move): String {
        val moving = pieceAt(move.from) ?: return move.toUci()
        val after = makeMove(move)
        val suffix = when {
            after.generateLegalMoves().isEmpty() && after.isInCheck(after.sideToMove) -> "#"
            after.isInCheck(after.sideToMove) -> "+"
            else -> ""
        }

        if (moving.type == PieceType.KING && abs(Squares.file(move.to) - Squares.file(move.from)) == 2) {
            val castle = if (Squares.file(move.to) == 6) "O-O" else "O-O-O"
            return castle + suffix
        }

        val isEpCapture = moving.type == PieceType.PAWN && move.to == enPassantSquare && pieceAt(move.to) == null
        val isCapture = pieceAt(move.to) != null || isEpCapture

        if (moving.type == PieceType.PAWN) {
            val sb = StringBuilder()
            if (isCapture) {
                sb.append(('a'.code + Squares.file(move.from)).toChar())
                sb.append('x')
            }
            sb.append(Squares.toAlgebraic(move.to))
            if (move.promotion != null) {
                sb.append('=').append(move.promotion.fenChar)
            }
            sb.append(suffix)
            return sb.toString()
        }

        // Piece disambiguation
        val others = generateLegalMoves().filter { other ->
            other.from != move.from &&
                other.to == move.to &&
                pieceAt(other.from)?.type == moving.type
        }
        val disambig = if (others.isEmpty()) {
            ""
        } else {
            val fromFile = Squares.file(move.from)
            val fromRank = Squares.rank(move.from)
            val sameFile = others.any { Squares.file(it.from) == fromFile }
            val sameRank = others.any { Squares.rank(it.from) == fromRank }
            buildString {
                if (!sameFile) {
                    append(('a'.code + fromFile).toChar())
                } else if (!sameRank) {
                    append(('1'.code + fromRank).toChar())
                } else {
                    append(('a'.code + fromFile).toChar())
                    append(('1'.code + fromRank).toChar())
                }
            }
        }

        return buildString {
            append(moving.type.sanLetter)
            append(disambig)
            if (isCapture) append('x')
            append(Squares.toAlgebraic(move.to))
            append(suffix)
        }
    }

    fun isInsufficientMaterial(): Boolean {
        var whiteMinors = 0
        var blackMinors = 0
        var whiteBishopSqColor = -1
        var blackBishopSqColor = -1

        for (sq in 0..63) {
            val p = pieceAt(sq) ?: continue
            when (p.type) {
                PieceType.PAWN, PieceType.ROOK, PieceType.QUEEN -> return false
                PieceType.KNIGHT -> {
                    if (p.color == Color.WHITE) whiteMinors++ else blackMinors++
                }
                PieceType.BISHOP -> {
                    val sqCol = (Squares.file(sq) + Squares.rank(sq)) and 1
                    if (p.color == Color.WHITE) {
                        whiteMinors++
                        if (whiteBishopSqColor == -1) whiteBishopSqColor = sqCol
                        else if (whiteBishopSqColor != sqCol) return false
                    } else {
                        blackMinors++
                        if (blackBishopSqColor == -1) blackBishopSqColor = sqCol
                        else if (blackBishopSqColor != sqCol) return false
                    }
                }
                PieceType.KING -> Unit
            }
        }

        val totalMinors = whiteMinors + blackMinors
        if (totalMinors <= 1) return true
        // K+B vs K+B on same color squares
        if (whiteMinors == 1 && blackMinors == 1 &&
            whiteBishopSqColor != -1 && whiteBishopSqColor == blackBishopSqColor
        ) {
            return true
        }
        return false
    }

    fun evaluateGameStatus(repetitionCount: Int = 1): GameStatus {
        val legal = generateLegalMoves()
        if (legal.isEmpty()) {
            return if (isInCheck(sideToMove)) {
                if (sideToMove == Color.WHITE) GameStatus.CHECKMATE_BLACK_WINS
                else GameStatus.CHECKMATE_WHITE_WINS
            } else {
                GameStatus.STALEMATE
            }
        }
        if (halfMoveClock >= 100) return GameStatus.DRAW_FIFTY_MOVE
        if (repetitionCount >= 3) return GameStatus.DRAW_REPETITION
        if (isInsufficientMaterial()) return GameStatus.DRAW_INSUFFICIENT_MATERIAL
        return GameStatus.ONGOING
    }

    fun repetitionKey(): String {
        val epValid = if (enPassantSquare != -1 && hasLegalEnPassant()) {
            Squares.toAlgebraic(enPassantSquare)
        } else {
            "-"
        }
        return "${boardFenPart()} ${if (sideToMove == Color.WHITE) 'w' else 'b'} ${castlingFenPart()} $epValid"
    }

    private fun hasLegalEnPassant(): Boolean {
        if (enPassantSquare == -1) return false
        val epFile = Squares.file(enPassantSquare)
        val capRank = if (sideToMove == Color.WHITE) 4 else 3
        val pawnCode = if (sideToMove == Color.WHITE) 1 else -1
        for (df in intArrayOf(-1, 1)) {
            val f = epFile + df
            if (f in 0..7) {
                val from = Squares.of(f, capRank)
                if (board[from].toInt() == pawnCode && isMoveLegal(Move(from, enPassantSquare))) {
                    return true
                }
            }
        }
        return false
    }

    fun materialDiffPawns(): Int {
        var white = 0
        var black = 0
        for (sq in 0..63) {
            val p = pieceAt(sq) ?: continue
            val pts = when (p.type) {
                PieceType.PAWN -> 1
                PieceType.KNIGHT, PieceType.BISHOP -> 3
                PieceType.ROOK -> 5
                PieceType.QUEEN -> 9
                PieceType.KING -> 0
            }
            if (p.color == Color.WHITE) white += pts else black += pts
        }
        return white - black
    }

    private fun boardFenPart(): String = buildString {
        for (r in 7 downTo 0) {
            var empty = 0
            for (f in 0..7) {
                val p = pieceAt(Squares.of(f, r))
                if (p == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        append(empty)
                        empty = 0
                    }
                    append(p.toFenChar())
                }
            }
            if (empty > 0) append(empty)
            if (r > 0) append('/')
        }
    }

    private fun castlingFenPart(): String = buildString {
        if ((castlingRights and CASTLE_WK) != 0) append('K')
        if ((castlingRights and CASTLE_WQ) != 0) append('Q')
        if ((castlingRights and CASTLE_BK) != 0) append('k')
        if ((castlingRights and CASTLE_BQ) != 0) append('q')
        if (isEmpty()) append('-')
    }

    fun toFen(): String {
        val side = if (sideToMove == Color.WHITE) 'w' else 'b'
        val ep = if (enPassantSquare == -1) "-" else Squares.toAlgebraic(enPassantSquare)
        return "${boardFenPart()} $side ${castlingFenPart()} $ep $halfMoveClock $fullMoveNumber"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Position) return false
        return sideToMove == other.sideToMove &&
            castlingRights == other.castlingRights &&
            enPassantSquare == other.enPassantSquare &&
            halfMoveClock == other.halfMoveClock &&
            fullMoveNumber == other.fullMoveNumber &&
            board.contentEquals(other.board)
    }

    override fun hashCode(): Int {
        var res = board.contentHashCode()
        res = 31 * res + sideToMove.hashCode()
        res = 31 * res + castlingRights
        res = 31 * res + enPassantSquare
        res = 31 * res + halfMoveClock
        res = 31 * res + fullMoveNumber
        return res
    }

    companion object {
        const val STARTPOS_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        const val CASTLE_WK = 1
        const val CASTLE_WQ = 2
        const val CASTLE_BK = 4
        const val CASTLE_BQ = 8

        private val KNIGHT_DF = intArrayOf(-2, -1, 1, 2, 2, 1, -1, -2)
        private val KNIGHT_DR = intArrayOf(1, 2, 2, 1, -1, -2, -2, -1)
        private val ORTHO_DIRS = arrayOf(
            intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1)
        )
        private val DIAG_DIRS = arrayOf(
            intArrayOf(1, 1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(-1, -1)
        )

        val STARTPOS: Position by lazy { fromFen(STARTPOS_FEN) }

        fun fromFen(fen: String): Position {
            val parts = fen.trim().split(Regex("\\s+"))
            require(parts.size >= 4) { "Invalid FEN: $fen" }

            val board = ByteArray(64)
            val ranks = parts[0].split('/')
            require(ranks.size == 8) { "Invalid FEN board: ${parts[0]}" }

            for ((idx, rankStr) in ranks.withIndex()) {
                val r = 7 - idx
                var f = 0
                for (ch in rankStr) {
                    if (ch in '1'..'8') {
                        f += ch - '0'
                    } else {
                        require(f in 0..7) { "FEN rank overflow: $rankStr" }
                        val piece = Piece.fromFenChar(ch) ?: error("Invalid FEN piece: $ch")
                        board[Squares.of(f, r)] = piece.toCode()
                        f++
                    }
                }
                require(f == 8) { "FEN rank width mismatch: $rankStr" }
            }

            val side = when (parts[1]) {
                "w" -> Color.WHITE
                "b" -> Color.BLACK
                else -> error("Invalid FEN side: ${parts[1]}")
            }

            var castle = 0
            if (parts[2] != "-") {
                for (ch in parts[2]) {
                    castle = castle or when (ch) {
                        'K' -> CASTLE_WK
                        'Q' -> CASTLE_WQ
                        'k' -> CASTLE_BK
                        'q' -> CASTLE_BQ
                        else -> error("Invalid FEN castling char: $ch")
                    }
                }
            }

            val ep = if (parts[3] == "-") -1 else Squares.fromAlgebraic(parts[3])
            val halfMove = parts.getOrNull(4)?.toIntOrNull() ?: 0
            val fullMove = parts.getOrNull(5)?.toIntOrNull() ?: 1

            return Position(board, side, castle, ep, halfMove, fullMove)
        }
    }
}
