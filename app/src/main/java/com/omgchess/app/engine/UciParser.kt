package com.omgchess.app.engine

object UciParser {

    fun parseOptionName(line: String): String? {
        if (!line.startsWith("option name ")) return null
        val afterPrefix = line.removePrefix("option name ")
        val typeIdx = afterPrefix.indexOf(" type ")
        if (typeIdx <= 0) return null
        return afterPrefix.substring(0, typeIdx).trim()
    }

    fun parseIdName(line: String): String? {
        if (!line.startsWith("id name ")) return null
        return line.removePrefix("id name ").trim()
    }

    fun parseBestMoveLine(line: String): BestMoveResult? {
        val tokens = line.trim().split(Regex("\\s+"))
        if (tokens.size < 2 || tokens[0] != "bestmove") return null
        val best = tokens[1]
        if (best == "(none)" || best == "0000") return null
        val ponderIdx = tokens.indexOf("ponder")
        val ponder = if (ponderIdx != -1 && ponderIdx + 1 < tokens.size) {
            val p = tokens[ponderIdx + 1]
            if (p == "(none)" || p == "0000") null else p
        } else {
            null
        }
        return BestMoveResult(bestMove = best, ponderMove = ponder)
    }

    fun parseInfoLine(line: String): ThinkingInfo? {
        if (!line.startsWith("info ")) return null
        val tokens = line.trim().split(Regex("\\s+"))
        var depth = 0
        var selDepth = 0
        var multipv = 1
        var scoreCp: Int? = null
        var mateIn: Int? = null
        var nodes = 0L
        var nps = 0L
        var tbHits = 0L
        var timeMs = 0L
        var pvUci: List<String> = emptyList()

        var i = 1
        while (i < tokens.size) {
            when (tokens[i]) {
                "depth" -> {
                    depth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: depth
                    i += 2
                }
                "seldepth" -> {
                    selDepth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: selDepth
                    i += 2
                }
                "multipv" -> {
                    multipv = tokens.getOrNull(i + 1)?.toIntOrNull() ?: multipv
                    i += 2
                }
                "score" -> {
                    val kind = tokens.getOrNull(i + 1)
                    val valInt = tokens.getOrNull(i + 2)?.toIntOrNull()
                    if (kind == "cp" && valInt != null) {
                        scoreCp = valInt
                        mateIn = null
                        i += 3
                    } else if (kind == "mate" && valInt != null) {
                        mateIn = valInt
                        scoreCp = null
                        i += 3
                    } else {
                        i += 1
                    }
                }
                "nodes" -> {
                    nodes = tokens.getOrNull(i + 1)?.toLongOrNull() ?: nodes
                    i += 2
                }
                "nps" -> {
                    nps = tokens.getOrNull(i + 1)?.toLongOrNull() ?: nps
                    i += 2
                }
                "tbhits" -> {
                    tbHits = tokens.getOrNull(i + 1)?.toLongOrNull() ?: tbHits
                    i += 2
                }
                "time" -> {
                    timeMs = tokens.getOrNull(i + 1)?.toLongOrNull() ?: timeMs
                    i += 2
                }
                "pv" -> {
                    if (i + 1 < tokens.size) {
                        pvUci = tokens.subList(i + 1, tokens.size).toList()
                    }
                    break
                }
                "string", "currmove", "currmovenumber", "hashfull", "cpuload", "refutation", "currline" -> {
                    if (tokens[i] == "string") break
                    i += 2
                }
                else -> i += 1
            }
        }

        if (multipv != 1) return null
        if (depth == 0 && scoreCp == null && mateIn == null && pvUci.isEmpty()) return null

        return ThinkingInfo(
            depth = depth,
            selDepth = selDepth,
            scoreCp = scoreCp,
            mateIn = mateIn,
            nodes = nodes,
            nps = nps,
            tbHits = tbHits,
            timeMs = timeMs,
            pvUci = pvUci
        )
    }
}
