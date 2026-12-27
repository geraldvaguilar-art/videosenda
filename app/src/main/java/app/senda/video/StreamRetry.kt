/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.util.Log
import com.google.android.exoplayer2.upstream.HttpDataSource
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.util.InfoCache

/**
 * YouTube sometimes stops accepting the links of a video while it plays, and answers 403. New links
 * usually work, so the video is loaded again and goes on from the same second.
 *
 * Idea from https://github.com/TeamNewPipe/NewPipe/pull/14190, with a limit so that it does not
 * reload forever when YouTube keeps refusing.
 */
object StreamRetry {
    private const val MAX_ATTEMPTS = 3
    private const val PROGRESS_MILLIS = 10_000L

    /** Drops the links that are kept for a video. Only the emulator tests replace it. */
    var forget: (String) -> Unit = {
        InfoCache.getInstance().removeInfo(YOUTUBE_ID, it, InfoCache.Type.STREAM)
    }

    private var url = ""
    private var position = 0L
    private var attempts = 0

    /** Returns true if the player has to load the queue again, false if the error is final. */
    @JvmStatic
    fun prepare(error: Throwable, queue: PlayQueue?, position: Long): Boolean {
        val refused = generateSequence(error) { it.cause }
            .any { it is HttpDataSource.InvalidResponseCodeException && it.responseCode == 403 }
        val item = queue?.item
        if (!refused || queue == null || item == null || item.serviceId != YOUTUBE_ID) return false
        if (!allow(item.url, position)) return false

        Log.w("StreamRetry", "403 at $position ms, attempt $attempts")
        // The links of the next videos may be just as old
        queue.streams.filter { it.serviceId == YOUTUBE_ID }.forEach { forget(it.url) }
        queue.setRecovery(queue.index, position.coerceAtLeast(0))
        return true
    }

    /** The attempts start again with another video, or when this one has moved forward. */
    internal fun allow(url: String, position: Long): Boolean {
        if (url != this.url || position >= this.position + PROGRESS_MILLIS) attempts = 0
        this.url = url
        this.position = position
        return ++attempts <= MAX_ATTEMPTS
    }
}
