package com.epochiya.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File

/** Memory-safe image loading: small previews, a byte-capped cache, and never a crash on a bad file. */
object Images {
    // About 1/8 of the app's memory, counted in bytes rather than images.
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun decodeFile(f: File): ImageBitmap? = try {
        if (f.exists()) BitmapFactory.decodeFile(f.path)?.asImageBitmap() else null
    } catch (t: Throwable) { null }

    fun decodeBitmap(ctx: Context, uri: Uri, maxSide: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null
        else {
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxSide || bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }
    } catch (t: Throwable) {   // includes OutOfMemoryError
        null
    }

    /** Preview for chat embeds and lists. */
    fun load(ctx: Context, uri: Uri): ImageBitmap? {
        val key = uri.toString()
        cache.get(key)?.let { return it.asImageBitmap() }
        val b = decodeBitmap(ctx, uri, 640) ?: return null
        cache.put(key, b)
        return b.asImageBitmap()
    }

    /** Bigger copy for the full-screen viewer; not cached. */
    fun loadFull(ctx: Context, uri: Uri): ImageBitmap? = decodeBitmap(ctx, uri, 2048)?.asImageBitmap()
}
