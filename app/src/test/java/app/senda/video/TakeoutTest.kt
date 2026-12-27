/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TakeoutTest {
    private val history = """
        [{
          "header": "YouTube",
          "title": "Has visto Uno",
          "titleUrl": "https://www.youtube.com/watch?v\u003dabcdefghij1",
          "subtitles": [{"name": "Canal", "url": "https://www.youtube.com/channel/UC1"}],
          "time": "2026-12-01T10:20:30.123Z",
          "products": ["YouTube"],
          "activityControls": ["Historial de reproducciones de YouTube"]
        }, {
          "header": "YouTube",
          "title": "Has visto un video que se ha eliminado",
          "titleUrl": "https://www.youtube.com/watch?v=abcdefghij2",
          "time": "2026-12-01T10:20:30Z"
        }, {
          "header": "YouTube",
          "title": "Anuncio",
          "titleUrl": "https://www.youtube.com/watch?v=abcdefghij3",
          "time": "2026-12-01T10:20:30Z",
          "details": [{"name": "De Google Ads"}]
        }, {
          "header": "YouTube Music",
          "title": "Canción",
          "titleUrl": "https://music.youtube.com/watch?v=abcdefghij4",
          "time": "2026-12-01T10:20:30Z"
        }, {
          "header": "YouTube",
          "title": "Has buscado algo",
          "titleUrl": "https://www.youtube.com/results?search_query=algo",
          "time": "2026-12-01T10:20:30Z"
        }]
    """.trimIndent()

    private fun read(input: InputStream) = ArrayList<Watch>().also { list -> Takeout.read(input) { list.add(it) } }

    private fun zip(vararg files: Pair<String, String>): InputStream {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            files.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
        return bytes.toByteArray().inputStream()
    }

    @Test
    fun readsOnlyWatchedVideos() {
        val watches = read(history.byteInputStream())
        assertEquals(listOf("abcdefghij1", "abcdefghij2"), watches.map { it.videoId })
        assertEquals("https://www.youtube.com/channel/UC1", watches[0].channelUrl)
        assertEquals("Canal", watches[0].channelName)
        assertEquals(1796120430123, watches[0].time)
    }

    @Test
    fun readsTheWholeZip() {
        val input = zip(
            "Takeout/YouTube/suscripciones/suscripciones.csv" to "a,b",
            "Takeout/otro.json" to "{\"a\": 1}",
            "Takeout/YouTube y YouTube Music/historial/historial-de-reproducciones.json" to history,
            "Takeout/archive_browser.html" to "<html>"
        )
        assertEquals(2, read(input).size)
    }

    @Test
    fun explainsWhyThereIsNoHistory() {
        val html = assertThrows(Takeout.NoHistoryException::class.java) { read("<html></html>".byteInputStream()) }
        assertTrue(html.isHtml)
        val other = assertThrows(Takeout.NoHistoryException::class.java) { read(zip("a.json" to "{}")) }
        assertEquals(false, other.isHtml)
    }
}
