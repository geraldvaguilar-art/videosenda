/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.content.Context
import android.util.AttributeSet
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.preference.Preference
import org.schabi.newpipe.R

/** Shows the channels removed from the home screen, to recommend them again. */
class BlockedChannelsPreference(context: Context, attrs: AttributeSet?) : Preference(context, attrs) {

    override fun onClick() {
        val store = HomeStore.get(context)
        val channels = store.blocked().toList()
        if (channels.isEmpty()) {
            Toast.makeText(context, R.string.blocked_channels_none, Toast.LENGTH_SHORT).show()
            return
        }
        val chosen = BooleanArray(channels.size)
        AlertDialog.Builder(context)
            .setTitle(title)
            .setMultiChoiceItems(channels.map { it.second }.toTypedArray(), chosen) { _, index, isChecked ->
                chosen[index] = isChecked
            }
            .setPositiveButton(R.string.blocked_channels_restore) { _, _ ->
                channels.filterIndexed { index, _ -> chosen[index] }.forEach { store.unblock(it.first) }
                store.expireHome()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
