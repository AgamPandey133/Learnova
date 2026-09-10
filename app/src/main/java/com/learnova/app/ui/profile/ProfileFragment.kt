package com.learnova.app.ui.profile

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.learnova.app.data.model.SpokenLanguage
import com.learnova.app.data.model.UpdateProfileRequest
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.databinding.FragmentProfileBinding
import com.learnova.app.ui.auth.AuthActivity
import com.learnova.app.util.ApiResult
import com.learnova.app.util.Constants
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!
    private var selectedImageFile: File? = null

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        try {
            val file = File(requireContext().cacheDir, "profile_${System.currentTimeMillis()}.jpg")
            requireContext().contentResolver.openInputStream(uri)?.use { inp ->
                FileOutputStream(file).use { out -> inp.copyTo(out) }
            }
            selectedImageFile = file
            Glide.with(this).load(uri).circleCrop().into(binding.ivAvatar)
        } catch (_: Exception) {}
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val user = LearnovaRepository.currentUser.value
        binding.tvName.text = user?.fullName.orEmpty()
        binding.tvEmailRole.text = "${user?.email.orEmpty()} • ${user?.role?.uppercase() ?: "STUDENT"}"
        binding.etBio.setText(user?.bio.orEmpty())
        binding.etLocation.setText(user?.location.orEmpty())

        if (user?.role == "mentor") {
            binding.tilHourlyRate.visibility = View.VISIBLE
            binding.etHourlyRate.setText(user.hourlyRate.toInt().toString())
        }

        Glide.with(this)
            .load(user?.profilePic?.ifBlank { "https://ui-avatars.com/api/?name=${user.fullName}" })
            .circleCrop()
            .into(binding.ivAvatar)

        binding.spinnerLearningLang.adapter = ArrayAdapter(
            requireContext(), android.R.layout.simple_spinner_dropdown_item, Constants.LANGUAGES
        )
        val langIdx = Constants.LANGUAGES.indexOf(user?.learningLanguage).coerceAtLeast(0)
        binding.spinnerLearningLang.setSelection(langIdx)

        binding.spinnerProficiency.adapter = ArrayAdapter(
            requireContext(), android.R.layout.simple_spinner_dropdown_item, Constants.LEARNING_PROFICIENCIES
        )
        val profIdx = Constants.LEARNING_PROFICIENCIES.indexOf(user?.proficiencyLevel).coerceAtLeast(0)
        binding.spinnerProficiency.setSelection(profIdx)

        binding.btnChangePhoto.setOnClickListener { pickImage.launch("image/*") }

        binding.btnSaveProfile.setOnClickListener {
            saveProfile()
        }

        binding.btnLogout.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                LearnovaRepository.logout()
                startActivity(Intent(requireContext(), AuthActivity::class.java))
                activity?.finish()
            }
        }

        loadBookings()
    }

    private fun saveProfile() {
        val user = LearnovaRepository.currentUser.value ?: return
        binding.btnSaveProfile.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            var picUrl = user.profilePic
            selectedImageFile?.let { file ->
                val up = LearnovaRepository.uploadImage(file)
                if (up is ApiResult.Success) picUrl = up.data.imageUrl
            }

            val spoken = user.spokenLanguages.ifEmpty {
                listOf(SpokenLanguage(user.nativeLanguage.ifBlank { "English" }, "Native"))
            }
            val req = UpdateProfileRequest(
                bio = binding.etBio.text.toString().trim(),
                hourlyRate = binding.etHourlyRate.text?.toString()?.toDoubleOrNull() ?: user.hourlyRate,
                nativeLanguage = spoken.first().language,
                spokenLanguages = spoken,
                learningLanguage = binding.spinnerLearningLang.selectedItem.toString(),
                location = binding.etLocation.text.toString().trim(),
                profilePic = picUrl,
                proficiencyLevel = binding.spinnerProficiency.selectedItem.toString(),
                learningGoals = user.learningGoals.ifEmpty { listOf("Everyday Conversation") },
                availability = user.availability,
                communicationStyle = user.communicationStyle
            )
            val res = LearnovaRepository.updateProfile(req)
            if (!isAdded) return@launch
            binding.btnSaveProfile.isEnabled = true
            when (res) {
                is ApiResult.Success -> Toast.makeText(requireContext(), "Profile updated!", Toast.LENGTH_SHORT).show()
                is ApiResult.Error -> Toast.makeText(requireContext(), res.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadBookings() {
        viewLifecycleOwner.lifecycleScope.launch {
            val res = LearnovaRepository.getMyBookings()
            if (!isAdded) return@launch
            binding.tvBookingsList.text = when (res) {
                is ApiResult.Success -> {
                    if (res.data.isEmpty()) "No booked sessions yet."
                    else res.data.joinToString("\n\n") { b ->
                        val mentorName = b.mentorId?.fullName ?: "Mentor"
                        val studentName = b.studentId?.fullName ?: "Student"
                        "📅 ${b.date} at ${b.time} (${b.duration}m)\nMentor: $mentorName • Student: $studentName\nGoal: ${b.goal} • Status: ${b.status.uppercase()}"
                    }
                }
                is ApiResult.Error -> "Could not load bookings."
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
