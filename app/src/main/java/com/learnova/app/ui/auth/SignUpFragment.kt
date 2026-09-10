package com.learnova.app.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.learnova.app.R
import com.learnova.app.databinding.FragmentSignupBinding

class SignUpFragment : Fragment() {

    private var _binding: FragmentSignupBinding? = null
    private val binding get() = _binding!!
    private val viewModel: AuthViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSignupBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnSignup.setOnClickListener {
            val fullName = binding.etFullName.text?.toString()?.trim().orEmpty()
            val email = binding.etEmail.text?.toString()?.trim().orEmpty()
            val password = binding.etPassword.text?.toString().orEmpty()
            val role = if (binding.toggleRole.checkedButtonId == R.id.btnRoleMentor) "mentor" else "student"

            if (fullName.isBlank() || email.isBlank() || password.length < 6) {
                binding.tvError.text = "All fields are required and password must be at least 6 characters."
                binding.tvError.visibility = View.VISIBLE
                return@setOnClickListener
            }

            binding.tvError.visibility = View.GONE
            viewModel.signup(fullName, email, password, role)
        }

        binding.tvGoToLogin.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        viewModel.authState.observe(viewLifecycleOwner) { state ->
            val loading = state is AuthViewModel.AuthState.Loading
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            binding.btnSignup.isEnabled = !loading
            if (state is AuthViewModel.AuthState.Error) {
                binding.tvError.text = state.message
                binding.tvError.visibility = View.VISIBLE
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
