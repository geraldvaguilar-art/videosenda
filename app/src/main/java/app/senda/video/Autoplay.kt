/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.content.Context
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.google.android.exoplayer2.Player.REPEAT_MODE_OFF
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.player.Player
import org.schabi.newpipe.player.helper.PlayerHelper

/** When a video ends, the first of the suggested ones starts. */
object Autoplay {
    private const val DONE_KEY = "videosenda_autoplay"

    /** NewPipe has it turned off. After this, whatever is chosen is respected. */
    fun enableOnce(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (prefs.getBoolean(DONE_KEY, false)) return
        prefs.edit {
            putBoolean(context.getString(R.string.auto_queue_key), true)
            putBoolean(DONE_KEY, true)
        }
    }

    /** The first suggested video that is seen on the screen and was not in the queue. */
    @JvmStatic
    fun next(related: List<InfoItem>, queued: Set<String>): StreamInfoItem? = related
        .filterIsInstance<StreamInfoItem>()
        .firstOrNull { it.url !in queued && Video.from(it) != null }

    /** Turning it on or off also counts for the video that is already playing. */
    @JvmStatic
    fun onChanged(player: Player?) {
        val queue = player?.playQueue ?: return
        if (PlayerHelper.isAutoQueueEnabled(player.context)) {
            if (queue.index != queue.size() - 1 || player.repeatMode != REPEAT_MODE_OFF) return
            player.currentStreamInfo.ifPresent { info ->
                PlayerHelper.autoQueueOf(info, queue.streams)?.let { queue.append(it.streams) }
            }
        } else {
            val last = queue.size() - 1
            if (last > queue.index && queue.streams[last].isAutoQueued) queue.remove(last)
        }
    }
}
