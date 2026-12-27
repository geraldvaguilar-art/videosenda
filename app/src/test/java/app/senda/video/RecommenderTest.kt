/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommenderTest {
    private val now = 1_800_000_000_000
    private val day = 24 * 60 * 60 * 1000L
    private val recommender = Recommender(now, Random(1))

    private fun watch(id: String, channel: String, daysAgo: Int) = Watch(id, url(channel), channel, now - daysAgo * day)

    private fun url(channel: String) = "https://www.youtube.com/channel/$channel"

    private fun video(id: String, channel: String, reason: Reason, daysAgo: Int = 1, url: String = url(channel)) = Video(
        "https://www.youtube.com/watch?v=" + id.padEnd(11, '_'), id, channel, url, null, 600, 1000, now - daysAgo * day, null, null, reason
    )

    private fun choose(
        candidates: List<List<Video>>,
        tastes: List<ChannelTaste> = emptyList(),
        watched: Set<String> = emptySet(),
        hidden: Map<String, String> = emptyMap(),
        shown: Map<String, Int> = emptyMap(),
        blocked: Map<String, String> = emptyMap(),
        limit: Int = 60
    ) = recommender.choose(candidates, tastes, watched, hidden, shown, blocked, limit)

    @Test
    fun recentWatchesCountMore() {
        val watches = (1..4).map { watch("old$it", "old", 200) } + (1..2).map { watch("new$it", "new", 2) }
        assertEquals(listOf("new", "old"), recommender.tastes(watches, emptyList()).map { it.name })
    }

    @Test
    fun worksOnlyWithSubscriptions() {
        val tastes = recommender.tastes(emptyList(), listOf(Subscription(url("a"), "a", null)))
        assertEquals(listOf("a"), recommender.frequentChannels(tastes).map { it.name })
        assertTrue(recommender.forgottenChannels(tastes).isEmpty())
    }

    @Test
    fun forgottenAreThoseNotWatchedForWeeks() {
        val watches = (1..5).flatMap { listOf(watch("a$it", "a", 100), watch("b$it", "b", 3)) }
        val tastes = recommender.tastes(watches, emptyList())
        assertEquals(listOf("a"), recommender.forgottenChannels(tastes).map { it.name })
    }

    @Test
    fun mixesTheThreeKindsAndNeverRepeatsChannelInARow() {
        val candidates = (1..8).map { c -> (1..10).map { video("f$c-$it", "f$c", Reason.FREQUENT, it) } } +
            (1..4).map { s -> (1..15).map { video("r$s-$it", "r${it % 9}", Reason.RELATED) } } +
            (1..4).map { c -> (1..10).map { video("o$c-$it", "o$c", Reason.FORGOTTEN) } }
        val videos = choose(candidates)
        assertEquals(60, videos.size)
        assertEquals(60, videos.distinctBy { it.id }.size)
        assertEquals(30, videos.count { it.reason == Reason.FREQUENT })
        assertEquals(18, videos.count { it.reason == Reason.RELATED })
        assertTrue(videos.zipWithNext().none { (a, b) -> a.channelKey == b.channelKey })
    }

    @Test
    fun leavesOutWatchedAndNotInteresting() {
        val videos = listOf("a", "b", "c").mapIndexed { i, it -> video(it, "c$i", Reason.FREQUENT) }
        val result = choose(listOf(videos), watched = setOf(videos[0].id), hidden = mapOf(videos[1].id to "x"))
        assertEquals(listOf("c"), result.map { it.title })
    }

    @Test
    fun blockedChannelNeverAppears() {
        val videos = listOf(
            video("1", "a", Reason.FREQUENT),
            video("2", "a", Reason.RELATED, url = "https://www.youtube.com/@a"),
            video("3", "b", Reason.RELATED)
        )
        assertEquals(listOf("b"), choose(listOf(videos), blocked = mapOf(channelKey(url("a"), "a") to "a")).map { it.channelName })
    }

    @Test
    fun filters() {
        val videos = listOf(
            video("1", "a", Reason.FREQUENT, 1).copy(duration = 300),
            video("2", "a", Reason.FREQUENT, 30).copy(duration = 300),
            video("3", "b", Reason.FREQUENT, 2).copy(duration = 5000)
        )
        assertEquals(listOf("1", "2", "3"), Filter.ALL.apply(videos, now).map { it.title })
        assertEquals(listOf("1", "3"), Filter.NEW.apply(videos, now).map { it.title })
        assertEquals(listOf("1", "2"), Filter.SHORT.apply(videos, now).map { it.title })
        assertEquals(listOf("3"), Filter.LONG.apply(videos, now).map { it.title })
        assertEquals(listOf("1", "3", "2"), separateChannels(videos).map { it.title })
    }

    @Test
    fun ignoredSeveralTimesGoesDown() {
        val videos = (1..5).map { video("v$it", "c$it", Reason.FREQUENT) }
        val result = choose(listOf(videos), shown = mapOf(videos[0].id to 5))
        assertEquals("v1", result.last().title)
    }

    @Test
    fun recognizesTheChannelWithAnotherAddress() {
        val tastes = recommender.tastes(listOf(watch("x", "a", 1)), emptyList())
        val result = choose(
            listOf(
                listOf(video("1", "a", Reason.FREQUENT), video("2", "b", Reason.FREQUENT)),
                listOf(video("3", "a", Reason.RELATED, url = "https://www.youtube.com/@a"))
            ),
            tastes
        )
        assertEquals("b", result[1].channelName)
        assertFalse(result.any { "@" in it.channelKey })
    }

    @Test
    fun oneChannelAloneStillFillsTheScreen() {
        assertEquals(20, choose(listOf((1..20).map { video("v$it", "a", Reason.FREQUENT) })).size)
    }
}
