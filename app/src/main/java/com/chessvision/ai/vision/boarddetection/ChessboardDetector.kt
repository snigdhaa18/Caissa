package com.chessvision.ai.vision.boarddetection

import android.graphics.Bitmap
import com.chessvision.ai.data.models.BoardCorners
import com.chessvision.ai.data.models.NormalizedPoint
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.roundToInt

data class BoardDetectionResult(
    val corners: BoardCorners,
    val autoDetected: Boolean,
    val confidence: Float
)

object OpenCvInitializer {
    @Volatile
    private var initialized = false

    fun ensureInitialized(): Boolean {
        if (initialized) return true
        synchronized(this) {
            if (!initialized) {
                initialized = runCatching { OpenCVLoader.initLocal() }.getOrDefault(false)
            }
            return initialized
        }
    }
}

class ChessboardDetector {

    fun detectCorners(bitmap: Bitmap): BoardDetectionResult {
        if (!OpenCvInitializer.ensureInitialized()) {
            return BoardDetectionResult(BoardCorners.DEFAULT_CENTERED, autoDetected = false, confidence = 0f)
        }

        val src = Mat()
        val gray = Mat()
        val blurred = Mat()

        return try {
            Utils.bitmapToMat(bitmap, src)
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)

            val imageArea = src.width().toDouble() * src.height().toDouble()

            // Pass 1: Canny edge contours (RETR_LIST captures inner boards inside screens/frames)
            val cannyEdges = Mat()
            Imgproc.Canny(blurred, cannyEdges, 40.0, 140.0)
            var best = findBestGridQuad(gray, cannyEdges, imageArea)
            cannyEdges.release()

            // Pass 2: Adaptive threshold fallback for lower-contrast physical wooden boards
            if (best == null || best.second < 1.2f) {
                val adaptive = Mat()
                Imgproc.adaptiveThreshold(
                    blurred,
                    adaptive,
                    255.0,
                    Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                    Imgproc.THRESH_BINARY_INV,
                    15,
                    4.0
                )
                val adaptiveBest = findBestGridQuad(gray, adaptive, imageArea)
                adaptive.release()
                if (adaptiveBest != null && (best == null || adaptiveBest.second > best.second)) {
                    best = adaptiveBest
                }
            }

            if (best != null && best.second > 0.55f) {
                val snapped = snapQuadToExactGrid(gray, best.first)
                val w = src.width().toFloat().coerceAtLeast(1f)
                val h = src.height().toFloat().coerceAtLeast(1f)
                val corners = BoardCorners(
                    topLeft = NormalizedPoint((snapped[0].x.toFloat() / w).coerceIn(0f, 1f), (snapped[0].y.toFloat() / h).coerceIn(0f, 1f)),
                    topRight = NormalizedPoint((snapped[1].x.toFloat() / w).coerceIn(0f, 1f), (snapped[1].y.toFloat() / h).coerceIn(0f, 1f)),
                    bottomRight = NormalizedPoint((snapped[2].x.toFloat() / w).coerceIn(0f, 1f), (snapped[2].y.toFloat() / h).coerceIn(0f, 1f)),
                    bottomLeft = NormalizedPoint((snapped[3].x.toFloat() / w).coerceIn(0f, 1f), (snapped[3].y.toFloat() / h).coerceIn(0f, 1f))
                )
                BoardDetectionResult(
                    corners = corners,
                    autoDetected = true,
                    confidence = (best.second / 6f).coerceIn(0.45f, 0.98f)
                )
            } else {
                BoardDetectionResult(BoardCorners.DEFAULT_CENTERED, autoDetected = false, confidence = 0f)
            }
        } catch (_: Throwable) {
            BoardDetectionResult(BoardCorners.DEFAULT_CENTERED, autoDetected = false, confidence = 0f)
        } finally {
            src.release()
            gray.release()
            blurred.release()
        }
    }

    /**
     * Refines an approximate bounding quad (for example from YOLO's "board" class)
     * by snapping its borders to the sharpest 8x8 internal grid lines.
     */
    fun refineSeedCorners(bitmap: Bitmap, seed: BoardCorners): BoardDetectionResult {
        if (!OpenCvInitializer.ensureInitialized()) {
            return BoardDetectionResult(seed, autoDetected = true, confidence = 0.6f)
        }
        val src = Mat()
        val gray = Mat()
        return try {
            Utils.bitmapToMat(bitmap, src)
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
            val w = src.width().toDouble()
            val h = src.height().toDouble()
            val seedPts = arrayOf(
                Point(seed.topLeft.x * w, seed.topLeft.y * h),
                Point(seed.topRight.x * w, seed.topRight.y * h),
                Point(seed.bottomRight.x * w, seed.bottomRight.y * h),
                Point(seed.bottomLeft.x * w, seed.bottomLeft.y * h)
            )
            val snapped = snapQuadToExactGrid(gray, seedPts)
            val wf = w.toFloat().coerceAtLeast(1f)
            val hf = h.toFloat().coerceAtLeast(1f)
            BoardDetectionResult(
                corners = BoardCorners(
                    topLeft = NormalizedPoint((snapped[0].x.toFloat() / wf).coerceIn(0f, 1f), (snapped[0].y.toFloat() / hf).coerceIn(0f, 1f)),
                    topRight = NormalizedPoint((snapped[1].x.toFloat() / wf).coerceIn(0f, 1f), (snapped[1].y.toFloat() / hf).coerceIn(0f, 1f)),
                    bottomRight = NormalizedPoint((snapped[2].x.toFloat() / wf).coerceIn(0f, 1f), (snapped[2].y.toFloat() / hf).coerceIn(0f, 1f)),
                    bottomLeft = NormalizedPoint((snapped[3].x.toFloat() / wf).coerceIn(0f, 1f), (snapped[3].y.toFloat() / hf).coerceIn(0f, 1f))
                ),
                autoDetected = true,
                confidence = 0.85f
            )
        } catch (_: Throwable) {
            BoardDetectionResult(seed, autoDetected = true, confidence = 0.6f)
        } finally {
            src.release()
            gray.release()
        }
    }

    private fun findBestGridQuad(
        gray: Mat,
        edgeMask: Mat,
        imageArea: Double
    ): Pair<Array<Point>, Float>? {
        val dilated = Mat()
        val hierarchy = Mat()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
        Imgproc.dilate(edgeMask, dilated, kernel)
        kernel.release()

        val contours = mutableListOf<MatOfPoint>()
        Imgproc.findContours(dilated, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)

        var bestQuad: Array<Point>? = null
        var bestScore = 0f

        for (contour in contours) {
            val area = Imgproc.contourArea(contour)
            if (area < imageArea * 0.06 || area > imageArea * 0.94) {
                contour.release()
                continue
            }

            val contour2f = MatOfPoint2f(*contour.toArray())
            val peri = Imgproc.arcLength(contour2f, true)
            val approx = MatOfPoint2f()
            Imgproc.approxPolyDP(contour2f, approx, 0.02 * peri, true)

            val pts = approx.toArray()
            if (pts.size == 4) {
                val approxInt = MatOfPoint(*pts.map { Point(it.x, it.y) }.toTypedArray())
                val isConvex = Imgproc.isContourConvex(approxInt)
                approxInt.release()

                if (isConvex) {
                    val rect = Imgproc.boundingRect(contour)
                    val aspect = max(rect.width, rect.height).toDouble() /
                        max(1, minOf(rect.width, rect.height)).toDouble()
                    if (aspect < 1.65) {
                        val ordered = orderCorners(pts)
                        val gridScore = evaluateGridRegularity(gray, ordered)
                        if (gridScore > bestScore) {
                            bestScore = gridScore
                            bestQuad = ordered
                        }
                    }
                }
            }
            contour2f.release()
            approx.release()
            contour.release()
        }

        dilated.release()
        hierarchy.release()
        return bestQuad?.let { it to bestScore }
    }

    private fun evaluateGridRegularity(gray: Mat, orderedPts: Array<Point>): Float {
        val warp = Mat()
        val srcMat = MatOfPoint2f(*orderedPts)
        val dstMat = MatOfPoint2f(
            Point(0.0, 0.0),
            Point(255.0, 0.0),
            Point(255.0, 255.0),
            Point(0.0, 255.0)
        )
        return try {
            val m = Imgproc.getPerspectiveTransform(srcMat, dstMat)
            Imgproc.warpPerspective(gray, warp, m, Size(256.0, 256.0))
            m.release()

            val (profX, profY) = computeEdgeProjections(warp)
            val (_, _, scoreX) = findBestGridSpan(profX)
            val (_, _, scoreY) = findBestGridSpan(profY)
            if (scoreX <= 0f || scoreY <= 0f) 0f else (scoreX + scoreY) / 400f
        } finally {
            warp.release()
            srcMat.release()
            dstMat.release()
        }
    }

    private fun snapQuadToExactGrid(gray: Mat, orderedPts: Array<Point>): Array<Point> {
        val warp = Mat()
        val srcMat = MatOfPoint2f(*orderedPts)
        val dstMat = MatOfPoint2f(
            Point(0.0, 0.0),
            Point(255.0, 0.0),
            Point(255.0, 255.0),
            Point(0.0, 255.0)
        )
        return try {
            val m = Imgproc.getPerspectiveTransform(srcMat, dstMat)
            Imgproc.warpPerspective(gray, warp, m, Size(256.0, 256.0))

            val (profX, profY) = computeEdgeProjections(warp)
            val (sx, dx, scoreX) = findBestGridSpan(profX)
            val (sy, dy, scoreY) = findBestGridSpan(profY)

            if (scoreX <= 120f || scoreY <= 120f) {
                m.release()
                return orderedPts
            }

            val x0 = sx.toDouble()
            val x1 = (sx + 8f * dx).toDouble().coerceAtMost(255.0)
            val y0 = sy.toDouble()
            val y1 = (sy + 8f * dy).toDouble().coerceAtMost(255.0)

            val mInv = Mat()
            Core.invert(m, mInv)
            m.release()

            val snappedWarpPts = MatOfPoint2f(
                Point(x0, y0),
                Point(x1, y0),
                Point(x1, y1),
                Point(x0, y1)
            )
            val outPts = MatOfPoint2f()
            Core.perspectiveTransform(snappedWarpPts, outPts, mInv)
            mInv.release()
            snappedWarpPts.release()
            val arr = outPts.toArray()
            outPts.release()
            if (arr.size == 4) arr else orderedPts
        } catch (_: Throwable) {
            orderedPts
        } finally {
            warp.release()
            srcMat.release()
            dstMat.release()
        }
    }

    private fun computeEdgeProjections(warp256: Mat): Pair<FloatArray, FloatArray> {
        val sobelX = Mat()
        val sobelY = Mat()
        val absX = Mat()
        val absY = Mat()
        val meanRow = Mat()
        val meanCol = Mat()
        return try {
            Imgproc.Sobel(warp256, sobelX, CvType.CV_32F, 1, 0, 3)
            Imgproc.Sobel(warp256, sobelY, CvType.CV_32F, 0, 1, 3)
            Core.absdiff(sobelX, org.opencv.core.Scalar(0.0), absX)
            Core.absdiff(sobelY, org.opencv.core.Scalar(0.0), absY)

            Core.reduce(absX, meanRow, 0, Core.REDUCE_AVG) // 1 x 256
            Core.reduce(absY, meanCol, 1, Core.REDUCE_AVG) // 256 x 1

            val rawX = FloatArray(256)
            val rawY = FloatArray(256)
            meanRow.get(0, 0, rawX)
            meanCol.get(0, 0, rawY)

            smoothProfile(rawX) to smoothProfile(rawY)
        } finally {
            sobelX.release()
            sobelY.release()
            absX.release()
            absY.release()
            meanRow.release()
            meanCol.release()
        }
    }

    private fun smoothProfile(raw: FloatArray): FloatArray {
        val out = FloatArray(raw.size)
        for (i in raw.indices) {
            val prev = raw[(i - 1).coerceAtLeast(0)]
            val next = raw[(i + 1).coerceAtMost(raw.lastIndex)]
            out[i] = 0.25f * prev + 0.5f * raw[i] + 0.25f * next
        }
        return out
    }

    private fun findBestGridSpan(prof: FloatArray): Triple<Float, Float, Float> {
        var bestScore = Float.NEGATIVE_INFINITY
        var bestS = 0f
        var bestD = 32f

        for (dTenths in 220..324 step 2) {
            val d = dTenths / 10f
            val maxS = (255f - 8f * d).toInt()
            if (maxS < 0) continue

            for (sInt in 0..maxS) {
                val s = sInt.toFloat()
                var lines = 0f
                for (k in 1..7) {
                    val idx = (s + k * d).roundToInt().coerceIn(0, 255)
                    lines += prof[idx]
                }
                val b0 = prof[sInt.coerceIn(0, 255)]
                val b1 = prof[(s + 8f * d).roundToInt().coerceIn(0, 255)]
                var mids = 0f
                for (k in 0..7) {
                    val idx = (s + (k + 0.5f) * d).roundToInt().coerceIn(0, 255)
                    mids += prof[idx]
                }
                val score = (lines + 0.5f * (b0 + b1)) - 0.55f * mids
                if (score > bestScore) {
                    bestScore = score
                    bestS = s
                    bestD = d
                }
            }
        }
        return Triple(bestS, bestD, bestScore)
    }

    companion object {
        fun orderCorners(points: Array<Point>): Array<Point> {
            val sortedBySum = points.sortedBy { it.x + it.y }
            val topLeft = sortedBySum.first()
            val bottomRight = sortedBySum.last()
            val remaining = points.filter { it !== topLeft && it !== bottomRight }
            val sortedByDiff = remaining.sortedBy { it.y - it.x }
            val topRight = sortedByDiff.first()
            val bottomLeft = sortedByDiff.last()
            return arrayOf(topLeft, topRight, bottomRight, bottomLeft)
        }
    }
}
