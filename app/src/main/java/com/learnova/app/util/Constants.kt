package com.learnova.app.util

import org.json.JSONObject
import retrofit2.Response

object Constants {
    val LANGUAGES = listOf(
        "English", "Spanish", "French", "German", "Mandarin",
        "Japanese", "Korean", "Hindi", "Russian", "Portuguese",
        "Arabic", "Italian", "Turkish", "Dutch", "Swedish",
        "Polish", "Vietnamese", "Greek"
    )

    val SPOKEN_PROFICIENCIES = listOf("Native", "Fluent", "Conversational", "Basic")
    val LEARNING_PROFICIENCIES = listOf("Beginner", "Elementary", "Intermediate", "Advanced")
    val CEFR_LEVELS = listOf(
        "A1 - Beginner",
        "A2 - Elementary",
        "B1 - Intermediate",
        "B2 - Upper Intermediate",
        "C1 - Advanced",
        "C2 - Mastery"
    )

    val LEARNING_GOALS = listOf(
        "Everyday Conversation",
        "Vocabulary Building",
        "Business Fluency",
        "Travel & Culture",
        "Exam Preparation",
        "Grammar Accuracy"
    )

    val AVAILABILITY_OPTIONS = listOf("Flexible", "Weekdays", "Weekends", "Mornings", "Evenings")
    val COMMUNICATION_STYLES = listOf("Text & Voice Notes", "Video Calls", "Structured Lessons", "Casual Chat")

    val TOPIC_STARTERS = listOf(
        "What's your favorite local dish and how do you make it?",
        "Describe a memorable trip you took recently.",
        "What is a common idiom in your native language?",
        "If you could live in any city for a year, where would you go?",
        "What book, movie, or show are you enjoying right now?",
        "Tell me about a typical weekend in your hometown."
    )

    fun languageFlagEmoji(language: String?): String {
        return when (language?.lowercase()?.trim()) {
            "english" -> "🇬🇧"
            "spanish" -> "🇪🇸"
            "french" -> "🇫🇷"
            "german" -> "🇩🇪"
            "mandarin", "chinese" -> "🇨🇳"
            "japanese" -> "🇯🇵"
            "korean" -> "🇰🇷"
            "hindi" -> "🇮🇳"
            "russian" -> "🇷🇺"
            "portuguese" -> "🇵🇹"
            "arabic" -> "🇸🇦"
            "italian" -> "🇮🇹"
            "turkish" -> "🇹🇷"
            "dutch" -> "🇳🇱"
            "swedish" -> "🇸🇪"
            "polish" -> "🇵🇱"
            "vietnamese" -> "🇻🇳"
            "greek" -> "🇬🇷"
            else -> "🌐"
        }
    }
}

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(val message: String) : ApiResult<Nothing>()
}

suspend fun <T> safeApiCall(call: suspend () -> Response<T>): ApiResult<T> {
    return try {
        val res = call()
        if (res.isSuccessful && res.body() != null) {
            ApiResult.Success(res.body()!!)
        } else {
            val errBody = res.errorBody()?.string()
            val msg = try {
                JSONObject(errBody ?: "{}").optString("message").ifBlank {
                    JSONObject(errBody ?: "{}").optString("error")
                }
            } catch (_: Exception) {
                ""
            }
            ApiResult.Error(msg.ifBlank { "Request failed (${res.code()})" })
        }
    } catch (e: Exception) {
        ApiResult.Error(e.localizedMessage ?: "Network error")
    }
}
