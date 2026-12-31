package com.example.playback

import android.os.SystemClock
import com.example.audio.AudioPlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class SleepTimerState(
    val isActive: Boolean = false,
    val remainingMs: Long = 0L,
    val totalMinutes: Int = 0,
    val targetElapsedRealtimeMs: Long = 0L,
    val expiredCount: Int = 0
)

object SleepTimerManager {
    const val MIN_MINUTES = 1
    const val MAX_MINUTES = 360
    val PRESET_MINUTES = listOf(15, 30, 45, 60)

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var tickerJob: Job? = null

    private val videoPauseCallbacks = ConcurrentHashMap<String, () -> Unit>()

    @Volatile
    internal var elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() }

    @Volatile
    internal var audioPauseAction: () -> Unit = { AudioPlayerManager.pause() }

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    fun startTimer(minutes: Int) {
        val clampedMinutes = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
        val durationMs = clampedMinutes * 60_000L
        val targetMs = elapsedRealtimeProvider() + durationMs

        _state.value = _state.value.copy(
            isActive = true,
            remainingMs = durationMs,
            totalMinutes = clampedMinutes,
            targetElapsedRealtimeMs = targetMs
        )

        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && _state.value.isActive) {
                delay(1_000L)
                val current = _state.value
                if (!current.isActive) break
                val remaining = (current.targetElapsedRealtimeMs - elapsedRealtimeProvider()).coerceAtLeast(0L)
                if (remaining <= 0L) {
                    withContext(Dispatchers.Main.immediate) {
                        checkAndTriggerIfExpired()
                    }
                    break
                } else {
                    _state.value = current.copy(remainingMs = remaining)
                }
            }
        }
    }

    fun cancelTimer() {
        tickerJob?.cancel()
        tickerJob = null
        val prevExpired = _state.value.expiredCount
        _state.value = SleepTimerState(expiredCount = prevExpired)
    }

    fun registerVideoPauseCallback(key: String = "video_player", callback: () -> Unit) {
        videoPauseCallbacks[key] = callback
    }

    fun unregisterVideoPauseCallback(key: String = "video_player") {
        videoPauseCallbacks.remove(key)
    }

    fun checkAndTriggerIfExpired(): Boolean {
        val current = _state.value
        if (!current.isActive) return false

        val now = elapsedRealtimeProvider()
        val remaining = current.targetElapsedRealtimeMs - now
        if (remaining <= 0L) {
            tickerJob?.cancel()
            tickerJob = null
            _state.value = SleepTimerState(
                isActive = false,
                remainingMs = 0L,
                totalMinutes = 0,
                targetElapsedRealtimeMs = 0L,
                expiredCount = current.expiredCount + 1
            )
            runCatching { audioPauseAction.invoke() }
            videoPauseCallbacks.values.toList().forEach { cb ->
                runCatching { cb.invoke() }
            }
            return true
        } else {
            if (current.remainingMs != remaining) {
                _state.value = current.copy(remainingMs = remaining)
            }
            return false
        }
    }

    fun formatRemainingTime(remainingMs: Long): String {
        val totalSeconds = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L).toInt()
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    internal fun resetForTesting() {
        tickerJob?.cancel()
        tickerJob = null
        videoPauseCallbacks.clear()
        elapsedRealtimeProvider = { SystemClock.elapsedRealtime() }
        audioPauseAction = { AudioPlayerManager.pause() }
        _state.value = SleepTimerState()
    }
}
