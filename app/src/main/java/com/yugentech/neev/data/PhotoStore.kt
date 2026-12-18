package com.yugentech.neev.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val MAX_SIDE = 2048
private const val JPEG_QUALITY = 85

/** Keeps site photos in the app's own storage, so they stay when the original leaves the gallery. */
class PhotoStore(private val context: Context) {

    private val folder: File get() = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(photo: SitePhoto): File = File(folder, photo.fileName)

    /**
     * Saves a smaller, upright copy of the picture at [source] and returns its file name.
     * Throws IOException if it can't be read or saved.
     */
    suspend fun add(source: Uri): String = withContext(Dispatchers.IO) {
        val original = File.createTempFile("photo", null, context.cacheDir)
        val target = File(folder, "${newId()}.jpg")
        try {
            copy(source, original)
            val picture = decode(original)
            val saved = target.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            if (!saved) throw IOException("Can't save the picture")
            removeCameraFile(source)
            target.name
        } catch (e: Exception) {
            target.delete()
            throw e
        } finally {
            original.delete()
        }
    }

    suspend fun delete(fileNames: List<String>): Unit = withContext(Dispatchers.IO) {
        fileNames.forEach { File(folder, it).delete() }
    }

    private fun copy(source: Uri, target: File) {
        try {
            val input = context.contentResolver.openInputStream(source) ?: throw IOException("Can't open the picture")
            input.use { from -> target.outputStream().use { from.copyTo(it) } }
        } catch (e: SecurityException) {
            throw IOException(e)
        }
    }

    private fun decode(file: File): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val side = maxOf(bounds.outWidth, bounds.outHeight)
        // Halve while reading, staying at or above the limit, so a huge picture never fills memory.
        var sample = 1
        while (side / (sample * 2) >= MAX_SIDE) sample *= 2
        val rough = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IOException("Not a picture")

        val matrix = uprightMatrix(file)
        val scale = MAX_SIDE.toFloat() / maxOf(rough.width, rough.height)
        if (scale < 1f) matrix.postScale(scale, scale)
        return Bitmap.createBitmap(rough, 0, 0, rough.width, rough.height, matrix, true)
    }

    /** Turns the picture the way it was taken, because the saved copy carries no rotation tag. */
    private fun uprightMatrix(file: File) = Matrix().apply {
        val orientation = ExifInterface(file.path)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
        }
    }

    /** Removes the camera's full-size file. Pictures chosen from the gallery are never touched. */
    private fun removeCameraFile(source: Uri) {
        if (source.authority == "${context.packageName}.files") context.contentResolver.delete(source, null, null)
    }
}
