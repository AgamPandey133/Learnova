import Vocabulary from "../models/Vocabulary.js";
import AIChatSession from "../models/AIChatSession.js";
import LearningProfile from "../models/LearningProfile.js";
import SessionSummary from "../models/SessionSummary.js";
import Message from "../models/Message.js";
import User from "../models/User.js";
import {
  generateEmbedding,
  retrieveRelevantVocabulary,
} from "../lib/rag.js";

let cachedModelName = null;

export const chatWithAI = async (req, res) => {
  try {
    const { prompt, history } = req.body;
    const userId = req.user._id;

    if (!prompt) {
      return res.status(400).json({ message: "Prompt is required" });
    }

    const apiKey = process.env.GEMINI_API_KEY;

    // ──────────────────────────────────────────────
    // STEP 1: RAG — Retrieve relevant vocabulary
    // ──────────────────────────────────────────────
    let ragContext = "";

    try {
      // 1a. Generate an embedding for the user's prompt
      const promptEmbedding = await generateEmbedding(prompt);

      // 1b. Fetch all vocabulary docs that have embeddings for this user
      const userVocabulary = await Vocabulary.find({
        userId,
        embedding: { $exists: true, $not: { $size: 0 } },
      });

      if (userVocabulary.length > 0 && promptEmbedding) {
        // 1c. Retrieve the top 5 most semantically relevant words
        const relevantWords = retrieveRelevantVocabulary(
          promptEmbedding,
          userVocabulary,
          5
        );

        if (relevantWords.length > 0) {
          const wordList = relevantWords
            .map(
              (w) =>
                `- "${w.word}"${w.translation ? ` (translation: ${w.translation})` : ""}${w.originalContext ? ` [context: ${w.originalContext}]` : ""}`
            )
            .join("\n");

          ragContext = `\n\nIMPORTANT CONTEXT: The student is currently learning these vocabulary words. Naturally incorporate and reinforce these words in your response where relevant. If the student uses any of them incorrectly, gently correct them with examples:\n${wordList}\n`;

          console.log(
            `[RAG] Retrieved ${relevantWords.length} relevant words for prompt: "${prompt.substring(0, 50)}..."`
          );
        }
      }
    } catch (ragError) {
      // If RAG fails, we still want the AI to respond — just without context
      console.error("[RAG] Retrieval failed, falling back to zero-shot:", ragError.message);
    }

    // ──────────────────────────────────────────────
    // STEP 2: Learning Profile Memory Injection
    // ──────────────────────────────────────────────
    let profileContext = "";
    try {
      let profile = await LearningProfile.findOne({ userId });
      if (!profile) {
        profile = await LearningProfile.create({ userId });
      }

      const targetLang = req.user?.learningLanguage || "Spanish";
      const nativeLang = req.user?.nativeLanguage || "English";
      const spokenSummary = Array.isArray(req.user?.spokenLanguages) && req.user.spokenLanguages.length > 0
        ? req.user.spokenLanguages.map((s) => `${s.language} (${s.proficiency || "Fluent"})`).join(", ")
        : nativeLang;
      const weakWordsList = profile.recentWeakWords?.length
        ? profile.recentWeakWords.slice(-6).join(", ")
        : "None recorded yet";
      const grammarIssues = profile.grammarMistakes?.length
        ? profile.grammarMistakes.slice(-3).map((m) => m.rule).join("; ")
        : "None recorded yet";

      profileContext = `\n\nSTUDENT LEARNING MEMORY:
- Target Language (learning): ${targetLang}
- Known / Spoken Languages: ${spokenSummary}
- Proficiency Level in ${targetLang}: ${profile.proficiencyLevel || req.user?.proficiencyLevel || "Beginner"}
- Goals: ${profile.learningGoals.join(", ")}
- Words the student frequently struggles with: ${weakWordsList}
- Recurring grammar challenges: ${grammarIssues}
Adapt your tone, vocabulary difficulty, and explanations to match the student's proficiency (${profile.proficiencyLevel || "Beginner"}). You can make helpful analogies to the languages they already speak (${spokenSummary}) when explaining complex concepts. If the student uses any of their weak words, reinforce their correct usage.`;
    } catch (profileErr) {
      console.warn("[Memory] Could not load learning profile:", profileErr.message);
    }

    // ──────────────────────────────────────────────
    // STEP 3: Model Resolution (with memory cache)
    // ──────────────────────────────────────────────
    let modelName = cachedModelName;
    if (!modelName) {
      try {
        const modelsResponse = await fetch(
          `https://generativelanguage.googleapis.com/v1beta/models?key=${apiKey}`
        );
        if (modelsResponse.ok) {
          const modelsData = await modelsResponse.json();
          const availableModel = modelsData.models?.find(
            (m) =>
              m.supportedGenerationMethods?.includes("generateContent") &&
              (m.name.includes("gemini") || m.name.includes("chat"))
          );
          if (availableModel) {
            cachedModelName = availableModel.name;
            modelName = availableModel.name;
          }
        }
      } catch (listErr) {
        console.warn("Could not list models dynamically:", listErr.message);
      }
    }

    if (!modelName) {
      modelName = "models/gemini-1.5-flash";
    }

    // ──────────────────────────────────────────────
    // STEP 4: Augmented Generation — Build the prompt with RAG context & multi-turn history
    // ──────────────────────────────────────────────
    const systemInstruction = `You are Learnova AI — a friendly, expert language tutor. Your role is to help students learn and practice languages. When the student makes grammatical errors or uses a word incorrectly, correct them with a clear explanation and provide 2-3 example sentences showing the correct usage. Be encouraging but precise.${profileContext}${ragContext}`;

    // Build multi-turn contents if history provided
    const contents = [];
    if (Array.isArray(history) && history.length > 0) {
      for (const msg of history.slice(-8)) {
        if (msg.text && (msg.sender === "user" || msg.sender === "ai")) {
          contents.push({
            role: msg.sender === "ai" ? "model" : "user",
            parts: [{ text: msg.text }],
          });
        }
      }
    }
    contents.push({
      role: "user",
      parts: [{ text: prompt }],
    });

    const url = `https://generativelanguage.googleapis.com/v1beta/${modelName}:generateContent?key=${apiKey}`;

    const response = await fetch(url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        system_instruction: {
          parts: [{ text: systemInstruction }],
        },
        contents,
      }),
    });

    const data = await response.json();

    if (!response.ok) {
      throw new Error(
        data.error?.message || "Failed to fetch from Gemini API"
      );
    }

    const text = data.candidates?.[0]?.content?.parts?.[0]?.text;

    if (!text) {
      throw new Error("No text returned from Gemini");
    }

    // Persist to AIChatSession
    try {
      await AIChatSession.findOneAndUpdate(
        { userId },
        {
          $push: {
            messages: [
              { sender: "user", text: prompt, createdAt: new Date() },
              { sender: "ai", text, createdAt: new Date() },
            ],
          },
        },
        { upsert: true, new: true }
      );
    } catch (saveErr) {
      console.warn("Failed to persist AI chat message:", saveErr.message);
    }

    res.status(200).json({ text });
  } catch (error) {
    console.error("Error in chatWithAI:", error);
    res
      .status(500)
      .json({
        message: "AI Error: " + (error.message || "Internal Server Error"),
      });
  }
};

export const getAIHistory = async (req, res) => {
  try {
    const userId = req.user._id;
    const session = await AIChatSession.findOne({ userId });
    res.status(200).json(session ? session.messages : []);
  } catch (error) {
    console.error("Error fetching AI history:", error);
    res.status(500).json({ message: "Failed to fetch AI history" });
  }
};

export const clearAIHistory = async (req, res) => {
  try {
    const userId = req.user._id;
    await AIChatSession.findOneAndDelete({ userId });
    res.status(200).json({ message: "AI history cleared" });
  } catch (error) {
    console.error("Error clearing AI history:", error);
    res.status(500).json({ message: "Failed to clear AI history" });
  }
};

export const polishText = async (req, res) => {
  try {
    const { text, targetLanguage } = req.body;
    if (!text || !text.trim()) {
      return res.status(400).json({ message: "Text is required" });
    }

    const apiKey = process.env.GEMINI_API_KEY;
    const model = "models/gemini-1.5-flash";
    const prompt = `You are an expert language tutor. Polish the following sentence or phrase to sound natural and grammatically correct in ${targetLanguage || "the intended language"}. If there are corrections, briefly note them.
Format output strictly as JSON with two fields:
{
  "polishedText": "the corrected/polished sentence",
  "explanation": "brief 1-sentence explanation of changes made, or 'Looks great and natural!' if already correct"
}

Text to polish: "${text.trim()}"`;

    const url = `https://generativelanguage.googleapis.com/v1beta/${model}:generateContent?key=${apiKey}`;
    const response = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        contents: [{ parts: [{ text: prompt }] }],
        generationConfig: { responseMimeType: "application/json" },
      }),
    });

    const data = await response.json();
    if (!response.ok) {
      throw new Error(data.error?.message || "Failed to polish text");
    }

    const rawResponse = data.candidates?.[0]?.content?.parts?.[0]?.text;
    const parsed = JSON.parse(rawResponse);
    res.status(200).json(parsed);
  } catch (error) {
    console.error("Error in polishText:", error);
    res.status(500).json({ message: error.message || "Failed to polish text" });
  }
};

export const translateText = async (req, res) => {
  try {
    const { text, targetLanguage } = req.body;
    if (!text || !text.trim()) {
      return res.status(400).json({ message: "Text is required" });
    }

    const apiKey = process.env.GEMINI_API_KEY;
    const model = "models/gemini-1.5-flash";
    const prompt = `Translate the following text accurately into ${targetLanguage || "English"}.
Format output strictly as JSON with two fields:
{
  "translatedText": "the translation",
  "detectedLanguage": "the detected source language name"
}

Text to translate: "${text.trim()}"`;

    const url = `https://generativelanguage.googleapis.com/v1beta/${model}:generateContent?key=${apiKey}`;
    const response = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        contents: [{ parts: [{ text: prompt }] }],
        generationConfig: { responseMimeType: "application/json" },
      }),
    });

    const data = await response.json();
    if (!response.ok) {
      throw new Error(data.error?.message || "Failed to translate text");
    }

    const rawResponse = data.candidates?.[0]?.content?.parts?.[0]?.text;
    const parsed = JSON.parse(rawResponse);
    res.status(200).json(parsed);
  } catch (error) {
    console.error("Error in translateText:", error);
    res.status(500).json({ message: error.message || "Failed to translate text" });
  }
};

// ──────────────────────────────────────────────
// LEARNING PROFILE & PERSISTENT MEMORY
// ──────────────────────────────────────────────

export const getLearningProfile = async (req, res) => {
  try {
    const userId = req.user._id;

    let profile = await LearningProfile.findOne({ userId });
    if (!profile) {
      profile = await LearningProfile.create({
        userId,
        proficiencyLevel: "A1 - Beginner",
        learningGoals: ["Everyday Conversation", "Vocabulary Building"],
      });
    }

    const weakWords = await Vocabulary.find({ userId, isWeak: true })
      .select("word translation mistakeCount correctCount masteryLevel")
      .sort({ mistakeCount: -1 })
      .limit(10);

    const totalVocabulary = await Vocabulary.countDocuments({ userId });
    const masteredWordsCount = await Vocabulary.countDocuments({
      userId,
      masteryLevel: { $gte: 4 },
    });

    res.status(200).json({
      profile,
      weakWords,
      totalVocabulary,
      masteredWordsCount,
    });
  } catch (error) {
    console.error("Error in getLearningProfile:", error);
    res.status(500).json({ message: error.message || "Failed to fetch learning profile" });
  }
};

export const updateLearningProfile = async (req, res) => {
  try {
    const userId = req.user._id;
    const { proficiencyLevel, learningGoals, topicsStrugglingWith } = req.body;

    const updatedProfile = await LearningProfile.findOneAndUpdate(
      { userId },
      {
        ...(proficiencyLevel && { proficiencyLevel }),
        ...(learningGoals && { learningGoals }),
        ...(topicsStrugglingWith && { topicsStrugglingWith }),
      },
      { new: true, upsert: true }
    );

    res.status(200).json(updatedProfile);
  } catch (error) {
    console.error("Error in updateLearningProfile:", error);
    res.status(500).json({ message: error.message || "Failed to update learning profile" });
  }
};

// ──────────────────────────────────────────────
// DYNAMIC AI EXERCISES & VOCABULARY QUIZZES
// ──────────────────────────────────────────────

export const generateQuiz = async (req, res) => {
  try {
    const userId = req.user._id;
    const targetLanguage = req.user.learningLanguage || "Spanish";
    const nativeLanguage = req.user.nativeLanguage || "English";

    // 1. Fetch user's learning profile
    let profile = await LearningProfile.findOne({ userId });
    if (!profile) {
      profile = await LearningProfile.create({ userId });
    }

    // 2. Fetch vocabulary prioritized by weak words & recency
    const userVocab = await Vocabulary.find({ userId })
      .sort({ isWeak: -1, mistakeCount: -1, createdAt: -1 })
      .limit(10);

    const vocabListText = userVocab.length > 0
      ? userVocab.map((v) => `Word: "${v.word}", Meaning: "${v.translation || ""}", Context: "${v.originalContext || ""}", Weak: ${v.isWeak}`).join("\n")
      : "The student has no saved vocabulary words yet. Generate essential daily words for this level.";

    const prompt = `You are an expert language curriculum designer.
Generate a high-quality 5-question language quiz for a student learning ${targetLanguage} (Native language: ${nativeLanguage}).
Student Proficiency Level: ${profile.proficiencyLevel}
Student Goals: ${profile.learningGoals.join(", ")}
Weak Words to reinforce: ${profile.recentWeakWords?.join(", ") || "None"}

SAVED VOCABULARY BANK:
${vocabListText}

Generate 5 varied, practical questions:
- At least 2 Multiple Choice questions (mcq) testing definition, nuance, or antonyms.
- At least 1 Fill in the Blank question (fill_blank) with a realistic conversational sentence.
- At least 1 Sentence Formation question (sentence_formation) checking word order or grammar.
- At least 1 Translation question (translation) translating in context.

Return ONLY a strict JSON object with this exact structure:
{
  "quizTitle": "Daily Language Mastery Drill",
  "targetLanguage": "${targetLanguage}",
  "questions": [
    {
      "id": "q1",
      "type": "mcq",
      "question": "Clear question text in ${nativeLanguage} or ${targetLanguage}",
      "targetWord": "the target word or phrase being tested",
      "options": ["Option A", "Option B", "Option C", "Option D"],
      "correctAnswer": "Exact matching string from options",
      "explanation": "Clear, friendly explanation of why this answer is correct and why other options are wrong",
      "hint": "Helpful hint without giving away the exact answer"
    }
  ]
}`;

    const apiKey = process.env.GEMINI_API_KEY;
    const model = "models/gemini-1.5-flash";
    const url = `https://generativelanguage.googleapis.com/v1beta/${model}:generateContent?key=${apiKey}`;

    const response = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        contents: [{ parts: [{ text: prompt }] }],
        generationConfig: { responseMimeType: "application/json" },
      }),
    });

    const data = await response.json();
    if (!response.ok) {
      throw new Error(data.error?.message || "Failed to generate quiz from Gemini");
    }

    const rawResponse = data.candidates?.[0]?.content?.parts?.[0]?.text;
    const quiz = JSON.parse(rawResponse);

    res.status(200).json(quiz);
  } catch (error) {
    console.error("Error in generateQuiz:", error);
    res.status(500).json({ message: error.message || "Failed to generate quiz" });
  }
};

export const submitQuiz = async (req, res) => {
  try {
    const userId = req.user._id;
    const { answers } = req.body; // Array of { questionId, targetWord, selectedAnswer, isCorrect, explanation }

    if (!Array.isArray(answers) || answers.length === 0) {
      return res.status(400).json({ message: "Answers array is required" });
    }

    let correctCount = 0;
    const weakWordsEncountered = [];

    for (const ans of answers) {
      if (ans.isCorrect) {
        correctCount += 1;
      } else if (ans.targetWord) {
        weakWordsEncountered.push(ans.targetWord.trim());
      }

      // Update matching vocabulary document if targetWord exists
      if (ans.targetWord) {
        try {
          const vocabDoc = await Vocabulary.findOne({
            userId,
            word: { $regex: new RegExp(`^${ans.targetWord.trim()}$`, "i") },
          });

          if (vocabDoc) {
            if (ans.isCorrect) {
              vocabDoc.correctCount = (vocabDoc.correctCount || 0) + 1;
              vocabDoc.masteryLevel = Math.min(5, (vocabDoc.masteryLevel || 0) + 1);
              if (vocabDoc.masteryLevel >= 3) {
                vocabDoc.isWeak = false;
              }
            } else {
              vocabDoc.mistakeCount = (vocabDoc.mistakeCount || 0) + 1;
              vocabDoc.masteryLevel = Math.max(0, (vocabDoc.masteryLevel || 0) - 1);
              vocabDoc.isWeak = true;
            }
            vocabDoc.lastReviewedAt = new Date();
            await vocabDoc.save();
          }
        } catch (vocabErr) {
          console.warn("Could not update vocab doc for word:", ans.targetWord, vocabErr.message);
        }
      }
    }

    const total = answers.length;
    const percentage = Math.round((correctCount / total) * 100);

    // Update Learning Profile
    let profile = await LearningProfile.findOne({ userId });
    if (!profile) {
      profile = await LearningProfile.create({ userId });
    }

    const prevQuizzes = profile.quizStats?.totalQuizzes || 0;
    const prevQuestions = profile.quizStats?.totalQuestions || 0;
    const prevCorrect = profile.quizStats?.correctAnswers || 0;

    const newTotalQuizzes = prevQuizzes + 1;
    const newTotalQuestions = prevQuestions + total;
    const newCorrectAnswers = prevCorrect + correctCount;
    const newAccuracy = Math.round((newCorrectAnswers / newTotalQuestions) * 100);

    profile.quizStats = {
      totalQuizzes: newTotalQuizzes,
      totalQuestions: newTotalQuestions,
      correctAnswers: newCorrectAnswers,
      accuracy: newAccuracy,
    };
    profile.lastQuizDate = new Date();

    // Deduplicate and update recent weak words
    if (weakWordsEncountered.length > 0) {
      const mergedWeak = Array.from(new Set([...weakWordsEncountered, ...(profile.recentWeakWords || [])])).slice(0, 15);
      profile.recentWeakWords = mergedWeak;
    }

    // Optional quick AI coaching tip
    let coachingTip = "Great effort! Practice regularly to lock words into your long-term memory.";
    if (weakWordsEncountered.length > 0) {
      try {
        const apiKey = process.env.GEMINI_API_KEY;
        const model = "models/gemini-1.5-flash";
        const prompt = `Give a 1-2 sentence encouraging language coach tip for a student who just struggled with these words: ${weakWordsEncountered.join(", ")}. Provide one memorable memory hook or tip.`;

        const tipRes = await fetch(
          `https://generativelanguage.googleapis.com/v1beta/${model}:generateContent?key=${apiKey}`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ contents: [{ parts: [{ text: prompt }] }] }),
          }
        );
        if (tipRes.ok) {
          const tipData = await tipRes.json();
          coachingTip = tipData.candidates?.[0]?.content?.parts?.[0]?.text || coachingTip;
        }
      } catch (tipErr) {
        console.warn("Could not fetch coaching tip:", tipErr.message);
      }
    }

    await profile.save();

    res.status(200).json({
      score: correctCount,
      total,
      percentage,
      coachingTip,
      profile,
    });
  } catch (error) {
    console.error("Error in submitQuiz:", error);
    res.status(500).json({ message: error.message || "Failed to submit quiz" });
  }
};

// ──────────────────────────────────────────────
// AI SESSION SUMMARIES (OPT-IN WITH PRIVACY CONTROLS)
// ──────────────────────────────────────────────

export const generateSessionSummary = async (req, res) => {
  try {
    const userId = req.user._id;
    const { peerId, sessionType = "chat", notesOrTranscript, durationMinutes = 15, consentGiven } = req.body;

    if (!peerId) {
      return res.status(400).json({ message: "Peer ID is required" });
    }

    if (!consentGiven) {
      return res.status(400).json({
        message: "Explicit opt-in consent is required to generate and retain AI session summaries.",
      });
    }

    // 1. Collect conversation context
    let conversationText = (notesOrTranscript || "").trim();

    if (!conversationText) {
      const recentMessages = await Message.find({
        $or: [
          { senderId: userId, receiverId: peerId },
          { senderId: peerId, receiverId: userId },
        ],
      })
        .sort({ createdAt: -1 })
        .limit(20);

      if (recentMessages.length > 0) {
        conversationText = recentMessages
          .reverse()
          .map((m) => `${m.senderId.toString() === userId.toString() ? "Student" : "Partner"}: ${m.text || "[Voice/Image Message]"}`)
          .join("\n");
      }
    }

    if (!conversationText) {
      return res.status(400).json({
        message: "No conversation content or notes found to generate a summary for.",
      });
    }

    const peer = await User.findById(peerId).select("fullName nativeLanguage learningLanguage");
    const targetLanguage = req.user.learningLanguage || "Spanish";

    const prompt = `You are an expert language pedagogue analyzing a language learning exchange session.
Target Language: ${targetLanguage}
Student Native Language: ${req.user.nativeLanguage || "English"}
Peer Partner: ${peer?.fullName || "Language Partner"}

SESSION CONVERSATION / NOTES:
"""
${conversationText}
"""

Analyze this session and return a JSON summary strictly conforming to this schema:
{
  "importantVocabulary": [
    { "word": "word in target language", "translation": "english meaning", "context": "example or usage in session" }
  ],
  "grammarMistakes": [
    { "original": "erroneous phrase", "corrected": "correct phrasing", "ruleExplanation": "brief explanation of grammar rule" }
  ],
  "newExpressions": [
    { "expression": "idiomatic or conversational expression", "meaning": "what it means and when to use it" }
  ],
  "areasForImprovement": ["1-2 concise bullet points"],
  "recommendedExercises": ["1-2 actionable exercises to practice next"],
  "coachingNotes": "2-3 encouraging sentences highlighting progress and next steps."
}`;

    const apiKey = process.env.GEMINI_API_KEY;
    const model = "models/gemini-1.5-flash";
    const url = `https://generativelanguage.googleapis.com/v1beta/${model}:generateContent?key=${apiKey}`;

    const response = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        contents: [{ parts: [{ text: prompt }] }],
        generationConfig: { responseMimeType: "application/json" },
      }),
    });

    const data = await response.json();
    if (!response.ok) {
      throw new Error(data.error?.message || "Failed to generate session summary");
    }

    const rawResponse = data.candidates?.[0]?.content?.parts?.[0]?.text;
    const parsed = JSON.parse(rawResponse);

    // Save persistent summary
    const summary = await SessionSummary.create({
      userId,
      peerId,
      sessionType,
      durationMinutes,
      importantVocabulary: parsed.importantVocabulary || [],
      grammarMistakes: parsed.grammarMistakes || [],
      newExpressions: parsed.newExpressions || [],
      areasForImprovement: parsed.areasForImprovement || [],
      recommendedExercises: parsed.recommendedExercises || [],
      coachingNotes: parsed.coachingNotes || "",
      consentGiven: true,
    });

    res.status(201).json(summary);
  } catch (error) {
    console.error("Error in generateSessionSummary:", error);
    res.status(500).json({ message: error.message || "Failed to generate session summary" });
  }
};

export const getMySessionSummaries = async (req, res) => {
  try {
    const userId = req.user._id;
    const summaries = await SessionSummary.find({ userId })
      .populate("peerId", "fullName profilePic nativeLanguage learningLanguage")
      .sort({ createdAt: -1 });

    res.status(200).json(summaries);
  } catch (error) {
    console.error("Error in getMySessionSummaries:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
};

export const deleteSessionSummary = async (req, res) => {
  try {
    const { id } = req.params;
    const userId = req.user._id;

    const deleted = await SessionSummary.findOneAndDelete({ _id: id, userId });
    if (!deleted) {
      return res.status(404).json({ message: "Session summary not found or unauthorized" });
    }

    res.status(200).json({ message: "Session summary deleted successfully" });
  } catch (error) {
    console.error("Error in deleteSessionSummary:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
};
