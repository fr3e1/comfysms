/*
 * Copyright (C) 2026 ComfySMS contributors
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
package dev.octoshrimpy.quik.media

import android.system.ErrnoException
import android.system.OsConstants
import dev.octoshrimpy.quik.util.Constants
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.CancellationException

/** Stream, name and directory helpers of the media preparer. */
internal object MediaFiles {
    const val PREPARED_DIR = "prepared-media"
    private const val BUFFER_BYTES = 64 * 1024

    fun newOutputDir(cacheDir: File): File = File(File(cacheDir, PREPARED_DIR), UUID.randomUUID().toString())

    /** True for a file this app wrote for sending: under cache `prepared-media/` or files `scheduled-*`. */
    fun isOwnFile(file: File, cacheDir: File, filesDir: File): Boolean {
        val path = file.canonicalPath
        return path.startsWith(File(cacheDir, PREPARED_DIR).canonicalPath + File.separator) ||
            path.startsWith(File(filesDir, Constants.SCHEDULED_MESSAGE_FILE_PREFIX).canonicalPath) &&
            file.canonicalFile.parentFile != filesDir.canonicalFile
    }

    /** The first [length] bytes, fewer if the source is shorter. */
    fun readHeader(input: InputStream, length: Int = MediaTypes.SNIFF_BYTES): ByteArray {
        val header = ByteArray(length)
        var filled = 0
        while (filled < header.size) {
            val read = input.read(header, filled, header.size - filled)
            if (read < 0) break
            filled += read
        }
        return header.copyOf(filled)
    }

    /** Counting and copying stop once past `maxBytes`, so an endless source can't run on or fill the disk. */
    fun countBytes(input: InputStream, isCancelled: () -> Boolean, maxBytes: Long): Long =
        transfer(input, null, isCancelled, maxBytes)

    fun copy(input: InputStream, target: File, isCancelled: () -> Boolean, maxBytes: Long): Long =
        FileOutputStream(target).use { transfer(input, it, isCancelled, maxBytes) }

    /** Returns the bytes read; more than [maxBytes] means the rest was left unread. */
    fun transfer(input: InputStream, output: OutputStream?, isCancelled: () -> Boolean, maxBytes: Long): Long {
        val buffer = ByteArray(BUFFER_BYTES)
        var total = 0L
        while (total <= maxBytes) {
            if (isCancelled()) throw CancellationException()
            val read = input.read(buffer)
            if (read < 0) break
            output?.write(buffer, 0, read)
            total += read
        }
        return total
    }

    /** `ENOSPC` anywhere in the cause chain. */
    fun isNoSpace(error: Throwable): Boolean = generateSequence(error) { it.cause }.take(10).any {
        val message = it.message.orEmpty()
        (it is ErrnoException && OsConstants.ENOSPC != 0 && it.errno == OsConstants.ENOSPC) ||
            (it is IOException && ("ENOSPC" in message || "No space left" in message))
    }
}
