/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.getLongOrNull
import androidx.core.database.getStringOrNull
import androidx.core.database.sqlite.transaction

/**
 * What the home screen needs to remember. It is a separate file from the database of NewPipe, so
 * that its updates and backups keep working. Nothing here ever leaves the phone.
 */
class HomeStore private constructor(context: Context) : SQLiteOpenHelper(context, "videosenda.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE history (video_id TEXT NOT NULL, time INTEGER NOT NULL, channel_url TEXT, " +
                "channel_name TEXT, PRIMARY KEY (video_id, time)) WITHOUT ROWID"
        )
        db.execSQL("CREATE TABLE hidden (id TEXT PRIMARY KEY, channel TEXT NOT NULL)")
        db.execSQL("CREATE TABLE blocked (channel TEXT PRIMARY KEY, name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE shown (id TEXT PRIMARY KEY, times INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE avatars (channel TEXT PRIMARY KEY, url TEXT NOT NULL)")
        // source is "home" for the home screen, or the id of the video these are related to
        db.execSQL(
            "CREATE TABLE videos (source TEXT NOT NULL, position INTEGER NOT NULL, saved INTEGER NOT NULL, " +
                "url TEXT NOT NULL, title TEXT NOT NULL, channel_name TEXT NOT NULL, channel_url TEXT, " +
                "thumbnail TEXT, duration INTEGER NOT NULL, views INTEGER NOT NULL, upload_time INTEGER, " +
                "upload_text TEXT, avatar TEXT, reason TEXT NOT NULL, PRIMARY KEY (source, position))"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    // Imported history

    /** Importing the same file twice does not repeat anything. Returns how many were new. */
    fun importHistory(read: (add: (Watch) -> Unit) -> Unit): Int {
        var added = 0
        writableDatabase.transaction {
            read { watch ->
                val values = ContentValues().apply {
                    put("video_id", watch.videoId)
                    put("time", watch.time)
                    put("channel_url", watch.channelUrl)
                    put("channel_name", watch.channelName)
                }
                if (insertWithOnConflict("history", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L) added++
            }
        }
        return added
    }

    fun importedHistory(): List<Watch> = readableDatabase
        .rawQuery("SELECT video_id, channel_url, channel_name, time FROM history", null)
        .map { Watch(it.getString(0), it.getStringOrNull(1), it.getStringOrNull(2), it.getLong(3)) }

    // Not interested

    /** The id of each video that is not interesting, with its channel. */
    fun hidden(): Map<String, String> = readableDatabase.rawQuery("SELECT id, channel FROM hidden", null)
        .map { it.getString(0) to it.getString(1) }
        .toMap()

    fun hide(video: Video) = hide(video.id, video.channelKey)

    /** Without the channel, because having left a video halfway says nothing bad about it. */
    fun hideUnfinished(video: Video) = hide(video.id, "")

    private fun hide(id: String, channel: String) = writableDatabase
        .execSQL("INSERT OR REPLACE INTO hidden VALUES (?, ?)", arrayOf(id, channel))

    fun showAgain(video: Video) {
        writableDatabase.delete("hidden", "id = ?", arrayOf(video.id))
    }

    // Channels that must not be recommended

    /** The key of each channel, with its name. */
    fun blocked(): Map<String, String> = readableDatabase
        .rawQuery("SELECT channel, name FROM blocked ORDER BY name COLLATE NOCASE", null)
        .map { it.getString(0) to it.getString(1) }
        .toMap()

    fun block(video: Video) = writableDatabase
        .execSQL("INSERT OR REPLACE INTO blocked VALUES (?, ?)", arrayOf(video.channelKey, video.channelName))

    fun unblock(channel: String) {
        writableDatabase.delete("blocked", "channel = ?", arrayOf(channel))
    }

    // Shown but not opened

    fun addShown(ids: Collection<String>) {
        writableDatabase.transaction {
            ids.forEach {
                execSQL("INSERT OR IGNORE INTO shown VALUES (?, 0)", arrayOf(it))
                execSQL("UPDATE shown SET times = times + 1 WHERE id = ?", arrayOf(it))
            }
        }
    }

    fun shown(): Map<String, Int> = readableDatabase.rawQuery("SELECT id, times FROM shown", null)
        .map { it.getString(0) to it.getInt(1) }
        .toMap()

    // Pictures of the channels without subscription

    fun avatars(): Map<String, String> = readableDatabase.rawQuery("SELECT channel, url FROM avatars", null)
        .map { it.getString(0) to it.getString(1) }
        .toMap()

    fun saveAvatar(channel: String, url: String) = writableDatabase
        .execSQL("INSERT OR REPLACE INTO avatars VALUES (?, ?)", arrayOf(channel, url))

    // Videos

    fun home(): List<Video> = videos(HOME)

    fun homeSavedAt(): Long = readableDatabase.rawQuery("SELECT MAX(saved) FROM videos WHERE source = ?", arrayOf(HOME))
        .map { it.getLongOrNull(0) }
        .firstOrNull() ?: 0

    fun saveHome(videos: List<Video>, savedAt: Long = System.currentTimeMillis()) = save(HOME, videos, savedAt)

    /** Makes the home screen be prepared again the next time it is seen. */
    fun expireHome() = writableDatabase.execSQL("UPDATE videos SET saved = 0 WHERE source = ?", arrayOf(HOME))

    fun related(videoId: String): List<Video> = videos(videoId)

    fun saveRelated(videoId: String, videos: List<Video>) {
        save(videoId, videos, System.currentTimeMillis())
        writableDatabase.execSQL(
            "DELETE FROM videos WHERE source != ? AND source NOT IN (SELECT source FROM videos " +
                "WHERE source != ? GROUP BY source ORDER BY MAX(saved) DESC LIMIT $MAX_RELATED)",
            arrayOf(HOME, HOME)
        )
    }

    private fun save(source: String, videos: List<Video>, savedAt: Long) {
        writableDatabase.transaction {
            delete("videos", "source = ?", arrayOf(source))
            videos.forEachIndexed { index, video ->
                insert(
                    "videos",
                    null,
                    ContentValues().apply {
                        put("source", source)
                        put("position", index)
                        put("saved", savedAt)
                        put("url", video.url)
                        put("title", video.title)
                        put("channel_name", video.channelName)
                        put("channel_url", video.channelUrl)
                        put("thumbnail", video.thumbnail)
                        put("duration", video.duration)
                        put("views", video.views)
                        put("upload_time", video.uploadTime)
                        put("upload_text", video.uploadText)
                        put("avatar", video.avatar)
                        put("reason", video.reason.name)
                    }
                )
            }
        }
    }

    private fun videos(source: String) = readableDatabase.rawQuery(
        "SELECT url, title, channel_name, channel_url, thumbnail, duration, views, upload_time, " +
            "upload_text, avatar, reason FROM videos WHERE source = ? ORDER BY position",
        arrayOf(source)
    ).map {
        Video(
            url = it.getString(0),
            title = it.getString(1),
            channelName = it.getString(2),
            channelUrl = it.getStringOrNull(3),
            thumbnail = it.getStringOrNull(4),
            duration = it.getLong(5),
            views = it.getLong(6),
            uploadTime = it.getLongOrNull(7),
            uploadText = it.getStringOrNull(8),
            avatar = it.getStringOrNull(9),
            reason = Reason.valueOf(it.getString(10))
        )
    }

    private fun <T> Cursor.map(transform: (Cursor) -> T): List<T> = use {
        val list = ArrayList<T>(count)
        while (moveToNext()) list.add(transform(this))
        list
    }

    companion object {
        private const val HOME = "home"
        private const val MAX_RELATED = 60

        @Volatile
        private var instance: HomeStore? = null

        fun get(context: Context): HomeStore = instance ?: synchronized(this) {
            instance ?: HomeStore(context.applicationContext).also { instance = it }
        }
    }
}
