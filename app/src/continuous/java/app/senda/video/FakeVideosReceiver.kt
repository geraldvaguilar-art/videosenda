/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.concurrent.thread
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import org.schabi.newpipe.extractor.stream.VideoStream
import org.schabi.newpipe.player.Player
import org.schabi.newpipe.player.PlayerIntentType
import org.schabi.newpipe.player.PlayerService
import org.schabi.newpipe.player.helper.PlayerHolder
import org.schabi.newpipe.util.InfoCache
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.util.image.PreferredImageQuality

/**
 * YouTube does not let GitHub's computers play anything. For the tests, this makes the videos of
 * the home screen play a local file, with the other ones as suggestions.
 */
class FakeVideosReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.hasExtra("vuelta")) return returnTwice(context)
        if (intent.hasExtra("temporizador")) return SleepTimer.pauseIn(5_000)
        if (intent.hasExtra("final")) {
            val player = checkNotNull(player().exoPlayer)
            return player.seekTo(player.duration - 6_000)
        }
        if (intent.hasExtra("cortos")) {
            val pending = goAsync()
            thread {
                saveOpenMovies(context)
                pending.finish()
            }
            return
        }
        val videos = HomeStore.get(context).home().take(20)
        var links = 0
        fun put(video: Video) {
            val info = StreamInfo(YOUTUBE_ID, video.url, video.url, StreamType.VIDEO_STREAM, video.id, video.title, 0)
            info.duration = 180
            info.viewCount = video.views
            info.uploaderName = video.channelName
            info.uploaderUrl = video.channelUrl
            info.uploaderAvatars = ImageStrategy.dbUrlToImageList(video.avatar)
            info.thumbnails = video.toStreamInfoItem().thumbnails
            info.description = Description("Descripción de prueba", Description.Type.PLAIN_TEXT)
            info.relatedItems = videos.filter { it != video }.map<Video, InfoItem> { it.toStreamInfoItem() }
            when (intent.getStringExtra("idioma")) {
                "doblado" -> info.speak("en", audio("en", AudioTrackType.ORIGINAL), audio("es", AudioTrackType.DUBBED))
                "ingles" -> info.speak("en", audio("en", null))
                "espanol" -> info.speak("es", audio("es", null))
                else -> info.videoStreams = listOf(video("video.mp4?v=$links", false))
            }
            InfoCache.getInstance().putInfo(YOUTUBE_ID, video.url, info, InfoCache.Type.STREAM)
        }
        videos.forEach(::put)
        // The server refuses the old links when asked to, so new ones are needed
        StreamRetry.forget = { url ->
            links++
            videos.find { it.url == url }?.let(::put)
        }
        Log.i("FakeVideos", "${videos.size} videos")
    }

    /**
     * Takes the video out of the floating window while its page also asks for it. The page then gets
     * it before the window has let go, which is rare but closed the app when leaving it again.
     */
    private fun returnTwice(context: Context) {
        val player = player()
        val main = NavigationHelper.getPlayerIntent(
            context,
            PlayerService::class.java,
            player.playQueue,
            PlayerIntentType.AllOthers
        )
        ContextCompat.startForegroundService(context, main)
        // The order is already waiting for this thread, and what the page asks for goes behind it
        Thread.sleep(700)
        player.fragmentListener.ifPresent { it.onViewCreated() }
        Log.i("FakeVideos", "returned twice from ${player.playerType}")
    }

    private fun player(): Player {
        val service = PlayerHolder::class.java.declaredFields.first { it.type == PlayerService::class.java }
            .apply { isAccessible = true }.get(PlayerHolder.getInstance()) as PlayerService
        return checkNotNull(service.player)
    }

    /** Fills the home screen with Blender's films, whose license allows showing them in the store. */
    private fun saveOpenMovies(context: Context) {
        val avatar = runCatching {
            val images = ChannelInfo.getInfo(NewPipe.getService(YOUTUBE_ID), CHANNEL).avatars
            ImageStrategy.choosePreferredImage(images, PreferredImageQuality.HIGH)
        }.onFailure { Log.w("FakeVideos", "No avatar", it) }.getOrNull()
        val videos = OPEN_MOVIES.map { (id, title, duration) ->
            Video(
                url = "https://www.youtube.com/watch?v=$id",
                title = title,
                channelName = "Blender",
                channelUrl = CHANNEL,
                // Sintel is the only one without the big picture
                thumbnail = "https://i.ytimg.com/vi/$id/${if (title == "Sintel") "hq" else "maxres"}default.jpg",
                duration = duration,
                views = -1,
                uploadTime = null,
                uploadText = null,
                avatar = avatar
            )
        }
        HomeStore.get(context).saveHome(videos)
        Log.i("FakeVideos", "${videos.size} open movies")
    }

    private fun video(file: String, onlyVideo: Boolean) = VideoStream.Builder()
        .setId("18")
        .setContent(SERVER + file, true)
        .setIsVideoOnly(onlyVideo)
        .setResolution("360p")
        .setMediaFormat(MediaFormat.MPEG_4)
        .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
        .build()

    /** As YouTube does, the language is only known when there are several. */
    private fun audio(language: String, type: AudioTrackType?) = AudioStream.Builder()
        .setId(language)
        .setContent("$SERVER$language.m4a", true)
        .setMediaFormat(MediaFormat.M4A)
        .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
        .setAverageBitrate(128)
        .setAudioTrackId(type?.let { language })
        .setAudioLocale(type?.let { Locale.forLanguageTag(language) })
        .setAudioTrackType(type)
        .build()

    /** With automatic captions in the language that is spoken. */
    private fun StreamInfo.speak(language: String, vararg audios: AudioStream) {
        videoOnlyStreams = listOf(video("solo.mp4", true))
        audioStreams = audios.toList()
        subtitles = listOf(
            SubtitlesStream.Builder()
                .setContent("${SERVER}subtitulos?lang=$language&fmt=ttml&v=${System.currentTimeMillis()}", true)
                .setMediaFormat(MediaFormat.TTML)
                .setLanguageCode(language)
                .setAutoGenerated(true)
                .build()
        )
    }

    private companion object {
        const val SERVER = "http://127.0.0.1:8000/"
        const val CHANNEL = "https://www.youtube.com/channel/UCSMOQeBJ2RAnuFungnQOxLg"

        val OPEN_MOVIES = listOf(
            Triple("eRsGyueVLvQ", "Sintel", 888L),
            Triple("WhWc3b3KhnY", "Spring", 465L),
            Triple("_cMxraX_5RE", "Sprite Fright", 630L),
            Triple("aqz-KE-bpKQ", "Big Buck Bunny", 635L),
            Triple("UXqq0ZvbOnk", "Charge", 263L),
            Triple("PVGeM40dABA", "Coffee Run", 185L),
            Triple("mN0zPOpADL4", "Agent 327: Operation Barbershop", 232L),
            Triple("Y-rmzh0PI3c", "Cosmos Laundromat", 730L),
            Triple("R6MlUcmOul8", "Tears of Steel", 734L)
        )
    }
}
