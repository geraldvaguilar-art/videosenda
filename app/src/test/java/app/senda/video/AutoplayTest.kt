/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

class AutoplayTest {
    private fun item(id: String, type: StreamType = StreamType.VIDEO_STREAM, seconds: Long = 600) = StreamInfoItem(YOUTUBE_ID, "https://www.youtube.com/watch?v=$id", id, type).also { it.duration = seconds }

    @Test
    fun takesTheFirstVideoThatWasNotPlayed() {
        val played = item("abcdefghij1")
        val related = listOf(
            played,
            item("abcdefghij2", StreamType.LIVE_STREAM, -1),
            item("abcdefghij3", seconds = 30),
            item("abcdefghij4"),
            item("abcdefghij5")
        )
        assertEquals("abcdefghij4", Autoplay.next(related, setOf(played.url))?.name)
        assertNull(Autoplay.next(listOf(played), setOf(played.url)))
    }
}
