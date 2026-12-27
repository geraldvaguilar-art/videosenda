/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import kotlin.math.pow
import kotlin.random.Random

/** How much a channel is liked, according to the history. */
data class ChannelTaste(
    val key: String,
    val url: String?,
    val name: String,
    /** Watches, where recent ones count more. */
    val recent: Double,
    /** All watches, no matter when. */
    val total: Double,
    val lastWatch: Long,
    val subscribed: Boolean
)

data class Subscription(val url: String, val name: String, val avatar: String?)

/**
 * Chooses what the home screen shows. It only does calculations: it neither uses the network nor
 * stores anything.
 */
class Recommender(private val now: Long, private val random: Random = Random.Default) {

    fun tastes(watches: List<Watch>, subscriptions: List<Subscription>): List<ChannelTaste> {
        val subscribed = subscriptions.associateBy { channelKey(it.url, it.name) }
        val fromHistory = watches.groupBy { channelKey(it.channelUrl, it.channelName) }
            .filterKeys { it.isNotEmpty() }
            .map { (key, group) ->
                ChannelTaste(
                    key = key,
                    url = group.firstNotNullOfOrNull { it.channelUrl },
                    name = group.firstNotNullOfOrNull { it.channelName }.orEmpty(),
                    recent = group.sumOf { it.weight * 0.5.pow(days(it.time) / HALF_LIFE_DAYS) },
                    total = group.sumOf { it.weight },
                    lastWatch = group.maxOf { it.time },
                    subscribed = key in subscribed
                )
            }
        val known = fromHistory.mapTo(HashSet()) { it.key }
        val notWatched = subscribed.filterKeys { it !in known }
            .map { (key, it) -> ChannelTaste(key, it.url, it.name, 0.0, 0.0, 0, true) }
        return (fromHistory + notWatched).sortedByDescending { it.recent }
    }

    /** The favourites, plus some others so that it is not always the same. */
    fun frequentChannels(tastes: List<ChannelTaste>, count: Int = 12): List<ChannelTaste> {
        val watched = tastes.filter { it.url != null && it.recent >= MIN_RECENT }
        val favourites = watched.take(count * 2 / 3)
        val others = watched.drop(favourites.size).take(count * 2).shuffled(random)
        val rest = tastes.filter { it.url != null && it.subscribed && it.recent < MIN_RECENT }.shuffled(random)
        return (favourites + others + rest).take(count)
    }

    /** Channels that were watched several times, but not for weeks. */
    fun forgottenChannels(tastes: List<ChannelTaste>, count: Int = 4): List<ChannelTaste> = tastes
        .filter { it.url != null && it.total >= 2 && days(it.lastWatch) > FORGOTTEN_DAYS }
        .sortedByDescending { it.total }
        .take(count * 5)
        .shuffled(random)
        .take(count)

    /** Videos whose related ones are worth looking at: the latest, from different channels. */
    fun seeds(watches: List<Watch>, count: Int = 8): List<String> {
        val latest = watches.filter { it.weight >= 0.5 }
            .sortedByDescending { it.time }
            .distinctBy { channelKey(it.channelUrl, it.channelName) }
            .take(count * 3)
            .map { it.videoId }
        return (latest.take(count / 2) + latest.drop(count / 2).shuffled(random)).distinct().take(count)
    }

    /**
     * @param candidates the videos found, in the order in which YouTube gave them for each source
     * @param hidden the videos that are not interesting, with their channel
     * @param blocked the channels that must not appear, with their name
     * @param shown how many times each video was already shown without being opened
     */
    fun choose(
        candidates: List<List<Video>>,
        tastes: List<ChannelTaste>,
        watchedIds: Set<String>,
        hidden: Map<String, String>,
        shown: Map<String, Int>,
        blocked: Map<String, String> = emptyMap(),
        limit: Int = 150
    ): List<Video> {
        val tasteByKey = tastes.associateBy { it.key }
        // YouTube sometimes gives the address with the channel's name instead of its id
        val urlByName = tastes.filter { it.url != null && it.name.isNotEmpty() }.associate { it.name to it.url }
        val dislikes = hidden.values.groupingBy { it }.eachCount()
        val maxRecent = tastes.maxOfOrNull { it.recent }?.takeIf { it > 0 } ?: 1.0
        val scores = HashMap<String, Double>()
        val videos = LinkedHashMap<String, Video>()

        for (source in candidates) {
            val maxViews = source.maxOfOrNull { it.views }?.coerceAtLeast(1) ?: 1
            source.forEachIndexed { index, original ->
                val id = original.id
                if (id in watchedIds || id in hidden) return@forEachIndexed
                if (original.channelKey in blocked || original.channelName in blocked.values) return@forEachIndexed
                val video = if (original.channelKey in tasteByKey) {
                    original
                } else {
                    original.copy(channelUrl = urlByName[original.channelName] ?: original.channelUrl)
                }
                val taste = (tasteByKey[video.channelKey]?.recent ?: 0.0) / maxRecent
                val score = when (video.reason) {
                    Reason.RELATED -> 0.5 * (1 - index.toDouble() / source.size) + 0.2 * taste

                    else -> 0.4 * taste.pow(0.5) +
                        // Either new, or one of those the channel is known for
                        maxOf(0.35 * freshness(video), 0.3 * video.views.coerceAtLeast(0) / maxViews)
                } + 0.2 * random.nextDouble() -
                    0.15 * (shown[id] ?: 0) -
                    0.15 * (dislikes[video.channelKey] ?: 0)
                if (id in videos) {
                    // Found through several sources: it fits better
                    scores[id] = maxOf(scores.getValue(id), score) + 0.2
                } else {
                    videos[id] = video
                    scores[id] = score
                }
            }
        }

        val queues = Reason.entries.associateWith { reason ->
            videos.values.filter { it.reason == reason }
                .sortedByDescending { scores.getValue(it.id) }
                .toMutableList()
        }
        return mix(queues, limit)
    }

    private fun mix(queues: Map<Reason, MutableList<Video>>, limit: Int): List<Video> {
        val result = ArrayList<Video>()
        val perChannel = HashMap<String, Int>()
        val channels = queues.values.flatten().distinctBy { it.channelKey }.size

        fun take(queue: MutableList<Video>, max: Int): Video? {
            val index = queue.indexOfFirst {
                (channels == 1 || it.channelKey != result.lastOrNull()?.channelKey) &&
                    (perChannel[it.channelKey] ?: 0) < max
            }
            return if (index < 0) null else queue.removeAt(index)
        }

        while (result.size < limit) {
            val wanted = queues.getValue(PATTERN[result.size % PATTERN.size])
            val next = take(wanted, MAX_PER_CHANNEL)
                ?: queues.values.firstNotNullOfOrNull { take(it, MAX_PER_CHANNEL) }
                ?: queues.values.firstNotNullOfOrNull { take(it, Int.MAX_VALUE) }
                ?: break
            result.add(next)
            perChannel.merge(next.channelKey, 1, Int::plus)
        }
        return result
    }

    private fun freshness(video: Video) = video.uploadTime?.let { 0.5.pow(days(it) / FRESH_DAYS) } ?: 0.0

    private fun days(time: Long) = (now - time).coerceAtLeast(0) / DAY

    companion object {
        private const val DAY = 24 * 60 * 60 * 1000.0
        private const val HALF_LIFE_DAYS = 30.0
        private const val FORGOTTEN_DAYS = 30
        private const val FRESH_DAYS = 10.0
        private const val MIN_RECENT = 0.05
        private const val MAX_PER_CHANNEL = 8

        /** Half from frequent channels, a third related and the rest forgotten. */
        private val PATTERN = listOf(
            Reason.FREQUENT, Reason.RELATED, Reason.FREQUENT, Reason.FORGOTTEN, Reason.FREQUENT,
            Reason.RELATED, Reason.FREQUENT, Reason.RELATED, Reason.FREQUENT, Reason.FORGOTTEN
        )
    }
}
