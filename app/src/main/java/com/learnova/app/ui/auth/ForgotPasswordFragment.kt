package com.learnova.app.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.learnova.app.databinding.FragmentForgotPasswordBinding

class ForgotPasswordFragment : Fragment() {

    private var _binding: FragmentForgotPasswordBinding? = null
    private val binding get() = _binding!!
    private val viewModel: AuthViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentForgotPasswordBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnRequestReset.setOnClickListener {
            val email = binding.etEmail.text?.toString()?.trim().orEmpty()
            if (email.isNotBlank()) {
                viewModel.forgotPassword(email)
            }
        }

        binding.btnConfirmReset.setOnClickListener {
            val email = binding.etEmail.text?.toString()?.trim().orEmpty()
            val token = binding.etToken.text?.toString()?.trim().orEmpty()
            val newPass = binding.etNewPassword.text?.toString().orEmpty()
            if (email.isNotBlank() && token.isNotBlank() && newPass.length >= 6) {
                viewModel.resetPassword(token, email, newPass)
            }
        }

        viewModel.resetStatus.observe(viewLifecycleOwner) { status ->
            if (!status.isNullOrBlank()) {
                binding.tvStatus.text = status
                binding.tvStatus.visibility = View.VISIBLE
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
