package com.example.data.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

// --- 1. Retrofit Request Structure ---

@JsonClass(generateAdapter = true)
data class GenerateContentRequest(
    @Json(name = "contents") val contents: List<Content>,
    @Json(name = "generationConfig") val generationConfig: GenerationConfig? = null,
    @Json(name = "systemInstruction") val systemInstruction: Content? = null
)

@JsonClass(generateAdapter = true)
data class Content(
    @Json(name = "parts") val parts: List<Part>
)

@JsonClass(generateAdapter = true)
data class Part(
    @Json(name = "text") val text: String? = null,
    @Json(name = "inlineData") val inlineData: InlineData? = null
)

@JsonClass(generateAdapter = true)
data class InlineData(
    @Json(name = "mimeType") val mimeType: String,
    @Json(name = "data") val data: String
)

@JsonClass(generateAdapter = true)
data class GenerationConfig(
    @Json(name = "responseFormat") val responseFormat: ResponseFormat? = null,
    @Json(name = "temperature") val temperature: Float? = null,
    @Json(name = "topP") val topP: Float? = null
)

@JsonClass(generateAdapter = true)
data class ResponseFormat(
    @Json(name = "type") val type: String = "OBJECT",
    @Json(name = "text") val text: ResponseFormatText? = null
)

@JsonClass(generateAdapter = true)
data class ResponseFormatText(
    @Json(name = "mimeType") val mimeType: String
)

// --- 2. Retrofit Response Structure ---

@JsonClass(generateAdapter = true)
data class GenerateContentResponse(
    @Json(name = "candidates") val candidates: List<Candidate>? = null
)

@JsonClass(generateAdapter = true)
data class Candidate(
    @Json(name = "content") val content: Content? = null
)

// --- 3. Structured Output Formats ---

@JsonClass(generateAdapter = true)
data class TextToneResponse(
    @Json(name = "sentiment") val sentiment: String,
    @Json(name = "pitch") val pitch: Float,
    @Json(name = "speechRate") val speechRate: Float,
    @Json(name = "vibeColor") val vibeColor: String,
    @Json(name = "emoji") val emoji: String,
    @Json(name = "explanation") val explanation: String
)

@JsonClass(generateAdapter = true)
data class EnvironmentScanResponse(
    @Json(name = "detectedText") val detectedText: String,
    @Json(name = "objectsFound") val objectsFound: List<String>,
    @Json(name = "environmentVibe") val environmentVibe: String,
    @Json(name = "meaningBreakdown") val meaningBreakdown: String,
    @Json(name = "suggestedAction") val suggestedAction: String
)

@JsonClass(generateAdapter = true)
data class TranslationResponse(
    @Json(name = "translatedText") val translatedText: String,
    @Json(name = "sourceLanguage") val sourceLanguage: String
)

@JsonClass(generateAdapter = true)
data class QuestionOption(
    @Json(name = "optionKey") val optionKey: String,
    @Json(name = "optionText") val optionText: String
)

@JsonClass(generateAdapter = true)
data class ComprehensionQuestion(
    @Json(name = "questionId") val questionId: Int,
    @Json(name = "questionText") val questionText: String,
    @Json(name = "options") val options: List<com.example.data.api.QuestionOption>,
    @Json(name = "correctOptionKey") val correctOptionKey: String,
    @Json(name = "explanation") val explanation: String
)

@JsonClass(generateAdapter = true)
data class QuizResponse(
    @Json(name = "quizTitle") val quizTitle: String,
    @Json(name = "questions") val questions: List<com.example.data.api.ComprehensionQuestion>
)

// --- 4. API Service & Client ---

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun generateContent(
        @Query("key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

object RetrofitClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(loggingInterceptor)
        .build()

    val service: GeminiApiService by lazy {
        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
        retrofit.create(GeminiApiService::class.java)
    }

    val moshiParser: Moshi get() = moshi
}
