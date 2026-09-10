package com.learnova.app.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.learnova.app.R
import com.learnova.app.databinding.ActivityAuthBinding
import com.learnova.app.ui.main.MainActivity

class AuthActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAuthBinding
    val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            showFragment(LoginFragment(), addToBackStack = false)
        }

        viewModel.authState.observe(this) { state ->
            when (state) {
                is AuthViewModel.AuthState.Checking -> {
                    binding.splashOverlay.visibility = View.VISIBLE
                }
                is AuthViewModel.AuthState.Unauthenticated -> {
                    binding.splashOverlay.visibility = View.GONE
                }
                is AuthViewModel.AuthState.Authenticated -> {
                    binding.splashOverlay.visibility = View.GONE
                    val dest = if (state.user.isOnboarded) {
                        MainActivity::class.java
                    } else {
                        OnboardingActivity::class.java
                    }
                    startActivity(Intent(this, dest))
                    finish()
                }
                is AuthViewModel.AuthState.Error -> {
                    binding.splashOverlay.visibility = View.GONE
                }
                else -> Unit
            }
        }

        viewModel.checkSession()
    }

    fun showFragment(fragment: Fragment, addToBackStack: Boolean = true) {
        val tx = supportFragmentManager.beginTransaction()
            .replace(R.id.authContainer, fragment)
        if (addToBackStack) tx.addToBackStack(null)
        tx.commit()
    }
}
