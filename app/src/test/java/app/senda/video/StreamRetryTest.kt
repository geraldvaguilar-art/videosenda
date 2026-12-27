/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamRetryTest {
    @Test
    fun givesUpOnlyWhenTheVideoDoesNotAdvance() {
        repeat(3) { assertTrue(StreamRetry.allow("a", 60_000)) }
        assertFalse(StreamRetry.allow("a", 60_000))
        assertFalse(StreamRetry.allow("a", 61_000))
        assertTrue(StreamRetry.allow("a", 120_000))
        repeat(3) { assertTrue(StreamRetry.allow("b", 0)) }
        assertFalse(StreamRetry.allow("b", 0))
    }
}
