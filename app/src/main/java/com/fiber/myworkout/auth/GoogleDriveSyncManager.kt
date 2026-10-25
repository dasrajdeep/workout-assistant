package com.fiber.myworkout.auth

import android.accounts.Account
import android.content.Context
import android.content.Intent
import com.fiber.myworkout.data.DriveBackupPayload
import com.fiber.myworkout.data.DriveFileListResponse
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class DriveConsentRequiredException(val consentIntent: Intent) : Exception("Google Drive authorization consent required.")

class GoogleDriveSyncManager(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build(),
    private val gson: Gson = Gson()
) {
    companion object {
        private const val BACKUP_FILE_NAME = "myworkout_backup.json"
        private const val DRIVE_APPDATA_SCOPE = "oauth2:https://www.googleapis.com/auth/drive.appdata"
    }

    private suspend fun getDriveAccessToken(accountEmail: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val account = Account(accountEmail, "com.google")
            val token = GoogleAuthUtil.getToken(context, account, DRIVE_APPDATA_SCOPE)
            Result.success(token)
        } catch (e: UserRecoverableAuthException) {
            val intent = e.intent
            if (intent != null) {
                Result.failure(DriveConsentRequiredException(intent))
            } else {
                Result.failure(e)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun backupToGoogleDrive(
        accountEmail: String,
        payload: DriveBackupPayload
    ): Result<Long> = withContext(Dispatchers.IO) {
        val tokenResult = getDriveAccessToken(accountEmail)
        val token = tokenResult.getOrElse { return@withContext Result.failure(it) }

        try {
            // 1. Check if backup file already exists in appDataFolder
            val existingFileId = findExistingBackupFileId(token)

            val backupJson = gson.toJson(payload)
            val jsonMedia = "application/json; charset=utf-8".toMediaType()

            val uploadUrl: String
            val request: Request

            if (existingFileId != null) {
                // Update existing backup file via PATCH
                uploadUrl = "https://www.googleapis.com/upload/drive/v3/files/$existingFileId?uploadType=media"
                request = Request.Builder()
                    .url(uploadUrl)
                    .addHeader("Authorization", "Bearer $token")
                    .patch(backupJson.toRequestBody(jsonMedia))
                    .build()
            } else {
                // Upload new backup file into appDataFolder via multipart POST
                uploadUrl = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart"
                val metadataJson = """{"name":"$BACKUP_FILE_NAME","parents":["appDataFolder"]}"""

                val multipartBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addPart(metadataJson.toRequestBody(jsonMedia))
                    .addPart(backupJson.toRequestBody(jsonMedia))
                    .build()

                request = Request.Builder()
                    .url(uploadUrl)
                    .addHeader("Authorization", "Bearer $token")
                    .post(multipartBody)
                    .build()
            }

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string() ?: ""
                    return@withContext Result.failure(
                        IOException("Drive upload failed (${response.code}): $errBody")
                    )
                }
                Result.success(System.currentTimeMillis())
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreFromGoogleDrive(
        accountEmail: String
    ): Result<DriveBackupPayload> = withContext(Dispatchers.IO) {
        val tokenResult = getDriveAccessToken(accountEmail)
        val token = tokenResult.getOrElse { return@withContext Result.failure(it) }

        try {
            val fileId = findExistingBackupFileId(token)
                ?: return@withContext Result.failure(IOException("No backup found in Google Drive appDataFolder."))

            val downloadUrl = "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
            val request = Request.Builder()
                .url(downloadUrl)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("Drive restore download failed: ${response.code}"))
                }
                val content = response.body?.string() ?: ""
                val payload = gson.fromJson(content, DriveBackupPayload::class.java)
                if (payload != null) {
                    Result.success(payload)
                } else {
                    Result.failure(IOException("Corrupted or empty backup file in Google Drive."))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun findExistingBackupFileId(token: String): String? {
        val queryUrl = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=name='$BACKUP_FILE_NAME'%20and%20trashed=false&fields=files(id,name,modifiedTime)"
        val request = Request.Builder()
            .url(queryUrl)
            .addHeader("Authorization", "Bearer $token")
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val bodyString = response.body?.string() ?: ""
                    val listResponse = gson.fromJson(bodyString, DriveFileListResponse::class.java)
                    listResponse.files.firstOrNull()?.id
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
