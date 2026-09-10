package com.learnova.app.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.learnova.app.data.local.PrefsManager
import com.learnova.app.data.remote.RetrofitClient
import com.learnova.app.databinding.FragmentLoginBinding

class LoginFragment : Fragment() {

    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!
    private val viewModel: AuthViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnLogin.setOnClickListener {
            val email = binding.etEmail.text?.toString()?.trim().orEmpty()
            val password = binding.etPassword.text?.toString().orEmpty()
            if (email.isBlank() || password.isBlank()) {
                showError("Please enter both email and password")
                return@setOnClickListener
            }
            binding.tvError.visibility = View.GONE
            viewModel.login(email, password)
        }

        binding.tvGoToSignup.setOnClickListener {
            (activity as? AuthActivity)?.showFragment(SignUpFragment())
        }

        binding.tvForgotPassword.setOnClickListener {
            (activity as? AuthActivity)?.showFragment(ForgotPasswordFragment())
        }

        binding.btnServerSettings.setOnClickListener {
            showServerUrlDialog()
        }

        viewModel.authState.observe(viewLifecycleOwner) { state ->
            val loading = state is AuthViewModel.AuthState.Loading
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            binding.btnLogin.isEnabled = !loading
            if (state is AuthViewModel.AuthState.Error) {
                showError(state.message)
            }
        }
    }

    private fun showError(msg: String) {
        binding.tvError.text = msg
        binding.tvError.visibility = View.VISIBLE
    }

    private fun showServerUrlDialog() {
        val input = EditText(requireContext()).apply {
            setText(PrefsManager.baseUrl)
            hint = "http://10.0.2.2:5001/"
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Backend Server URL")
            .setMessage("Use http://10.0.2.2:5001/ for Android Emulator, or your PC's LAN IP (e.g. http://192.168.1.10:5001/) on a physical device.")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val url = input.text.toString().trim()
                if (url.startsWith("http")) {
                    PrefsManager.baseUrl = url
                    RetrofitClient.rebuildIfNeeded()
                    Toast.makeText(requireContext(), "Server URL updated", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(requireContext(), "URL must start with http:// or https://", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
