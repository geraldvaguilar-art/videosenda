/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.fragment.app.Fragment
import java.io.IOException
import org.schabi.newpipe.R

/** Imports the YouTube history, which decides the videos on the home screen. */
class HistoryImporter(fragment: Fragment, onDone: Runnable) :
    TakeoutImporter(
        fragment,
        R.string.import_youtube_history,
        R.string.import_youtube_history_help,
        R.string.importing_history,
        onDone
    ) {

    override suspend fun load(context: Context, uri: Uri, onProgress: (String) -> Unit): String = try {
        val store = HomeStore.get(context)
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")
        val added = input.use { store.importHistory { add -> Takeout.read(it, add) } }
        store.expireHome()
        context.resources.getQuantityString(R.plurals.history_imported, added, added)
    } catch (e: Takeout.NoHistoryException) {
        context.getString(if (e.isHtml) R.string.history_is_html else R.string.history_not_found)
    } catch (e: Exception) {
        Log.e("HistoryImporter", "Could not import the history", e)
        context.getString(R.string.history_not_read)
    }
}
