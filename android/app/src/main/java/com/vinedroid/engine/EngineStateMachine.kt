package com.vinedroid.engine

import com.vinedroid.domain.model.VmRuntimeState

class EngineStateMachine(initialState: VmRuntimeState = VmRuntimeState.STOPPED) {

    var currentState: VmRuntimeState = initialState
        private set

    fun canTransition(from: VmRuntimeState, to: VmRuntimeState): Boolean {
        if (from == to) return true
        return when (from) {
            VmRuntimeState.STOPPED ->
                to == VmRuntimeState.PREPARING ||
                    to == VmRuntimeState.ENGINE_NOT_AVAILABLE ||
                    to == VmRuntimeState.ERROR

            VmRuntimeState.ENGINE_NOT_AVAILABLE ->
                to == VmRuntimeState.STOPPED ||
                    to == VmRuntimeState.PREPARING

            VmRuntimeState.PREPARING ->
                to == VmRuntimeState.BOOTING ||
                    to == VmRuntimeState.ENGINE_NOT_AVAILABLE ||
                    to == VmRuntimeState.ERROR ||
                    to == VmRuntimeState.STOPPED

            VmRuntimeState.BOOTING ->
                to == VmRuntimeState.RUNNING ||
                    to == VmRuntimeState.STOPPING ||
                    to == VmRuntimeState.ERROR ||
                    to == VmRuntimeState.STOPPED

            VmRuntimeState.RUNNING ->
                to == VmRuntimeState.STOPPING ||
                    to == VmRuntimeState.ERROR

            VmRuntimeState.STOPPING ->
                to == VmRuntimeState.STOPPED ||
                    to == VmRuntimeState.ERROR

            VmRuntimeState.ERROR ->
                to == VmRuntimeState.STOPPED ||
                    to == VmRuntimeState.PREPARING ||
                    to == VmRuntimeState.ENGINE_NOT_AVAILABLE
        }
    }

    fun transitionTo(target: VmRuntimeState): Boolean {
        if (!canTransition(currentState, target)) {
            return false
        }
        currentState = target
        return true
    }

    fun requireTransition(target: VmRuntimeState) {
        check(transitionTo(target)) {
            "Illegal VM state transition: $currentState -> $target"
        }
    }
}
