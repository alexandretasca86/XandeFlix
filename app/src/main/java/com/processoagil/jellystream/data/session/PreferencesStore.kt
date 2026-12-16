package com.processoagil.jellystream.data.session

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.prefsDataStore by preferencesDataStore(name = "user_preferences")

/**
 * Persistência das [UserPreferences] por perfil (mapa userId -> prefs) em DataStore.
 * Independente do [SessionStore] para manter auth e preferências desacoplados.
 */
@Singleton
class PreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mapSerializer = MapSerializer(String.serializer(), UserPreferences.serializer())

    private val KEY = stringPreferencesKey("prefs_by_user_json")

    suspend fun readAll(): Map<String, UserPreferences> {
        val raw = context.prefsDataStore.data.first()[KEY] ?: return emptyMap()
        return runCatching { json.decodeFromString(mapSerializer, raw) }.getOrDefault(emptyMap())
    }

    suspend fun read(userId: String): UserPreferences = readAll()[userId] ?: UserPreferences()

    suspend fun save(userId: String, preferences: UserPreferences) {
        val updated = readAll() + (userId to preferences)
        context.prefsDataStore.edit { it[KEY] = json.encodeToString(mapSerializer, updated) }
    }

    /** Remove as preferências de um perfil (chamado ao remover a conta). */
    suspend fun remove(userId: String) {
        val updated = readAll() - userId
        context.prefsDataStore.edit { it[KEY] = json.encodeToString(mapSerializer, updated) }
    }
}
