/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.app.Activity
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.R
import org.schabi.newpipe.streams.io.NoFileManagerSafeGuard
import org.schabi.newpipe.streams.io.StoredFileHelper

/** Lets the user choose the Google Takeout file and imports it. Create it before the fragment starts. */
class HistoryImporter(private val fragment: Fragment, private val onDone: Runnable) {

    private val picker = fragment.registerForActivityResult(StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) importFile(uri)
    }

    /** First says where to get the file, because nobody has it at hand. */
    fun start() {
        AlertDialog.Builder(fragment.requireContext())
            .setTitle(R.string.import_youtube_history)
            .setMessage(R.string.import_youtube_history_help)
            .setPositiveButton(R.string.choose_file) { _, _ ->
                NoFileManagerSafeGuard.launchSafe(
                    picker,
                    StoredFileHelper.getPicker(fragment.requireContext(), "*/*"),
                    TAG,
                    fragment.requireContext()
                )
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun importFile(uri: Uri) {
        val context = fragment.requireContext().applicationContext
        val progress = AlertDialog.Builder(fragment.requireContext())
            .setMessage(R.string.importing_history)
            .setCancelable(false)
            .show()
        fragment.lifecycleScope.launch {
            try {
                val message = withContext(Dispatchers.IO) {
                    try {
                        val store = HomeStore.get(context)
                        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")
                        val added = input.use { store.importHistory { add -> Takeout.read(it, add) } }
                        store.expireHome()
                        context.resources.getQuantityString(R.plurals.history_imported, added, added)
                    } catch (e: Takeout.NoHistoryException) {
                        context.getString(if (e.isHtml) R.string.history_is_html else R.string.history_not_found)
                    } catch (e: Exception) {
                        Log.e(TAG, "Could not import the history", e)
                        context.getString(R.string.history_not_read)
                    }
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                onDone.run()
            } finally {
                progress.dismiss()
            }
        }
    }

    private companion object {
        const val TAG = "HistoryImporter"
    }
}
