package com.chessvision.ai.engine.uci

import com.chessvision.ai.data.models.EngineScore

object UciParser {

    fun parseInfoLine(line: String): UciInfoLine? {
        if (!line.startsWith("info ")) return null
        val tokens = line.trim().split(Regex("\\s+"))
        var depth: Int? = null
        var multiPv = 1
        var score: EngineScore? = null
        var nodes = 0L
        var nps = 0L
        var pvMoves: List<String> = emptyList()

        var i = 1
        while (i < tokens.size) {
            when (tokens[i]) {
                "depth" -> {
                    depth = tokens.getOrNull(i + 1)?.toIntOrNull()
                    i += 2
                }
                "multipv" -> {
                    multiPv = tokens.getOrNull(i + 1)?.toIntOrNull() ?: 1
                    i += 2
                }
                "nodes" -> {
                    nodes = tokens.getOrNull(i + 1)?.toLongOrNull() ?: 0L
                    i += 2
                }
                "nps" -> {
                    nps = tokens.getOrNull(i + 1)?.toLongOrNull() ?: 0L
                    i += 2
                }
                "score" -> {
                    val kind = tokens.getOrNull(i + 1)
                    val valInt = tokens.getOrNull(i + 2)?.toIntOrNull()
                    if (kind == "cp" && valInt != null) {
                        score = EngineScore(centipawns = valInt)
                        i += 3
                    } else if (kind == "mate" && valInt != null) {
                        score = EngineScore(mateIn = valInt)
                        i += 3
                    } else {
                        i++
                    }
                    // Skip optional upperbound / lowerbound
                    if (tokens.getOrNull(i) in setOf("upperbound", "lowerbound")) {
                        i++
                    }
                }
                "pv" -> {
                    pvMoves = tokens.subList(i + 1, tokens.size).filter { it.length in 4..5 }
                    break
                }
                else -> i++
            }
        }

        if (depth == null || score == null || pvMoves.isEmpty()) return null
        return UciInfoLine(
            depth = depth,
            multiPvIndex = multiPv,
            score = score,
            pvMovesUci = pvMoves,
            nodes = nodes,
            nps = nps
        )
    }

    fun parseBestMove(line: String): Pair<String?, String?>? {
        if (!line.startsWith("bestmove ")) return null
        val tokens = line.trim().split(Regex("\\s+"))
        val best = tokens.getOrNull(1)?.takeUnless { it == "(none)" }
        val ponderIdx = tokens.indexOf("ponder")
        val ponder = if (ponderIdx != -1) tokens.getOrNull(ponderIdx + 1) else null
        return best to ponder
    }
}
