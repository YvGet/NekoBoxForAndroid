package io.nekohasekai.sagernet.bg

import io.nekohasekai.sagernet.bg.BaseService.State
import io.nekohasekai.sagernet.bg.ServiceStateMachine.ReloadAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceStateMachineTest {

    @Test
    fun startIsOnlyAcceptedFromStopped() {
        assertTrue(ServiceStateMachine.canAcceptStart(State.Stopped))
        assertFalse(ServiceStateMachine.canAcceptStart(State.Idle))
        assertFalse(ServiceStateMachine.canAcceptStart(State.Connecting))
        assertFalse(ServiceStateMachine.canAcceptStart(State.Connected))
        assertFalse(ServiceStateMachine.canAcceptStart(State.Stopping))
    }

    @Test
    fun reloadStartsWhenStoppedAndStopsWhenRunning() {
        assertEquals(ReloadAction.Start, ServiceStateMachine.reloadAction(State.Stopped, selectorOnly = false))
        assertEquals(ReloadAction.Stop, ServiceStateMachine.reloadAction(State.Connecting, selectorOnly = false))
        assertEquals(ReloadAction.Stop, ServiceStateMachine.reloadAction(State.Connected, selectorOnly = false))
    }

    @Test
    fun reloadIsRejectedWhileStoppingOrIdle() {
        assertEquals(ReloadAction.Reject, ServiceStateMachine.reloadAction(State.Stopping, selectorOnly = false))
        assertEquals(ReloadAction.Reject, ServiceStateMachine.reloadAction(State.Idle, selectorOnly = false))
    }

    @Test
    fun selectorOnlyReloadNeverStartsOrStopsTheRunner() {
        for (state in State.entries) {
            assertEquals(
                "state=$state",
                ReloadAction.SelectProfile,
                ServiceStateMachine.reloadAction(state, selectorOnly = true),
            )
        }
    }

    @Test
    fun stateChangeNotifiesOnTransitionOrMessageOnly() {
        assertFalse(ServiceStateMachine.shouldNotify(State.Connected, State.Connected, null))
        assertTrue(ServiceStateMachine.shouldNotify(State.Connected, State.Connected, "msg"))
        assertTrue(ServiceStateMachine.shouldNotify(State.Connecting, State.Connected, null))
        assertTrue(ServiceStateMachine.shouldNotify(State.Stopping, State.Stopped, "empty"))
    }

    @Test
    fun stopIsIgnoredOnlyWhileAlreadyStopping() {
        assertFalse(ServiceStateMachine.shouldStop(State.Stopping))
        assertTrue(ServiceStateMachine.shouldStop(State.Stopped))
        assertTrue(ServiceStateMachine.shouldStop(State.Connecting))
        assertTrue(ServiceStateMachine.shouldStop(State.Connected))
        assertTrue(ServiceStateMachine.shouldStop(State.Idle))
    }
}
