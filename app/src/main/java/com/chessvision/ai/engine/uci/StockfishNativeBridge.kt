package com.chessvision.ai.engine.uci

object StockfishNativeBridge {
    private var loadError: Throwable? = null

    init {
        try {
            System.loadLibrary("stockfish_jni")
        } catch (t: Throwable) {
            loadError = t
        }
    }

    fun isLibraryLoaded(): Boolean = loadError == null

    fun getLoadErrorMessage(): String? = loadError?.message

    external fun nativeStart(): Boolean
    external fun nativeSendCommand(command: String)
    external fun nativeReadLine(timeoutMs: Int = 250): String?
    external fun nativeStop()
    external fun nativeIsAlive(): Boolean
}
