package com.learnova.app.ui.chat

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.learnova.app.data.model.ChatUserDto
import com.learnova.app.data.remote.SocketManager
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.databinding.FragmentChatListBinding
import com.learnova.app.databinding.ItemChatUserBinding
import com.learnova.app.util.ApiResult
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ChatListFragment : Fragment() {

    private var _binding: FragmentChatListBinding? = null
    private val binding get() = _binding!!
    private var users = listOf<ChatUserDto>()
    private var onlineIds = setOf<String>()

    private val adapter = object : RecyclerView.Adapter<VH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemChatUserBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val u = users[position]
            val b = holder.binding
            b.tvName.text = u.fullName
            val isOnline = onlineIds.contains(u.id)
            b.viewOnlineDot.visibility = if (isOnline) View.VISIBLE else View.GONE
            b.tvStatus.text = if (isOnline) "Online" else ""

            val last = u.lastMessage
            b.tvLastMessage.text = when {
                last == null -> "Tap to start chatting"
                last.audio -> if (last.isSender) "You: 🎤 Voice note" else "🎤 Voice note"
                last.image -> if (last.isSender) "You: 📷 Photo" else "📷 Photo"
                !last.text.isNullOrBlank() -> if (last.isSender) "You: ${last.text}" else last.text
                else -> "Tap to start chatting"
            }

            Glide.with(b.ivAvatar)
                .load(u.profilePic.ifBlank { "https://ui-avatars.com/api/?name=${u.fullName}" })
                .circleCrop()
                .into(b.ivAvatar)

            b.root.setOnClickListener {
                startActivity(Intent(requireContext(), ChatActivity::class.java).apply {
                    putExtra(ChatActivity.EXTRA_PEER_ID, u.id)
                    putExtra(ChatActivity.EXTRA_PEER_NAME, u.fullName)
                    putExtra(ChatActivity.EXTRA_PEER_PIC, u.profilePic)
                    putExtra(ChatActivity.EXTRA_PEER_LEARNING_LANG, u.learningLanguage)
                })
            }
        }

        override fun getItemCount(): Int = users.size
    }

    class VH(val binding: ItemChatUserBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentChatListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.rvChatUsers.layoutManager = LinearLayoutManager(requireContext())
        binding.rvChatUsers.adapter = adapter
        binding.swipeRefresh.setOnRefreshListener { loadUsers() }

        viewLifecycleOwner.lifecycleScope.launch {
            SocketManager.onlineUsers.collectLatest { online ->
                onlineIds = online
                adapter.notifyDataSetChanged()
            }
        }

        loadUsers()
    }

    private fun loadUsers() {
        binding.swipeRefresh.isRefreshing = true
        viewLifecycleOwner.lifecycleScope.launch {
            val res = LearnovaRepository.getChatUsers()
            if (!isAdded) return@launch
            binding.swipeRefresh.isRefreshing = false
            if (res is ApiResult.Success) {
                users = res.data
                binding.tvEmpty.visibility = if (users.isEmpty()) View.VISIBLE else View.GONE
                adapter.notifyDataSetChanged()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
