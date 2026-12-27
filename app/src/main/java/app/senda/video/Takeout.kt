/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.text.Normalizer
import java.time.Instant
import java.util.zip.ZipInputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeToSequence

/** Reads what Google Takeout gives about YouTube: history, subscriptions and playlists. */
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

    class Subscription(val url: String, val name: String)

    class Playlist(val name: String, val videoIds: List<String>)

    /** The subscriptions of the ZIP, whatever other files come before them. */
    fun readSubscriptions(input: InputStream): List<Subscription> {
        var found = emptyList<Subscription>()
        forEachCsv(input) { _, rows ->
            if (found.isEmpty()) {
                found = rows.mapNotNull { row ->
                    val id = row.getOrNull(1)?.let { CHANNEL_URL.find(it) }?.groupValues?.get(1)
                    if (id == null) null else Subscription("https://www.youtube.com/channel/$id", row.getOrElse(2) { "" })
                }
            }
        }
        return found
    }

    /**
     * The playlists of the ZIP. The names of folders and columns depend on the language, so a
     * playlist is known by its rows: the id of a video and when it was added.
     */
    fun readPlaylists(input: InputStream): List<Playlist> {
        val playlists = ArrayList<Playlist>()
        forEachCsv(input) { name, rows ->
            val ids = rows
                .filter { it.size >= 2 && VIDEO_ID.matches(it[0].trim()) && DATE.containsMatchIn(it[1]) }
                .map { it[0].trim() }
                .distinct()
            if (ids.isNotEmpty()) playlists.add(Playlist(playlistName(name), ids))
        }
        return playlists
    }

    private fun playlistName(path: String) = Normalizer.normalize(path, Normalizer.Form.NFC)
        .substringAfterLast('/')
        .dropLast(".csv".length)
        .replace(VIDEOS_SUFFIX, "")

    private fun forEachCsv(input: InputStream, onFile: (String, List<List<String>>) -> Unit) {
        val zip = ZipInputStream(input)
        generateSequence { zip.nextEntry }.forEach { entry ->
            // The reader must not be closed, because that would close the whole ZIP
            if (entry.name.endsWith(".csv", ignoreCase = true)) onFile(entry.name, parseCsv(zip.reader().readText()))
        }
    }

    internal fun parseCsv(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() {
            row.add(cell.toString())
            cell.clear()
        }
        while (i < text.length) {
            val c = text[i++]
            when {
                quoted && c == '"' && text.getOrNull(i) == '"' -> {
                    cell.append(c)
                    i++
                }

                c == '"' -> quoted = !quoted

                quoted -> cell.append(c)

                c == ',' -> endCell()

                c == '\n' -> {
                    endCell()
                    rows.add(row)
                    row = ArrayList()
                }

                c != '\r' && c != '\uFEFF' -> cell.append(c)
            }
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            endCell()
            rows.add(row)
        }
        return rows
    }

    private val CHANNEL_URL = Regex("""youtube\.com/channel/(UC[\w-]{22})""")
    private val VIDEO_ID = Regex("""[\w-]{11}""")
    private val DATE = Regex("""^\s*\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}""")
    private val VIDEOS_SUFFIX = Regex("""-v[ií]deos$""", RegexOption.IGNORE_CASE)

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
