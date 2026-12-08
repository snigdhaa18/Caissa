package com.chessvision.ai.engine.uci

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

interface UciTransport {
    val isAlive: Boolean
    fun start()
    fun sendCommand(command: String)
    fun readLine(): String?
    fun close()
}

/**
 * In-process JNI transport backed by libstockfish_jni.so.
 * Works on all Android versions (API 26-36) without fork/execve SELinux restrictions.
 */
class JniUciTransport : UciTransport {
    override val isAlive: Boolean
        get() = StockfishNativeBridge.isLibraryLoaded() && StockfishNativeBridge.nativeIsAlive()

    override fun start() {
        if (!StockfishNativeBridge.isLibraryLoaded()) {
            error("Native library libstockfish_jni.so failed to load: ${StockfishNativeBridge.getLoadErrorMessage()}")
        }
        val ok = StockfishNativeBridge.nativeStart()
        check(ok) { "Stockfish JNI engine thread failed to start." }
    }

    override fun sendCommand(command: String) {
        StockfishNativeBridge.nativeSendCommand(command)
    }

    override fun readLine(): String? {
        return StockfishNativeBridge.nativeReadLine(250)
    }

    override fun close() {
        if (StockfishNativeBridge.isLibraryLoaded()) {
            StockfishNativeBridge.nativeStop()
        }
    }
}

class ProcessUciTransport(
    private val executablePath: String,
    private val workingDir: File? = null
) : UciTransport {
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null

    override val isAlive: Boolean
        get() = process?.isAlive == true

    override fun start() {
        val file = File(executablePath)
        require(file.exists()) { "Stockfish binary not found at $executablePath" }
        require(file.canExecute()) { "Stockfish binary at $executablePath is not executable" }

        val builder = ProcessBuilder(executablePath).apply {
            redirectErrorStream(true)
            if (workingDir != null) directory(workingDir)
        }
        val proc = builder.start()
        process = proc
        writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
        reader = BufferedReader(InputStreamReader(proc.inputStream))
    }

    override fun sendCommand(command: String) {
        val w = writer ?: error("Engine process is not started")
        w.write(command)
        w.newLine()
        w.flush()
    }

    override fun readLine(): String? {
        return reader?.readLine()
    }

    override fun close() {
        runCatching {
            writer?.write("quit\n")
            writer?.flush()
        }
        runCatching { writer?.close() }
        runCatching { reader?.close() }
        runCatching { process?.destroy() }
        writer = null
        reader = null
        process = null
    }
}
