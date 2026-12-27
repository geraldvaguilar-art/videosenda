/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.fragment.app.Fragment
import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.schabi.newpipe.DownloaderImpl
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.stream.model.StreamEntity
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.local.playlist.LocalPlaylistManager

/**
 * Copies the YouTube playlists to the phone. Takeout only gives the ids of the videos, so their
 * titles are asked to YouTube. They are saved little by little: choosing the same file again
 * adds only what is missing.
 */
class PlaylistImporter(fragment: Fragment) :
    TakeoutImporter(
        fragment,
        R.string.import_youtube_playlists,
        R.string.import_youtube_playlists_help,
        R.string.importing_playlists,
        Runnable { }
    ) {

    @Serializable
    private class Details(val title: String = "", @SerialName("author_name") val author: String = "", @SerialName("author_url") val authorUrl: String? = null)

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    override suspend fun load(context: Context, uri: Uri, onProgress: (String) -> Unit): String {
        val playlists = try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")
            input.use(Takeout::readPlaylists)
        } catch (e: Exception) {
            Log.e(TAG, "Could not read the file", e)
            return context.getString(R.string.history_not_read)
        }
        if (playlists.isEmpty()) return context.getString(R.string.playlists_not_found)

        var added = 0
        var unavailable = 0
        try {
            playlists.forEach { playlist ->
                importPlaylist(context, playlist) { done, total, newOnes, missing ->
                    added += newOnes
                    unavailable += missing
                    onProgress(context.getString(R.string.importing_playlist, playlist.name, done, total))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Could not finish importing the playlists", e)
            return context.getString(R.string.playlists_interrupted)
        }
        val result = context.getString(R.string.playlists_imported, playlists.size, added)
        return if (unavailable == 0) result else "$result ${context.getString(R.string.playlists_unavailable, unavailable)}"
    }

    private suspend fun importPlaylist(
        context: Context,
        playlist: Takeout.Playlist,
        onProgress: (done: Int, total: Int, added: Int, unavailable: Int) -> Unit
    ) {
        val database = NewPipeDatabase.getInstance(context)
        val manager = LocalPlaylistManager(database)
        fun find() = manager.getPlaylists().blockingFirst().firstOrNull { it.orderingName == playlist.name }?.uid

        var id = find()
        val present = id?.let { existing ->
            manager.getPlaylistStreams(existing).blockingFirst().mapNotNull { videoId(it.streamEntity.url) }.toSet()
        }.orEmpty()
        val missing = playlist.videoIds.filter { it !in present }
        var done = present.size
        onProgress(done, playlist.videoIds.size, 0, 0)

        missing.chunked(PARALLEL).chunked(SAVE_EVERY).forEach { groups ->
            val streams = groups.flatMap { group ->
                coroutineScope {
                    group.map { video ->
                        async {
                            val saved = database.streamDAO().getStream(YOUTUBE_ID.toLong(), videoUrl(video)).blockingFirst()
                            saved.firstOrNull() ?: request(video)
                        }
                    }.awaitAll()
                }
            }
            val available = streams.filterNotNull()
            if (available.isNotEmpty()) {
                val current = id
                if (current == null) {
                    manager.createPlaylist(playlist.name, available).blockingGet()
                    id = find()
                } else {
                    manager.appendToPlaylist(current, available).blockingGet()
                }
            }
            done += streams.size
            onProgress(done, playlist.videoIds.size, available.size, streams.size - available.size)
        }
    }

    /** Returns null if the video was deleted or is private. */
    private suspend fun request(id: String): StreamEntity? {
        var wait = 1000L
        while (true) {
            val failure = try {
                val address = URLEncoder.encode(videoUrl(id), "UTF-8")
                val response = DownloaderImpl.getInstance().get("https://www.youtube.com/oembed?format=json&url=$address")
                when (response.responseCode()) {
                    200 -> return toStream(id, json.decodeFromString<Details>(response.responseBody()))

                    // It exists, but it cannot be shown on other websites
                    401 -> return requestWhole(id)

                    400, 403, 404 -> return null

                    else -> IOException("YouTube answered ${response.responseCode()}")
                }
            } catch (e: IOException) {
                e
            } catch (e: ReCaptchaException) {
                e
            }
            if (wait > MAX_WAIT) throw failure
            delay(wait)
            wait *= 3
        }
    }

    private fun requestWhole(id: String): StreamEntity? = try {
        StreamEntity(StreamInfo.getInfo(NewPipe.getService(YOUTUBE_ID), videoUrl(id)))
    } catch (e: Exception) {
        Log.w(TAG, "Could not get $id", e)
        null
    }

    private fun toStream(id: String, details: Details) = StreamEntity(
        serviceId = YOUTUBE_ID,
        url = videoUrl(id),
        title = details.title,
        streamType = StreamType.VIDEO_STREAM,
        // Not known until it is opened
        duration = -1,
        uploader = details.author,
        uploaderUrl = details.authorUrl,
        thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    )

    private fun videoUrl(id: String) = "https://www.youtube.com/watch?v=$id"

    private companion object {
        const val TAG = "PlaylistImporter"
        const val PARALLEL = 4
        const val SAVE_EVERY = 5
        const val MAX_WAIT = 10_000L
    }
}
