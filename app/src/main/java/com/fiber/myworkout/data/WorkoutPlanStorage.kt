package com.fiber.myworkout.data

import android.content.Context
import com.google.gson.Gson

class WorkoutPlanStorage(context: Context) {
    private val prefs = context.getSharedPreferences("workout_plan_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        private const val KEY_WORKOUT_PLAN = "saved_workout_plan_json"
        private const val KEY_EQUIPMENT_CONFIG = "saved_equipment_config_json"
        private const val KEY_DAYS_PER_WEEK = "saved_days_per_week"
        private const val KEY_RESET_DAY_OF_WEEK = "saved_reset_day_of_week"
        private const val KEY_LAST_CHECKED_RESET_TIMESTAMP = "saved_last_checked_reset_timestamp"
        private const val KEY_REMOTE_SERVER_URL = "saved_remote_server_url"
        private const val KEY_TRAINING_SESSIONS_HISTORY = "saved_training_sessions_history_json"
        private const val KEY_AUTH_USER_PROFILE = "saved_auth_user_profile_json"
    }

    fun saveUserProfile(profile: com.fiber.myworkout.auth.UserProfile?) {
        if (profile == null) {
            prefs.edit().remove(KEY_AUTH_USER_PROFILE).apply()
        } else {
            val json = gson.toJson(profile)
            prefs.edit().putString(KEY_AUTH_USER_PROFILE, json).apply()
        }
    }

    fun loadUserProfile(): com.fiber.myworkout.auth.UserProfile? {
        val json = prefs.getString(KEY_AUTH_USER_PROFILE, null) ?: return null
        return try {
            gson.fromJson(json, com.fiber.myworkout.auth.UserProfile::class.java)
        } catch (_: Exception) {
            null
        }
    }

    fun saveTrainingSession(session: com.fiber.myworkout.ble.TrainingSession) {
        val currentHistory = loadTrainingSessions().toMutableList()
        // Replace if exists, or append at the top
        val index = currentHistory.indexOfFirst { it.id == session.id }
        if (index >= 0) {
            currentHistory[index] = session
        } else {
            currentHistory.add(0, session)
        }
        val json = gson.toJson(currentHistory)
        prefs.edit().putString(KEY_TRAINING_SESSIONS_HISTORY, json).apply()
    }

    fun loadTrainingSessions(): List<com.fiber.myworkout.ble.TrainingSession> {
        val json = prefs.getString(KEY_TRAINING_SESSIONS_HISTORY, null) ?: return emptyList()
        return try {
            val type = object : com.google.gson.reflect.TypeToken<List<com.fiber.myworkout.ble.TrainingSession>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveRemoteServerUrl(url: String) {
        prefs.edit().putString(KEY_REMOTE_SERVER_URL, url.trim()).apply()
    }

    fun loadRemoteServerUrl(): String {
        return prefs.getString(KEY_REMOTE_SERVER_URL, "http://10.0.2.2:8000") ?: "http://10.0.2.2:8000"
    }

    fun saveDaysPerWeek(days: Int) {
        prefs.edit().putInt(KEY_DAYS_PER_WEEK, days).apply()
    }

    fun loadDaysPerWeek(): Int {
        return prefs.getInt(KEY_DAYS_PER_WEEK, 3)
    }

    fun saveResetDayOfWeek(dayName: String) {
        prefs.edit().putString(KEY_RESET_DAY_OF_WEEK, dayName).apply()
    }

    fun loadResetDayOfWeek(): String {
        return prefs.getString(KEY_RESET_DAY_OF_WEEK, "Monday") ?: "Monday"
    }

    fun saveLastResetTimestamp(timestamp: Long) {
        prefs.edit().putLong(KEY_LAST_CHECKED_RESET_TIMESTAMP, timestamp).apply()
    }

    fun loadLastResetTimestamp(): Long {
        return prefs.getLong(KEY_LAST_CHECKED_RESET_TIMESTAMP, 0L)
    }

    fun saveWorkoutPlan(plan: WorkoutPlan) {
        val json = gson.toJson(plan)
        prefs.edit().putString(KEY_WORKOUT_PLAN, json).apply()
    }

    fun loadWorkoutPlan(): WorkoutPlan? {
        val json = prefs.getString(KEY_WORKOUT_PLAN, null) ?: return null
        return try {
            gson.fromJson(json, WorkoutPlan::class.java)
        } catch (_: Exception) {
            null
        }
    }

    fun saveEquipmentConfig(config: EquipmentConfig) {
        val json = gson.toJson(config)
        prefs.edit().putString(KEY_EQUIPMENT_CONFIG, json).apply()
    }

    fun loadEquipmentConfig(): EquipmentConfig {
        val json = prefs.getString(KEY_EQUIPMENT_CONFIG, null) ?: return EquipmentConfig()
        return try {
            gson.fromJson(json, EquipmentConfig::class.java) ?: EquipmentConfig()
        } catch (_: Exception) {
            EquipmentConfig()
        }
    }

    fun clearSavedPlan() {
        prefs.edit().remove(KEY_WORKOUT_PLAN).apply()
    }
}
