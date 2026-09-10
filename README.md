# 🎓 Learnova

**Learnova** is a full-stack native Android language-exchange and AI learning platform built with **Kotlin**, **XML layouts**, **MVVM**, **Retrofit**, **Socket.IO**, and **WebRTC**, backed by a **Node.js / Express / MongoDB / Gemini AI** server included in `backend/`.

---

## ✨ Key Features

- **Authentication & Role-Based Onboarding**
  - Student and Mentor registration/login with persistent HTTP-only JWT cookie session management (`PersistentCookieJar`).
  - Forgot/reset password flow and profile onboarding (spoken languages with proficiencies, target learning language, proficiency level, bio, location, mentor hourly rate, and avatar upload or random avatar).
- **Role-Based Dashboard (`Home`)**
  - Displays daily streak, connected partners, vocabulary bank count, proficiency level, active bookings, and quick actions.
- **Language-Based Discovery & Mentor Marketplace (`Discover`)**
  - **Students**: Weighted compatibility score matching native and target languages, match highlights, search, and friend request management.
  - **Mentors**: Browse mentors with hourly rates and star ratings, book 1-on-1 sessions, and read/submit mentor reviews.
  - **Friends & Notifications**: Live online presence indicators, accept/decline friend requests, and instant chat/call shortcuts.
- **Real-Time Chat & WebRTC Video Calling**
  - Socket.IO messaging with typing indicators, image attachments, voice note recording & playback, synchronized language split-timers, Topic Roulette icebreakers, AI Polish & Translate, one-tap word saving, and AI session summaries.
  - Peer-to-peer **WebRTC** video/audio calling (`stream-webrtc-android`) with Socket.IO signaling (`callUser`, `answerCall`, `rejectCall`, `endCall`).
- **AI Language Tutor & Vocabulary Notebook**
  - **RAG AI Tutor**: Context-aware Gemini chat using saved vocabulary vector embeddings and learning memory.
  - **Adaptive Quizzes**: 5-question drills (MCQ, fill-in-the-blank, translation, sentence formation) with explanations and coaching tips.
  - **Vocabulary Notebook**: Searchable word bank, interactive Flashcard study mode, and native Android `TextToSpeech` pronunciation.

---

## 🛠️ Tech Stack

| Layer | Technologies |
|---|---|
| **Android Client** | Kotlin, XML Layouts, Material Design 3, ViewBinding, MVVM, Coroutines |
| **Networking** | Retrofit 2, OkHttp 4 (`PersistentCookieJar`), Gson |
| **Real-Time & Calls** | Socket.IO (`io.socket:socket.io-client`), WebRTC (`io.getstream:stream-webrtc-android`) |
| **Backend Server** | Node.js, Express.js, Socket.IO, MongoDB (Mongoose), JWT, Multer |
| **AI & Media** | Google Gemini API (Chat + `gemini-embedding-001` RAG), Cloudinary |

---

## 📂 Project Structure

```text
Learnova/
├── app/                                 # Native Android Application (Kotlin + XML)
│   └── src/main/java/com/learnova/app/
│       ├── LearnovaApp.kt               # Application entry point
│       ├── data/
│       │   ├── local/PrefsManager.kt    # Server URL & cookie persistence
│       │   ├── model/Models.kt          # Retrofit & Socket DTOs
│       │   ├── remote/                  # LearnovaApi, RetrofitClient, PersistentCookieJar, SocketManager
│       │   └── repository/LearnovaRepository.kt
│       ├── ui/
│       │   ├── auth/                    # AuthActivity, Login, SignUp, ForgotPassword, Onboarding
│       │   ├── main/                    # MainActivity (BottomNav + incoming call alerts)
│       │   ├── home/                    # HomeFragment
│       │   ├── discover/                # DiscoverFragment, UserAdapter
│       │   ├── chat/                    # ChatListFragment, ChatActivity
│       │   ├── call/                    # CallActivity (WebRTC P2P video/audio)
│       │   ├── ai/                      # AITutorFragment (Chat, Quiz, Memory)
│       │   ├── vocabulary/              # VocabularyFragment (List + Flashcards + TTS)
│       │   ├── notifications/           # NotificationsFragment
│       │   └── profile/                 # ProfileFragment (Profile edit + Bookings)
│       └── util/Constants.kt
└── backend/                             # Node.js + Express + Socket.IO Backend
    └── src/
        ├── controllers/                 # ai, auth, chat, user, vocabulary
        ├── lib/                         # db, socket, rag, cloudinary
        ├── middleware/                  # JWT protectRoute
        ├── models/                      # User, Message, Vocabulary, Booking, MentorReview, etc.
        ├── routes/                      # REST endpoints
        └── server.js                    # Express + Socket.IO entry point
```

---

## 🚀 Setup & Running

### 1. Start the Backend (`backend/`)
```bash
cd backend
npm install
```
Create `backend/.env` (see `backend/.env.example`):
```env
PORT=5001
MONGO_URI=your_mongodb_connection_string
JWT_SECRET_KEY=your_jwt_secret
CLOUDINARY_CLOUD_NAME=your_cloud_name
CLOUDINARY_API_KEY=your_api_key
CLOUDINARY_API_SECRET=your_api_secret
GEMINI_API_KEY=your_gemini_api_key
NODE_ENV=development
```
Run the server:
```bash
npm run dev
```

### 2. Run the Android App (`app/`)
1. Open `Learnova/` in **Android Studio** (JDK 17, Android SDK 35).
2. Configure the backend URL:
   - **Android Emulator**: Uses `http://10.0.2.2:5001/` automatically.
   - **Physical Device**: Tap **Server URL** on the Login screen and enter your PC's LAN IP (e.g. `http://192.168.1.10:5001/`) or forward the port via `adb reverse tcp:5001 tcp:5001`.
3. Build & run:
   ```bash
   ./gradlew assembleDebug
   ```
