import User from "../models/User.js";
import FriendRequest from "../models/FriendRequest.js";
import Message from "../models/Message.js";
import Booking from "../models/Booking.js";
import MentorReview from "../models/MentorReview.js";
import { getReceiverSocketId, io } from "../lib/socket.js";

function calculateCompatibility(currentUser, candidate) {
  let score = 0;
  const highlights = [];

  // Extract all spoken languages for current user & candidate
  const mySpokenList = (
    Array.isArray(currentUser.spokenLanguages) && currentUser.spokenLanguages.length > 0
      ? currentUser.spokenLanguages.map((s) => (typeof s === "string" ? s : s.language))
      : [currentUser.nativeLanguage]
  )
    .filter(Boolean)
    .map((l) => l.toLowerCase().trim());

  const theirSpokenList = (
    Array.isArray(candidate.spokenLanguages) && candidate.spokenLanguages.length > 0
      ? candidate.spokenLanguages.map((s) => (typeof s === "string" ? s : s.language))
      : [candidate.nativeLanguage]
  )
    .filter(Boolean)
    .map((l) => l.toLowerCase().trim());

  const myLearning = (currentUser.learningLanguage || "").toLowerCase().trim();
  const theirLearning = (candidate.learningLanguage || "").toLowerCase().trim();

  // 1. Language Tandem Match (Max 45 points)
  const candidateSpeaksMyTarget = myLearning && theirSpokenList.includes(myLearning);
  const iSpeakCandidateTarget = theirLearning && mySpokenList.includes(theirLearning);

  if (candidateSpeaksMyTarget && iSpeakCandidateTarget) {
    score += 45;
    highlights.push("100% Tandem Exchange");
  } else if (myLearning && theirLearning && myLearning === theirLearning) {
    score += 25;
    highlights.push(`Both learning ${candidate.learningLanguage || currentUser.learningLanguage}`);
  } else if (candidateSpeaksMyTarget || iSpeakCandidateTarget) {
    score += 25;
    const matchLang = candidateSpeaksMyTarget ? currentUser.learningLanguage : candidate.learningLanguage;
    highlights.push(`Language Match (${matchLang})`);
  }

  // 2. Proficiency Match (Max 20 points)
  const myProf = currentUser.proficiencyLevel || "Beginner";
  const theirProf = candidate.proficiencyLevel || "Beginner";
  if (myProf === theirProf) {
    score += 20;
    highlights.push(`Level: ${myProf}`);
  } else {
    score += 10;
  }

  // 3. Shared Learning Goals (Max 15 points)
  const myGoals = Array.isArray(currentUser.learningGoals) ? currentUser.learningGoals : [];
  const theirGoals = Array.isArray(candidate.learningGoals) ? candidate.learningGoals : [];
  const sharedGoals = myGoals.filter((g) => theirGoals.includes(g));
  if (sharedGoals.length > 0) {
    const goalPoints = Math.min(15, sharedGoals.length * 5);
    score += goalPoints;
    highlights.push(sharedGoals[0]);
  } else {
    score += 5;
  }

  // 4. Availability Overlap (Max 10 points)
  const myAvail = currentUser.availability || "Flexible";
  const theirAvail = candidate.availability || "Flexible";
  if (myAvail === "Flexible" || theirAvail === "Flexible" || myAvail === theirAvail) {
    score += 10;
    highlights.push(myAvail === theirAvail ? `${myAvail} schedule` : "Flexible schedule");
  } else {
    score += 3;
  }

  // 5. Preferred Communication Style (Max 10 points)
  const myStyle = currentUser.communicationStyle || "Text & Voice Notes";
  const theirStyle = candidate.communicationStyle || "Text & Voice Notes";
  if (myStyle === theirStyle) {
    score += 10;
    highlights.push(myStyle);
  } else {
    score += 5;
  }

  return {
    score: Math.min(100, Math.max(20, score)),
    highlights: highlights.slice(0, 3),
  };
}

export async function getRecommendedUsers(req, res) {
  try {
    const currentUserId = req.user.id;
    const currentUser = req.user;

    const recommendedUsers = await User.find({
      $and: [
        { _id: { $ne: currentUserId } }, // exclude current user
        { _id: { $nin: currentUser.friends } }, // exclude current user's friends
        { isOnboarded: true },
        { role: { $ne: "mentor" } }, // exclude mentors from new learners
      ],
    }).select("-password");

    // Compute transparent weighted compatibility score for each user
    const scoredUsers = recommendedUsers.map((candidate) => {
      const match = calculateCompatibility(currentUser, candidate);
      const userObj = candidate.toObject();
      return {
        ...userObj,
        compatibilityScore: match.score,
        matchHighlights: match.highlights,
      };
    });

    // Sort descending by highest compatibility
    scoredUsers.sort((a, b) => b.compatibilityScore - a.compatibilityScore);

    res.status(200).json(scoredUsers);
  } catch (error) {
    console.error("Error in getRecommendedUsers controller", error.message);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function getMyFriends(req, res) {
  try {
    const user = await User.findById(req.user.id)
      .select("friends")
      .populate(
        "friends",
        "fullName profilePic nativeLanguage learningLanguage"
      );

    res.status(200).json(user.friends);
  } catch (error) {
    console.error("Error in getMyFriends controller", error.message);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function sendFriendRequest(req, res) {
  try {
    const myId = req.user.id;
    const { id: recipientId } = req.params;

    // prevent sending req to yourself
    if (myId === recipientId) {
      return res
        .status(400)
        .json({ message: "You can't send friend request to yourself" });
    }

    const recipient = await User.findById(recipientId);
    if (!recipient) {
      return res.status(404).json({ message: "Recipient not found" });
    }

    // check if user is already friends
    if (recipient.friends.includes(myId)) {
      return res
        .status(400)
        .json({ message: "You are already friends with this user" });
    }

    // check if a req already exists
    const existingRequest = await FriendRequest.findOne({
      $or: [
        { sender: myId, recipient: recipientId },
        { sender: recipientId, recipient: myId },
      ],
    });

    if (existingRequest) {
      return res
        .status(400)
        .json({
          message: "A friend request already exists between you and this user",
        });
    }

    const friendRequest = await FriendRequest.create({
      sender: myId,
      recipient: recipientId,
    });

    res.status(201).json(friendRequest);
  } catch (error) {
    console.error("Error in sendFriendRequest controller", error.message);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function acceptFriendRequest(req, res) {
  try {
    const { id: requestId } = req.params;

    const friendRequest = await FriendRequest.findById(requestId);

    if (!friendRequest) {
      return res.status(404).json({ message: "Friend request not found" });
    }

    // Verify the current user is the recipient
    if (friendRequest.recipient.toString() !== req.user.id) {
      return res
        .status(403)
        .json({ message: "You are not authorized to accept this request" });
    }

    friendRequest.status = "accepted";
    await friendRequest.save();

    // add each user to the other's friends array
    // $addToSet: adds elements to an array only if they do not already exist.
    await User.findByIdAndUpdate(friendRequest.sender, {
      $addToSet: { friends: friendRequest.recipient },
    });

    await User.findByIdAndUpdate(friendRequest.recipient, {
      $addToSet: { friends: friendRequest.sender },
    });

    res.status(200).json({ message: "Friend request accepted" });
  } catch (error) {
    console.log("Error in acceptFriendRequest controller", error.message);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function rejectFriendRequest(req, res) {
  try {
    const { id: requestId } = req.params;
    const friendRequest = await FriendRequest.findById(requestId);

    if (!friendRequest) {
      return res.status(404).json({ message: "Friend request not found" });
    }

    if (friendRequest.recipient.toString() !== req.user.id) {
      return res
        .status(403)
        .json({ message: "You are not authorized to reject this request" });
    }

    friendRequest.status = "rejected";
    await friendRequest.save();

    res.status(200).json({ message: "Friend request declined" });
  } catch (error) {
    console.error("Error in rejectFriendRequest controller", error.message);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function cancelFriendRequest(req, res) {
  try {
    const { id: targetId } = req.params;
    const myId = req.user.id;

    // Delete pending request sent to targetId (recipient ID or request ID)
    const deleted = await FriendRequest.findOneAndDelete({
      $or: [
        { sender: myId, recipient: targetId, status: "pending" },
        { _id: targetId, sender: myId, status: "pending" },
      ],
    });

    if (!deleted) {
      return res.status(404).json({ message: "Pending request not found" });
    }

    res.status(200).json({ message: "Friend request cancelled" });
  } catch (error) {
    console.error("Error in cancelFriendRequest controller", error.message);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function getFriendRequests(req, res) {
  try {
    const incomingReqs = await FriendRequest.find({
      recipient: req.user.id,
      status: "pending",
    }).populate(
      "sender",
      "fullName profilePic nativeLanguage learningLanguage"
    );

    const acceptedReqs = await FriendRequest.find({
      sender: req.user.id,
      status: "accepted",
    }).populate("recipient", "fullName profilePic");

    res.status(200).json({ incomingReqs, acceptedReqs });
  } catch (error) {
    console.log("Error in getPendingFriendRequests controller", error.message);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function getOutgoingFriendReqs(req, res) {
  try {
    const outgoingRequests = await FriendRequest.find({
      sender: req.user.id,
      status: "pending",
    }).populate(
      "recipient",
      "fullName profilePic nativeLanguage learningLanguage"
    );

    res.status(200).json(outgoingRequests);
  } catch (error) {
    console.log("Error in getOutgoingFriendReqs controller", error.message);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function updateProfile(req, res) {
  try {
    const userId = req.user.id;
    const {
      bio,
      hourlyRate,
      nativeLanguage,
      spokenLanguages,
      learningLanguage,
      location,
      profilePic,
      proficiencyLevel,
      learningGoals,
      availability,
      communicationStyle,
    } = req.body;

    const resolvedNative =
      (spokenLanguages && spokenLanguages.length > 0 && spokenLanguages[0].language) ||
      nativeLanguage;

    const normalizedSpoken = Array.isArray(spokenLanguages) && spokenLanguages.length > 0
      ? spokenLanguages
      : resolvedNative ? [{ language: resolvedNative, proficiency: "Native" }] : undefined;

    const updateFields = {
      bio,
      hourlyRate,
      nativeLanguage: resolvedNative,
      learningLanguage,
      location,
      profilePic,
      ...(normalizedSpoken && { spokenLanguages: normalizedSpoken }),
      ...(proficiencyLevel && { proficiencyLevel }),
      ...(learningGoals && { learningGoals }),
      ...(availability && { availability }),
      ...(communicationStyle && { communicationStyle }),
    };

    const updatedUser = await User.findByIdAndUpdate(
      userId,
      updateFields,
      { new: true }
    ).select("-password");

    res.status(200).json(updatedUser);
  } catch (error) {
    console.error("Error in updateProfile:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function getMentors(req, res) {
  try {
    const mentors = await User.find({ role: "mentor", isOnboarded: true })
      .select("-password");

    // Fetch review aggregates for each mentor
    const mentorsWithRatings = await Promise.all(
      mentors.map(async (mentor) => {
        const reviews = await MentorReview.find({ mentorId: mentor._id });
        const reviewCount = reviews.length;
        const avgRating = reviewCount > 0
          ? Number((reviews.reduce((sum, r) => sum + r.rating, 0) / reviewCount).toFixed(1))
          : 5.0;

        const mentorObj = mentor.toObject();
        return {
          ...mentorObj,
          rating: avgRating,
          reviewCount,
        };
      })
    );

    res.status(200).json(mentorsWithRatings);
  } catch (error) {
    console.error("Error in getMentors:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function bookMentor(req, res) {
  try {
    const { id: mentorId } = req.params;
    const studentId = req.user.id;

    if (mentorId === studentId) {
      return res.status(400).json({ message: "You cannot book yourself" });
    }

    const mentor = await User.findById(mentorId);
    if (!mentor || mentor.role !== "mentor") {
      return res.status(404).json({ message: "Mentor not found" });
    }

    // Add each user to the other's friends array
    await User.findByIdAndUpdate(studentId, {
      $addToSet: { friends: mentorId },
    });

    await User.findByIdAndUpdate(mentorId, {
      $addToSet: { friends: studentId },
    });

    // Create booking confirmation record
    const { date, time, duration, goal } = req.body;
    const durationNum = parseInt(duration) || 60;
    const hourlyRate = mentor.hourlyRate || 0;
    const calculatedFee = Math.round((hourlyRate * durationNum) / 60);

    const booking = await Booking.create({
      studentId,
      mentorId,
      date: date || new Date().toISOString().split("T")[0],
      time: time || "14:00",
      duration: durationNum,
      fee: calculatedFee,
      goal: goal || "Conversation Practice",
      status: "confirmed",
    });

    const bookingSummary =
      `📅 Lesson Session Booked!\n` +
      `• Date: ${booking.date}\n` +
      `• Time: ${booking.time}\n` +
      `• Duration: ${booking.duration} minutes\n` +
      `• Fee: $${booking.fee}\n` +
      `• Learning Goal: ${booking.goal}\n` +
      `Looking forward to our session!`;

    const bookingMessage = new Message({
      senderId: studentId,
      receiverId: mentorId,
      text: bookingSummary,
    });
    await bookingMessage.save();

    const receiverSocketId = getReceiverSocketId(mentorId);
    if (receiverSocketId) {
      io.to(receiverSocketId).emit("newMessage", bookingMessage);
    }

    res.status(200).json({
      message: "Successfully booked session and connected!",
      booking,
    });
  } catch (error) {
    console.error("Error in bookMentor:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function getMyBookings(req, res) {
  try {
    const userId = req.user.id;
    const bookings = await Booking.find({
      $or: [{ studentId: userId }, { mentorId: userId }],
    })
      .populate("studentId", "fullName profilePic nativeLanguage learningLanguage")
      .populate("mentorId", "fullName profilePic hourlyRate nativeLanguage learningLanguage")
      .sort({ createdAt: -1 });

    res.status(200).json(bookings);
  } catch (error) {
    console.error("Error in getMyBookings:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function cancelBooking(req, res) {
  try {
    const { id: bookingId } = req.params;
    const userId = req.user.id;
    const { reason } = req.body;

    const booking = await Booking.findOne({
      _id: bookingId,
      $or: [{ studentId: userId }, { mentorId: userId }],
    });

    if (!booking) {
      return res.status(404).json({ message: "Booking not found or unauthorized" });
    }

    if (booking.status === "cancelled") {
      return res.status(400).json({ message: "Booking is already cancelled" });
    }

    booking.status = "cancelled";
    booking.cancellationReason = reason || "Cancelled by participant";
    await booking.save();

    res.status(200).json({ message: "Booking cancelled successfully", booking });
  } catch (error) {
    console.error("Error in cancelBooking:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function createMentorReview(req, res) {
  try {
    const { id: mentorId } = req.params;
    const studentId = req.user.id;
    const { rating, comment } = req.body;

    if (!rating || !comment || !comment.trim()) {
      return res.status(400).json({ message: "Rating and comment are required" });
    }

    if (mentorId === studentId) {
      return res.status(400).json({ message: "You cannot review yourself" });
    }

    const review = await MentorReview.findOneAndUpdate(
      { mentorId, studentId },
      { rating: Math.min(5, Math.max(1, Number(rating))), comment: comment.trim() },
      { new: true, upsert: true }
    );

    res.status(200).json({ message: "Review submitted successfully", review });
  } catch (error) {
    console.error("Error in createMentorReview:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function getMentorReviews(req, res) {
  try {
    const { id: mentorId } = req.params;
    const reviews = await MentorReview.find({ mentorId })
      .populate("studentId", "fullName profilePic")
      .sort({ createdAt: -1 });

    res.status(200).json(reviews);
  } catch (error) {
    console.error("Error in getMentorReviews:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
}
