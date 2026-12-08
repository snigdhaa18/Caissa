package com.chessvision.ai.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chessvision.ai.data.models.AnalysisDepthPreset
import com.chessvision.ai.data.models.BoardTheme
import com.chessvision.ai.data.models.CameraOrientation
import com.chessvision.ai.data.models.ExplanationLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "chessvision_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val EXPLANATION_LEVEL = stringPreferencesKey("explanation_level")
        val ANALYSIS_DEPTH = stringPreferencesKey("analysis_depth")
        val CANDIDATE_MOVES_COUNT = intPreferencesKey("candidate_moves_count")
        val CAMERA_ORIENTATION = stringPreferencesKey("camera_orientation")
        val BOARD_THEME = stringPreferencesKey("board_theme")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val CAISSA_VOICE_ENABLED = booleanPreferencesKey("caissa_voice_enabled")
        val LANGUAGE = stringPreferencesKey("language")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val LOCAL_ONLY_PRIVACY = booleanPreferencesKey("local_only_privacy")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { prefs ->
            UserPreferences(
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                explanationLevel = prefs[Keys.EXPLANATION_LEVEL]
                    ?.let { runCatching { ExplanationLevel.valueOf(it) }.getOrNull() }
                    ?: ExplanationLevel.INTERMEDIATE,
                analysisDepth = prefs[Keys.ANALYSIS_DEPTH]
                    ?.let { runCatching { AnalysisDepthPreset.valueOf(it) }.getOrNull() }
                    ?: AnalysisDepthPreset.BALANCED,
                candidateMovesCount = (prefs[Keys.CANDIDATE_MOVES_COUNT] ?: 3).coerceIn(1, 50),
                cameraOrientation = prefs[Keys.CAMERA_ORIENTATION]
                    ?.let { runCatching { CameraOrientation.valueOf(it) }.getOrNull() }
                    ?: CameraOrientation.AUTO,
                boardTheme = prefs[Keys.BOARD_THEME]
                    ?.let { runCatching { BoardTheme.valueOf(it) }.getOrNull() }
                    ?: BoardTheme.OBSIDIAN,
                soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
                caissaVoiceEnabled = prefs[Keys.CAISSA_VOICE_ENABLED] ?: true,
                language = prefs[Keys.LANGUAGE] ?: "English",
                aiBaseUrl = prefs[Keys.AI_BASE_URL] ?: "https://api.openai.com/v1",
                aiModel = prefs[Keys.AI_MODEL] ?: "gpt-4o-mini",
                aiApiKey = prefs[Keys.AI_API_KEY] ?: "",
                localOnlyPrivacyMode = prefs[Keys.LOCAL_ONLY_PRIVACY] ?: false
            )
        }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setExplanationLevel(level: ExplanationLevel) {
        context.dataStore.edit { it[Keys.EXPLANATION_LEVEL] = level.name }
    }

    suspend fun setAnalysisDepth(depth: AnalysisDepthPreset) {
        context.dataStore.edit { it[Keys.ANALYSIS_DEPTH] = depth.name }
    }

    suspend fun setCandidateMovesCount(count: Int) {
        context.dataStore.edit { it[Keys.CANDIDATE_MOVES_COUNT] = count.coerceIn(1, 50) }
    }

    suspend fun setCameraOrientation(orientation: CameraOrientation) {
        context.dataStore.edit { it[Keys.CAMERA_ORIENTATION] = orientation.name }
    }

    suspend fun setBoardTheme(theme: BoardTheme) {
        context.dataStore.edit { it[Keys.BOARD_THEME] = theme.name }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setCaissaVoiceEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CAISSA_VOICE_ENABLED] = enabled }
    }

    suspend fun setLanguage(language: String) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun updateAiConfig(baseUrl: String, model: String, apiKey: String) {
        context.dataStore.edit {
            it[Keys.AI_BASE_URL] = baseUrl.trim().trimEnd('/')
            it[Keys.AI_MODEL] = model.trim()
            it[Keys.AI_API_KEY] = apiKey.trim()
        }
    }

    suspend fun setLocalOnlyPrivacyMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LOCAL_ONLY_PRIVACY] = enabled }
    }
}
