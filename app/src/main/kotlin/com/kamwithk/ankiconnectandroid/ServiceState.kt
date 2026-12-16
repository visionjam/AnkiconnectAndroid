package com.kamwithk.ankiconnectandroid

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide state of the AnkiConnect server so the UI can show the correct control.
 *
 * <p>All updates happen on the main thread (service lifecycle callbacks and the activity's button
 * handlers), so collectors see transitions in order.
 */
object ServiceState {
    enum class State {
        STOPPED,
        STARTING,
        RUNNING,
        STOPPING,
    }

    private val mutableState = MutableStateFlow(State.STOPPED)

    /** Observable state for the Compose UI. */
    val state: StateFlow<State> = mutableState.asStateFlow()

    fun get(): State = mutableState.value

    fun set(newState: State) {
        if (newState == mutableState.value) {
            return
        }
        mutableState.value = newState
    }
}
