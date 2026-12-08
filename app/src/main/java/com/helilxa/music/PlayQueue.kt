package com.helilxa.music

import kotlin.random.Random

/**
 * Pure Kotlin play queue (no Android types).
 *
 * `base` is the canonical order (what you get when shuffle is off), `active` is the order that is
 * actually played (a permutation of base while shuffle is on). Tracks are unique by id.
 */
class PlayQueue {

    private var base: MutableList<Track> = mutableListOf()
    private var active: MutableList<Track> = mutableListOf()

    var currentIndex: Int = -1
        private set

    var shuffleEnabled: Boolean = false
        private set

    var repeatMode: RepeatMode = RepeatMode.OFF
        private set

    val tracks: List<Track> get() = active.toList()
    val baseIds: List<Long> get() = base.map { it.id }
    val currentTrack: Track? get() = active.getOrNull(currentIndex)
    val size: Int get() = active.size

    fun configure(shuffle: Boolean, repeat: RepeatMode) {
        shuffleEnabled = shuffle
        repeatMode = repeat
    }

    fun replaceQueue(newTracks: List<Track>, startTrackId: Long?): Track? {
        val unique = LinkedHashMap<Long, Track>()
        for (t in newTracks) unique[t.id] = t
        base = unique.values.toMutableList()

        if (base.isEmpty()) {
            active = mutableListOf()
            currentIndex = -1
            return null
        }

        val anchor = base.firstOrNull { it.id == startTrackId } ?: base.first()
        active = if (shuffleEnabled) anchoredShuffle(base, anchor) else base.toMutableList()
        currentIndex = active.indexOfFirst { it.id == anchor.id }.coerceAtLeast(0)
        return currentTrack
    }

    fun playNext(track: Track) {
        val cur = currentTrack
        if (cur == null) {
            replaceQueue(listOf(track), track.id)
            return
        }
        if (cur.id == track.id) return

        val existing = active.indexOfFirst { it.id == track.id }
        if (existing >= 0) {
            active.removeAt(existing)
            if (existing < currentIndex) currentIndex--
        }
        base.removeAll { it.id == track.id }

        active.add(currentIndex + 1, track)
        val baseCur = base.indexOfFirst { it.id == cur.id }
        base.add((baseCur + 1).coerceIn(0, base.size), track)
    }

    fun addToQueue(track: Track) {
        if (currentTrack == null) {
            replaceQueue(listOf(track), track.id)
            return
        }
        if (active.any { it.id == track.id }) return
        active.add(track)
        base.add(track)
    }

    fun jumpToIndex(index: Int): Track? {
        if (index !in active.indices) return null
        currentIndex = index
        return currentTrack
    }

    fun moveItem(fromIndex: Int, toIndex: Int): Boolean {
        if (fromIndex !in active.indices || toIndex !in active.indices || fromIndex == toIndex) {
            return false
        }
        val cur = currentTrack
        val moving = active.removeAt(fromIndex)
        active.add(toIndex, moving)
        currentIndex = if (cur == null) -1 else active.indexOfFirst { it.id == cur.id }
        // Without shuffle the reorder is the new canonical order; with shuffle it only affects this run.
        if (!shuffleEnabled) base = active.toMutableList()
        return true
    }

    /** Removes the entry; reports whether the playing track was removed and what is current now. */
    fun removeAt(index: Int): RemoveOutcome {
        if (index !in active.indices) return RemoveOutcome(false, currentTrack)
        val removed = active.removeAt(index)
        base.removeAll { it.id == removed.id }

        if (active.isEmpty()) {
            currentIndex = -1
            return RemoveOutcome(true, null)
        }
        return if (index == currentIndex) {
            currentIndex = index.coerceAtMost(active.lastIndex)
            RemoveOutcome(true, currentTrack)
        } else {
            if (index < currentIndex) currentIndex--
            RemoveOutcome(false, currentTrack)
        }
    }

    fun toggleShuffle(): Boolean {
        shuffleEnabled = !shuffleEnabled
        val anchor = currentTrack
        if (base.isEmpty()) return shuffleEnabled

        active = if (shuffleEnabled) anchoredShuffle(base, anchor) else base.toMutableList()
        currentIndex = if (anchor != null) {
            active.indexOfFirst { it.id == anchor.id }.coerceAtLeast(0)
        } else {
            0
        }
        return shuffleEnabled
    }

    fun cycleRepeatMode(): RepeatMode {
        repeatMode = when (repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        return repeatMode
    }

    /** The track that will follow the current one on natural completion, without changing state. */
    fun peekNext(): Track? {
        val cur = currentTrack ?: return null
        if (repeatMode == RepeatMode.ONE) return cur
        if (currentIndex + 1 <= active.lastIndex) return active[currentIndex + 1]
        if (repeatMode == RepeatMode.ALL) {
            if (active.size == 1) return cur
            // A shuffled queue is re-shuffled when it wraps, so the next track is not known yet.
            return if (shuffleEnabled) null else active[0]
        }
        return null
    }

    fun moveNext(fromAutoCompletion: Boolean): StepResult {
        val cur = currentTrack ?: return StepResult(null, stoppedAtEnd = true)

        if (fromAutoCompletion && repeatMode == RepeatMode.ONE) {
            return StepResult(cur, restartCurrent = true)
        }
        if (currentIndex + 1 <= active.lastIndex) {
            currentIndex++
            return StepResult(currentTrack)
        }
        if (repeatMode != RepeatMode.OFF) {
            if (active.size == 1) return StepResult(cur, restartCurrent = true)
            if (shuffleEnabled) {
                val reshuffled = anchoredShuffle(base, null)
                if (reshuffled.first().id == cur.id) {
                    reshuffled.add(reshuffled.removeAt(0))
                }
                active = reshuffled
            }
            currentIndex = 0
            return StepResult(currentTrack)
        }
        return StepResult(null, stoppedAtEnd = true)
    }

    fun movePrevious(positionMs: Long): StepResult {
        val cur = currentTrack ?: return StepResult(null, stoppedAtEnd = true)
        if (positionMs > 3_000L) return StepResult(cur, restartCurrent = true)

        currentIndex = when {
            currentIndex > 0 -> currentIndex - 1
            repeatMode == RepeatMode.ALL -> active.lastIndex
            else -> 0
        }
        return StepResult(currentTrack)
    }

    private fun anchoredShuffle(source: List<Track>, anchor: Track?): MutableList<Track> {
        if (source.size <= 1) return source.toMutableList()
        if (anchor == null) return source.shuffled(Random.Default).toMutableList()
        val rest = source.filterNot { it.id == anchor.id }.shuffled(Random.Default)
        val out = ArrayList<Track>(source.size)
        out.add(anchor)
        out.addAll(rest)
        return out
    }

    data class StepResult(
        val track: Track?,
        val restartCurrent: Boolean = false,
        val stoppedAtEnd: Boolean = false
    )

    data class RemoveOutcome(
        val removedCurrent: Boolean,
        val newCurrent: Track?
    )
}
