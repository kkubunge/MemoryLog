package com.kkubunge.memorylog.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream

data class CompressedImageResult(
    val bytes: ByteArray,
    val fileName: String,
    val mimeType: String = "image/jpeg",
)

object ImageCompressor {
    private const val MAX_DIMENSION_PX = 1600
    private const val JPEG_QUALITY = 82

    fun compressFromUri(
        context: Context,
        uri: Uri,
        fallbackName: String,
    ): Result<CompressedImageResult> = runCatching {
        val resolver = context.contentResolver

        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: throw IllegalStateException("이미지 파일을 열 수 없습니다.")

        val srcWidth = boundsOpts.outWidth
        val srcHeight = boundsOpts.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) {
            throw IllegalStateException("올바른 이미지 형식이 아닙니다.")
        }

        val sampleSize = calculateInSampleSize(srcWidth, srcHeight, MAX_DIMENSION_PX)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
        }

        val sampledBitmap = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalStateException("이미지를 디코딩하지 못했습니다.")

        val rotationDegrees = readExifRotation(context, uri)
        val rotatedBitmap = if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(
                sampledBitmap,
                0,
                0,
                sampledBitmap.width,
                sampledBitmap.height,
                matrix,
                true,
            ).also {
                if (it !== sampledBitmap) sampledBitmap.recycle()
            }
        } else {
            sampledBitmap
        }

        val finalBitmap = scaleDownIfNeeded(rotatedBitmap, MAX_DIMENSION_PX)
        val output = ByteArrayOutputStream()
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        finalBitmap.recycle()

        val bytes = output.toByteArray()
        val safeName = fallbackName.substringBeforeLast('.').ifBlank { "photo" } + ".jpg"
        CompressedImageResult(
            bytes = bytes,
            fileName = safeName,
            mimeType = "image/jpeg",
        )
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        var curW = width
        var curH = height
        while (curW / 2 >= maxDim && curH / 2 >= maxDim) {
            curW /= 2
            curH /= 2
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val maxSide = maxOf(w, h)
        if (maxSide <= maxDim) return bitmap

        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun readExifRotation(context: Context, uri: Uri): Float {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
    }
}
