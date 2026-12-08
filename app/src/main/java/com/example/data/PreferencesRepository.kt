package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AppLanguage
import com.example.domain.PostureMode
import com.example.domain.ShutterTriggerMode
import com.example.domain.UnitSystem
import com.example.domain.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vektorDataStore by preferencesDataStore(name = "vektor_3d_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val USER_HEIGHT_CM = intPreferencesKey("user_height_cm")
        val POSTURE_MODE = stringPreferencesKey("posture_mode")
        val CUSTOM_LENS_HEIGHT_M = doublePreferencesKey("custom_lens_height_m")
        val PITCH_ZERO_OFFSET_DEG = doublePreferencesKey("pitch_zero_offset_deg")
        val IS_ZERO_CALIBRATED = booleanPreferencesKey("is_zero_calibrated")
        val IS_HEIGHT_CALIBRATED = booleanPreferencesKey("is_height_calibrated")
        val SHUTTER_TRIGGER_MODE = stringPreferencesKey("shutter_trigger_mode")
        val UNIT_SYSTEM = stringPreferencesKey("unit_system")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val HAS_SEEN_POSTURE_GUIDE = booleanPreferencesKey("has_seen_posture_guide")
    }

    val preferences: Flow<UserPreferences> = context.vektorDataStore.data.map { prefs ->
        UserPreferences(
            userHeightCm = prefs[Keys.USER_HEIGHT_CM] ?: 170,
            postureMode = prefs[Keys.POSTURE_MODE]
                ?.let { runCatching { PostureMode.valueOf(it) }.getOrNull() }
                ?: PostureMode.STANDING_CHEST,
            customLensHeightMeters = prefs[Keys.CUSTOM_LENS_HEIGHT_M] ?: 1.50,
            pitchZeroOffsetDeg = prefs[Keys.PITCH_ZERO_OFFSET_DEG] ?: 0.0,
            isZeroCalibrated = prefs[Keys.IS_ZERO_CALIBRATED] ?: false,
            isHeightCalibrated = prefs[Keys.IS_HEIGHT_CALIBRATED] ?: false,
            shutterTriggerMode = prefs[Keys.SHUTTER_TRIGGER_MODE]
                ?.let { runCatching { ShutterTriggerMode.valueOf(it) }.getOrNull() }
                ?: ShutterTriggerMode.AUTO_STABLE,
            unitSystem = prefs[Keys.UNIT_SYSTEM]
                ?.let { runCatching { UnitSystem.valueOf(it) }.getOrNull() }
                ?: UnitSystem.METRIC,
            appLanguage = prefs[Keys.APP_LANGUAGE]
                ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.ZH_TW,
            hasSeenPostureGuide = prefs[Keys.HAS_SEEN_POSTURE_GUIDE] ?: false
        )
    }

    suspend fun updateUserHeightCm(heightCm: Int) {
        context.vektorDataStore.edit { it[Keys.USER_HEIGHT_CM] = heightCm.coerceIn(90, 230) }
    }

    suspend fun updatePostureMode(mode: PostureMode) {
        context.vektorDataStore.edit { it[Keys.POSTURE_MODE] = mode.name }
    }

    suspend fun updateCustomLensHeight(meters: Double, calibrated: Boolean = false) {
        context.vektorDataStore.edit {
            it[Keys.CUSTOM_LENS_HEIGHT_M] = meters.coerceIn(0.15, 5.0)
            if (calibrated) {
                it[Keys.POSTURE_MODE] = PostureMode.CUSTOM_TRIPOD.name
                it[Keys.IS_HEIGHT_CALIBRATED] = true
            }
        }
    }

    suspend fun updatePitchZeroOffset(offsetDeg: Double, calibrated: Boolean = true) {
        context.vektorDataStore.edit {
            it[Keys.PITCH_ZERO_OFFSET_DEG] = offsetDeg.coerceIn(-15.0, 15.0)
            it[Keys.IS_ZERO_CALIBRATED] = calibrated
        }
    }

    suspend fun resetCalibration() {
        context.vektorDataStore.edit {
            it[Keys.PITCH_ZERO_OFFSET_DEG] = 0.0
            it[Keys.IS_ZERO_CALIBRATED] = false
            it[Keys.IS_HEIGHT_CALIBRATED] = false
        }
    }

    suspend fun updateShutterTriggerMode(mode: ShutterTriggerMode) {
        context.vektorDataStore.edit { it[Keys.SHUTTER_TRIGGER_MODE] = mode.name }
    }

    suspend fun updateUnitSystem(unit: UnitSystem) {
        context.vektorDataStore.edit { it[Keys.UNIT_SYSTEM] = unit.name }
    }

    suspend fun updateAppLanguage(language: AppLanguage) {
        context.vektorDataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun markPostureGuideSeen() {
        context.vektorDataStore.edit { it[Keys.HAS_SEEN_POSTURE_GUIDE] = true }
    }
}
