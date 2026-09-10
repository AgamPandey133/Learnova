import mongoose from "mongoose"; 
import bcrypt from "bcryptjs";

const userSchema = new mongoose.Schema({
    fullName: {
        type: String,
        required: true,
    },
    email: {
        type: String,
        required: true,
        unique: true,
    },
    password: {
        type: String,
        required: true,
        minlength: 6,
    },
    bio: {
        type: String,
        default: "",
    },
    profilePic: {
        type: String,
        default: "",
    },
    nativeLanguage: {
        type: String,
        default: "",
    },
    spokenLanguages: [
        {
            language: {
                type: String,
                required: true,
            },
            proficiency: {
                type: String,
                enum: ["Native", "Fluent", "Conversational", "Basic"],
                default: "Native",
            },
        },
    ],
    learningLanguage: {
        type: String,
        default: "",
    },
    location: {
        type: String,
        default: "",
    },
    isOnboarded: {
        type: Boolean,
        default: false,
    },
    friends: [
        {
            type: mongoose.Schema.Types.ObjectId,
            ref: "User",
        },
    ],
    role: {
        type: String,
        enum: ["student", "mentor"],
        default: "student",
    },
    hourlyRate: {
        type: Number,
        default: 0,
    },
    resetPasswordToken: {
        type: String,
    },
    resetPasswordExpires: {
        type: Date,
    },
    streak: {
        type: Number,
        default: 1,
    },
    lastActiveDate: {
        type: Date,
        default: Date.now,
    },
    proficiencyLevel: {
        type: String,
        default: "Beginner",
    },
    learningGoals: {
        type: [String],
        default: ["Everyday Conversation"],
    },
    availability: {
        type: String,
        default: "Flexible",
    },
    communicationStyle: {
        type: String,
        default: "Text & Voice Notes",
    },
},
    { timestamps: true });

userSchema.pre("save", async function (next) {
    // Keep spokenLanguages and nativeLanguage in sync
    if (this.spokenLanguages && this.spokenLanguages.length > 0) {
        if (!this.nativeLanguage) {
            this.nativeLanguage = this.spokenLanguages[0].language;
        }
    } else if (this.nativeLanguage) {
        this.spokenLanguages = [{ language: this.nativeLanguage, proficiency: "Native" }];
    }

    if (!this.isModified('password')) return next();
    try {
        const salt = await bcrypt.genSalt(10);
        this.password = await bcrypt.hash(this.password, salt);
        next();
    } catch (error) {
        next(error);
    }
})
userSchema.methods.matchPassword = async function (enteredPass) {
    if (!enteredPass || !this.password) return false;
    try {
        const isCorrect = await bcrypt.compare(String(enteredPass), String(this.password));
        return isCorrect;
    } catch (error) {
        console.error("Error comparing passwords:", error);
        return false;
    }
}

const User = mongoose.model("User", userSchema);

export default User;