package com.omgchess.app.game

sealed class TimeControl {
    abstract val label: String

    data class Fischer(val initialMs: Long, val incrementMs: Long) : TimeControl() {
        override val label: String
            get() {
                val mins = initialMs / 60_000L
                val secs = (initialMs % 60_000L) / 1000L
                val incS = incrementMs / 1000L
                return if (secs == 0L) "$mins+$incS" else "${mins}m${secs}s+$incS"
            }
    }

    data class FixedMoveTime(val moveTimeMs: Long) : TimeControl() {
        override val label: String
            get() = "Move ${moveTimeMs / 1000L}s"
    }

    companion object {
        val PRESETS: List<TimeControl> = listOf(
            Fischer(60_000L, 0L),
            Fischer(180_000L, 0L),
            Fischer(180_000L, 2_000L),
            Fischer(300_000L, 0L),
            Fischer(300_000L, 3_000L),
            Fischer(600_000L, 0L),
            Fischer(900_000L, 10_000L),
            FixedMoveTime(1_000L),
            FixedMoveTime(3_000L),
            FixedMoveTime(5_000L),
            FixedMoveTime(10_000L),
            FixedMoveTime(30_000L)
        )
    }
}
