import dotenv from "dotenv";
dotenv.config({});
import jwt from "jsonwebtoken";
import User from "../models/User.js";

export async function protectRoute(req, res, next) {
  try {
    const token = req.cookies.jwt;

    if (!token) {
      return res
        .status(401)
        .json({ message: "Unauthorized - No token provided" });
    }

    let decoded;
    try {
      decoded = jwt.verify(token, process.env.JWT_SECRET_KEY);
    } catch (err) {
      return res.status(401).json({ message: "Unauthorized - Invalid token" });
    }

    const user = await User.findById(decoded.userId).select("-password");

    if (!user) {
      return res.status(401).json({ message: "Unauthorized - User not found" });
    }

    // Check & update daily streak
    try {
      const now = new Date();
      const lastActive = user.lastActiveDate ? new Date(user.lastActiveDate) : null;

      if (lastActive) {
        const isSameDay =
          now.getFullYear() === lastActive.getFullYear() &&
          now.getMonth() === lastActive.getMonth() &&
          now.getDate() === lastActive.getDate();

        if (!isSameDay) {
          const yesterday = new Date(now);
          yesterday.setDate(now.getDate() - 1);
          const isConsecutive =
            yesterday.getFullYear() === lastActive.getFullYear() &&
            yesterday.getMonth() === lastActive.getMonth() &&
            yesterday.getDate() === lastActive.getDate();

          user.streak = isConsecutive ? (user.streak || 0) + 1 : 1;
          user.lastActiveDate = now;
          await User.updateOne(
            { _id: user._id },
            { $set: { streak: user.streak, lastActiveDate: now } }
          );
        }
      } else {
        user.streak = 1;
        user.lastActiveDate = now;
        await User.updateOne(
          { _id: user._id },
          { $set: { streak: 1, lastActiveDate: now } }
        );
      }
    } catch (streakErr) {
      console.warn("Streak update error:", streakErr.message);
    }

    req.user = user;
    next();
  } catch (error) {
    console.error("Error in protectRoute middleware", error);
    return res.status(500).json({ message: "Internal Server Error" });
  }
}
