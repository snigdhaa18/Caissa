package com.chessvision.ai.vision.boarddetection

import android.graphics.Bitmap
import com.chessvision.ai.data.models.BoardCorners
import com.chessvision.ai.domain.chess.Square
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

class PerspectiveTransformer {

    fun warpBoard(
        source: Bitmap,
        corners: BoardCorners,
        outputSize: Int = 640
    ): Bitmap {
        if (!OpenCvInitializer.ensureInitialized()) {
            return cropFallback(source, corners, outputSize)
        }

        val srcMat = Mat()
        val dstMat = Mat()
        return try {
            Utils.bitmapToMat(source, srcMat)
            val w = source.width.toDouble()
            val h = source.height.toDouble()

            val srcPoints = MatOfPoint2f(
                Point(corners.topLeft.x * w, corners.topLeft.y * h),
                Point(corners.topRight.x * w, corners.topRight.y * h),
                Point(corners.bottomRight.x * w, corners.bottomRight.y * h),
                Point(corners.bottomLeft.x * w, corners.bottomLeft.y * h)
            )
            val size = outputSize.toDouble()
            val dstPoints = MatOfPoint2f(
                Point(0.0, 0.0),
                Point(size - 1, 0.0),
                Point(size - 1, size - 1),
                Point(0.0, size - 1)
            )

            val transform = Imgproc.getPerspectiveTransform(srcPoints, dstPoints)
            Imgproc.warpPerspective(srcMat, dstMat, transform, Size(size, size))

            srcPoints.release()
            dstPoints.release()
            transform.release()

            val output = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(dstMat, output)
            output
        } catch (_: Throwable) {
            cropFallback(source, corners, outputSize)
        } finally {
            srcMat.release()
            dstMat.release()
        }
    }

    fun sliceIntoSquares(warpedBoard: Bitmap, whiteAtBottom: Boolean): Map<Square, Bitmap> {
        val sqWidth = warpedBoard.width / 8
        val sqHeight = warpedBoard.height / 8
        val result = LinkedHashMap<Square, Bitmap>(64)

        for (row in 0..7) {
            for (col in 0..7) {
                val file = if (whiteAtBottom) col else 7 - col
                val rank = if (whiteAtBottom) 7 - row else row
                val square = Square(file, rank)
                val crop = Bitmap.createBitmap(
                    warpedBoard,
                    col * sqWidth,
                    row * sqHeight,
                    sqWidth,
                    sqHeight
                )
                result[square] = crop
            }
        }
        return result
    }

    private fun cropFallback(source: Bitmap, corners: BoardCorners, outputSize: Int): Bitmap {
        val minX = (minOf(corners.topLeft.x, corners.bottomLeft.x) * source.width).toInt().coerceIn(0, source.width - 1)
        val minY = (minOf(corners.topLeft.y, corners.topRight.y) * source.height).toInt().coerceIn(0, source.height - 1)
        val maxX = (maxOf(corners.topRight.x, corners.bottomRight.x) * source.width).toInt().coerceIn(minX + 1, source.width)
        val maxY = (maxOf(corners.bottomLeft.y, corners.bottomRight.y) * source.height).toInt().coerceIn(minY + 1, source.height)
        val cropped = Bitmap.createBitmap(source, minX, minY, maxX - minX, maxY - minY)
        return Bitmap.createScaledBitmap(cropped, outputSize, outputSize, true)
    }
}
