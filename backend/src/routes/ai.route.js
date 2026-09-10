import express from "express";
import { protectRoute } from "../middleware/auth.middleware.js";
import {
  chatWithAI,
  getAIHistory,
  clearAIHistory,
  polishText,
  translateText,
  getLearningProfile,
  updateLearningProfile,
  generateQuiz,
  submitQuiz,
  generateSessionSummary,
  getMySessionSummaries,
  deleteSessionSummary,
} from "../controllers/ai.controller.js";

const router = express.Router();

router.use(protectRoute);

router.post("/chat", chatWithAI);
router.get("/history", getAIHistory);
router.delete("/history", clearAIHistory);
router.post("/polish", polishText);
router.post("/translate", translateText);

// Learning Memory & Practice Quizzes
router.get("/profile", getLearningProfile);
router.put("/profile", updateLearningProfile);
router.post("/quiz/generate", generateQuiz);
router.post("/quiz/submit", submitQuiz);

// AI Session Summaries (Opt-in with Consent & Deletion)
router.post("/session-summary", generateSessionSummary);
router.get("/session-summaries", getMySessionSummaries);
router.delete("/session-summary/:id", deleteSessionSummary);

export default router;
