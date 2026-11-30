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
import dev.octoshrimpy.quik.manager.ChatBackgroundCleaner
import dev.octoshrimpy.quik.repository.ConversationRepository
import dev.octoshrimpy.quik.util.Preferences
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class ChatBackgroundImportError { UNSAFE_URI, TOO_LARGE, UNREADABLE, BAD_DIMENSIONS, IO }

/** Thrown inside an import to stop with a specific [error]. */
class ChatBackgroundImportFailure(val error: ChatBackgroundImportError) : Exception()

/** Maps anything an import can throw to an error code, so a bad file never crashes the caller. Pure, JVM-testable. */
object ChatBackgroundImportGuard {
    fun run(block: () -> ChatBackgroundImportError?): ChatBackgroundImportError? = try {
        block()
    } catch (failure: ChatBackgroundImportFailure) {
        failure.error
    } catch (e: IOException) {
        ChatBackgroundImportError.IO
    } catch (e: SecurityException) {
        ChatBackgroundImportError.UNREADABLE
    } catch (e: OutOfMemoryError) {
        ChatBackgroundImportError.TOO_LARGE
    } catch (e: Exception) {
        ChatBackgroundImportError.UNREADABLE
    }
}

/**
 * Imports a user-picked image as the chat wallpaper (global or per thread). The picked Uri is only read during
 * [importImage]: it is never stored or logged, and the result is a re-encoded JPEG in app-private storage whose name
 * comes only from the numeric thread id. Every import/clear/reset/delete for a thread runs under that thread's lock.
 */
@Singleton
class ChatBackgroundStore @Inject constructor(
    private val context: Context,
    private val prefs: Preferences,
    private val conversationRepo: ConversationRepository
) : ChatBackgroundCleaner {

    companion object {
        private const val STATS_EDGE = 64
    }

    private val directory: File get() = File(context.filesDir, ChatBackgroundFiles.DIR)

    private val importDirectory: File get() = File(context.cacheDir, ChatBackgroundFiles.IMPORT_DIR)

    private val locks = ConcurrentHashMap<Long, Any>()

    /** Fingerprint last confirmed against the thread's recipients in this process (skips repeated Realm lookups). */
    private val verified = ConcurrentHashMap<Long, String>()

    private fun lockFor(threadId: Long): Any = locks.getOrPut(threadId) { Any() }

    /** filesDir/chat_background/<global.jpg | thread_<id>.jpg>; any threadId <= 0 is the global file. */
    fun imageFile(threadId: Long = 0): File =
        File(directory, ChatBackgroundFiles.fileName(maxOf(threadId, 0L)))

    /**
     * Raw values of one scope (threadId <= 0 = global). A thread whose recipients no longer match the ones recorded
     * when its background was set (a reused thread id, L1) is cleaned first, so it reads as "use global".
     */
    fun settings(threadId: Long): BackgroundSettings {
        val t = maxOf(threadId, 0L)
        if (t > 0) validateThread(t)
        return BackgroundSettings(
            mode = prefs.chatBackground(t).get(),
            color = prefs.chatBackgroundColor(t).get(),
            imageVersion = prefs.chatBackgroundImageVersion(t).get(),
            dim = prefs.chatBackgroundDim(t).get(),
            blur = prefs.chatBackgroundBlur(t).get(),
            focusX = prefs.chatBackgroundFocusX(t).get(),
            focusY = prefs.chatBackgroundFocusY(t).get(),
            zoom = prefs.chatBackgroundZoom(t).get(),
            luma = prefs.chatBackgroundLuma(t).get(),
            seed = prefs.chatBackgroundSeed(t).get(),
            autoDim = prefs.chatBackgroundAutoDim(t).get(),
            matchColors = prefs.chatBackgroundMatchColors(t).get()
        )
    }

    /**
     * Checks the recipients fingerprint of [threadId]: a mismatch deletes the thread's image and keys and returns
     * false; a thread with its own background but no fingerprint (set before L1) adopts the current one.
     */
    fun validateThread(threadId: Long): Boolean {
        if (threadId <= 0) return true
        val fingerprint = prefs.chatBackgroundFingerprint(threadId)
        val stored = fingerprint.get()
        if (stored.isNotEmpty() && verified[threadId] == stored) return true
        if (stored.isEmpty() && prefs.chatBackground(threadId).get() == Preferences.CHAT_BG_INHERIT) return true

        val current = currentFingerprint(threadId)
        return when (RecipientFingerprint.decide(stored, current)) {
            RecipientFingerprint.Decision.KEEP -> true.also { if (current != null) verified[threadId] = current }
            RecipientFingerprint.Decision.ADOPT -> true.also { fingerprint.set(current!!); verified[threadId] = current }
            RecipientFingerprint.Decision.MISMATCH -> false.also { deleteForThreads(listOf(threadId)) }
        }
    }

    private fun currentFingerprint(threadId: Long): String? = try {
        RecipientFingerprint.of(conversationRepo.getRecipientAddresses(threadId))
    } catch (e: Exception) {
        null
    }

    /** Blocking; call on Schedulers.io(). Returns null on success. */
    fun importImage(uri: Uri, threadId: Long = 0): ChatBackgroundImportError? {
        if (!UriSafety.isSafeIncomingAttachment(uri, context)) return ChatBackgroundImportError.UNSAFE_URI

        val t = maxOf(threadId, 0L)
        return synchronized(lockFor(t)) {
            var input: File? = null
            var output: File? = null
            try {
                ChatBackgroundImportGuard.run {
                    checkSize(uri)
                    importDirectory.mkdirs()
                    val temp = File.createTempFile(ChatBackgroundFiles.IMPORT_TEMP_PREFIX, ".tmp", importDirectory)
                    input = temp
                    copyCapped(uri, temp)

                    val bitmap = decode(temp)
                    val stats: ImageStatsResult
                    val tempOutput = File(directory, ChatBackgroundFiles.fileName(t) + ".tmp")
                    try {
                        stats = statsOf(bitmap)
                        directory.mkdirs()
                        output = tempOutput
                        FileOutputStream(tempOutput).use { out ->
                            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, ChatBackgroundImagePolicy.JPEG_QUALITY, out)) {
                                throw ChatBackgroundImportFailure(ChatBackgroundImportError.IO)
                            }
                        }
                    } finally {
                        bitmap.recycle()
                    }

                    val target = imageFile(t)
                    if (!tempOutput.renameTo(target)) {
                        target.delete()
                        if (!tempOutput.renameTo(target)) throw ChatBackgroundImportFailure(ChatBackgroundImportError.IO)
                    }

                    // the mode is written last so an open chat re-renders with every other value in place
                    if (t > 0) currentFingerprint(t)?.let {
                        prefs.chatBackgroundFingerprint(t).set(it)
                        verified[t] = it
                    }
                    prefs.chatBackgroundLuma(t).set(stats.meanLuma)
                    prefs.chatBackgroundSeed(t).set(stats.seed)
                    prefs.chatBackgroundFocusX(t).set(0.5f)
                    prefs.chatBackgroundFocusY(t).set(0.5f)
                    prefs.chatBackgroundZoom(t).set(Preferences.CHAT_BG_ZOOM_MIN)
                    prefs.chatBackgroundImageVersion(t).set(System.currentTimeMillis())
                    prefs.chatBackground(t).set(Preferences.CHAT_BG_IMAGE)
                    null
                }
            } finally {
                input?.delete()
                output?.delete()
            }
        }
    }

    /** Blocking; call on Schedulers.io(). Computes luma and seed for an image that has none (e.g. imported by M1). */
    fun ensureStats(threadId: Long) {
        val t = maxOf(threadId, 0L)
        synchronized(lockFor(t)) {
            val file = imageFile(t)
            if (!ImageStats.needsCompute(prefs.chatBackgroundLuma(t).get(), file.isFile)) return
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= STATS_EDGE) sample *= 2
                val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: return
                try {
                    val stats = statsOf(bitmap)
                    prefs.chatBackgroundLuma(t).set(stats.meanLuma)
                    prefs.chatBackgroundSeed(t).set(stats.seed)
                } finally {
                    bitmap.recycle()
                }
            } catch (e: Exception) {
                Timber.w("chat background stats failed for thread %d", t)
            } catch (e: OutOfMemoryError) {
                Timber.w("chat background stats ran out of memory for thread %d", t)
            }
        }
    }

    /** Deletes the image; an Image mode falls back to None (global) or Inherit (thread). */
    fun clearImage(threadId: Long = 0) {
        val t = maxOf(threadId, 0L)
        synchronized(lockFor(t)) {
            imageFile(t).delete()
            prefs.chatBackgroundLuma(t).delete()
            prefs.chatBackgroundSeed(t).delete()
            val mode = prefs.chatBackground(t)
            if (mode.get() == Preferences.CHAT_BG_IMAGE) {
                mode.set(if (t == 0L) Preferences.CHAT_BG_NONE else Preferences.CHAT_BG_INHERIT)
            }
        }
    }

    /** Drops every per-thread value and the thread's image so the chat follows the global background again. */
    fun resetToGlobal(threadId: Long) {
        if (threadId > 0) deleteForThreads(listOf(threadId))
    }

    override fun deleteForThreads(threadIds: Collection<Long>) {
        for (id in threadIds.filter { it > 0 }.distinct()) {
            synchronized(lockFor(id)) {
                imageFile(id).delete()
                File(directory, ChatBackgroundFiles.fileName(id) + ".tmp").delete()
                perThreadPreferences(id).forEach { it.delete() }
                verified.remove(id)
            }
            locks.remove(id)
        }
    }

    /**
     * Deletes the images of threads in neither Realm nor the telephony provider, and stale temp files. Files
     * modified at or after [sweepStartMillis] (take it before reading the id snapshots) are left alone (I1).
     */
    fun sweep(realmThreadIds: Set<Long>, providerThreadIds: Set<Long>?, sweepStartMillis: Long = System.currentTimeMillis()) {
        val now = System.currentTimeMillis()
        val files = directory.listFiles()?.map { it.name to it.lastModified() }.orEmpty()
        val settled = ChatBackgroundFiles.settled(files, sweepStartMillis)
        val orphanIds = ChatBackgroundFiles.orphans(settled, realmThreadIds, providerThreadIds)
            .mapNotNull { ChatBackgroundFiles.threadIdOf(it) }
        deleteForThreads(orphanIds)

        ChatBackgroundFiles.staleTemps(files, now).forEach { File(directory, it).delete() }
        val imports = importDirectory.listFiles()?.map { it.name to it.lastModified() }.orEmpty()
        ChatBackgroundFiles.staleTemps(imports, now).forEach { File(importDirectory, it).delete() }
    }

    private fun perThreadPreferences(t: Long) = listOf(
        prefs.chatBackground(t), prefs.chatBackgroundColor(t), prefs.chatBackgroundImageVersion(t),
        prefs.chatBackgroundDim(t), prefs.chatBackgroundBlur(t), prefs.chatBackgroundFocusX(t),
        prefs.chatBackgroundFocusY(t), prefs.chatBackgroundZoom(t), prefs.chatBackgroundLuma(t),
        prefs.chatBackgroundSeed(t), prefs.chatBackgroundAutoDim(t), prefs.chatBackgroundMatchColors(t),
        prefs.chatBackgroundFingerprint(t)
    )

    /** ImageStats on a 64x64 copy of [bitmap]; [bitmap] is left untouched. */
    private fun statsOf(bitmap: Bitmap): ImageStatsResult {
        val small = Bitmap.createScaledBitmap(bitmap, STATS_EDGE, STATS_EDGE, true)
        try {
            val pixels = IntArray(STATS_EDGE * STATS_EDGE)
            small.getPixels(pixels, 0, STATS_EDGE, 0, 0, STATS_EDGE, STATS_EDGE)
            return ImageStats.compute(pixels)
        } finally {
            if (small !== bitmap) small.recycle()
        }
    }

    private fun checkSize(uri: Uri) {
        val size = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) cursor.getLong(column) else null
            }

        if (size != null && size <= 0) throw ChatBackgroundImportFailure(ChatBackgroundImportError.UNREADABLE)
        if (!ChatBackgroundImagePolicy.acceptSize(size)) throw ChatBackgroundImportFailure(ChatBackgroundImportError.TOO_LARGE)
    }

    private fun copyCapped(uri: Uri, destination: File) {
        val source = context.contentResolver.openInputStream(uri)
            ?: throw ChatBackgroundImportFailure(ChatBackgroundImportError.UNREADABLE)
        source.use { stream ->
            FileOutputStream(destination).use { out ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > ChatBackgroundImagePolicy.MAX_INPUT_BYTES) {
                        throw ChatBackgroundImportFailure(ChatBackgroundImportError.TOO_LARGE)
                    }
                    out.write(buffer, 0, read)
                }
            }
        }
    }

    private fun decode(file: File): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw ChatBackgroundImportFailure(ChatBackgroundImportError.UNREADABLE)
        if (!ChatBackgroundImagePolicy.acceptDimensions(bounds.outWidth, bounds.outHeight)) {
            throw ChatBackgroundImportFailure(ChatBackgroundImportError.BAD_DIMENSIONS)
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = ChatBackgroundImagePolicy.inSampleSize(bounds.outWidth, bounds.outHeight)
        }
        val decoded = BitmapFactory.decodeFile(file.path, options)
            ?: throw ChatBackgroundImportFailure(ChatBackgroundImportError.UNREADABLE)

        // downscale first, then rotate: the rotated copy is at most 2048 px, not the full decoded size
        val (width, height) = ChatBackgroundImagePolicy.targetSize(decoded.width, decoded.height)
        val scaled = if (width == decoded.width && height == decoded.height) decoded
            else Bitmap.createScaledBitmap(decoded, width, height, true)
        if (scaled !== decoded) decoded.recycle()

        return flattenAlpha(rotateUpright(scaled, file))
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
