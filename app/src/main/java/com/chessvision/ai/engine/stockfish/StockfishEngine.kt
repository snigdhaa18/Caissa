package com.chessvision.ai.engine.stockfish

import android.content.Context
import com.chessvision.ai.engine.uci.JniUciTransport
import com.chessvision.ai.engine.uci.ProcessUciTransport
import com.chessvision.ai.engine.uci.StockfishNativeBridge
import com.chessvision.ai.engine.uci.UciAnalysisResult
import com.chessvision.ai.engine.uci.UciInfoLine
import com.chessvision.ai.engine.uci.UciParser
import com.chessvision.ai.engine.uci.UciTransport
import com.chessvision.ai.utils.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class StockfishEngine(
    private val transportFactory: () -> AppResult<UciTransport>,
    private val threadCount: Int = Runtime.getRuntime().availableProcessors().coerceIn(1, 4),
    private val hashMb: Int = 32
) {
    private val mutex = Mutex()
    private var transport: UciTransport? = null
    private var initialized = false

    constructor(context: Context) : this(
        transportFactory = {
            if (StockfishNativeBridge.isLibraryLoaded()) {
                AppResult.Success(JniUciTransport())
            } else {
                when (val lookup = StockfishBinaryLocator.locate(context)) {
                    is BinaryLookupResult.Found -> AppResult.Success(
                        ProcessUciTransport(lookup.executablePath, context.filesDir)
                    )
                    is BinaryLookupResult.Missing -> AppResult.Error(
                        "Stockfish JNI load error: ${StockfishNativeBridge.getLoadErrorMessage() ?: "unknown"}. ${lookup.reason}"
                    )
                }
            }
        }
    )

    suspend fun ensureStarted(): AppResult<Unit> = mutex.withLock {
        withContext(Dispatchers.IO) {
            ensureStartedLocked()
        }
    }

    suspend fun analyze(
        fen: String,
        depth: Int,
        multiPv: Int = 2,
        timeoutMs: Long = 25_000L
    ): AppResult<UciAnalysisResult> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val started = ensureStartedLocked()
            if (started is AppResult.Error) return@withContext started

            val t = transport ?: return@withContext AppResult.Error("Stockfish transport unavailable.")
            val startTime = System.currentTimeMillis()
            val deadline = startTime + timeoutMs
            val bestLines = mutableMapOf<Int, UciInfoLine>()
            var bestMove: String? = null
            var ponderMove: String? = null

            try {
                t.sendCommand("setoption name MultiPV value $multiPv")
                t.sendCommand("isready")
                val ready = waitForToken(t, "readyok", 6_000L)
                if (!ready) {
                    resetLocked()
                    return@withContext AppResult.Error("Stockfish engine did not respond to readyok.")
                }

                t.sendCommand("position fen $fen")
                t.sendCommand("go depth $depth")

                var timedOut = true
                while (currentCoroutineContext().isActive && System.currentTimeMillis() < deadline) {
                    val line = t.readLine() ?: break
                    if (line.isEmpty()) continue
                    if (line.startsWith("info ")) {
                        val parsed = UciParser.parseInfoLine(line)
                        if (parsed != null && parsed.multiPvIndex in 1..multiPv) {
                            val existing = bestLines[parsed.multiPvIndex]
                            if (existing == null || parsed.depth >= existing.depth) {
                                bestLines[parsed.multiPvIndex] = parsed
                            }
                        }
                    } else if (line.startsWith("bestmove ")) {
                        val pair = UciParser.parseBestMove(line)
                        bestMove = pair?.first
                        ponderMove = pair?.second
                        timedOut = false
                        break
                    }
                }

                if (timedOut) {
                    runCatching { t.sendCommand("stop") }
                    val stopDeadline = System.currentTimeMillis() + 2_000L
                    while (System.currentTimeMillis() < stopDeadline) {
                        val line = t.readLine() ?: break
                        if (line.isEmpty()) continue
                        if (line.startsWith("info ")) {
                            val parsed = UciParser.parseInfoLine(line)
                            if (parsed != null && parsed.multiPvIndex in 1..multiPv) {
                                val existing = bestLines[parsed.multiPvIndex]
                                if (existing == null || parsed.depth >= existing.depth) {
                                    bestLines[parsed.multiPvIndex] = parsed
                                }
                            }
                        } else if (line.startsWith("bestmove ")) {
                            val pair = UciParser.parseBestMove(line)
                            bestMove = pair?.first
                            ponderMove = pair?.second
                            break
                        }
                    }
                }

                if (bestLines.isEmpty() && bestMove == null) {
                    return@withContext AppResult.Error("Stockfish returned no candidate moves for position.")
                }

                AppResult.Success(
                    UciAnalysisResult(
                        fen = fen,
                        targetDepth = depth,
                        lines = bestLines.toSortedMap(),
                        bestMoveUci = bestMove ?: bestLines[1]?.pvMovesUci?.firstOrNull(),
                        ponderMoveUci = ponderMove,
                        durationMs = System.currentTimeMillis() - startTime
                    )
                )
            } catch (e: Exception) {
                resetLocked()
                AppResult.Error("Stockfish analysis failed: ${e.message ?: "unknown error"}", e)
            }
        }
    }

    suspend fun shutdown() = mutex.withLock {
        withContext(Dispatchers.IO) {
            resetLocked()
        }
    }

    private fun ensureStartedLocked(): AppResult<Unit> {
        val current = transport
        if (initialized && current?.isAlive == true) {
            return AppResult.Success(Unit)
        }
        resetLocked()

        val created = transportFactory()
        if (created is AppResult.Error) return created
        val t = (created as AppResult.Success).data

        return try {
            t.start()
            t.sendCommand("uci")
            if (!waitForToken(t, "uciok", 8_000L)) {
                t.close()
                return AppResult.Error("Stockfish failed UCI handshake (uciok timeout).")
            }
            t.sendCommand("setoption name Threads value $threadCount")
            t.sendCommand("setoption name Hash value $hashMb")
            t.sendCommand("isready")
            if (!waitForToken(t, "readyok", 8_000L)) {
                t.close()
                return AppResult.Error("Stockfish failed readiness check (readyok timeout).")
            }
            transport = t
            initialized = true
            AppResult.Success(Unit)
        } catch (e: Exception) {
            runCatching { t.close() }
            AppResult.Error("Unable to start Stockfish engine: ${e.message}", e)
        }
    }

    private fun waitForToken(t: UciTransport, token: String, maxLinesTimeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + maxLinesTimeoutMs
        while (System.currentTimeMillis() < deadline) {
            val line = t.readLine() ?: return false
            if (line.isEmpty()) continue
            if (line.trim().startsWith(token)) return true
        }
        return false
    }

    private fun resetLocked() {
        runCatching { transport?.close() }
        transport = null
        initialized = false
    }
}
