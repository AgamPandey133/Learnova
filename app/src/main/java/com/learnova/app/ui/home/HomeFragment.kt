package com.learnova.app.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.learnova.app.data.remote.SocketManager
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.databinding.FragmentHomeBinding
import com.learnova.app.ui.call.CallActivity
import com.learnova.app.ui.chat.ChatActivity
import com.learnova.app.ui.discover.UserAdapter
import com.learnova.app.ui.main.MainActivity
import com.learnova.app.util.ApiResult
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private lateinit var friendsAdapter: UserAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        friendsAdapter = UserAdapter { b, user ->
            b.tvBadge.visibility = View.GONE
            b.tvLocationOrRating.visibility = View.GONE
            b.btnSecondaryAction.visibility = View.VISIBLE
            b.btnSecondaryAction.text = "Call"
            b.btnSecondaryAction.setOnClickListener {
                startActivity(Intent(requireContext(), CallActivity::class.java).apply {
                    putExtra(CallActivity.EXTRA_PEER_ID, user.id)
                    putExtra(CallActivity.EXTRA_PEER_NAME, user.fullName)
                })
            }
            b.btnPrimaryAction.text = "Chat"
            b.btnPrimaryAction.setOnClickListener {
                startActivity(Intent(requireContext(), ChatActivity::class.java).apply {
                    putExtra(ChatActivity.EXTRA_PEER_ID, user.id)
                    putExtra(ChatActivity.EXTRA_PEER_NAME, user.fullName)
                    putExtra(ChatActivity.EXTRA_PEER_PIC, user.profilePic)
                    putExtra(ChatActivity.EXTRA_PEER_LEARNING_LANG, user.learningLanguage)
                })
            }
        }

        binding.rvRecentFriends.layoutManager = LinearLayoutManager(requireContext())
        binding.rvRecentFriends.adapter = friendsAdapter

        binding.btnQuickAiTutor.setOnClickListener {
            (activity as? MainActivity)?.selectTab(MainActivity.TAB_AI_TUTOR)
        }
        binding.btnQuickDiscover.setOnClickListener {
            (activity as? MainActivity)?.selectTab(MainActivity.TAB_DISCOVER)
        }
        binding.swipeRefresh.setOnRefreshListener { loadDashboard() }

        viewLifecycleOwner.lifecycleScope.launch {
            SocketManager.onlineUsers.collectLatest { online ->
                // Refresh online dots
                friendsAdapter.submitList(cachedFriends, online)
            }
        }

        loadDashboard()
    }

    private var cachedFriends: List<com.learnova.app.data.model.UserDto> = emptyList()

    private fun loadDashboard() {
        binding.swipeRefresh.isRefreshing = true
        val user = LearnovaRepository.currentUser.value
        val firstName = user?.fullName?.split(" ")?.firstOrNull() ?: "Learner"
        val roleLabel = if (user?.role == "mentor") "Mentor" else "Student"
        val streak = user?.streak ?: 1

        binding.tvRoleChip.text = "🔥 $streak-Day Streak • $roleLabel"
        binding.tvWelcome.text = "Welcome back, $firstName!"
        binding.tvLanguageSubtitle.text = if (user?.role == "mentor") {
            "Teaching ${user.nativeLanguage} (\$${user.hourlyRate.toInt()}/hr) • Learning ${user.learningLanguage}"
        } else {
            "You speak ${user?.nativeLanguage ?: "English"} and you're learning ${user?.learningLanguage ?: "Spanish"}."
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val friendsRes = LearnovaRepository.getMyFriends()
            val vocabRes = LearnovaRepository.getWords()
            val profileRes = LearnovaRepository.getLearningProfile()
            val bookingsRes = LearnovaRepository.getMyBookings()

            if (!isAdded) return@launch
            binding.swipeRefresh.isRefreshing = false

            if (friendsRes is ApiResult.Success) {
                cachedFriends = friendsRes.data
                binding.tvFriendsCount.text = friendsRes.data.size.toString()
                binding.tvEmptyFriends.visibility = if (friendsRes.data.isEmpty()) View.VISIBLE else View.GONE
                friendsAdapter.submitList(friendsRes.data.take(5), SocketManager.onlineUsers.value)
            }

            if (vocabRes is ApiResult.Success) {
                binding.tvVocabCount.text = vocabRes.data.size.toString()
            }

            if (profileRes is ApiResult.Success) {
                val prof = profileRes.data.profile?.proficiencyLevel ?: user?.proficiencyLevel ?: "A1"
                binding.tvProficiency.text = prof.split(" - ").firstOrNull() ?: prof
            }

            if (bookingsRes is ApiResult.Success) {
                val activeCount = bookingsRes.data.count { it.status != "cancelled" }
                binding.tvBookingsCount.text = activeCount.toString()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
