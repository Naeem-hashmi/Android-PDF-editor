package com.naeemhashmi.pdfeditor.core.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.naeemhashmi.pdfeditor.core.image.Corners
import com.naeemhashmi.pdfeditor.core.image.Perspective
import java.io.File

/** Decodes photos memory-safely and upright (honours EXIF orientation from phone cameras). */
object ImageDecoder {

    /**
     * Decodes upright, then flattens the page inside [corners] (fractions of the upright photo),
     * then applies [extraRotation] and fits the result within [maxDimension].
     */
    fun decode(file: File, maxDimension: Int, extraRotation: Int = 0, corners: List<Float>?): Bitmap {
        if (Corners.isFull(corners) || !Corners.valid(corners)) return decode(file, maxDimension, extraRotation)
        // Decode with headroom: the crop keeps only part of the photo.
        val upright = decode(file, (maxDimension * 1.4f).toInt())
        val flat = Perspective.warp(upright, corners!!)
        if (flat !== upright) upright.recycle()
        val matrix = Matrix()
        if (extraRotation != 0) matrix.postRotate(extraRotation.toFloat())
        val longest = maxOf(flat.width, flat.height)
        if (longest > maxDimension) matrix.postScale(maxDimension.toFloat() / longest, maxDimension.toFloat() / longest)
        if (matrix.isIdentity) return flat
        val result = Bitmap.createBitmap(flat, 0, 0, flat.width, flat.height, matrix, true)
        if (result !== flat) flat.recycle()
        return result
    }

    fun decode(file: File, maxDimension: Int, extraRotation: Int = 0): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("${file.name} is not a supported image")
        }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDimension) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IllegalArgumentException("${file.name} could not be decoded")

        val matrix = Matrix()
        applyExif(file, matrix)
        if (extraRotation != 0) matrix.postRotate(extraRotation.toFloat())
        val longest = maxOf(decoded.width, decoded.height)
        if (longest > maxDimension) {
            val scale = maxDimension.toFloat() / longest
            matrix.postScale(scale, scale)
        }
        if (matrix.isIdentity) return decoded
        val result = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (result !== decoded) decoded.recycle()
        return result
    }

    private fun applyExif(file: File, matrix: Matrix) {
        val orientation = runCatching {
            ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
        }
    }
}
