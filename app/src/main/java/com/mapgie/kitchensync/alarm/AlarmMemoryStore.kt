package com.mapgie.kitchensync.alarm

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.alarmDataStore by preferencesDataStore(name = "kitchensync_alarms")

/** Keeps [AlarmMemory] on this phone. It is never shared: each phone rings for itself. */
class AlarmMemoryStore(private val context: Context) {
    private val key = stringPreferencesKey("memory")

    suspend fun read(): AlarmMemory = AlarmMemory.decode(context.alarmDataStore.data.first()[key])

    suspend fun write(memory: AlarmMemory) {
        context.alarmDataStore.edit { it[key] = memory.encode() }
    }
}
