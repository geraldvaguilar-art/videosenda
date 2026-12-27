/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.util.image.PreferredImageQuality

/** Why a video was chosen for the home screen. */
enum class Reason { FREQUENT, RELATED, FORGOTTEN }

/** One time a video was watched, here or in the imported YouTube history. */
data class Watch(
    val videoId: String,
    val channelUrl: String?,
    val channelName: String?,
    val time: Long,
    /** 1 for a normal watch; less if it was left soon. */
    val weight: Double = 1.0
)

/** A video that can be shown on the home screen. */
data class Video(
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String?,
    val thumbnail: String?,
    val duration: Long,
    val views: Long,
    val uploadTime: Long?,
    val uploadText: String?,
    val avatar: String?,
    val reason: Reason = Reason.FREQUENT
) {
    val id: String get() = videoId(url) ?: url
    val channelKey: String get() = channelKey(channelUrl, channelName)

    fun toStreamInfoItem(): StreamInfoItem = StreamInfoItem(YOUTUBE_ID, url, title, StreamType.VIDEO_STREAM).also {
        it.uploaderName = channelName
        it.uploaderUrl = channelUrl
        it.duration = duration
        it.viewCount = views
        it.thumbnails = ImageStrategy.dbUrlToImageList(thumbnail)
    }

    companion object {
        /** Returns null for what does not belong on the home screen: shorts, live streams and premieres. */
        fun from(item: StreamInfoItem): Video? {
            if (item.serviceId != YOUTUBE_ID || item.streamType != StreamType.VIDEO_STREAM ||
                item.isShortFormContent || item.duration <= SHORT_SECONDS || item.name.isNullOrBlank()
            ) {
                return null
            }
            val uploadTime = item.uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli()
            if (uploadTime != null && uploadTime > System.currentTimeMillis()) return null
            return Video(
                url = item.url,
                title = item.name,
                channelName = item.uploaderName.orEmpty(),
                channelUrl = item.uploaderUrl?.takeIf { it.isNotBlank() },
                // The picture fills the width of the screen, so a small one would look blurry
                thumbnail = ImageStrategy.choosePreferredImage(item.thumbnails, PreferredImageQuality.HIGH),
                duration = item.duration,
                views = item.viewCount,
                uploadTime = uploadTime,
                uploadText = item.textualUploadDate,
                avatar = ImageStrategy.choosePreferredImage(item.uploaderAvatars, PreferredImageQuality.MEDIUM)
            )
        }
    }
}

const val YOUTUBE_ID = 0
private const val SHORT_SECONDS = 60
private val VIDEO_ID = Regex("""(?:[?&]v=|youtu\.be/|/shorts/|/live/|/embed/)([\w-]{11})""")

fun videoId(url: String): String? = VIDEO_ID.find(url)?.groupValues?.get(1)

fun channelKey(url: String?, name: String?): String = url?.substringAfter("youtube.com/", "")?.trim('/')?.takeIf { it.isNotEmpty() }
    ?: name.orEmpty().trim().lowercase()
