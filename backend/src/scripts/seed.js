import mongoose from "mongoose";
import dotenv from "dotenv";
import User from "../models/User.js";
import { connectDB } from "../lib/db.js";

dotenv.config();

const seedData = async () => {
    try {
        await connectDB();
        
        console.log("Connected to DB, clearing old seed data...");
        // Delete users matching our seed emails
        const seedEmails = [];
        for(let i=1; i<=5; i++) {
            seedEmails.push(`student${i}@gmail.com`);
            seedEmails.push(`mentor${i}@gmail.com`);
        }
        await User.deleteMany({ email: { $in: seedEmails } });

        console.log("Creating students...");
        const students = [];
        for (let i = 1; i <= 5; i++) {
            students.push({
                fullName: `Student User ${i}`,
                email: `student${i}@gmail.com`,
                password: "password123", // Will be hashed by pre-save hook
                role: "student",
                isOnboarded: true,
                bio: `Hi, I am student ${i} and I want to learn Spanish!`,
                nativeLanguage: "English",
                spokenLanguages: [
                    { language: "English", proficiency: "Native" },
                    ...(i % 2 === 0 ? [{ language: "Hindi", proficiency: "Fluent" }] : []),
                    ...(i % 3 === 0 ? [{ language: "French", proficiency: "Conversational" }] : []),
                ],
                learningLanguage: "Spanish",
                proficiencyLevel: i === 1 ? "Beginner" : i === 2 ? "Intermediate" : "Beginner",
                location: "New York, USA",
                profilePic: `https://ui-avatars.com/api/?name=Student+${i}&background=random&color=fff&size=200`
            });
        }

        console.log("Creating mentors...");
        const mentors = [];
        for (let i = 1; i <= 5; i++) {
            mentors.push({
                fullName: `Mentor User ${i}`,
                email: `mentor${i}@gmail.com`,
                password: "password123", // Will be hashed by pre-save hook
                role: "mentor",
                isOnboarded: true,
                bio: `Hello! I am mentor ${i}. I have 5 years of experience teaching Spanish.`,
                nativeLanguage: "Spanish",
                spokenLanguages: [
                    { language: "Spanish", proficiency: "Native" },
                    { language: "English", proficiency: "Fluent" },
                ],
                learningLanguage: "English",
                proficiencyLevel: "Advanced",
                location: "Madrid, Spain",
                hourlyRate: 10 + i * 5,
                profilePic: `https://ui-avatars.com/api/?name=Mentor+${i}&background=random&color=fff&size=200`
            });
        }

        // We must use create or save() to trigger the pre-save hook for password hashing
        for (const student of students) {
            await User.create(student);
        }
        for (const mentor of mentors) {
            await User.create(mentor);
        }

        console.log("Successfully seeded 5 students and 5 mentors!");
        process.exit(0);
    } catch (error) {
        console.error("Error seeding database:", error);
        process.exit(1);
    }
};

seedData();
