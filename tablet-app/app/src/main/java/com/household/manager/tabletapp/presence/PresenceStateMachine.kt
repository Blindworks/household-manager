package com.household.manager.tabletapp.presence

/**
 * Hybrid-Logik der Anwesenheitserkennung, bewusst ohne Android-Abhängigkeiten:
 * Bewegung weckt das Display, ein erkanntes Gesicht hält es wach. Ohne beides
 * schaltet [tick] das Display nach Ablauf des Timeouts ab.
 *
 * Switching off darkens the room for the camera, which looks like motion. Motion is therefore
 * ignored for [settleMs] after switching off; a touch ([onTouch]) always wakes the display.
 *
 * Zeit wird als monotone Millisekunden übergeben (z. B. SystemClock.elapsedRealtime()).
 */
class PresenceStateMachine(
    private val timeoutMs: Long,
    startMs: Long,
    private val settleMs: Long = DEFAULT_SETTLE_MS
) {

    enum class DisplayState { ON, OFF }

    var displayState: DisplayState = DisplayState.ON
        private set

    private var lastPresenceMs: Long = startMs
    private var switchedOffMs: Long = startMs

    fun onMotion(nowMs: Long): DisplayState {
        val settling = displayState == DisplayState.OFF && nowMs - switchedOffMs < settleMs
        return if (settling) displayState else wake(nowMs)
    }

    fun onTouch(nowMs: Long): DisplayState = wake(nowMs)

    private fun wake(nowMs: Long): DisplayState {
        lastPresenceMs = nowMs
        displayState = DisplayState.ON
        return displayState
    }

    fun onFace(nowMs: Long): DisplayState {
        if (displayState == DisplayState.ON) {
            lastPresenceMs = nowMs
        }
        return displayState
    }

    fun tick(nowMs: Long): DisplayState {
        if (displayState == DisplayState.ON && nowMs - lastPresenceMs >= timeoutMs) {
            displayState = DisplayState.OFF
            switchedOffMs = nowMs
        }
        return displayState
    }

    companion object {
        /** Time for the camera's auto exposure to adapt to the dark display. */
        const val DEFAULT_SETTLE_MS = 3_000L
    }
}
