/*
 * Copyright (C) 2017 Moez Bhatti <moez.bhatti@gmail.com>
 *
 * This file is part of QKSMS.
 *
 * QKSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QKSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QKSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.moez.QKSMS.contentproviders

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.FileNotFoundException


// the primary use case for this provider is to re-provide mms attachments but with a file name
// as the last part of the uri as opposed to the system mms provider uri which has a part id as
// it's 'filename' component. with this provider external applications can save/display using the
// original file name, if available, of the attachment when it is shared and/or saved
// it seems a needlessly complicated way to achieve the requirement, but it has to be done
class MmsPartProvider : ContentProvider() {
    companion object {
        /** The system mms part Uri that backs one of our Uris, or null if [uri] is not a valid provider Uri. */
        private fun getUnderlyingUriFromUri(uri: Uri): Uri? {
            val partId = MmsPartUriParser.partId(uri.pathSegments) ?: return null
            return Uri
                .Builder()
                .scheme(ContentResolver.SCHEME_CONTENT)
                .authority("mms")
                .encodedPath("part/$partId")
                .build()
        }
    }

    override fun onCreate(): Boolean {
        return true
    }

    fun getUriForMmsPartId(context: Context, partId: Long, partName: String): Uri {
        return Uri
            .Builder()
            .scheme(ContentResolver.SCHEME_CONTENT)
            .authority("${context.packageName}.mmspart")
            .encodedPath("part/$partId/${Uri.encode(partName)}")
            .build()
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?
    ): Cursor? {
        // selection, selectionArgs and sortOrder are deliberately ignored (never forwarded to the system provider)
        val partId = MmsPartUriParser.partId(uri.pathSegments) ?: return null
        val columns = MmsPartQuery.columns(projection) ?: return null
        val underlying = getUnderlyingUriFromUri(uri) ?: return null
        val resolver = context?.contentResolver ?: return null

        var contentType: String? = null
        resolver.query(underlying, arrayOf(MmsPartQuery.COLUMN_CONTENT_TYPE), null, null, null)?.use {
            if (!it.moveToFirst()) return null
            contentType = it.getString(0)
        } ?: return null
        val size: Long? = try {
            resolver.openAssetFileDescriptor(underlying, "r")?.use { it.length.takeIf { len -> len >= 0 } }
        } catch (e: Exception) {
            null
        }

        return MatrixCursor(columns.toTypedArray()).apply {
            addRow(columns.map {
                when (it) {
                    MmsPartQuery.COLUMN_DISPLAY_NAME -> MmsPartQuery.displayName(uri.pathSegments[2])
                    MmsPartQuery.COLUMN_SIZE -> size
                    MmsPartQuery.COLUMN_ID -> partId.toLong()
                    else -> contentType
                }
            })
        }
    }

    override fun getType(uri: Uri): String? {
        val underlying = getUnderlyingUriFromUri(uri) ?: return null
        return context?.contentResolver?.getType(underlying)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        throw UnsupportedOperationException("MmsPartProvider is read-only")
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?
    ): Int {
        throw UnsupportedOperationException("MmsPartProvider is read-only")
    }

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<String>?
    ): Int {
        throw UnsupportedOperationException("MmsPartProvider is read-only")
    }

    @Throws(FileNotFoundException::class)
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (mode != "r") throw SecurityException("MmsPartProvider is read-only")
        val underlying = getUnderlyingUriFromUri(uri) ?: throw FileNotFoundException("Not a part uri")
        return context?.contentResolver?.openFileDescriptor(underlying, mode)
    }
}
