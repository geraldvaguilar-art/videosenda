/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.content.Context
import android.util.Log
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.database.stream.StreamStatisticsEntry
import org.schabi.newpipe.database.stream.model.StreamStateEntity
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.util.image.PreferredImageQuality

/** Gathers the history and the videos, and prepares the home screen. Not for the main thread. */
class HomeLoader(context: Context) {
    private val context = context.applicationContext
    private val store = HomeStore.get(context)

    class Result(val videos: List<Video>, val hasTastes: Boolean)

    fun load(): Result {
        val subscriptions = subscriptions()
        val watches = watchesHere() + store.importedHistory()

        val recommender = Recommender(System.currentTimeMillis())
        val allTastes = recommender.tastes(watches, subscriptions)
        if (allTastes.isEmpty()) return Result(emptyList(), false)
        val blocked = store.blocked()
        val tastes = allTastes.filter { it.key !in blocked }

        val frequent = recommender.frequentChannels(tastes)
        val forgotten = recommender.forgottenChannels(tastes).filter { it !in frequent }
        val seeds = recommender.seeds(watches).associateWith { store.related(it) }
        // Those watched here already have their related videos. Asking for the rest is slow, so
        // only a few each time.
        val missing = seeds.filterValues { it.isEmpty() }.keys.take(MAX_RELATED_REQUESTS)

        val jobs = frequent.mapIndexed { i, it -> Callable { channelVideos(it, Reason.FREQUENT, older = i % 3 == 0) } } +
            forgotten.map { Callable { channelVideos(it, Reason.FORGOTTEN, older = false) } } +
            missing.map { Callable { fetchRelated(it) } }
        val (found, errors) = runAll(jobs)

        val candidates = found + seeds.values.filter { it.isNotEmpty() }
        if (candidates.all { it.isEmpty() } && errors.isNotEmpty()) throw errors.first()

        val chosen = recommender.choose(
            candidates = candidates,
            tastes = tastes,
            watchedIds = watches.mapTo(HashSet()) { it.videoId },
            hidden = store.hidden(),
            shown = store.shown(),
            blocked = blocked
        )
        val videos = withAvatars(chosen, subscriptions)

        if (videos.isNotEmpty()) store.saveHome(videos)
        return Result(videos, true)
    }

    /** The videos of a channel come without its picture, so it is asked for once and kept. */
    private fun withAvatars(videos: List<Video>, subscriptions: List<Subscription>): List<Video> {
        val known = store.avatars() + subscriptions.mapNotNull { sub ->
            sub.avatar?.let { channelKey(sub.url, sub.name) to it }
        }
        val missing = videos.filter { it.avatar == null && it.channelKey !in known }.distinctBy { it.channelKey }
        val jobs = missing.mapNotNull { video ->
            video.channelUrl?.let { url ->
                Callable {
                    val avatars = ChannelInfo.getInfo(ServiceList.YouTube, url).avatars
                    ImageStrategy.choosePreferredImage(avatars, PreferredImageQuality.MEDIUM)
                        ?.also { store.saveAvatar(video.channelKey, it) }
                        .let { video.channelKey to it }
                }
            }
        }
        val avatars = known + runAll(jobs).first
        return videos.map { if (it.avatar == null) it.copy(avatar = avatars[it.channelKey]) else it }
    }

    private fun <T> runAll(jobs: List<Callable<T>>): Pair<List<T>, List<Throwable>> {
        // As few at a time as when NewPipe updates the subscriptions, so that YouTube does not block us
        val executor = Executors.newFixedThreadPool(PARALLEL_REQUESTS)
        try {
            val errors = ArrayList<Throwable>()
            val found = executor.invokeAll(jobs).mapNotNull { future ->
                runCatching { future.get() }
                    .onFailure {
                        Log.w(TAG, "Could not load part of the home screen", it)
                        errors.add(it.cause ?: it)
                    }
                    .getOrNull()
            }
            return found to errors
        } finally {
            executor.shutdownNow()
        }
    }

    private fun channelVideos(channel: ChannelTaste, reason: Reason, older: Boolean): List<Video> {
        val service = ServiceList.YouTube
        val id = service.channelLHFactory.getId(channel.url)
        val tab = service.channelTabLHFactory.fromQuery(id, listOf(ChannelTabs.VIDEOS), "")
        val info = ChannelTabInfo.getInfo(service, tab)
        val items = info.relatedItems.toMutableList()
        if (older && info.hasNextPage()) {
            runCatching { items += ChannelTabInfo.getMoreItems(service, tab, info.nextPage).items }
        }
        return items
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { Video.from(it) }
            // The channel may appear with another address, and it must count as the same one
            .map { it.copy(reason = reason, channelUrl = channel.url, channelName = it.channelName.ifBlank { channel.name }) }
    }

    private fun fetchRelated(videoId: String): List<Video> {
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        return saveRelated(store, info)
    }

    private fun subscriptions(): List<Subscription> = NewPipeDatabase.getInstance(context)
        .subscriptionDAO().getAll().blockingFirst()
        .filter { it.serviceId == YOUTUBE_ID }
        .mapNotNull { entity -> entity.url?.let { Subscription(it, entity.name.orEmpty(), entity.avatarUrl) } }

    private fun watchesHere(): List<Watch> = NewPipeDatabase.getInstance(context)
        .streamHistoryDAO().getStatistics().blockingFirst()
        .filter { it.streamEntity.serviceId == YOUTUBE_ID }
        .mapNotNull { entry ->
            val stream = entry.streamEntity
            val id = videoId(stream.url) ?: return@mapNotNull null
            // Without progress it was either finished or not even started; count it as watched
            val part = if (entry.progressMillis > 0 && stream.duration > 0) {
                entry.progressMillis / 1000.0 / stream.duration
            } else {
                1.0
            }
            val weight = if (part < 0.1) 0.2 else 1.0
            Watch(
                videoId = id,
                channelUrl = stream.uploaderUrl,
                channelName = stream.uploader,
                time = entry.latestAccessDate.toInstant().toEpochMilli(),
                weight = weight * entry.watchCount.coerceIn(1, 5)
            )
        }

    companion object {
        private const val TAG = "HomeLoader"
        private const val MAX_UNFINISHED = 12
        private const val UNFINISHED_MILLIS = 30 * 24 * 60 * 60 * 1000L
        private const val PARALLEL_REQUESTS = 3
        private const val MAX_RELATED_REQUESTS = 3

        private fun saveRelated(store: HomeStore, info: StreamInfo): List<Video> {
            val videos = info.relatedItems.orEmpty()
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull { Video.from(it) }
                .map { it.copy(reason = Reason.RELATED) }
            if (videos.isNotEmpty()) videoId(info.url)?.let { store.saveRelated(it, videos) }
            return videos
        }

        /** The videos that were left halfway lately, the last one first. */
        fun unfinished(history: List<StreamStatisticsEntry>, hidden: Set<String>, now: Long): List<Unfinished> = history
            .filter {
                val stream = it.streamEntity
                stream.serviceId == YOUTUBE_ID && stream.duration > 0 && it.progressMillis > 0 &&
                    now - it.latestAccessDate.toInstant().toEpochMilli() < UNFINISHED_MILLIS &&
                    !StreamStateEntity(it.streamId, it.progressMillis).isFinished(stream.duration)
            }
            .sortedByDescending { it.latestAccessDate }
            .map {
                val stream = it.streamEntity
                val video = Video(
                    stream.url, stream.title, stream.uploader, stream.uploaderUrl, stream.thumbnailUrl,
                    stream.duration, stream.viewCount ?: -1, null, null, null
                )
                Unfinished(video, (it.progressMillis / 10 / stream.duration).toInt().coerceIn(1, 100))
            }
            .filter { it.video.id !in hidden }
            .take(MAX_UNFINISHED)

        /** Called when a video is opened: its related ones were loaded anyway. It must never fail. */
        @JvmStatic
        fun onViewed(context: Context, info: StreamInfo) {
            if (info.serviceId != YOUTUBE_ID) return
            runCatching { saveRelated(HomeStore.get(context), info) }
                .onFailure { Log.w(TAG, "Could not save the related videos", it) }
        }
    }
}
