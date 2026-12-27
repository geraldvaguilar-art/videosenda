/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.schedulers.Schedulers
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.NewPipeDatabase

/** Keeps the home screen while the phone is rotated or a video is being watched. */
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    data class State(
        val videos: List<Video> = emptyList(),
        val unfinished: List<Unfinished> = emptyList(),
        val filter: Filter = Filter.ALL,
        val loading: Boolean = false,
        val hasTastes: Boolean = true,
        val error: Throwable? = null,
        /** Changes each time the videos are others, to go back to the top. */
        val edition: Int = 0
    )

    private val store = HomeStore.get(application)
    private val mutableState = MutableLiveData(State(loading = true))
    private val current get() = mutableState.value!!
    private var loading = false
    private val seen = HashSet<String>()

    val state: LiveData<State> = mutableState

    /** It changes by itself after watching a video. */
    private val history = NewPipeDatabase.getInstance(application).streamHistoryDAO().getStatistics()
        .throttleLatest(2, TimeUnit.SECONDS)
        .map { HomeLoader.unfinished(it, store.hidden().keys, System.currentTimeMillis()) }
        .distinctUntilChanged()
        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread())
        .subscribe(
            { mutableState.value = current.copy(unfinished = it) },
            { Log.w("HomeViewModel", "Could not read the history", it) }
        )

    override fun onCleared() = history.dispose()

    fun setFilter(filter: Filter) {
        mutableState.value = current.copy(filter = filter, edition = current.edition + 1)
    }

    /** Shows at once what was saved, and prepares the home screen again if it is old. */
    fun refreshIfOld() {
        if (loading) return
        loading = true
        viewModelScope.launch {
            val savedAt = withContext(Dispatchers.IO) { store.homeSavedAt() }
            if (current.videos.isEmpty()) {
                val videos = withContext(Dispatchers.IO) { store.home() }
                if (videos.isNotEmpty()) mutableState.value = current.copy(videos = videos)
            }
            loading = false
            if (current.videos.isEmpty() || System.currentTimeMillis() - savedAt !in 0..MAX_AGE) {
                refresh()
            } else {
                mutableState.value = current.copy(loading = false)
            }
        }
    }

    fun refresh() {
        if (loading) return
        loading = true
        mutableState.value = current.copy(loading = true, error = null)
        viewModelScope.launch {
            mutableState.value = try {
                val result = withContext(Dispatchers.IO) {
                    saveSeen()
                    HomeLoader(getApplication()).load()
                }
                current.copy(
                    videos = result.videos,
                    loading = false,
                    hasTastes = result.hasTastes,
                    edition = current.edition + 1
                )
            } catch (e: Exception) {
                current.copy(loading = false, error = e)
            }
            loading = false
        }
    }

    fun errorShown() {
        mutableState.value = current.copy(error = null)
    }

    /** The video was on the screen. If it is not opened, it goes down the next time. */
    fun onSeen(video: Video) {
        seen.add(video.id)
    }

    private fun saveSeen() {
        val ids = seen.toList()
        seen.clear()
        store.addShown(ids)
    }

    /** Both return how to undo it. */
    fun hide(video: Video): () -> Unit {
        val before = current.videos
        changeVideos(before.filter { it.id != video.id }) { store.hide(video) }
        return { changeVideos(before) { store.showAgain(video) } }
    }

    fun block(video: Video): () -> Unit {
        val before = current.videos
        changeVideos(before.filter { it.channelKey != video.channelKey }) { store.block(video) }
        return { changeVideos(before) { store.unblock(video.channelKey) } }
    }

    fun hideUnfinished(video: Video): () -> Unit {
        val before = current.unfinished
        fun change(unfinished: List<Unfinished>, change: () -> Unit) {
            mutableState.value = current.copy(unfinished = unfinished)
            viewModelScope.launch(Dispatchers.IO) { change() }
        }
        change(before.filter { it.video.id != video.id }) { store.hideUnfinished(video) }
        return { change(before) { store.showAgain(video) } }
    }

    private fun changeVideos(videos: List<Video>, change: () -> Unit) {
        mutableState.value = current.copy(videos = videos)
        viewModelScope.launch(Dispatchers.IO) {
            change()
            // With the old date, or it would never be prepared again
            store.saveHome(videos, store.homeSavedAt())
        }
    }

    private companion object {
        const val MAX_AGE = 60 * 60 * 1000L
    }
}
