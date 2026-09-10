import User from "../models/User.js";
import jwt from "jsonwebtoken";
import crypto from "crypto";

export async function signup(req, res) {
  const { email, password, fullName } = req.body;

  try {
    if (!email || !password || !fullName) {
      return res.status(400).json({ message: "All fields are required" });
    }

    if (password.length < 6) {
      return res
        .status(400)
        .json({ message: "Password must be at least 6 characters" });
    }

    const emailRegex = /^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}$/;

    if (!emailRegex.test(email)) {
      return res.status(400).json({ message: "Please provide a valid email address." });
    }

    const existingUser = await User.findOne({ email });
    if (existingUser) {
      return res
        .status(400)
        .json({ message: "Email already exists, please use a diffrent one" });
    }

    // Generate initials avatar by default using ui-avatars
    const initialsAvatar = `https://ui-avatars.com/api/?name=${encodeURIComponent(fullName)}&background=random&color=fff&size=200`;

    const newUser = await User.create({
      email,
      fullName,
      password,
      profilePic: initialsAvatar,
      role: req.body.role || "student",
    });



    const token = jwt.sign(
      { userId: newUser._id },
      process.env.JWT_SECRET_KEY,
      {
        expiresIn: "7d",
      }
    );

    res.cookie("jwt", token, {
      maxAge: 7 * 24 * 60 * 60 * 1000,
      httpOnly: true, // prevent XSS attacks,
      sameSite: "strict", // prevent CSRF attacks
      secure: process.env.NODE_ENV === "production",
    });

    const fs = await import('fs');
    try {
        await fs.promises.appendFile('backend_error.log', `[${new Date().toISOString()}] New User Signed Up: ${newUser.email}\n`);
    } catch (logErr) {
        console.error("Logging error", logErr);
    }

    res.status(201).json({ success: true, user: newUser });
  } catch (error) {
    const fs = await import('fs');
    try {
         await fs.promises.appendFile('backend_error.log', `[${new Date().toISOString()}] Signup Error: ${error.stack}\n`);
    } catch (logErr) {
        console.error("Logging error", logErr);
    }
    console.log("Error in signup controller", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function login(req, res) {
  try {
    const { email, password } = req.body;

    console.log("Login attempt for email:", email);

    if (!email || !password) {
      console.log("Missing email or password");
      return res.status(400).json({ message: "All fields are required" });
    }

    const user = await User.findOne({ email });
    if (!user) {
      console.log("User not found for email:", email);
      return res.status(401).json({ message: "Invalid email or password" });
    }

    console.log("User found:", user._id);

    const isPasswordCorrect = await user.matchPassword(password);
    console.log("Password match result:", isPasswordCorrect);

    if (!isPasswordCorrect) {
      console.log("Password incorrect");
      return res.status(401).json({ message: "Invalid email or password" });
    }

    if (!process.env.JWT_SECRET_KEY) {
      console.error("JWT_SECRET_KEY is not defined in environment variables!");
      return res.status(500).json({ message: "Server configuration error: JWT secret missing" });
    }

    const token = jwt.sign({ userId: user._id }, process.env.JWT_SECRET_KEY, {
      expiresIn: "7d",
    });

    console.log("Token generated successfully");

    res.cookie("jwt", token, {
      maxAge: 7 * 24 * 60 * 60 * 1000,
      httpOnly: true, // prevent XSS attacks,
      sameSite: "strict", // prevent CSRF attacks
      secure: process.env.NODE_ENV === "production",
    });

    const userResponse = user.toObject();
    delete userResponse.password;

    res.status(200).json({ success: true, user: userResponse });
  } catch (error) {
    console.error("Error in login controller:", error);
    const fs = await import("fs");
    try {
      await fs.promises.appendFile(
        "backend_error.log",
        `[${new Date().toISOString()}] Login Error: ${error.stack || error}\n`
      );
    } catch (logErr) {
      console.error("Logging error", logErr);
    }
    res.status(500).json({
      message: process.env.NODE_ENV === "development" ? (error.message || "Internal Server Error") : "Internal Server Error",
    });
  }
}

export function logout(req, res) {
  res.clearCookie("jwt");
  res.status(200).json({ success: true, message: "Logout successful" });
}

export async function onboard(req, res) {
  try {
    const userId = req.user._id;

    const { fullName, bio, nativeLanguage, spokenLanguages, learningLanguage, location, proficiencyLevel } =
      req.body;

    const resolvedNative =
      (spokenLanguages && spokenLanguages.length > 0 && spokenLanguages[0].language) ||
      nativeLanguage;

    if (
      !fullName ||
      !bio ||
      (!resolvedNative && (!spokenLanguages || spokenLanguages.length === 0)) ||
      !learningLanguage ||
      !location
    ) {
      return res.status(400).json({
        message: "All fields are required",
        missingFields: [
          !fullName && "fullName",
          !bio && "bio",
          !resolvedNative && "nativeLanguage",
          !learningLanguage && "learningLanguage",
          !location && "location",
        ].filter(Boolean),
      });
    }

    const normalizedSpoken = Array.isArray(spokenLanguages) && spokenLanguages.length > 0
      ? spokenLanguages
      : [{ language: resolvedNative, proficiency: "Native" }];

    const updatedUser = await User.findByIdAndUpdate(
      userId,
      {
        ...req.body,
        nativeLanguage: resolvedNative,
        spokenLanguages: normalizedSpoken,
        learningLanguage,
        ...(proficiencyLevel && { proficiencyLevel }),
        isOnboarded: true,
      },
      { new: true }
    );

    if (!updatedUser)
      return res.status(404).json({ message: "User not found" });

    res.status(200).json({ success: true, user: updatedUser });
  } catch (error) {
    console.error("Onboarding error:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function forgotPassword(req, res) {
  try {
    const { email } = req.body;
    
    if (!email) {
      return res.status(400).json({ message: "Email is required" });
    }

    const emailRegex = /^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}$/;
    if (!emailRegex.test(email)) {
      return res.status(400).json({ message: "Please provide a valid email address." });
    }

    const user = await User.findOne({ email });
    if (!user) {
      // Keep message consistent to prevent user enumeration attacks
      return res.status(200).json({ success: true, message: "If an account exists with that email, a reset link has been sent." });
    }

    // Generate secure random reset token
    const rawToken = crypto.randomBytes(32).toString("hex");
    const hashedToken = crypto.createHash("sha256").update(rawToken).digest("hex");

    user.resetPasswordToken = hashedToken;
    user.resetPasswordExpires = new Date(Date.now() + 60 * 60 * 1000); // 1 hour
    await user.save();

    const resetLink = `http://localhost:5173/forgot-password?token=${rawToken}&email=${encodeURIComponent(email)}`;
    console.log(`\n\n--- PASSWORD RESET LINK GENERATED ---`);
    console.log(`To: ${email}`);
    console.log(`Reset Link: ${resetLink}`);
    console.log(`--------------------------------------\n\n`);

    res.status(200).json({
      success: true,
      message: "Reset link generated! (Check terminal console in dev mode)",
      devLink: process.env.NODE_ENV !== "production" ? resetLink : undefined,
    });
  } catch (error) {
    console.error("Forgot password error:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
}

export async function resetPassword(req, res) {
  try {
    const { token, email, newPassword } = req.body;
    if (!token || !email || !newPassword) {
      return res.status(400).json({ message: "All fields are required" });
    }

    if (newPassword.length < 6) {
      return res.status(400).json({ message: "Password must be at least 6 characters" });
    }

    const hashedToken = crypto.createHash("sha256").update(token).digest("hex");
    const user = await User.findOne({
      email,
      resetPasswordToken: hashedToken,
      resetPasswordExpires: { $gt: new Date() },
    });

    if (!user) {
      return res.status(400).json({ message: "Invalid or expired password reset link" });
    }

    user.password = newPassword;
    user.resetPasswordToken = undefined;
    user.resetPasswordExpires = undefined;
    await user.save(); // triggers pre-save bcrypt hash

    res.status(200).json({ success: true, message: "Password successfully updated! You can now log in." });
  } catch (error) {
    console.error("Reset password error:", error);
    res.status(500).json({ message: "Internal Server Error" });
  }
}
