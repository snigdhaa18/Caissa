package com.chessvision.ai.engine.stockfish

import android.content.Context
import android.os.Build
import java.io.File

sealed class BinaryLookupResult {
    data class Found(val executablePath: String) : BinaryLookupResult()
    data class Missing(val reason: String) : BinaryLookupResult()
}

object StockfishBinaryLocator {
    private const val STOCKFISH_LIB_NAME = "libstockfish.so"

    fun locate(context: Context): BinaryLookupResult {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val candidate = File(nativeDir, STOCKFISH_LIB_NAME)
        if (!candidate.exists()) {
            val abis = Build.SUPPORTED_ABIS.joinToString(", ")
            return BinaryLookupResult.Missing(
                "Stockfish native binary ($STOCKFISH_LIB_NAME) was not found in $nativeDir for device ABIs [$abis]."
            )
        }
        if (!candidate.canExecute()) {
            candidate.setExecutable(true, false)
        }
        return if (candidate.canExecute()) {
            BinaryLookupResult.Found(candidate.absolutePath)
        } else {
            BinaryLookupResult.Missing(
                "Stockfish binary at ${candidate.absolutePath} is not executable on this device."
            )
        }
    }
}
