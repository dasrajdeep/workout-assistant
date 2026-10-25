package com.fiber.myworkout.data

import com.fiber.myworkout.ble.TrainingSession
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class SyncPayload(
    @SerializedName("userId") val userId: String = "default_user",
    @SerializedName("workoutPlan") val workoutPlan: WorkoutPlan?,
    @SerializedName("equipmentConfig") val equipmentConfig: EquipmentConfig?,
    @SerializedName("daysPerWeek") val daysPerWeek: Int,
    @SerializedName("resetDayOfWeek") val resetDayOfWeek: String,
    @SerializedName("trainingSessions") val trainingSessions: List<TrainingSession> = emptyList(),
    @SerializedName("lastSyncTimestamp") val lastSyncTimestamp: Long = 0L
)

data class SyncResponse(
    @SerializedName("status") val status: String,
    @SerializedName("serverTimestamp") val serverTimestamp: Long,
    @SerializedName("workoutPlan") val workoutPlan: WorkoutPlan?,
    @SerializedName("equipmentConfig") val equipmentConfig: EquipmentConfig?,
    @SerializedName("daysPerWeek") val daysPerWeek: Int?,
    @SerializedName("resetDayOfWeek") val resetDayOfWeek: String?,
    @SerializedName("totalSyncedSessions") val totalSyncedSessions: Int = 0,
    @SerializedName("allSessions") val allSessions: List<TrainingSession>? = null
)

class RemoteSyncClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val gson: Gson = Gson()
) {
    suspend fun sync(
        serverBaseUrl: String,
        payload: SyncPayload,
        idToken: String
    ): Result<SyncResponse> = withContext(Dispatchers.IO) {
        var cleanUrl = serverBaseUrl.trim().removeSuffix("/")
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            cleanUrl = "http://$cleanUrl"
        }
        val endpoint = "$cleanUrl/api/sync"

        val jsonPayload = gson.toJson(payload)
        val body = jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Content-Type", "application/json")
            .addHeader("Authorization", "Bearer $idToken")
            .post(body)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val responseString = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Sync failed: HTTP ${response.code} ${response.message}: $responseString")
                    )
                }

                val syncResponse = gson.fromJson(responseString, SyncResponse::class.java)
                if (syncResponse != null) {
                    Result.success(syncResponse)
                } else {
                    Result.failure(IOException("Received empty response from sync service."))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
