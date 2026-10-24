package com.fiber.myworkout.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import java.io.InputStreamReader

data class LlmConfig(
    @SerializedName("provider") val provider: String = "openai",
    @SerializedName("api_key") val apiKey: String = ""
)

object LlmConfigStorage {
    fun loadApiKey(context: Context): String {
        return try {
            context.assets.open("llm.json").use { inputStream ->
                val reader = InputStreamReader(inputStream)
                val config = Gson().fromJson(reader, LlmConfig::class.java)
                config?.apiKey?.trim() ?: ""
            }
        } catch (_: Exception) {
            ""
        }
    }
}
