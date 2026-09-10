package com.learnova.app.data.model

import com.google.gson.annotations.SerializedName

data class SpokenLanguage(
    val language: String,
    val proficiency: String = "Native"
)

data class UserDto(
    @SerializedName("_id") val id: String = "",
    val fullName: String = "",
    val email: String = "",
    val bio: String = "",
    val profilePic: String = "",
    val nativeLanguage: String = "",
    val spokenLanguages: List<SpokenLanguage> = emptyList(),
    val learningLanguage: String = "",
    val location: String = "",
    val isOnboarded: Boolean = false,
    val role: String = "student",
    val hourlyRate: Double = 0.0,
    val streak: Int = 1,
    val proficiencyLevel: String = "Beginner",
    val learningGoals: List<String> = emptyList(),
    val availability: String = "Flexible",
    val communicationStyle: String = "Text & Voice Notes",
    // Computed fields on discovery/mentor endpoints
    val compatibilityScore: Int? = null,
    val matchHighlights: List<String>? = null,
    val rating: Double? = null,
    val reviewCount: Int? = null
)

data class AuthResponse(
    val success: Boolean = false,
    val user: UserDto? = null,
    val message: String? = null
)

data class ApiMessageResponse(
    val success: Boolean? = null,
    val message: String? = null,
    val devLink: String? = null
)

data class SignupRequest(
    val fullName: String,
    val email: String,
    val password: String,
    val role: String = "student"
)

data class LoginRequest(
    val email: String,
    val password: String
)

data class ForgotPasswordRequest(
    val email: String
)

data class ResetPasswordRequest(
    val token: String,
    val email: String,
    val newPassword: String
)

data class OnboardingRequest(
    val fullName: String,
    val bio: String,
    val nativeLanguage: String,
    val spokenLanguages: List<SpokenLanguage>,
    val learningLanguage: String,
    val proficiencyLevel: String,
    val location: String,
    val profilePic: String? = null,
    val hourlyRate: Double? = null
)

data class UpdateProfileRequest(
    val bio: String,
    val hourlyRate: Double,
    val nativeLanguage: String,
    val spokenLanguages: List<SpokenLanguage>,
    val learningLanguage: String,
    val location: String,
    val profilePic: String,
    val proficiencyLevel: String,
    val learningGoals: List<String>,
    val availability: String,
    val communicationStyle: String
)

data class FriendRequestDto(
    @SerializedName("_id") val id: String = "",
    val sender: UserDto? = null,
    val recipient: UserDto? = null,
    val status: String = "pending",
    val createdAt: String? = null
)

data class FriendRequestsResponse(
    val incomingReqs: List<FriendRequestDto> = emptyList(),
    val acceptedReqs: List<FriendRequestDto> = emptyList()
)

data class OutgoingFriendRequestDto(
    @SerializedName("_id") val id: String = "",
    val recipient: UserDto? = null,
    val status: String = "pending"
)

data class LastMessageDto(
    val text: String? = null,
    val image: Boolean = false,
    val audio: Boolean = false,
    val createdAt: String? = null,
    val isSender: Boolean = false
)

data class ChatUserDto(
    @SerializedName("_id") val id: String = "",
    val fullName: String = "",
    val profilePic: String = "",
    val nativeLanguage: String = "",
    val learningLanguage: String = "",
    val role: String = "student",
    val lastMessage: LastMessageDto? = null
)

data class MessageDto(
    @SerializedName("_id") val id: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val text: String? = null,
    val image: String? = null,
    val audioUrl: String? = null,
    val createdAt: String? = null
)

data class SendMessageRequest(
    val text: String? = null,
    val image: String? = null,
    val audioUrl: String? = null
)

data class UploadAudioResponse(
    val audioUrl: String = ""
)

data class UploadImageResponse(
    val imageUrl: String = ""
)

data class VocabularyDto(
    @SerializedName("_id") val id: String = "",
    val word: String = "",
    val translation: String? = null,
    val originalContext: String? = null,
    val masteryLevel: Int = 0,
    val mistakeCount: Int = 0,
    val correctCount: Int = 0,
    val isWeak: Boolean = false,
    val createdAt: String? = null
)

data class AddVocabularyRequest(
    val word: String,
    val translation: String? = null,
    val originalContext: String? = null
)

data class MentorReviewDto(
    @SerializedName("_id") val id: String = "",
    val mentorId: String = "",
    val studentId: UserDto? = null,
    val rating: Int = 5,
    val comment: String = "",
    val createdAt: String? = null
)

data class CreateReviewRequest(
    val rating: Int,
    val comment: String
)

data class BookingDto(
    @SerializedName("_id") val id: String = "",
    val studentId: UserDto? = null,
    val mentorId: UserDto? = null,
    val date: String = "",
    val time: String = "",
    val duration: Int = 60,
    val fee: Double = 0.0,
    val goal: String = "",
    val status: String = "confirmed",
    val cancellationReason: String? = null
)

data class BookMentorRequest(
    val date: String,
    val time: String,
    val duration: Int,
    val goal: String
)

data class BookMentorResponse(
    val message: String = "",
    val booking: BookingDto? = null
)

data class CancelBookingRequest(
    val reason: String
)

data class AIChatMessageDto(
    val sender: String = "user",
    val text: String = "",
    val createdAt: String? = null
)

data class AIChatRequest(
    val prompt: String,
    val history: List<AIChatMessageDto> = emptyList()
)

data class AIChatResponse(
    val text: String = ""
)

data class PolishRequest(
    val text: String,
    val targetLanguage: String
)

data class PolishResponse(
    val polishedText: String = "",
    val explanation: String = ""
)

data class TranslateRequest(
    val text: String,
    val targetLanguage: String
)

data class TranslateResponse(
    val translatedText: String = "",
    val detectedLanguage: String = ""
)

data class GrammarMistakeDto(
    val rule: String = "",
    val example: String = "",
    val correction: String = "",
    val count: Int = 1
)

data class QuizStatsDto(
    val totalQuizzes: Int = 0,
    val totalQuestions: Int = 0,
    val correctAnswers: Int = 0,
    val accuracy: Int = 0
)

data class LearningProfileDto(
    val proficiencyLevel: String = "A1 - Beginner",
    val learningGoals: List<String> = emptyList(),
    val grammarMistakes: List<GrammarMistakeDto> = emptyList(),
    val topicsStrugglingWith: List<String> = emptyList(),
    val quizStats: QuizStatsDto? = null,
    val recentWeakWords: List<String> = emptyList()
)

data class LearningProfileResponse(
    val profile: LearningProfileDto? = null,
    val weakWords: List<VocabularyDto> = emptyList(),
    val totalVocabulary: Int = 0,
    val masteredWordsCount: Int = 0
)

data class UpdateLearningProfileRequest(
    val proficiencyLevel: String? = null,
    val learningGoals: List<String>? = null,
    val topicsStrugglingWith: List<String>? = null
)

data class QuizQuestionDto(
    val id: String = "",
    val type: String = "mcq",
    val question: String = "",
    val targetWord: String? = null,
    val options: List<String> = emptyList(),
    val correctAnswer: String = "",
    val explanation: String = "",
    val hint: String? = null
)

data class QuizResponse(
    val quizTitle: String = "",
    val targetLanguage: String = "",
    val questions: List<QuizQuestionDto> = emptyList()
)

data class QuizAnswerDto(
    val questionId: String,
    val targetWord: String?,
    val selectedAnswer: String,
    val isCorrect: Boolean,
    val explanation: String
)

data class SubmitQuizRequest(
    val answers: List<QuizAnswerDto>
)

data class SubmitQuizResponse(
    val score: Int = 0,
    val total: Int = 0,
    val percentage: Int = 0,
    val coachingTip: String = "",
    val profile: LearningProfileDto? = null
)

data class SummaryVocabItem(
    val word: String = "",
    val translation: String = "",
    val context: String = ""
)

data class SummaryGrammarItem(
    val original: String = "",
    val corrected: String = "",
    val ruleExplanation: String = ""
)

data class SummaryExpressionItem(
    val expression: String = "",
    val meaning: String = ""
)

data class SessionSummaryDto(
    @SerializedName("_id") val id: String = "",
    val peerId: String = "",
    val sessionType: String = "chat",
    val durationMinutes: Int = 15,
    val importantVocabulary: List<SummaryVocabItem> = emptyList(),
    val grammarMistakes: List<SummaryGrammarItem> = emptyList(),
    val newExpressions: List<SummaryExpressionItem> = emptyList(),
    val areasForImprovement: List<String> = emptyList(),
    val recommendedExercises: List<String> = emptyList(),
    val coachingNotes: String = "",
    val createdAt: String? = null
)

data class GenerateSummaryRequest(
    val peerId: String,
    val sessionType: String = "chat",
    val notesOrTranscript: String = "",
    val durationMinutes: Int = 15,
    val consentGiven: Boolean = true
)
