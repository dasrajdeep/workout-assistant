package com.fiber.myworkout.data

import com.fiber.myworkout.ble.TrainingSession
import com.google.gson.annotations.SerializedName

data class DriveBackupPayload(
    @SerializedName("version") val version: Int = 1,
    @SerializedName("exportedAt") val exportedAt: Long = System.currentTimeMillis(),
    @SerializedName("workoutPlan") val workoutPlan: WorkoutPlan,
    @SerializedName("equipmentConfig") val equipmentConfig: EquipmentConfig,
    @SerializedName("daysPerWeek") val daysPerWeek: Int,
    @SerializedName("resetDayOfWeek") val resetDayOfWeek: String,
    @SerializedName("trainingSessions") val trainingSessions: List<TrainingSession> = emptyList()
)

data class DriveFileListResponse(
    @SerializedName("files") val files: List<DriveFileItem> = emptyList()
)

data class DriveFileItem(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("modifiedTime") val modifiedTime: String?
)
