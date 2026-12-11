package com.vinedroid

import com.vinedroid.domain.model.VmRuntimeState
import com.vinedroid.engine.EngineStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineStateMachineTest {

    @Test
    fun `valid boot and shutdown lifecycle transitions succeed`() {
        val sm = EngineStateMachine(VmRuntimeState.STOPPED)

        assertTrue(sm.transitionTo(VmRuntimeState.PREPARING))
        assertTrue(sm.transitionTo(VmRuntimeState.BOOTING))
        assertTrue(sm.transitionTo(VmRuntimeState.RUNNING))
        assertTrue(sm.transitionTo(VmRuntimeState.STOPPING))
        assertTrue(sm.transitionTo(VmRuntimeState.STOPPED))
        assertEquals(VmRuntimeState.STOPPED, sm.currentState)
    }

    @Test
    fun `cannot transition directly from STOPPED to RUNNING`() {
        val sm = EngineStateMachine(VmRuntimeState.STOPPED)
        assertFalse(sm.transitionTo(VmRuntimeState.RUNNING))
        assertEquals(VmRuntimeState.STOPPED, sm.currentState)
    }

    @Test
    fun `cannot transition from ENGINE_NOT_AVAILABLE directly to RUNNING`() {
        val sm = EngineStateMachine(VmRuntimeState.ENGINE_NOT_AVAILABLE)
        assertFalse(sm.transitionTo(VmRuntimeState.RUNNING))
        assertEquals(VmRuntimeState.ENGINE_NOT_AVAILABLE, sm.currentState)
    }
}
