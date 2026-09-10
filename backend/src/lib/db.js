import mongoose from "mongoose";

export const connectDB = async () => {
  try {
    const mongoUri = process.env.MONGO_URI;
    if (!mongoUri) {
      console.error("error in DB connection: MONGO_URI is not set in environment variables");
      return;
    }
    await mongoose.connect(mongoUri);
    console.log("DB connected successfully");
  } catch (error) {
    console.error("error in DB connection:", error.message || error);
  }
};
