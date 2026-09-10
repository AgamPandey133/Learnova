package com.learnova.app.ui.notifications

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.learnova.app.data.model.FriendRequestDto
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.databinding.FragmentNotificationsBinding
import com.learnova.app.databinding.ItemUserCardBinding
import com.learnova.app.util.ApiResult
import kotlinx.coroutines.launch

class NotificationsFragment : Fragment() {

    private var _binding: FragmentNotificationsBinding? = null
    private val binding get() = _binding!!
    private var requests = listOf<FriendRequestDto>()

    private val adapter = object : RecyclerView.Adapter<VH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemUserCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val req = requests[position]
            val sender = req.sender
            val b = holder.binding
            b.tvName.text = sender?.fullName ?: "User"
            b.tvLanguages.text = "Speaks ${sender?.nativeLanguage ?: "-"} • Learning ${sender?.learningLanguage ?: "-"}"
            Glide.with(b.ivAvatar).load(sender?.profilePic).circleCrop().into(b.ivAvatar)

            b.btnSecondaryAction.visibility = View.VISIBLE
            b.btnSecondaryAction.text = "Decline"
            b.btnSecondaryAction.setOnClickListener { handleAction(req.id, accept = false) }

            b.btnPrimaryAction.text = "Accept"
            b.btnPrimaryAction.setOnClickListener { handleAction(req.id, accept = true) }
        }

        override fun getItemCount(): Int = requests.size
    }

    class VH(val binding: ItemUserCardBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentNotificationsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.rvRequests.layoutManager = LinearLayoutManager(requireContext())
        binding.rvRequests.adapter = adapter
        binding.swipeRefresh.setOnRefreshListener { loadRequests() }
        loadRequests()
    }

    private fun loadRequests() {
        binding.swipeRefresh.isRefreshing = true
        viewLifecycleOwner.lifecycleScope.launch {
            val res = LearnovaRepository.getFriendRequests()
            if (!isAdded) return@launch
            binding.swipeRefresh.isRefreshing = false
            if (res is ApiResult.Success) {
                requests = res.data.incomingReqs
                binding.tvEmpty.visibility = if (requests.isEmpty()) View.VISIBLE else View.GONE
                adapter.notifyDataSetChanged()
            }
        }
    }

    private fun handleAction(requestId: String, accept: Boolean) {
        viewLifecycleOwner.lifecycleScope.launch {
            val res = if (accept) {
                LearnovaRepository.acceptFriendRequest(requestId)
            } else {
                LearnovaRepository.rejectFriendRequest(requestId)
            }
            if (!isAdded) return@launch
            when (res) {
                is ApiResult.Success -> {
                    Toast.makeText(requireContext(), if (accept) "Accepted!" else "Declined", Toast.LENGTH_SHORT).show()
                    loadRequests()
                }
                is ApiResult.Error -> Toast.makeText(requireContext(), res.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
