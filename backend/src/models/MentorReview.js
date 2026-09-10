import mongoose from "mongoose";

const mentorReviewSchema = new mongoose.Schema(
  {
    mentorId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: "User",
      required: true,
      index: true,
    },
    studentId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: "User",
      required: true,
    },
    rating: {
      type: Number,
      required: true,
      min: 1,
      max: 5,
    },
    comment: {
      type: String,
      required: true,
    },
  },
  { timestamps: true }
);

// One review per student per mentor to prevent spam
mentorReviewSchema.index({ mentorId: 1, studentId: 1 }, { unique: true });

const MentorReview = mongoose.model("MentorReview", mentorReviewSchema);
export default MentorReview;

