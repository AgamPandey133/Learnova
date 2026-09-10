import express from "express";
import { protectRoute } from "../middleware/auth.middleware.js";
import {
  acceptFriendRequest,
  rejectFriendRequest,
  cancelFriendRequest,
  getFriendRequests,
  getMyFriends,
  getOutgoingFriendReqs,
  getRecommendedUsers,
  sendFriendRequest,
  updateProfile,
  getMentors,
  bookMentor,
  getMyBookings,
  cancelBooking,
  createMentorReview,
  getMentorReviews,
} from "../controllers/user.controller.js";

const router = express.Router();

// apply auth middleware to all routes
router.use(protectRoute);

router.get("/", getRecommendedUsers);
router.get("/friends", getMyFriends);

router.post("/friend-request/:id", sendFriendRequest);
router.put("/friend-request/:id/accept", acceptFriendRequest);
router.put("/friend-request/:id/reject", rejectFriendRequest);
router.delete("/friend-request/:id/cancel", cancelFriendRequest);

router.get("/friend-requests", getFriendRequests);
router.get("/outgoing-friend-requests", getOutgoingFriendReqs);

router.put("/profile", updateProfile);
router.get("/mentors", getMentors);
router.post("/mentors/:id/book", bookMentor);
router.get("/mentors/:id/reviews", getMentorReviews);
router.post("/mentors/:id/reviews", createMentorReview);

router.get("/bookings", getMyBookings);
router.put("/bookings/:id/cancel", cancelBooking);

export default router;
