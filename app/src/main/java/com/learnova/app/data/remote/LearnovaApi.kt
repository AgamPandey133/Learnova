package com.learnova.app.data.remote

import com.learnova.app.data.model.*
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.*

interface LearnovaApi {

    // ── Auth ──────────────────────────────────────────────
    @POST("api/auth/signup")
    suspend fun signup(@Body req: SignupRequest): Response<AuthResponse>

    @POST("api/auth/login")
    suspend fun login(@Body req: LoginRequest): Response<AuthResponse>

    @POST("api/auth/logout")
    suspend fun logout(): Response<ApiMessageResponse>

    @POST("api/auth/forgot-password")
    suspend fun forgotPassword(@Body req: ForgotPasswordRequest): Response<ApiMessageResponse>

    @POST("api/auth/reset-password")
    suspend fun resetPassword(@Body req: ResetPasswordRequest): Response<ApiMessageResponse>

    @POST("api/auth/onboarding")
    suspend fun completeOnboarding(@Body req: OnboardingRequest): Response<AuthResponse>

    @GET("api/auth/me")
    suspend fun getMe(): Response<AuthResponse>

    // ── Users, Discovery, Friends, Mentors, Bookings ─────
    @GET("api/users")
    suspend fun getRecommendedUsers(): Response<List<UserDto>>

    @GET("api/users/friends")
    suspend fun getMyFriends(): Response<List<UserDto>>

    @POST("api/users/friend-request/{id}")
    suspend fun sendFriendRequest(@Path("id") userId: String): Response<FriendRequestDto>

    @PUT("api/users/friend-request/{id}/accept")
    suspend fun acceptFriendRequest(@Path("id") requestId: String): Response<ApiMessageResponse>

    @PUT("api/users/friend-request/{id}/reject")
    suspend fun rejectFriendRequest(@Path("id") requestId: String): Response<ApiMessageResponse>

    @DELETE("api/users/friend-request/{id}/cancel")
    suspend fun cancelFriendRequest(@Path("id") recipientId: String): Response<ApiMessageResponse>

    @GET("api/users/friend-requests")
    suspend fun getFriendRequests(): Response<FriendRequestsResponse>

    @GET("api/users/outgoing-friend-requests")
    suspend fun getOutgoingFriendRequests(): Response<List<OutgoingFriendRequestDto>>

    @PUT("api/users/profile")
    suspend fun updateProfile(@Body req: UpdateProfileRequest): Response<UserDto>

    @GET("api/users/mentors")
    suspend fun getMentors(): Response<List<UserDto>>

    @POST("api/users/mentors/{id}/book")
    suspend fun bookMentor(
        @Path("id") mentorId: String,
        @Body req: BookMentorRequest
    ): Response<BookMentorResponse>

    @GET("api/users/mentors/{id}/reviews")
    suspend fun getMentorReviews(@Path("id") mentorId: String): Response<List<MentorReviewDto>>

    @POST("api/users/mentors/{id}/reviews")
    suspend fun createMentorReview(
        @Path("id") mentorId: String,
        @Body req: CreateReviewRequest
    ): Response<MentorReviewDto>

    @GET("api/users/bookings")
    suspend fun getMyBookings(): Response<List<BookingDto>>

    @PUT("api/users/bookings/{id}/cancel")
    suspend fun cancelBooking(
        @Path("id") bookingId: String,
        @Body req: CancelBookingRequest
    ): Response<ApiMessageResponse>

    // ── Chat ──────────────────────────────────────────────
    @GET("api/chat/users")
    suspend fun getChatUsers(): Response<List<ChatUserDto>>

    @GET("api/chat/{id}")
    suspend fun getMessages(@Path("id") userId: String): Response<List<MessageDto>>

    @POST("api/chat/send/{id}")
    suspend fun sendMessage(
        @Path("id") receiverId: String,
        @Body req: SendMessageRequest
    ): Response<MessageDto>

    // ── Uploads ───────────────────────────────────────────
    @Multipart
    @POST("api/upload/audio")
    suspend fun uploadAudio(@Part audio: MultipartBody.Part): Response<UploadAudioResponse>

    @Multipart
    @POST("api/upload/image")
    suspend fun uploadImage(@Part image: MultipartBody.Part): Response<UploadImageResponse>

    // ── Vocabulary ────────────────────────────────────────
    @POST("api/vocabulary")
    suspend fun addWord(@Body req: AddVocabularyRequest): Response<VocabularyDto>

    @GET("api/vocabulary")
    suspend fun getWords(): Response<List<VocabularyDto>>

    @DELETE("api/vocabulary/{id}")
    suspend fun deleteWord(@Path("id") id: String): Response<ApiMessageResponse>

    // ── AI Tutor, Memory, Quizzes & Summaries ─────────────
    @POST("api/ai/chat")
    suspend fun chatWithAI(@Body req: AIChatRequest): Response<AIChatResponse>

    @GET("api/ai/history")
    suspend fun getAIHistory(): Response<List<AIChatMessageDto>>

    @DELETE("api/ai/history")
    suspend fun clearAIHistory(): Response<ApiMessageResponse>

    @POST("api/ai/polish")
    suspend fun polishText(@Body req: PolishRequest): Response<PolishResponse>

    @POST("api/ai/translate")
    suspend fun translateText(@Body req: TranslateRequest): Response<TranslateResponse>

    @GET("api/ai/profile")
    suspend fun getLearningProfile(): Response<LearningProfileResponse>

    @PUT("api/ai/profile")
    suspend fun updateLearningProfile(@Body req: UpdateLearningProfileRequest): Response<LearningProfileDto>

    @POST("api/ai/quiz/generate")
    suspend fun generateQuiz(): Response<QuizResponse>

    @POST("api/ai/quiz/submit")
    suspend fun submitQuiz(@Body req: SubmitQuizRequest): Response<SubmitQuizResponse>

    @POST("api/ai/session-summary")
    suspend fun generateSessionSummary(@Body req: GenerateSummaryRequest): Response<SessionSummaryDto>

    @GET("api/ai/session-summaries")
    suspend fun getMySessionSummaries(): Response<List<SessionSummaryDto>>

    @DELETE("api/ai/session-summary/{id}")
    suspend fun deleteSessionSummary(@Path("id") id: String): Response<ApiMessageResponse>
}
