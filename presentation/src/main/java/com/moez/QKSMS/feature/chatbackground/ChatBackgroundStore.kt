/*
 * Copyright (C) 2026 ComfySMS contributors.
 *
 * This file is part of ComfySMS, based on QUIK and QKSMS.
 *
 * ComfySMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * ComfySMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with ComfySMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.feature.chatbackground

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import dev.octoshrimpy.quik.common.security.UriSafety
import dev.octoshrimpy.quik.common.security.isSafeIncomingAttachment
import dev.octoshrimpy.quik.util.Preferences
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ChatBackgroundImportError { UNSAFE_URI, TOO_LARGE, UNREADABLE, BAD_DIMENSIONS, IO }

/**
 * Imports a user-picked image as the chat wallpaper. The picked Uri is only read during [importImage]: it is never
 * stored or logged, and the result is a re-encoded JPEG in app-private storage.
 */
@Singleton
class ChatBackgroundStore @Inject constructor(
    private val context: Context,
    private val prefs: Preferences
) {

    private class ImportFailure(val error: ChatBackgroundImportError) : Exception()

    private val directory: File get() = File(context.filesDir, "chat_background")

    fun imageFile(): File = File(directory, "global.jpg")

    /** Blocking; call on Schedulers.io(). Returns null on success. */
    fun importImage(uri: Uri): ChatBackgroundImportError? {
        if (!UriSafety.isSafeIncomingAttachment(uri, context)) return ChatBackgroundImportError.UNSAFE_URI

        var input: File? = null
        var output: File? = null
        return try {
            checkSize(uri)
            input = File.createTempFile("chat_bg_", ".tmp", context.cacheDir)
            copyCapped(uri, input)

            val bitmap = decode(input)
            try {
                directory.mkdirs()
                output = File(directory, "global.jpg.tmp")
                FileOutputStream(output).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, ChatBackgroundImagePolicy.JPEG_QUALITY, out)) {
                        throw ImportFailure(ChatBackgroundImportError.IO)
                    }
                }
            } finally {
                bitmap.recycle()
            }

            val target = imageFile()
            if (!output.renameTo(target)) {
                target.delete()
                if (!output.renameTo(target)) throw ImportFailure(ChatBackgroundImportError.IO)
            }

            prefs.chatBackgroundImageVersion.set(System.currentTimeMillis())
            prefs.chatBackground.set(Preferences.CHAT_BG_IMAGE)
            null
        } catch (failure: ImportFailure) {
            failure.error
        } catch (e: IOException) {
            Timber.w("chat background import failed: ${e.javaClass.simpleName}") // log-ok: class only, no uri
            ChatBackgroundImportError.IO
        } catch (e: SecurityException) {
            ChatBackgroundImportError.UNREADABLE
        } catch (e: OutOfMemoryError) {
            ChatBackgroundImportError.TOO_LARGE
        } finally {
            input?.delete()
            output?.delete()
        }
    }

    fun clearImage() {
        imageFile().delete()
        if (prefs.chatBackground.get() == Preferences.CHAT_BG_IMAGE) {
            prefs.chatBackground.set(Preferences.CHAT_BG_NONE)
        }
    }

    private fun checkSize(uri: Uri) {
        val size = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) cursor.getLong(column) else null
            }

        if (size != null && size <= 0) throw ImportFailure(ChatBackgroundImportError.UNREADABLE)
        if (!ChatBackgroundImagePolicy.acceptSize(size)) throw ImportFailure(ChatBackgroundImportError.TOO_LARGE)
    }

    private fun copyCapped(uri: Uri, destination: File) {
        val source = context.contentResolver.openInputStream(uri)
            ?: throw ImportFailure(ChatBackgroundImportError.UNREADABLE)
        source.use { stream ->
            FileOutputStream(destination).use { out ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > ChatBackgroundImagePolicy.MAX_INPUT_BYTES) {
                        throw ImportFailure(ChatBackgroundImportError.TOO_LARGE)
                    }
                    out.write(buffer, 0, read)
                }
            }
        }
    }

    private fun decode(file: File): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw ImportFailure(ChatBackgroundImportError.UNREADABLE)
        if (!ChatBackgroundImagePolicy.acceptDimensions(bounds.outWidth, bounds.outHeight)) {
            throw ImportFailure(ChatBackgroundImportError.BAD_DIMENSIONS)
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = ChatBackgroundImagePolicy.inSampleSize(bounds.outWidth, bounds.outHeight)
        }
        val decoded = BitmapFactory.decodeFile(file.path, options)
            ?: throw ImportFailure(ChatBackgroundImportError.UNREADABLE)

        val oriented = rotateUpright(decoded, file)
        val (width, height) = ChatBackgroundImagePolicy.targetSize(oriented.width, oriented.height)
        val scaled = if (width == oriented.width && height == oriented.height) oriented
            else Bitmap.createScaledBitmap(oriented, width, height, true)
        if (scaled !== oriented) oriented.recycle()

        return flattenAlpha(scaled)
    }

    private fun rotateUpright(bitmap: Bitmap, file: File): Bitmap {
        val orientation = try {
            ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (e: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }

        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    /** JPEG has no alpha; draw transparent images onto white instead of letting them turn black. */
    private fun flattenAlpha(bitmap: Bitmap): Bitmap {
        if (!bitmap.hasAlpha()) return bitmap
        val flat = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply {
            drawColor(Color.WHITE)
            drawBitmap(bitmap, 0f, 0f, null)
        }
        bitmap.recycle()
        return flat
    }

}
