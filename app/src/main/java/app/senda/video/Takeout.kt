/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.util.zip.ZipInputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeToSequence

/** Reads the YouTube history from Google Takeout: the JSON file or the whole ZIP. */
object Takeout {
    /** The file holds no history that can be read. */
    class NoHistoryException(val isHtml: Boolean) : IOException("No YouTube history found")

    @Serializable
    private class Entry(
        val header: String = "",
        val titleUrl: String? = null,
        val subtitles: List<Channel> = emptyList(),
        val time: String = "",
        val details: List<Detail> = emptyList()
    )

    @Serializable
    private class Channel(val name: String = "", val url: String? = null)

    @Serializable
    private class Detail(val name: String = "")

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /** Calls [onWatch] for each watched video. The file is never held whole in memory. */
    fun read(input: InputStream, onWatch: (Watch) -> Unit) {
        val stream = BufferedInputStream(input)
        stream.mark(4)
        val start = ByteArray(2).also { stream.read(it) }
        stream.reset()

        var count = 0
        var html = false
        if (start[0] == 'P'.code.toByte() && start[1] == 'K'.code.toByte()) {
            val zip = ZipInputStream(stream)
            generateSequence { zip.nextEntry }.forEach { entry ->
                if (entry.name.endsWith(".json", ignoreCase = true)) {
                    count += readJson(zip, onWatch)
                } else if (entry.name.endsWith(".html", ignoreCase = true)) {
                    html = true
                }
            }
        } else if (start[0] == '<'.code.toByte()) {
            html = true
        } else {
            count = readJson(stream, onWatch)
        }
        if (count == 0) throw NoHistoryException(html)
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun readJson(stream: InputStream, onWatch: (Watch) -> Unit): Int {
        var count = 0
        try {
            json.decodeToSequence<Entry>(stream, DecodeSequenceMode.ARRAY_WRAPPED).forEach { entry ->
                toWatch(entry)?.let {
                    onWatch(it)
                    count++
                }
            }
        } catch (e: SerializationException) {
            // Another of the files in the ZIP; or a damaged one, of which the first part is useful
        }
        return count
    }

    private fun toWatch(entry: Entry): Watch? {
        // Ads have details, and music would fill the home screen with songs
        if (entry.details.isNotEmpty() || entry.header == "YouTube Music") return null
        val id = entry.titleUrl?.let(::videoId) ?: return null
        val time = runCatching { Instant.parse(entry.time).toEpochMilli() }.getOrNull() ?: return null
        val channel = entry.subtitles.firstOrNull()
        return Watch(id, channel?.url, channel?.name, time)
    }
}
