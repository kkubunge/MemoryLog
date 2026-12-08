package com.kkubunge.memorylog.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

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
        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("이미지 파일을 열 수 없습니다.")

        if (rawBytes.isEmpty()) {
            throw IllegalStateException("비어 있는 이미지 파일입니다.")
        }

        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { decodeWithImageDecoder(rawBytes) }.getOrElse {
                decodeWithBitmapFactory(rawBytes)
            }
        } else {
            decodeWithBitmapFactory(rawBytes)
        }

        val finalBitmap = scaleDownIfNeeded(bitmap, MAX_DIMENSION_PX)
        val output = ByteArrayOutputStream()
        val compressedOk = finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        finalBitmap.recycle()

        if (!compressedOk) {
            throw IllegalStateException("이미지를 JPEG로 변환하지 못했습니다.")
        }

        val bytes = output.toByteArray()
        val safeName = fallbackName.substringBeforeLast('.').ifBlank { "photo" } + ".jpg"
        CompressedImageResult(
            bytes = bytes,
            fileName = safeName,
            mimeType = "image/jpeg",
        )
    }

    private fun decodeWithImageDecoder(rawBytes: ByteArray): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw IllegalStateException("ImageDecoder requires API 28+")
        }
        val source = ImageDecoder.createSource(ByteBuffer.wrap(rawBytes))
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width
            val srcH = info.size.height
            val maxSide = maxOf(srcW, srcH)
            if (maxSide > MAX_DIMENSION_PX && maxSide > 0) {
                val ratio = MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()
                val targetW = (srcW * ratio).toInt().coerceAtLeast(1)
                val targetH = (srcH * ratio).toInt().coerceAtLeast(1)
                decoder.setTargetSize(targetW, targetH)
            }
        }
    }

    private fun decodeWithBitmapFactory(rawBytes: ByteArray): Bitmap {
        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        // inJustDecodeBounds=true 일 때는 항상 null을 반환하므로 반환값이 아닌 outWidth/outHeight를 확인한다.
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)

        val srcWidth = boundsOpts.outWidth
        val srcHeight = boundsOpts.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) {
            throw IllegalStateException("올바른 이미지 형식이 아닙니다.")
        }

        val sampleSize = calculateInSampleSize(srcWidth, srcHeight, MAX_DIMENSION_PX)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
        }

        val sampledBitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: throw IllegalStateException("이미지를 디코딩하지 못했습니다.")

        val rotationDegrees = readExifRotation(rawBytes)
        return if (rotationDegrees != 0f) {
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

    private fun readExifRotation(rawBytes: ByteArray): Float {
        return runCatching {
            ByteArrayInputStream(rawBytes).use { stream ->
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
            }
        }.getOrDefault(0f)
    }
}
