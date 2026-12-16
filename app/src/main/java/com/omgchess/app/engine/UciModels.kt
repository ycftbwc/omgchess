package com.omgchess.app.engine

data class EngineConfig(
    val threads: Int = 2,
    val hashMb: Int = 256,
    val ponder: Boolean = true,
    val syzygyPath: String = "",
    val syzygyProbeDepth: Int = 1,
    val syzygyProbeLimit: Int = 5,
    val syzygy50MoveRule: Boolean = true,
    val moveOverheadMs: Int = 15
)

sealed class GoParams {
    data class Clock(
        val wTimeMs: Long,
        val bTimeMs: Long,
        val wIncMs: Long,
        val bIncMs: Long
    ) : GoParams()

    data class MoveTime(val moveTimeMs: Long) : GoParams()

    data object Infinite : GoParams()
}

data class ThinkingInfo(
    val depth: Int = 0,
    val selDepth: Int = 0,
    val scoreCp: Int? = null,
    val mateIn: Int? = null,
    val nodes: Long = 0L,
    val nps: Long = 0L,
    val tbHits: Long = 0L,
    val timeMs: Long = 0L,
    val pvUci: List<String> = emptyList()
)

data class BestMoveResult(
    val bestMove: String,
    val ponderMove: String?
)
