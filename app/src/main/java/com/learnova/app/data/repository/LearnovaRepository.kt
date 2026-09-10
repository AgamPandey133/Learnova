package com.learnova.app.data.repository

import com.learnova.app.data.local.PrefsManager
import com.learnova.app.data.model.*
import com.learnova.app.data.remote.RetrofitClient
import com.learnova.app.data.remote.SocketManager
import com.learnova.app.util.ApiResult
import com.learnova.app.util.safeApiCall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

object LearnovaRepository {
    private val api get() = RetrofitClient.api

    private val _currentUser = MutableStateFlow<UserDto?>(null)
    val currentUser = _currentUser.asStateFlow()

    suspend fun fetchMe(): ApiResult<UserDto> {
        val result = safeApiCall { api.getMe() }
        return when (result) {
            is ApiResult.Success -> {
                val user = result.data.user
                if (user != null) {
                    _currentUser.value = user
                    PrefsManager.currentUserId = user.id
                    if (user.isOnboarded) {
                        SocketManager.connect(user.id)
                    }
                    ApiResult.Success(user)
                } else {
                    ApiResult.Error("Not authenticated")
                }
            }
            is ApiResult.Error -> result
        }
    }

    suspend fun login(email: String, password: String): ApiResult<UserDto> {
        return when (val res = safeApiCall { api.login(LoginRequest(email, password)) }) {
            is ApiResult.Success -> {
                val user = res.data.user
                if (user != null) {
                    _currentUser.value = user
                    PrefsManager.currentUserId = user.id
                    if (user.isOnboarded) SocketManager.connect(user.id)
                    ApiResult.Success(user)
                } else ApiResult.Error(res.data.message ?: "Login failed")
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun signup(fullName: String, email: String, password: String, role: String): ApiResult<UserDto> {
        return when (val res = safeApiCall { api.signup(SignupRequest(fullName, email, password, role)) }) {
            is ApiResult.Success -> {
                val user = res.data.user
                if (user != null) {
                    _currentUser.value = user
                    PrefsManager.currentUserId = user.id
                    ApiResult.Success(user)
                } else ApiResult.Error(res.data.message ?: "Signup failed")
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun logout(): ApiResult<ApiMessageResponse> {
        val res = safeApiCall { api.logout() }
        SocketManager.disconnect()
        PrefsManager.clearSession()
        _currentUser.value = null
        return res
    }

    suspend fun forgotPassword(email: String) =
        safeApiCall { api.forgotPassword(ForgotPasswordRequest(email)) }

    suspend fun resetPassword(token: String, email: String, newPassword: String) =
        safeApiCall { api.resetPassword(ResetPasswordRequest(token, email, newPassword)) }

    suspend fun completeOnboarding(req: OnboardingRequest): ApiResult<UserDto> {
        return when (val res = safeApiCall { api.completeOnboarding(req) }) {
            is ApiResult.Success -> {
                val user = res.data.user
                if (user != null) {
                    _currentUser.value = user
                    SocketManager.connect(user.id)
                    ApiResult.Success(user)
                } else ApiResult.Error("Onboarding failed")
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun updateProfile(req: UpdateProfileRequest): ApiResult<UserDto> {
        return when (val res = safeApiCall { api.updateProfile(req) }) {
            is ApiResult.Success -> {
                _currentUser.value = res.data
                ApiResult.Success(res.data)
            }
            is ApiResult.Error -> res
        }
    }

    // Discovery, Friends, Mentors, Bookings
    suspend fun getRecommendedUsers() = safeApiCall { api.getRecommendedUsers() }
    suspend fun getMyFriends() = safeApiCall { api.getMyFriends() }
    suspend fun getOutgoingFriendRequests() = safeApiCall { api.getOutgoingFriendRequests() }
    suspend fun sendFriendRequest(userId: String) = safeApiCall { api.sendFriendRequest(userId) }
    suspend fun cancelFriendRequest(recipientId: String) = safeApiCall { api.cancelFriendRequest(recipientId) }
    suspend fun getFriendRequests() = safeApiCall { api.getFriendRequests() }
    suspend fun acceptFriendRequest(requestId: String) = safeApiCall { api.acceptFriendRequest(requestId) }
    suspend fun rejectFriendRequest(requestId: String) = safeApiCall { api.rejectFriendRequest(requestId) }
    suspend fun getMentors() = safeApiCall { api.getMentors() }
    suspend fun bookMentor(mentorId: String, req: BookMentorRequest) = safeApiCall { api.bookMentor(mentorId, req) }
    suspend fun getMentorReviews(mentorId: String) = safeApiCall { api.getMentorReviews(mentorId) }
    suspend fun createMentorReview(mentorId: String, rating: Int, comment: String) =
        safeApiCall { api.createMentorReview(mentorId, CreateReviewRequest(rating, comment)) }
    suspend fun getMyBookings() = safeApiCall { api.getMyBookings() }
    suspend fun cancelBooking(bookingId: String, reason: String) =
        safeApiCall { api.cancelBooking(bookingId, CancelBookingRequest(reason)) }

    // Chat & Uploads
    suspend fun getChatUsers() = safeApiCall { api.getChatUsers() }
    suspend fun getMessages(userId: String) = safeApiCall { api.getMessages(userId) }
    suspend fun sendMessage(receiverId: String, text: String?, image: String? = null, audioUrl: String? = null) =
        safeApiCall { api.sendMessage(receiverId, SendMessageRequest(text, image, audioUrl)) }

    suspend fun uploadAudio(file: File): ApiResult<UploadAudioResponse> {
        val body = file.asRequestBody("audio/mp4".toMediaTypeOrNull())
        val part = MultipartBody.Part.createFormData("audio", file.name, body)
        return safeApiCall { api.uploadAudio(part) }
    }

    suspend fun uploadImage(file: File, mimeType: String = "image/jpeg"): ApiResult<UploadImageResponse> {
        val body = file.asRequestBody(mimeType.toMediaTypeOrNull())
        val part = MultipartBody.Part.createFormData("image", file.name, body)
        return safeApiCall { api.uploadImage(part) }
    }

    // Vocabulary
    suspend fun getWords() = safeApiCall { api.getWords() }
    suspend fun addWord(word: String, translation: String?, context: String?) =
        safeApiCall { api.addWord(AddVocabularyRequest(word, translation, context)) }
    suspend fun deleteWord(id: String) = safeApiCall { api.deleteWord(id) }

    // AI Tutor
    suspend fun chatWithAI(prompt: String, history: List<AIChatMessageDto>) =
        safeApiCall { api.chatWithAI(AIChatRequest(prompt, history)) }
    suspend fun getAIHistory() = safeApiCall { api.getAIHistory() }
    suspend fun clearAIHistory() = safeApiCall { api.clearAIHistory() }
    suspend fun polishText(text: String, targetLanguage: String) =
        safeApiCall { api.polishText(PolishRequest(text, targetLanguage)) }
    suspend fun translateText(text: String, targetLanguage: String) =
        safeApiCall { api.translateText(TranslateRequest(text, targetLanguage)) }
    suspend fun getLearningProfile() = safeApiCall { api.getLearningProfile() }
    suspend fun updateLearningProfile(req: UpdateLearningProfileRequest) =
        safeApiCall { api.updateLearningProfile(req) }
    suspend fun generateQuiz() = safeApiCall { api.generateQuiz() }
    suspend fun submitQuiz(answers: List<QuizAnswerDto>) =
        safeApiCall { api.submitQuiz(SubmitQuizRequest(answers)) }
    suspend fun generateSessionSummary(req: GenerateSummaryRequest) =
        safeApiCall { api.generateSessionSummary(req) }
    suspend fun getMySessionSummaries() = safeApiCall { api.getMySessionSummaries() }
    suspend fun deleteSessionSummary(id: String) = safeApiCall { api.deleteSessionSummary(id) }
}
