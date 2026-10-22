package com.fiber.myworkout.ble

import com.google.gson.annotations.SerializedName
import java.util.UUID

data class HeartRateSample(
    @SerializedName("timestamp") val timestamp: Long = System.currentTimeMillis(),
    @SerializedName("bpm") val bpm: Int
)

data class TrainingSession(
    @SerializedName("id") val id: String = UUID.randomUUID().toString(),
    @SerializedName("startTime") val startTime: Long = System.currentTimeMillis(),
    @SerializedName("endTime") val endTime: Long? = null,
    @SerializedName("samples") val samples: List<HeartRateSample> = emptyList()
) {
    val durationSeconds: Long
        get() {
            val end = endTime ?: System.currentTimeMillis()
            return ((end - startTime) / 1000).coerceAtLeast(0)
        }

    val avgBpm: Int?
        get() = if (samples.isEmpty()) null else (samples.map { it.bpm }.average()).toInt()

    val maxBpm: Int?
        get() = samples.maxOfOrNull { it.bpm }

    val minBpm: Int?
        get() = samples.minOfOrNull { it.bpm }
}
