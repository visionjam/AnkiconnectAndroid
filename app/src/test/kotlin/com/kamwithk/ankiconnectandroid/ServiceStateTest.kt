package com.kamwithk.ankiconnectandroid

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The main screen shows the start button, stop button or a progress indicator based on this state,
 * so its transitions are worth pinning down.
 */
class ServiceStateTest {
    @After
    fun resetState() {
        ServiceState.set(ServiceState.State.STOPPED)
    }

    @Test
    fun reportsTheCurrentStateImmediately() {
        ServiceState.set(ServiceState.State.RUNNING)

        assertEquals(ServiceState.State.RUNNING, ServiceState.state.value)
    }

    @Test
    fun tracksEachTransition() {
        ServiceState.set(ServiceState.State.STOPPED)
        ServiceState.set(ServiceState.State.STARTING)
        assertEquals(ServiceState.State.STARTING, ServiceState.state.value)

        ServiceState.set(ServiceState.State.RUNNING)
        assertEquals(ServiceState.State.RUNNING, ServiceState.state.value)

        ServiceState.set(ServiceState.State.STOPPING)
        assertEquals(ServiceState.State.STOPPING, ServiceState.state.value)

        ServiceState.set(ServiceState.State.STOPPED)
        assertEquals(ServiceState.State.STOPPED, ServiceState.state.value)
    }

    @Test
    fun ignoresAnUnchangedState() {
        ServiceState.set(ServiceState.State.RUNNING)
        ServiceState.set(ServiceState.State.RUNNING)

        assertEquals(ServiceState.State.RUNNING, ServiceState.state.value)
    }

    @Test
    fun getReturnsTheSameValueAsTheFlow() {
        ServiceState.set(ServiceState.State.STARTING)

        assertEquals(ServiceState.state.value, ServiceState.get())
    }
}
