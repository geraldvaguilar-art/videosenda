/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import org.schabi.newpipe.util.InfoCache

/**
 * YouTube does not let GitHub's computers play anything. For the tests, this makes the videos of
 * the home screen play a local file, with the other ones as suggestions.
 */
class FakeVideosReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val videos = HomeStore.get(context).home().take(20)
        var links = 0
        fun put(video: Video) {
            val info = StreamInfo(YOUTUBE_ID, video.url, video.url, StreamType.VIDEO_STREAM, video.id, video.title, 0)
            info.duration = 180
            info.viewCount = video.views
            info.uploaderName = video.channelName
            info.uploaderUrl = video.channelUrl
            info.thumbnails = video.toStreamInfoItem().thumbnails
            info.description = Description("Descripción de prueba", Description.Type.PLAIN_TEXT)
            info.relatedItems = videos.filter { it != video }.map<Video, InfoItem> { it.toStreamInfoItem() }
            info.videoStreams = listOf(
                VideoStream.Builder()
                    .setId("18")
                    .setContent("http://127.0.0.1:8000/video.mp4?v=$links", true)
                    .setIsVideoOnly(false)
                    .setResolution("360p")
                    .setMediaFormat(MediaFormat.MPEG_4)
                    .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
                    .build()
            )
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
}
