import mongoose from "mongoose";

const vocabularySchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: "User",
      required: true,
    },
    word: {
      type: String,
      required: true,
    },
    translation: {
      type: String,
    },
    originalContext: {
        type: String
    },
    embedding: {
        type: [Number],
        default: [],
    },
    masteryLevel: {
        type: Number,
        default: 0,
        min: 0,
        max: 5,
    },
    mistakeCount: {
        type: Number,
        default: 0,
    },
    correctCount: {
        type: Number,
        default: 0,
    },
    isWeak: {
        type: Boolean,
        default: false,
    },
    lastReviewedAt: {
        type: Date,
    },
  },
  { timestamps: true }
);

const Vocabulary = mongoose.model("Vocabulary", vocabularySchema);

export default Vocabulary;
