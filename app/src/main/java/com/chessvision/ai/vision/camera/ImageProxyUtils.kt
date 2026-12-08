package com.chessvision.ai.vision.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy

object ImageProxyUtils {

    fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
        return runCatching {
            val bitmap = image.toBitmap()
            val rotation = image.imageInfo.rotationDegrees
            if (rotation == 0) {
                bitmap
            } else {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
        }.getOrNull()
    }
}
