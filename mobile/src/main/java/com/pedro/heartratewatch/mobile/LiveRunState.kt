package com.pedro.heartratewatch.mobile

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide holder for the live session shown on the Cardio menu, written by
 * [PhoneTrackingService] while it tracks. Ephemeral/in-memory only: there's nothing to restore
 * across an app restart, since a session ends with the process that was tracking it.
 */
object LiveRunState {

    data class Snapshot(
        val isActive: Boolean = false,
        val activityType: ActivityType = ActivityType.RUN,
        val distanceMeters: Float = 0f,
        val currentPaceSecPerKm: Int? = null
    )

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    fun set(snapshot: Snapshot) {
        _state.value = snapshot
    }

    fun clear() {
        _state.value = Snapshot()
    }
}
