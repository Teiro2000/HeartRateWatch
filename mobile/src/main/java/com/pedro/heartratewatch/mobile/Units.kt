package com.pedro.heartratewatch.mobile

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Read-only view over SettingsRepository's paceUnit/distanceUnit fields (see TrainingSettings),
 * for screens that just display runs formatted in the current unit (RunHistoryActivity,
 * MonthlyChartActivity) without editing settings themselves. The Cardio settings edit these two
 * directly as part of their own draft (see MainActivity.CardioSettingsContent).
 */
class UnitPreferencesRepository(context: Context) {

    private val settingsRepository = SettingsRepository(context)

    val paceUnitFlow: Flow<DistanceUnit> = settingsRepository.settingsFlow.map { it.paceUnit }
    val targetDistanceUnitFlow: Flow<DistanceUnit> = settingsRepository.settingsFlow.map { it.distanceUnit }
}
