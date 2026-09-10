import mongoose from "mongoose";

const sessionSummarySchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: "User",
      required: true,
      index: true,
    },
    peerId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: "User",
      required: true,
    },
    sessionType: {
      type: String,
      enum: ["chat", "call"],
      default: "chat",
    },
    durationMinutes: {
      type: Number,
      default: 15,
    },
    importantVocabulary: [
      {
        word: { type: String, required: true },
        translation: { type: String, default: "" },
        context: { type: String, default: "" },
      },
    ],
    grammarMistakes: [
      {
        original: { type: String, required: true },
        corrected: { type: String, required: true },
        ruleExplanation: { type: String, default: "" },
      },
    ],
    newExpressions: [
      {
        expression: { type: String, required: true },
        meaning: { type: String, default: "" },
      },
    ],
    areasForImprovement: {
      type: [String],
      default: [],
    },
    recommendedExercises: {
      type: [String],
      default: [],
    },
    coachingNotes: {
      type: String,
      default: "",
    },
    consentGiven: {
      type: Boolean,
      default: true,
    },
  },
  { timestamps: true }
);

const SessionSummary = mongoose.model("SessionSummary", sessionSummarySchema);
export default SessionSummary;

