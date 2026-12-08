package com.helilxa.music

import android.os.CountDownTimer

/** Sleep timer: fixed minutes, or stop at the end of the current track. Main thread only. */
class SleepTimer(
    private val onChanged: (mode: Mode, remainingMs: Long) -> Unit,
    private val onFinished: () -> Unit
) {

    enum class Mode { OFF, COUNTDOWN, END_OF_TRACK }

    private var timer: CountDownTimer? = null

    var mode: Mode = Mode.OFF
        private set

    fun startMinutes(minutes: Int) {
        stopTimer()
        if (minutes <= 0) {
            cancel()
            return
        }
        val totalMs = minutes * 60_000L
        mode = Mode.COUNTDOWN
        onChanged(mode, totalMs)
        timer = object : CountDownTimer(totalMs, 1_000L) {
            override fun onTick(millisUntilFinished: Long) {
                onChanged(Mode.COUNTDOWN, millisUntilFinished)
            }

            override fun onFinish() {
                mode = Mode.OFF
                onChanged(Mode.OFF, 0L)
                onFinished()
            }
        }.start()
    }

    fun startEndOfTrack() {
        stopTimer()
        mode = Mode.END_OF_TRACK
        onChanged(mode, 0L)
    }

    /** Called when a track ends: returns true if the timer was waiting for that moment. */
    fun consumeEndOfTrack(): Boolean {
        if (mode != Mode.END_OF_TRACK) return false
        cancel()
        return true
    }

    fun cancel() {
        stopTimer()
        mode = Mode.OFF
        onChanged(Mode.OFF, 0L)
    }

    private fun stopTimer() {
        timer?.cancel()
        timer = null
    }
}
