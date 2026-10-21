package com.fiber.myworkout.data

import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class OpenAiRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS) // Fast timeout: gpt-image-1-mini generates in a few seconds
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build(),
    private val gson: Gson = Gson()
) {
    suspend fun getChatCompletion(
        apiKey: String,
        messages: List<ApiChatMessage>,
        model: String = "gpt-4o-mini"
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("OpenAI API Key cannot be empty. Please provide a valid key."))
        }

        val requestBodyObject = ChatCompletionRequest(
            model = model,
            messages = messages
        )

        val jsonPayload = gson.toJson(requestBodyObject)
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val body = jsonPayload.toRequestBody(mediaType)

        val request = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .addHeader("Authorization", "Bearer $cleanKey")
            .addHeader("Content-Type", "application/json")
            .post(body)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    val parsedError = try {
                        gson.fromJson(responseBody, ChatCompletionResponse::class.java)?.error?.message
                    } catch (_: Exception) {
                        null
                    }
                    val errorMsg = parsedError ?: "HTTP ${response.code}: ${response.message}"
                    return@withContext Result.failure(IOException(errorMsg))
                }

                val chatResponse = gson.fromJson(responseBody, ChatCompletionResponse::class.java)
                val replyContent = chatResponse?.choices?.firstOrNull()?.message?.content
                if (replyContent != null) {
                    Result.success(replyContent)
                } else {
                    Result.failure(IOException("Received empty response from OpenAI"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateExerciseImages(
        apiKey: String,
        prompt: String,
        count: Int = 1
    ): Result<List<ByteArray>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("OpenAI API Key cannot be empty."))
        }

        val requestBodyObject = ImageGenerationRequest(
            model = "gpt-image-2.5-sunburst",
            prompt = prompt,
            n = count.coerceIn(1, 2),
            size = "1024x1024"
        )

        val jsonPayload = gson.toJson(requestBodyObject)
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val body = jsonPayload.toRequestBody(mediaType)

        val request = Request.Builder()
            .url("https://api.openai.com/v1/images/generations")
            .addHeader("Authorization", "Bearer $cleanKey")
            .addHeader("Content-Type", "application/json")
            .post(body)
            .build()

        var lastError: Exception? = null

        // Automatically attempt up to 2 retries on transient socket timeout or gateway stalls
        for (attempt in 1..2) {
            if (attempt > 1) {
                kotlinx.coroutines.delay(1000)
            }
            try {
                val call = client.newCall(request)
                call.execute().use { response ->
                    val responseBody = response.body?.string() ?: ""
                    if (!response.isSuccessful) {
                        val parsedError = try {
                            gson.fromJson(responseBody, ImageGenerationResponse::class.java)?.error?.message
                        } catch (_: Exception) {
                            null
                        }
                        val errorMsg = parsedError ?: "HTTP ${response.code}: ${response.message}"
                        return@withContext Result.failure(IOException(errorMsg))
                    }

                    val imageResponse = gson.fromJson(responseBody, ImageGenerationResponse::class.java)
                    val byteArrayList = mutableListOf<ByteArray>()

                    imageResponse?.data?.forEach { item ->
                        if (!item.b64Json.isNullOrEmpty()) {
                            try {
                                val decoded = android.util.Base64.decode(item.b64Json, android.util.Base64.DEFAULT)
                                byteArrayList.add(decoded)
                            } catch (_: Exception) {}
                        }
                    }

                    if (byteArrayList.isNotEmpty()) {
                        return@withContext Result.success(byteArrayList)
                    } else {
                        return@withContext Result.failure(IOException("No image data returned from OpenAI."))
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        Result.failure(lastError ?: IOException("Failed to generate image after retry."))
    }
}
