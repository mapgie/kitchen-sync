package com.mapgie.kitchensync.data.photos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.net.URLEncoder

/** A saved photo. [changed] tells a new one from the one it replaced, as both have the same [file]. */
data class MealPhoto(val file: File, val changed: Long)

/**
 * One photo for each meal, on this phone only. They're never shared, and aren't in a saved copy.
 *
 * A meal that's gone from the list may only be out of reach for now, so photos are deleted by whoever deletes the meal
 * here, never by looking for meals that are missing.
 */
class MealPhotos(private val folder: File, private val open: (Uri) -> InputStream?) {

    constructor(context: Context) : this(File(context.filesDir, "meal-photos"), context.contentResolver::openInputStream)

    private val changing = Mutex()
    private val _photos = MutableStateFlow(
        folder.listFiles { file -> file.name.endsWith(ENDING) }.orEmpty().associate { it.name to MealPhoto(it, it.lastModified()) },
    )

    /** By file name. Ask [of] for a meal's. */
    val photos: StateFlow<Map<String, MealPhoto>> = _photos.asStateFlow()

    /** Copies the picture at [from], made smaller. False when it can't be read or there's no room for it. */
    suspend fun save(mealId: String, from: Uri): Boolean = withContext(Dispatchers.IO) {
        changing.withLock {
            // Anything can come from another app's file, so a bad one is an answer, not a crash
            runCatching {
                val picture = read(from) ?: return@runCatching false
                folder.mkdirs()
                val name = nameFor(mealId)
                // Written beside the old one first, so that a full phone doesn't lose it
                val draft = File(folder, "$name.new")
                val saved = draft.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 85, it) } && draft.renameTo(File(folder, name))
                if (saved) _photos.value += name to MealPhoto(File(folder, name), System.nanoTime()) else draft.delete()
                saved
            }.getOrDefault(false)
        }
    }

    suspend fun remove(mealId: String) = withContext(Dispatchers.IO) {
        changing.withLock {
            val name = nameFor(mealId)
            File(folder, name).delete()
            _photos.value -= name
        }
    }

    private fun read(from: Uri): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(from)?.use { BitmapFactory.decodeStream(it, null, size) }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(maxOf(size.outWidth, size.outHeight), LONGEST) }
        val picture = open(from)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val turn = open(from)?.use { turnOf(it) } ?: 0f
        val scale = (LONGEST.toFloat() / maxOf(picture.width, picture.height)).coerceAtMost(1f)
        if (scale == 1f && turn == 0f) return picture
        val change = Matrix().apply { postScale(scale, scale); postRotate(turn) }
        return Bitmap.createBitmap(picture, 0, 0, picture.width, picture.height, change, true)
    }

    /** Cameras save a picture taken upright on its side, with a note of how far to turn it. */
    private fun turnOf(picture: InputStream): Float =
        when (ExifInterface(picture).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

    companion object {
        private const val ENDING = ".jpg"
        private const val LONGEST = 1600

        /** An id can come from an imported file, so it's made safe to be a file's name. */
        private fun nameFor(mealId: String) = URLEncoder.encode(mealId, "UTF-8") + ENDING

        fun Map<String, MealPhoto>.of(mealId: String): MealPhoto? = this[nameFor(mealId)]

        /** How much smaller to read a picture whose longest side is [longest], without going under [wanted]. */
        internal fun sampleSize(longest: Int, wanted: Int): Int {
            var sample = 1
            while (longest / (sample * 2) >= wanted) sample *= 2
            return sample
        }

        /** Reads a saved photo at about [wanted] pixels, or null if it has gone. */
        suspend fun load(photo: MealPhoto, wanted: Int): Bitmap? = withContext(Dispatchers.IO) {
            val path = photo.file.path
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, size)
            // By the shorter side, as the longer one is cropped
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sampleSize(minOf(size.outWidth, size.outHeight), wanted) })
        }

        /** Where the camera app is asked to put a picture. It's copied from there, and the next one replaces it. */
        fun forCamera(context: Context): Uri {
            val file = File(context.cacheDir, "camera/meal.jpg").apply { parentFile?.mkdirs() }
            return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }
}
