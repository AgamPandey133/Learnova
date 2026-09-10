package com.learnova.app.ui.discover

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.learnova.app.data.model.UserDto
import com.learnova.app.databinding.ItemUserCardBinding
import com.learnova.app.util.Constants

class UserAdapter(
    private val onBindActions: (ItemUserCardBinding, UserDto) -> Unit
) : RecyclerView.Adapter<UserAdapter.VH>() {

    private var items: List<UserDto> = emptyList()
    private var onlineIds: Set<String> = emptySet()

    fun submitList(list: List<UserDto>, online: Set<String> = onlineIds) {
        items = list
        onlineIds = online
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemUserCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val user = items[position]
        val b = holder.binding
        b.tvName.text = user.fullName
        b.viewOnlineDot.visibility = if (onlineIds.contains(user.id)) View.VISIBLE else View.GONE

        val nativeEmoji = Constants.languageFlagEmoji(user.nativeLanguage)
        val learningEmoji = Constants.languageFlagEmoji(user.learningLanguage)
        b.tvLanguages.text = "$nativeEmoji Speaks ${user.nativeLanguage.ifBlank { "English" }}  •  $learningEmoji Learning ${user.learningLanguage.ifBlank { "-" }}"

        Glide.with(b.ivAvatar)
            .load(user.profilePic.ifBlank { "https://ui-avatars.com/api/?name=${user.fullName}" })
            .circleCrop()
            .into(b.ivAvatar)

        if (user.bio.isNotBlank()) {
            b.tvBio.text = user.bio
            b.tvBio.visibility = View.VISIBLE
        } else {
            b.tvBio.visibility = View.GONE
        }

        if (!user.matchHighlights.isNullOrEmpty()) {
            b.tvHighlights.text = user.matchHighlights.joinToString(" • ")
            b.tvHighlights.visibility = View.VISIBLE
        } else {
            b.tvHighlights.visibility = View.GONE
        }

        onBindActions(b, user)
    }

    override fun getItemCount(): Int = items.size

    class VH(val binding: ItemUserCardBinding) : RecyclerView.ViewHolder(binding.root)
}
