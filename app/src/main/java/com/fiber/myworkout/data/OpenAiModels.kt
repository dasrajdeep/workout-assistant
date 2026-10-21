package com.fiber.myworkout.data

import com.google.gson.annotations.SerializedName

data class ChatCompletionRequest(
    @SerializedName("model") val model: String = "gpt-4o-mini",
    @SerializedName("messages") val messages: List<ApiChatMessage>,
    @SerializedName("temperature") val temperature: Double = 0.7
)

data class ApiChatMessage(
    @SerializedName("role") val role: String,
    @SerializedName("content") val content: String
)

data class ChatCompletionResponse(
    @SerializedName("id") val id: String? = null,
    @SerializedName("choices") val choices: List<ChatChoice>? = null,
    @SerializedName("error") val error: ApiError? = null
)

data class ChatChoice(
    @SerializedName("index") val index: Int,
    @SerializedName("message") val message: ApiChatMessage,
    @SerializedName("finish_reason") val finishReason: String?
)

data class ApiError(
    @SerializedName("message") val message: String?,
    @SerializedName("type") val type: String?,
    @SerializedName("code") val code: String?
)

data class ImageGenerationRequest(
    @SerializedName("model") val model: String = "gpt-image-2.5-sunburst",
    @SerializedName("prompt") val prompt: String,
    @SerializedName("n") val n: Int = 1,
    @SerializedName("size") val size: String = "1024x1024"
)

data class ImageGenerationResponse(
    @SerializedName("created") val created: Long? = null,
    @SerializedName("data") val data: List<ImageData>? = null,
    @SerializedName("error") val error: ApiError? = null
)

data class ImageData(
    @SerializedName("url") val url: String? = null,
    @SerializedName("b64_json") val b64Json: String? = null,
    @SerializedName("revised_prompt") val revisedPrompt: String? = null
)
