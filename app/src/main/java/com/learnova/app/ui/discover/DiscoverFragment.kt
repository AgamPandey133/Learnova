package com.learnova.app.ui.discover

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RatingBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.learnova.app.data.model.BookMentorRequest
import com.learnova.app.data.model.UserDto
import com.learnova.app.data.remote.SocketManager
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.databinding.FragmentDiscoverBinding
import com.learnova.app.ui.call.CallActivity
import com.learnova.app.ui.chat.ChatActivity
import com.learnova.app.util.ApiResult
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DiscoverFragment : Fragment() {

    private var _binding: FragmentDiscoverBinding? = null
    private val binding get() = _binding!!

    private var currentTab = 0 // 0 = Students, 1 = Mentors, 2 = Friends
    private var studentsList = listOf<UserDto>()
    private var mentorsList = listOf<UserDto>()
    private var friendsList = listOf<UserDto>()
    private var outgoingIds = mutableSetOf<String>()

    private lateinit var adapter: UserAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDiscoverBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = UserAdapter { b, user ->
            when (currentTab) {
                0 -> bindStudentCard(b, user)
                1 -> bindMentorCard(b, user)
                2 -> bindFriendCard(b, user)
            }
        }

        binding.rvDiscover.layoutManager = LinearLayoutManager(requireContext())
        binding.rvDiscover.adapter = adapter

        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                currentTab = tab.position
                filterAndShow()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterAndShow()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.swipeRefresh.setOnRefreshListener { loadAll() }
        loadAll()
    }

    private fun loadAll() {
        binding.swipeRefresh.isRefreshing = true
        viewLifecycleOwner.lifecycleScope.launch {
            val recRes = LearnovaRepository.getRecommendedUsers()
            val outRes = LearnovaRepository.getOutgoingFriendRequests()
            val mentorsRes = LearnovaRepository.getMentors()
            val friendsRes = LearnovaRepository.getMyFriends()

            if (!isAdded) return@launch
            binding.swipeRefresh.isRefreshing = false

            if (recRes is ApiResult.Success) studentsList = recRes.data
            if (outRes is ApiResult.Success) {
                outgoingIds = outRes.data.mapNotNull { it.recipient?.id }.toMutableSet()
            }
            if (mentorsRes is ApiResult.Success) mentorsList = mentorsRes.data
            if (friendsRes is ApiResult.Success) friendsList = friendsRes.data

            filterAndShow()
        }
    }

    private fun filterAndShow() {
        val q = binding.etSearch.text?.toString()?.trim()?.lowercase().orEmpty()
        val source = when (currentTab) {
            0 -> studentsList
            1 -> mentorsList
            else -> friendsList
        }
        val filtered = if (q.isEmpty()) source else {
            source.filter {
                it.fullName.lowercase().contains(q) ||
                    it.nativeLanguage.lowercase().contains(q) ||
                    it.learningLanguage.lowercase().contains(q) ||
                    it.location.lowercase().contains(q)
            }
        }
        binding.tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        adapter.submitList(filtered, SocketManager.onlineUsers.value)
    }

    private fun bindStudentCard(b: com.learnova.app.databinding.ItemUserCardBinding, user: UserDto) {
        b.tvBadge.visibility = View.VISIBLE
        b.tvBadge.text = "${user.compatibilityScore ?: 75}% Match"
        b.tvLocationOrRating.visibility = if (user.location.isNotBlank()) View.VISIBLE else View.GONE
        b.tvLocationOrRating.text = "📍 ${user.location} • ${user.proficiencyLevel}"
        b.btnSecondaryAction.visibility = View.GONE

        val isPending = outgoingIds.contains(user.id)
        b.btnPrimaryAction.text = if (isPending) "Cancel Request" else "Connect"
        b.btnPrimaryAction.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                if (isPending) {
                    if (LearnovaRepository.cancelFriendRequest(user.id) is ApiResult.Success) {
                        outgoingIds.remove(user.id)
                        filterAndShow()
                    }
                } else {
                    if (LearnovaRepository.sendFriendRequest(user.id) is ApiResult.Success) {
                        outgoingIds.add(user.id)
                        Toast.makeText(requireContext(), "Request sent!", Toast.LENGTH_SHORT).show()
                        filterAndShow()
                    }
                }
            }
        }
    }

    private fun bindMentorCard(b: com.learnova.app.databinding.ItemUserCardBinding, mentor: UserDto) {
        b.tvBadge.visibility = View.VISIBLE
        b.tvBadge.text = "\$${mentor.hourlyRate.toInt()}/hr"
        b.tvLocationOrRating.visibility = View.VISIBLE
        val rating = mentor.rating ?: 5.0
        val count = mentor.reviewCount ?: 0
        b.tvLocationOrRating.text = "★ $rating ($count reviews) • 📍 ${mentor.location.ifBlank { "Remote" }}"

        b.btnSecondaryAction.visibility = View.VISIBLE
        b.btnSecondaryAction.text = "Reviews"
        b.btnSecondaryAction.setOnClickListener { showReviewsDialog(mentor) }

        b.btnPrimaryAction.text = "Book Session"
        b.btnPrimaryAction.setOnClickListener { showBookMentorDialog(mentor) }
    }

    private fun bindFriendCard(b: com.learnova.app.databinding.ItemUserCardBinding, friend: UserDto) {
        b.tvBadge.visibility = View.GONE
        b.tvLocationOrRating.visibility = View.GONE
        b.btnSecondaryAction.visibility = View.VISIBLE
        b.btnSecondaryAction.text = "Video Call"
        b.btnSecondaryAction.setOnClickListener {
            startActivity(Intent(requireContext(), CallActivity::class.java).apply {
                putExtra(CallActivity.EXTRA_PEER_ID, friend.id)
                putExtra(CallActivity.EXTRA_PEER_NAME, friend.fullName)
            })
        }
        b.btnPrimaryAction.text = "Message"
        b.btnPrimaryAction.setOnClickListener {
            startActivity(Intent(requireContext(), ChatActivity::class.java).apply {
                putExtra(ChatActivity.EXTRA_PEER_ID, friend.id)
                putExtra(ChatActivity.EXTRA_PEER_NAME, friend.fullName)
                putExtra(ChatActivity.EXTRA_PEER_PIC, friend.profilePic)
                putExtra(ChatActivity.EXTRA_PEER_LEARNING_LANG, friend.learningLanguage)
            })
        }
    }

    private fun showBookMentorDialog(mentor: UserDto) {
        val ctx = requireContext()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val etDate = EditText(ctx).apply { setText(today); hint = "Date (YYYY-MM-DD)" }
        val etTime = EditText(ctx).apply { setText("15:00"); hint = "Time (HH:MM)" }
        val durations = listOf("30 min", "60 min", "90 min")
        val spDuration = Spinner(ctx).apply {
            adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, durations)
            setSelection(1)
        }
        val etGoal = EditText(ctx).apply { setText("Conversation Practice"); hint = "Learning Goal" }

        container.addView(etDate)
        container.addView(etTime)
        container.addView(spDuration)
        container.addView(etGoal)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("Book ${mentor.fullName} (\$${mentor.hourlyRate.toInt()}/hr)")
            .setView(container)
            .setPositiveButton("Confirm Booking") { _, _ ->
                val mins = when (spDuration.selectedItemPosition) {
                    0 -> 30
                    2 -> 90
                    else -> 60
                }
                viewLifecycleOwner.lifecycleScope.launch {
                    val res = LearnovaRepository.bookMentor(
                        mentor.id,
                        BookMentorRequest(
                            date = etDate.text.toString().trim(),
                            time = etTime.text.toString().trim(),
                            duration = mins,
                            goal = etGoal.text.toString().trim().ifBlank { "Conversation Practice" }
                        )
                    )
                    when (res) {
                        is ApiResult.Success -> {
                            Toast.makeText(ctx, res.data.message, Toast.LENGTH_LONG).show()
                            loadAll()
                        }
                        is ApiResult.Error -> Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showReviewsDialog(mentor: UserDto) {
        val ctx = requireContext()
        viewLifecycleOwner.lifecycleScope.launch {
            val res = LearnovaRepository.getMentorReviews(mentor.id)
            if (!isAdded) return@launch
            val reviewsText = if (res is ApiResult.Success && res.data.isNotEmpty()) {
                res.data.joinToString("\n\n") { r ->
                    "★ ${r.rating}/5 by ${r.studentId?.fullName ?: "Student"}\n\"${r.comment}\""
                }
            } else {
                "No reviews yet. Be the first to review!"
            }

            val container = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(48, 24, 48, 8)
            }
            val tvReviews = TextView(ctx).apply { text = reviewsText }
            val ratingBar = RatingBar(ctx).apply { numStars = 5; stepSize = 1f; rating = 5f }
            val etComment = EditText(ctx).apply { hint = "Write your review..." }
            container.addView(tvReviews)
            container.addView(ratingBar)
            container.addView(etComment)

            MaterialAlertDialogBuilder(ctx)
                .setTitle("Reviews for ${mentor.fullName}")
                .setView(container)
                .setPositiveButton("Submit Review") { _, _ ->
                    val comment = etComment.text.toString().trim()
                    if (comment.isNotBlank()) {
                        viewLifecycleOwner.lifecycleScope.launch {
                            when (val postRes = LearnovaRepository.createMentorReview(mentor.id, ratingBar.rating.toInt(), comment)) {
                                is ApiResult.Success -> {
                                    Toast.makeText(ctx, "Review submitted!", Toast.LENGTH_SHORT).show()
                                    loadAll()
                                }
                                is ApiResult.Error -> Toast.makeText(ctx, postRes.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                .setNegativeButton("Close", null)
                .show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
