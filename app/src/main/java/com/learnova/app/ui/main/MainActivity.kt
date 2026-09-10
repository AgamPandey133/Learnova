package com.learnova.app.ui.main

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.learnova.app.R
import com.learnova.app.data.remote.SocketManager
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.databinding.ActivityMainBinding
import com.learnova.app.ui.ai.AITutorFragment
import com.learnova.app.ui.call.CallActivity
import com.learnova.app.ui.chat.ChatListFragment
import com.learnova.app.ui.discover.DiscoverFragment
import com.learnova.app.ui.home.HomeFragment
import com.learnova.app.ui.notifications.NotificationsFragment
import com.learnova.app.ui.profile.ProfileFragment
import com.learnova.app.ui.vocabulary.VocabularyFragment
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    companion object {
        val TAB_HOME = R.id.nav_home
        val TAB_DISCOVER = R.id.nav_discover
        val TAB_CHAT = R.id.nav_chat
        val TAB_AI_TUTOR = R.id.nav_ai_tutor
        val TAB_VOCAB = R.id.nav_vocab
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            showFragment(HomeFragment())
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            val frag: Fragment = when (item.itemId) {
                R.id.nav_home -> HomeFragment()
                R.id.nav_discover -> DiscoverFragment()
                R.id.nav_chat -> ChatListFragment()
                R.id.nav_ai_tutor -> AITutorFragment()
                R.id.nav_vocab -> VocabularyFragment()
                else -> HomeFragment()
            }
            showFragment(frag)
            true
        }

        binding.btnNotifications.setOnClickListener {
            showFragment(NotificationsFragment())
        }

        binding.ivToolbarProfile.setOnClickListener {
            showFragment(ProfileFragment())
        }

        lifecycleScope.launch {
            LearnovaRepository.currentUser.collectLatest { user ->
                user ?: return@collectLatest
                binding.tvToolbarStreak.text = "🔥 ${user.streak}d"
                Glide.with(this@MainActivity)
                    .load(user.profilePic.ifBlank { "https://ui-avatars.com/api/?name=${user.fullName}" })
                    .circleCrop()
                    .into(binding.ivToolbarProfile)
            }
        }

        // Listen for incoming WebRTC calls globally
        lifecycleScope.launch {
            SocketManager.incomingCalls.collectLatest { call ->
                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle("Incoming Video Call")
                    .setMessage("${call.name} is calling you...")
                    .setCancelable(false)
                    .setPositiveButton("Answer") { _, _ ->
                        startActivity(Intent(this@MainActivity, CallActivity::class.java).apply {
                            putExtra(CallActivity.EXTRA_PEER_ID, call.from)
                            putExtra(CallActivity.EXTRA_PEER_NAME, call.name)
                            putExtra(CallActivity.EXTRA_INCOMING_SDP, call.sdp)
                            putExtra(CallActivity.EXTRA_INCOMING_SDP_TYPE, call.signalType)
                        })
                    }
                    .setNegativeButton("Decline") { _, _ ->
                        SocketManager.emitRejectCall(call.from)
                    }
                    .show()
            }
        }
    }

    fun selectTab(tabId: Int) {
        binding.bottomNav.selectedItemId = tabId
    }

    private fun showFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.mainFragmentContainer, fragment)
            .commit()
    }
}
