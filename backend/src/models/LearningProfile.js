import mongoose from "mongoose";

const grammarMistakeSchema = new mongoose.Schema({
  rule: { type: String, required: true },
  example: { type: String, default: "" },
  correction: { type: String, default: "" },
  count: { type: Number, default: 1 },
  lastOccurred: { type: Date, default: Date.now },
});

const learningProfileSchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: "User",
      required: true,
      unique: true,
      index: true,
    },
    proficiencyLevel: {
      type: String,
      enum: [
        "A1 - Beginner",
        "A2 - Elementary",
        "B1 - Intermediate",
        "B2 - Upper Intermediate",
        "C1 - Advanced",
        "C2 - Mastery",
      ],
      default: "A1 - Beginner",
    },
    learningGoals: {
      type: [String],
      default: ["Everyday Conversation", "Vocabulary Building"],
    },
    grammarMistakes: [grammarMistakeSchema],
    topicsStrugglingWith: {
      type: [String],
      default: [],
    },
    quizStats: {
      totalQuizzes: { type: Number, default: 0 },
      totalQuestions: { type: Number, default: 0 },
      correctAnswers: { type: Number, default: 0 },
      accuracy: { type: Number, default: 0 },
    },
    recentWeakWords: {
      type: [String],
      default: [],
    },
    lastQuizDate: {
      type: Date,
    },
  },
  { timestamps: true }
);

const LearningProfile = mongoose.model("LearningProfile", learningProfileSchema);
export default LearningProfile;

