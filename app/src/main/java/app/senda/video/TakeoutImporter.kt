/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video
import android.app.Activity
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.R
import org.schabi.newpipe.streams.io.NoFileManagerSafeGuard
import org.schabi.newpipe.streams.io.StoredFileHelper

/** Lets the user choose the Google Takeout file and imports it. Create it before the fragment starts. */
abstract class TakeoutImporter(
    private val fragment: Fragment,
    @param:StringRes private val title: Int,
    @param:StringRes private val help: Int,
    @param:StringRes private val working: Int,
    private val onDone: Runnable
) {
    private val picker = fragment.registerForActivityResult(StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) importFile(uri)
    }

    /** Runs outside the main thread and returns what to tell the user. */
    protected abstract suspend fun load(context: Context, uri: Uri, onProgress: (String) -> Unit): String

    /** First says where to get the file, because nobody has it at hand. */
    fun start() {
        AlertDialog.Builder(fragment.requireContext())
            .setTitle(title)
            .setMessage(help)
            .setPositiveButton(R.string.choose_file) { _, _ ->
                NoFileManagerSafeGuard.launchSafe(
                    picker,
                    StoredFileHelper.getPicker(fragment.requireContext(), "*/*"),
                    "TakeoutImporter",
                    fragment.requireContext()
                )
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun importFile(uri: Uri) {
        val context = fragment.requireContext().applicationContext
        // With the texts of the activity, which may be in another language
        val texts = fragment.requireContext()
        val progress = AlertDialog.Builder(texts)
            .setMessage(working)
            .setCancelable(false)
            .show()
        progress.window?.decorView?.keepScreenOn = true
        fragment.lifecycleScope.launch {
            try {
                val message = withContext(Dispatchers.IO) {
                    load(texts, uri) { text -> launch(Dispatchers.Main) { progress.setMessage(text) } }
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                onDone.run()
            } finally {
                progress.dismiss()
            }
        }
    }
}
