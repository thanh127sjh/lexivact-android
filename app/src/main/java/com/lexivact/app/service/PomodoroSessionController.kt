package com.lexivact.app.service

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.ceil

enum class PomodoroPreset(
    val id: String,
    val label: String,
    val focusMinutes: Int,
    val shortBreakMinutes: Int,
    val longBreakMinutes: Int
) {
    CLASSIC_25_5("classic_25_5", "25/5 Chuẩn", 25, 5, 15),
    DEEP_50_10("deep_50_10", "50/10 Luyện đề", 50, 10, 20)
}

enum class PomodoroMode {
    FOCUS,
    SHORT_BREAK,
    LONG_BREAK
}

enum class PomodoroStatus {
    IDLE,
    RUNNING,
    PAUSED
}

data class PomodoroUiState(
    val preset: PomodoroPreset = PomodoroPreset.CLASSIC_25_5,
    val mode: PomodoroMode = PomodoroMode.FOCUS,
    val status: PomodoroStatus = PomodoroStatus.IDLE,
    val remainingSeconds: Int = PomodoroPreset.CLASSIC_25_5.focusMinutes * 60,
    val totalModeSeconds: Int = PomodoroPreset.CLASSIC_25_5.focusMinutes * 60,
    val elapsedFocusSeconds: Int = 0,
    val completedFocusCycles: Int = 0,
    val lastAwardedMinutes: Int = 0
)

/**
 * Wall-clock anchored Pomodoro state controller (safe across screen rotations and lock screens).
 * Returns exact focus minutes exactly once when a focus block completes or is finished early.
 */
class PomodoroSessionController(
    private val clockElapsedMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val _state = MutableStateFlow(PomodoroUiState())
    val state: StateFlow<PomodoroUiState> = _state.asStateFlow()

    private var endAtElapsedMs: Long? = null
    private var focusStartedAtMs: Long? = null
    private var accumulatedFocusMs: Long = 0L

    fun isFocusActive(): Boolean {
        val current = _state.value
        return current.mode == PomodoroMode.FOCUS && current.status == PomodoroStatus.RUNNING
    }

    fun selectPreset(preset: PomodoroPreset) {
        val current = _state.value
        if (current.status == PomodoroStatus.RUNNING) return
        endAtElapsedMs = null
        focusStartedAtMs = null
        accumulatedFocusMs = 0L
        val totalSeconds = preset.focusMinutes * 60
        _state.value = current.copy(
            preset = preset,
            mode = PomodoroMode.FOCUS,
            status = PomodoroStatus.IDLE,
            remainingSeconds = totalSeconds,
            totalModeSeconds = totalSeconds,
            elapsedFocusSeconds = 0
        )
    }

    fun startOrResume() {
        val current = _state.value
        if (current.status == PomodoroStatus.RUNNING) return
        val now = clockElapsedMs()
        val remaining = current.remainingSeconds.coerceAtLeast(1)
        endAtElapsedMs = now + remaining * 1000L
        if (current.mode == PomodoroMode.FOCUS) {
            focusStartedAtMs = now
        }
        _state.value = current.copy(
            status = PomodoroStatus.RUNNING,
            remainingSeconds = remaining
        )
    }

    fun pause() {
        val current = _state.value
        if (current.status != PomodoroStatus.RUNNING) return
        val now = clockElapsedMs()
        val remaining = computeRemainingSeconds(now)
        val totalFocusMs = currentFocusElapsedMs(now)
        if (current.mode == PomodoroMode.FOCUS) {
            accumulatedFocusMs = totalFocusMs
            focusStartedAtMs = null
        }
        endAtElapsedMs = null
        _state.value = current.copy(
            status = PomodoroStatus.PAUSED,
            remainingSeconds = remaining,
            elapsedFocusSeconds = (totalFocusMs / 1000L).toInt().coerceAtLeast(0)
        )
    }

    fun reset() {
        val current = _state.value
        endAtElapsedMs = null
        focusStartedAtMs = null
        accumulatedFocusMs = 0L
        val totalSeconds = durationSecondsFor(current.preset, current.mode)
        _state.value = current.copy(
            status = PomodoroStatus.IDLE,
            remainingSeconds = totalSeconds,
            totalModeSeconds = totalSeconds,
            elapsedFocusSeconds = if (current.mode == PomodoroMode.FOCUS) 0 else current.elapsedFocusSeconds
        )
    }

    fun skipBreak() {
        val current = _state.value
        if (current.mode == PomodoroMode.FOCUS) return
        endAtElapsedMs = null
        focusStartedAtMs = null
        accumulatedFocusMs = 0L
        val focusTotal = current.preset.focusMinutes * 60
        _state.value = current.copy(
            mode = PomodoroMode.FOCUS,
            status = PomodoroStatus.IDLE,
            remainingSeconds = focusTotal,
            totalModeSeconds = focusTotal,
            elapsedFocusSeconds = 0
        )
    }

    /**
     * Refreshes countdown from the monotonic clock.
     * Returns awarded focus minutes (non-zero exactly once) when a FOCUS cycle hits 00:00.
     */
    fun tick(): Int {
        val current = _state.value
        if (current.status != PomodoroStatus.RUNNING) return 0
        val now = clockElapsedMs()
        val remaining = computeRemainingSeconds(now)

        if (remaining > 0) {
            val focusSec = if (current.mode == PomodoroMode.FOCUS) {
                (currentFocusElapsedMs(now) / 1000L).toInt().coerceAtLeast(0)
            } else {
                current.elapsedFocusSeconds
            }
            if (remaining != current.remainingSeconds || focusSec != current.elapsedFocusSeconds) {
                _state.value = current.copy(
                    remainingSeconds = remaining,
                    elapsedFocusSeconds = focusSec
                )
            }
            return 0
        }

        endAtElapsedMs = null
        focusStartedAtMs = null
        accumulatedFocusMs = 0L

        return if (current.mode == PomodoroMode.FOCUS) {
            val nextCycles = current.completedFocusCycles + 1
            val nextMode = if (nextCycles % 4 == 0) {
                PomodoroMode.LONG_BREAK
            } else {
                PomodoroMode.SHORT_BREAK
            }
            val nextTotal = durationSecondsFor(current.preset, nextMode)
            val earned = current.preset.focusMinutes
            _state.value = current.copy(
                mode = nextMode,
                status = PomodoroStatus.PAUSED,
                remainingSeconds = nextTotal,
                totalModeSeconds = nextTotal,
                elapsedFocusSeconds = 0,
                completedFocusCycles = nextCycles,
                lastAwardedMinutes = earned
            )
            earned
        } else {
            val focusTotal = current.preset.focusMinutes * 60
            _state.value = current.copy(
                mode = PomodoroMode.FOCUS,
                status = PomodoroStatus.PAUSED,
                remainingSeconds = focusTotal,
                totalModeSeconds = focusTotal,
                elapsedFocusSeconds = 0
            )
            0
        }
    }

    /**
     * Ends the current focus session early, resets to IDLE FOCUS, and returns whole minutes studied.
     */
    fun finishFocusEarlyAndCollectMinutes(): Int {
        val current = _state.value
        val now = clockElapsedMs()
        val wholeMinutes = if (current.mode == PomodoroMode.FOCUS) {
            (currentFocusElapsedMs(now) / 60_000L).toInt().coerceIn(0, current.preset.focusMinutes)
        } else {
            0
        }
        endAtElapsedMs = null
        focusStartedAtMs = null
        accumulatedFocusMs = 0L
        val focusTotal = current.preset.focusMinutes * 60
        _state.value = current.copy(
            mode = PomodoroMode.FOCUS,
            status = PomodoroStatus.IDLE,
            remainingSeconds = focusTotal,
            totalModeSeconds = focusTotal,
            elapsedFocusSeconds = 0,
            lastAwardedMinutes = if (wholeMinutes > 0) wholeMinutes else current.lastAwardedMinutes
        )
        return wholeMinutes
    }

    private fun computeRemainingSeconds(nowMs: Long): Int {
        val target = endAtElapsedMs ?: return _state.value.remainingSeconds
        val diffMs = target - nowMs
        if (diffMs <= 0L) return 0
        return ceil(diffMs / 1000.0).toInt().coerceAtLeast(0)
    }

    private fun currentFocusElapsedMs(nowMs: Long): Long {
        val runningDelta = focusStartedAtMs?.let { (nowMs - it).coerceAtLeast(0L) } ?: 0L
        return accumulatedFocusMs + runningDelta
    }

    private fun durationSecondsFor(preset: PomodoroPreset, mode: PomodoroMode): Int = when (mode) {
        PomodoroMode.FOCUS -> preset.focusMinutes * 60
        PomodoroMode.SHORT_BREAK -> preset.shortBreakMinutes * 60
        PomodoroMode.LONG_BREAK -> preset.longBreakMinutes * 60
    }
}

/**
 * Lightweight per-screen study-minute tracker that caps idle spikes and suppresses
 * automatic minute accrual whenever Pomodoro focus mode is actively counting.
 */
class StudyTimeTracker(
    private val clockElapsedMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val maxDeltaMinutes: Int = 60
) {
    private var watermarkMs: Long = clockElapsedMs()

    fun reset() {
        watermarkMs = clockElapsedMs()
    }

    fun flushDeltaMinutes(isPomodoroFocusActive: Boolean): Int {
        val now = clockElapsedMs()
        if (isPomodoroFocusActive) {
            watermarkMs = now
            return 0
        }
        val elapsedMs = (now - watermarkMs).coerceAtLeast(0L)
        val wholeMinutes = (elapsedMs / 60_000L).toInt()
        if (wholeMinutes <= 0) {
            return 0
        }
        watermarkMs = now - (elapsedMs % 60_000L)
        return wholeMinutes.coerceAtMost(maxDeltaMinutes)
    }
}
