/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import androidx.appcompat.app.AlertDialog
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.Player
import java.util.Date
import org.schabi.newpipe.R

/** Pauses after some time, or when the video ends, to fall asleep with a video. */
object SleepTimer {
    private val MINUTES = listOf(15, 30, 45, 60)

    private val handler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var pausesAt: Long? = null
    private var atEnd = false

    /** Called when the timer is set, turned off or has paused the video. */
    var onChange: (() -> Unit)? = null

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (atEnd && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) turnOff()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (atEnd && playbackState == Player.STATE_ENDED) turnOff()
        }
    }

    /** NewPipe makes another player for each queue. */
    @JvmStatic
    fun attach(player: ExoPlayer) {
        this.player?.removeListener(listener)
        this.player = player
        player.addListener(listener)
        player.pauseAtEndOfMediaItems = atEnd
    }

    @JvmStatic
    fun detach() {
        player?.removeListener(listener)
        player = null
    }

    fun pauseIn(millis: Long) = set(millis, false)

    fun pauseAtEnd() = set(null, true)

    fun turnOff() = set(null, false)

    private fun set(millis: Long?, end: Boolean) {
        handler.removeCallbacksAndMessages(null)
        pausesAt = millis?.let { System.currentTimeMillis() + it }
        atEnd = end
        player?.pauseAtEndOfMediaItems = end
        if (millis != null) {
            handler.postDelayed({
                player?.pause()
                turnOff()
            }, millis)
        }
        onChange?.invoke()
    }

    fun label(context: Context): String {
        val time = pausesAt
        return when {
            atEnd -> context.getString(R.string.sleep_timer_on_end)
            time != null -> context.getString(R.string.sleep_timer_on, DateFormat.getTimeFormat(context).format(Date(time)))
            else -> context.getString(R.string.sleep_timer_off)
        }
    }

    fun choose(context: Context) {
        val names = listOf(context.getString(R.string.sleep_timer_none)) +
            MINUTES.map { context.getString(R.string.sleep_timer_minutes, it) } +
            context.getString(R.string.sleep_timer_end)
        AlertDialog.Builder(context)
            .setTitle(R.string.sleep_timer)
            .setItems(names.toTypedArray()) { _, which ->
                when (which) {
                    0 -> turnOff()
                    names.lastIndex -> pauseAtEnd()
                    else -> pauseIn(MINUTES[which - 1] * 60_000L)
                }
            }
            .show()
    }
}
