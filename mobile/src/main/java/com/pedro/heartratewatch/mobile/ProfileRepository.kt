package com.pedro.heartratewatch.mobile

import android.content.Context
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.profileDataStore by preferencesDataStore(name = "profile")

/** The [Profile] strength ranks are judged against. Bodyweight is stored in lb, like all weights. */
class ProfileRepository(private val context: Context) {

    private val sexKey = stringPreferencesKey("sex")
    private val bodyweightKey = doublePreferencesKey("bodyweight_lb")

    val profileFlow: Flow<Profile> = context.profileDataStore.data.map { prefs ->
        Profile(
            sex = prefs[sexKey]?.let { runCatching { Sex.valueOf(it) }.getOrNull() },
            bodyweightLb = prefs[bodyweightKey],
            compareTo = prefs.asMap().entries
                .filter { it.key.name.startsWith(COMPARE) }
                .associate { it.key.name.removePrefix(COMPARE) to it.value.toString() }
        )
    }

    suspend fun setSex(sex: Sex) {
        context.profileDataStore.edit { it[sexKey] = sex.name }
    }

    suspend fun setBodyweight(lb: Double?) {
        context.profileDataStore.edit { if (lb == null) it.remove(bodyweightKey) else it[bodyweightKey] = lb }
    }

    /** Which standard to rank an exercise by; null goes back to its own (if it has one). */
    suspend fun setComparison(exerciseId: String, standardId: String?) {
        val key = stringPreferencesKey(COMPARE + exerciseId)
        context.profileDataStore.edit { if (standardId == null) it.remove(key) else it[key] = standardId }
    }

    private companion object {
        const val COMPARE = "compare_"
    }
}
