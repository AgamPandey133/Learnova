package com.learnova.app.ui.auth

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.learnova.app.data.model.OnboardingRequest
import com.learnova.app.data.model.SpokenLanguage
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.databinding.ActivityOnboardingBinding
import com.learnova.app.ui.main.MainActivity
import com.learnova.app.util.Constants
import java.io.File
import java.io.FileOutputStream

class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding
    private val viewModel: AuthViewModel by viewModels()

    private val spokenLanguages = mutableListOf(SpokenLanguage("English", "Native"))
    private var profilePicUrl: String? = null
    private var selectedImageFile: File? = null

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        selectedImageFile = copyUriToTempFile(uri)
        Glide.with(this).load(uri).circleCrop().into(binding.ivAvatar)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val user = LearnovaRepository.currentUser.value
        binding.etFullName.setText(user?.fullName.orEmpty())
        binding.etBio.setText(user?.bio.orEmpty())
        binding.etLocation.setText(user?.location.orEmpty())
        profilePicUrl = user?.profilePic

        if (!profilePicUrl.isNullOrBlank()) {
            Glide.with(this).load(profilePicUrl).circleCrop().into(binding.ivAvatar)
        }

        val isMentor = user?.role == "mentor"
        binding.tvRoleBadge.text = if (isMentor) "🧑‍🏫 Mentor Profile Setup" else "🎒 Student Profile Setup"
        binding.tilHourlyRate.visibility = if (isMentor) View.VISIBLE else View.GONE

        if (!user?.spokenLanguages.isNullOrEmpty()) {
            spokenLanguages.clear()
            spokenLanguages.addAll(user!!.spokenLanguages)
        }
        renderSpokenChips()

        binding.spinnerLearningLang.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, Constants.LANGUAGES
        )
        binding.spinnerLearningLang.setSelection(Constants.LANGUAGES.indexOf("Spanish").coerceAtLeast(0))

        binding.spinnerLearningProficiency.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, Constants.LEARNING_PROFICIENCIES
        )

        binding.btnPickPhoto.setOnClickListener { pickImageLauncher.launch("image/*") }

        binding.btnRandomAvatar.setOnClickListener {
            val idx = (1..100).random()
            val url = "https://avatar.iran.liara.run/public/$idx.png"
            profilePicUrl = url
            selectedImageFile = null
            Glide.with(this).load(url).circleCrop().into(binding.ivAvatar)
        }

        binding.btnAddSpokenLang.setOnClickListener { showAddSpokenLanguageDialog() }

        binding.btnCompleteOnboarding.setOnClickListener {
            val fullName = binding.etFullName.text?.toString()?.trim().orEmpty()
            val bio = binding.etBio.text?.toString()?.trim().orEmpty()
            val location = binding.etLocation.text?.toString()?.trim().orEmpty()
            val learningLang = binding.spinnerLearningLang.selectedItem.toString()
            val proficiency = binding.spinnerLearningProficiency.selectedItem.toString()
            val hourlyRate = binding.etHourlyRate.text?.toString()?.toDoubleOrNull()

            if (fullName.isBlank() || bio.isBlank() || location.isBlank() || spokenLanguages.isEmpty()) {
                Toast.makeText(this, "Please fill all required fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            viewModel.completeOnboarding(
                OnboardingRequest(
                    fullName = fullName,
                    bio = bio,
                    nativeLanguage = spokenLanguages.first().language,
                    spokenLanguages = spokenLanguages.toList(),
                    learningLanguage = learningLang,
                    proficiencyLevel = proficiency,
                    location = location,
                    profilePic = profilePicUrl,
                    hourlyRate = if (isMentor) (hourlyRate ?: 15.0) else null
                ),
                selectedImageFile
            )
        }

        viewModel.authState.observe(this) { state ->
            val loading = state is AuthViewModel.AuthState.Loading
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            binding.btnCompleteOnboarding.isEnabled = !loading
            when (state) {
                is AuthViewModel.AuthState.Authenticated -> {
                    if (state.user.isOnboarded) {
                        startActivity(Intent(this, MainActivity::class.java))
                        finish()
                    }
                }
                is AuthViewModel.AuthState.Error -> {
                    Toast.makeText(this, state.message, Toast.LENGTH_LONG).show()
                }
                else -> Unit
            }
        }
    }

    private fun renderSpokenChips() {
        binding.chipGroupSpoken.removeAllViews()
        spokenLanguages.forEachIndexed { index, item ->
            val chip = Chip(this).apply {
                text = "${Constants.languageFlagEmoji(item.language)} ${item.language} (${item.proficiency})"
                isCloseIconVisible = spokenLanguages.size > 1
                setOnCloseIconClickListener {
                    spokenLanguages.removeAt(index)
                    renderSpokenChips()
                }
            }
            binding.chipGroupSpoken.addView(chip)
        }
    }

    private fun showAddSpokenLanguageDialog() {
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val langSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, Constants.LANGUAGES)
        }
        val profSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, Constants.SPOKEN_PROFICIENCIES)
        }
        container.addView(langSpinner)
        container.addView(profSpinner)

        MaterialAlertDialogBuilder(this)
            .setTitle("Add Spoken Language")
            .setView(container)
            .setPositiveButton("Add") { _, _ ->
                val lang = langSpinner.selectedItem.toString()
                val prof = profSpinner.selectedItem.toString()
                if (spokenLanguages.none { it.language.equals(lang, ignoreCase = true) }) {
                    spokenLanguages.add(SpokenLanguage(lang, prof))
                    renderSpokenChips()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun copyUriToTempFile(uri: Uri): File? {
        return try {
            val file = File(cacheDir, "avatar_${System.currentTimeMillis()}.jpg")
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output -> input.copyTo(output) }
            }
            file
        } catch (_: Exception) {
            null
        }
    }
}
