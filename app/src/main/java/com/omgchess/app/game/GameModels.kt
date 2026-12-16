package com.omgchess.app.game

import com.omgchess.app.chess.Color
import com.omgchess.app.chess.GameStatus
import com.omgchess.app.chess.Move
import com.omgchess.app.chess.Position
import com.omgchess.app.engine.ThinkingInfo

enum class SideChoice(val label: String) {
    WHITE("White"),
    BLACK("Black"),
    RANDOM("Random")
}

data class MoveRecord(
    val ply: Int,
    val move: Move,
    val san: String,
    val positionAfter: Position,
    val evalSummary: String? = null
)

data class GameUiState(
    val livePosition: Position = Position.STARTPOS,
    val humanColor: Color = Color.WHITE,
    val flipped: Boolean = false,
    val timeControl: TimeControl = TimeControl.Fischer(300_000L, 3_000L),
    val whiteTimeMs: Long = 300_000L,
    val blackTimeMs: Long = 300_000L,
    val status: GameStatus = GameStatus.ONGOING,
    val moves: List<MoveRecord> = emptyList(),
    val reviewPly: Int? = null,
    val engineThinking: Boolean = false,
    val enginePondering: Boolean = false,
    val ponderTargetSan: String? = null,
    val thinkingInfo: ThinkingInfo? = null,
    val formattedEval: String = "",
    val formattedPv: String = "",
    val bookInfoText: String? = null,
    val engineError: String? = null
) {
    val displayedPosition: Position
        get() = when {
            reviewPly == null -> livePosition
            reviewPly <= 0 -> Position.STARTPOS
            reviewPly <= moves.size -> moves[reviewPly - 1].positionAfter
            else -> livePosition
        }

    val displayedLastMove: Move?
        get() = when {
            reviewPly == null -> moves.lastOrNull()?.move
            reviewPly <= 0 -> null
            reviewPly <= moves.size -> moves[reviewPly - 1].move
            else -> moves.lastOrNull()?.move
        }

    val isReviewingHistory: Boolean
        get() = reviewPly != null && reviewPly < moves.size

    val isHumanTurn: Boolean
        get() = !status.isOver && livePosition.sideToMove == humanColor
}
