package com.chessvision.ai.vision.piecedetection

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.chessvision.ai.data.models.BoardCorners
import com.chessvision.ai.data.models.DetectorModelStatus
import com.chessvision.ai.data.models.NormalizedPoint
import com.chessvision.ai.domain.chess.Square
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max

class TFLiteYoloPieceDetector(
    private val context: Context,
    private val modelAssetPath: String = DEFAULT_MODEL_PATH,
    private val labelsAssetPath: String = DEFAULT_LABELS_PATH
) : ChessPieceDetector {

    private var interpreter: Interpreter? = null
    private var modelStatus: DetectorModelStatus = DetectorModelStatus.MISSING
    private var labels: List<String> = YoloPostProcessor.DEFAULT_13_LABELS

    init {
        loadModelIfAvailable()
    }

    override fun getModelStatus(): DetectorModelStatus = modelStatus

    override suspend fun detectBoardCorners(sourceBitmap: Bitmap): BoardCorners? = withContext(Dispatchers.Default) {
        val activeInterpreter = interpreter ?: return@withContext null
        if (modelStatus != DetectorModelStatus.READY) return@withContext null

        return@withContext runCatching {
            val inputShape = activeInterpreter.getInputTensor(0).shape()
            val inputH = inputShape.getOrNull(1) ?: 640
            val inputW = inputShape.getOrNull(2) ?: 640

            // Letterbox-pad source image to 640x640 preserving aspect ratio
            val (letterboxed, padInfo) = letterboxBitmap(sourceBitmap, inputW, inputH)
            val inputBuffer = bitmapToFloatBuffer(letterboxed, inputW, inputH)
            val outputShape = activeInterpreter.getOutputTensor(0).shape()
            val channelsFirst = runInference(activeInterpreter, outputShape, inputBuffer)

            val boxes = YoloPostProcessor.parseYoloOutput(
                channelsFirstOutput = channelsFirst,
                numClasses = (channelsFirst.size - 4).coerceAtLeast(1),
                inputSize = inputW.toFloat(),
                confidenceThreshold = 0.35f
            )
            val paddedBoard = YoloPostProcessor.extractBoardCorners(boxes, labels) ?: return@runCatching null

            // Un-pad normalized [0..1] coordinates back to sourceBitmap space
            fun unpad(pt: NormalizedPoint): NormalizedPoint {
                val ux = ((pt.x * inputW - padInfo.padX) / padInfo.scaledW).coerceIn(0f, 1f)
                val uy = ((pt.y * inputH - padInfo.padY) / padInfo.scaledH).coerceIn(0f, 1f)
                return NormalizedPoint(ux, uy)
            }

            BoardCorners(
                topLeft = unpad(paddedBoard.topLeft),
                topRight = unpad(paddedBoard.topRight),
                bottomRight = unpad(paddedBoard.bottomRight),
                bottomLeft = unpad(paddedBoard.bottomLeft)
            )
        }.getOrNull()
    }

    override suspend fun detectPieces(
        warpedBoardBitmap: Bitmap,
        squareBitmaps: Map<Square, Bitmap>,
        whiteAtBottom: Boolean?
    ): PieceDetectionOutput = withContext(Dispatchers.Default) {
        val activeInterpreter = interpreter
        if (activeInterpreter == null || modelStatus != DetectorModelStatus.READY) {
            val fallback = OccupancyHeuristicAnalyzer.analyzeSquares(squareBitmaps)
            val resolvedOrientation = whiteAtBottom ?: OccupancyHeuristicAnalyzer.estimateWhiteAtBottom(fallback)
            return@withContext PieceDetectionOutput(
                detections = fallback,
                modelStatus = modelStatus,
                whiteAtBottom = resolvedOrientation
            )
        }

        return@withContext try {
            val inputTensor = activeInterpreter.getInputTensor(0)
            val inputShape = inputTensor.shape() // [1, H, W, 3]
            val inputH = inputShape.getOrNull(1) ?: 640
            val inputW = inputShape.getOrNull(2) ?: 640

            val scaled = if (warpedBoardBitmap.width == inputW && warpedBoardBitmap.height == inputH) {
                warpedBoardBitmap
            } else {
                Bitmap.createScaledBitmap(warpedBoardBitmap, inputW, inputH, true)
            }

            val inputBuffer = bitmapToFloatBuffer(scaled, inputW, inputH)
            val outputShape = activeInterpreter.getOutputTensor(0).shape() // [1, 17, 8400]
            val channelsFirst = runInference(activeInterpreter, outputShape, inputBuffer)

            val effectiveLabels = when (channelsFirst.size - 4) {
                13 -> YoloPostProcessor.DEFAULT_13_LABELS
                12 -> YoloPostProcessor.DEFAULT_12_LABELS
                else -> labels
            }

            val boxes = YoloPostProcessor.parseYoloOutput(
                channelsFirstOutput = channelsFirst,
                numClasses = (channelsFirst.size - 4).coerceAtLeast(1),
                inputSize = inputW.toFloat(),
                confidenceThreshold = 0.28f
            )

            val resolvedWhiteAtBottom = whiteAtBottom
                ?: YoloPostProcessor.estimateWhiteAtBottomFromBoxes(boxes, effectiveLabels)

            val mapped = YoloPostProcessor.mapBoxesToSquares(
                boxes = boxes,
                labels = effectiveLabels,
                whiteAtBottom = resolvedWhiteAtBottom
            )

            PieceDetectionOutput(
                detections = mapped,
                modelStatus = DetectorModelStatus.READY,
                whiteAtBottom = resolvedWhiteAtBottom
            )
        } catch (_: Throwable) {
            val fallback = OccupancyHeuristicAnalyzer.analyzeSquares(squareBitmaps)
            val resolvedOrientation = whiteAtBottom ?: true
            PieceDetectionOutput(
                detections = fallback,
                modelStatus = DetectorModelStatus.LOAD_ERROR,
                whiteAtBottom = resolvedOrientation
            )
        }
    }

    override fun close() {
        runCatching { interpreter?.close() }
        interpreter = null
    }

    private fun loadModelIfAvailable() {
        runCatching {
            context.assets.open(labelsAssetPath).bufferedReader().use { reader ->
                val parsed = reader.readLines().map { it.trim() }.filter { it.isNotEmpty() }
                if (parsed.size in 12..13) labels = parsed
            }
        }

        val exists = runCatching {
            context.assets.openFd(modelAssetPath).close()
            true
        }.getOrDefault(false)

        if (!exists) {
            modelStatus = DetectorModelStatus.MISSING
            interpreter = null
            return
        }

        try {
            val buffer = loadAssetFile(modelAssetPath)
            val options = Interpreter.Options().apply { setNumThreads(4) }
            interpreter = Interpreter(buffer, options)
            modelStatus = DetectorModelStatus.READY
        } catch (_: Throwable) {
            modelStatus = DetectorModelStatus.LOAD_ERROR
            interpreter = null
        }
    }

    private fun loadAssetFile(path: String): MappedByteBuffer {
        val afd = context.assets.openFd(path)
        FileInputStream(afd.fileDescriptor).use { fis ->
            return fis.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.length)
        }
    }

    private fun bitmapToFloatBuffer(bitmap: Bitmap, width: Int, height: Int): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(4 * width * height * 3).order(ByteOrder.nativeOrder())
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        for (px in pixels) {
            buffer.putFloat(Color.red(px) / 255f)
            buffer.putFloat(Color.green(px) / 255f)
            buffer.putFloat(Color.blue(px) / 255f)
        }
        buffer.rewind()
        return buffer
    }

    @Synchronized
    private fun runInference(
        interp: Interpreter,
        outputShape: IntArray,
        inputBuffer: ByteBuffer
    ): Array<FloatArray> {
        val dim1 = outputShape.getOrNull(1) ?: 17
        val dim2 = outputShape.getOrNull(2) ?: 8400
        val raw = Array(1) { Array(dim1) { FloatArray(dim2) } }
        interp.run(inputBuffer, raw)
        val matrix = raw[0]

        return if (dim1 <= 32) {
            matrix
        } else {
            Array(dim2) { c ->
                FloatArray(dim1) { a -> matrix[a][c] }
            }
        }
    }

    private data class LetterboxInfo(val padX: Float, val padY: Float, val scaledW: Float, val scaledH: Float)

    private fun letterboxBitmap(src: Bitmap, targetW: Int, targetH: Int): Pair<Bitmap, LetterboxInfo> {
        val scale = minOf(targetW.toFloat() / src.width, targetH.toFloat() / src.height)
        val scaledW = (src.width * scale).coerceAtLeast(1f)
        val scaledH = (src.height * scale).coerceAtLeast(1f)
        val padX = (targetW - scaledW) / 2f
        val padY = (targetH - scaledH) / 2f

        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(114, 114, 114))
        val resized = Bitmap.createScaledBitmap(src, scaledW.toInt(), scaledH.toInt(), true)
        canvas.drawBitmap(resized, padX, padY, null)
        return out to LetterboxInfo(padX, padY, scaledW, scaledH)
    }

    companion object {
        const val DEFAULT_MODEL_PATH = "models/chess_yolov8n.tflite"
        const val DEFAULT_LABELS_PATH = "models/labels.txt"
    }
}
