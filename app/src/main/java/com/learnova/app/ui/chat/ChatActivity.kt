package com.learnova.app.ui.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.learnova.app.R
import com.learnova.app.data.local.PrefsManager
import com.learnova.app.data.model.GenerateSummaryRequest
import com.learnova.app.data.model.MessageDto
import com.learnova.app.data.remote.SocketManager
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.databinding.ActivityChatBinding
import com.learnova.app.databinding.ItemMessageBinding
import com.learnova.app.ui.call.CallActivity
import com.learnova.app.util.ApiResult
import com.learnova.app.util.Constants
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

class ChatActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PEER_ID = "peer_id"
        const val EXTRA_PEER_NAME = "peer_name"
        const val EXTRA_PEER_PIC = "peer_pic"
        const val EXTRA_PEER_LEARNING_LANG = "peer_learning_lang"
    }

    private lateinit var binding: ActivityChatBinding
    private lateinit var peerId: String
    private var peerName: String = "Partner"
    private var myId: String = ""

    private val messages = mutableListOf<MessageDto>()
    private var mediaRecorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var isRecording = false
    private var mediaPlayer: MediaPlayer? = null
    private var splitTimer: CountDownTimer? = null

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        uploadAndSendImage(uri)
    }

    private val requestMicPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) toggleVoiceRecording()
        else Toast.makeText(this, "Microphone permission required for voice notes", Toast.LENGTH_SHORT).show()
    }

    private val adapter = object : RecyclerView.Adapter<MsgVH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MsgVH {
            val b = ItemMessageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return MsgVH(b)
        }

        override fun onBindViewHolder(holder: MsgVH, position: Int) {
            val msg = messages[position]
            val isMine = msg.senderId == myId
            val b = holder.binding

            b.messageRoot.gravity = if (isMine) Gravity.END else Gravity.START
            b.cardBubble.setCardBackgroundColor(
                ContextCompat.getColor(
                    this@ChatActivity,
                    if (isMine) R.color.tm_chat_sent else R.color.tm_chat_received
                )
            )
            val textColor = ContextCompat.getColor(
                this@ChatActivity,
                if (isMine) R.color.tm_on_primary else R.color.tm_on_surface
            )
            b.tvMessageText.setTextColor(textColor)
            b.tvTime.setTextColor(textColor)

            if (!msg.text.isNullOrBlank()) {
                b.tvMessageText.text = msg.text
                b.tvMessageText.visibility = View.VISIBLE
            } else {
                b.tvMessageText.visibility = View.GONE
            }

            if (!msg.image.isNullOrBlank()) {
                b.ivMessageImage.visibility = View.VISIBLE
                Glide.with(b.ivMessageImage).load(msg.image).into(b.ivMessageImage)
            } else {
                b.ivMessageImage.visibility = View.GONE
            }

            if (!msg.audioUrl.isNullOrBlank()) {
                b.btnPlayAudio.visibility = View.VISIBLE
                b.btnPlayAudio.setOnClickListener { playAudioUrl(msg.audioUrl) }
            } else {
                b.btnPlayAudio.visibility = View.GONE
            }

            b.tvTime.text = msg.createdAt?.takeLast(13)?.take(5) ?: ""

            // Long-press on message to Save Word or Translate
            b.cardBubble.setOnLongClickListener {
                if (!msg.text.isNullOrBlank()) {
                    showMessageActionsDialog(msg.text)
                }
                true
            }
        }

        override fun getItemCount(): Int = messages.size
    }

    class MsgVH(val binding: ItemMessageBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityChatBinding.inflate(layoutInflater)
        setContentView(binding.root)

        peerId = intent.getStringExtra(EXTRA_PEER_ID) ?: run { finish(); return }
        peerName = intent.getStringExtra(EXTRA_PEER_NAME) ?: "Partner"
        val peerPic = intent.getStringExtra(EXTRA_PEER_PIC).orEmpty()
        myId = LearnovaRepository.currentUser.value?.id ?: PrefsManager.currentUserId.orEmpty()

        binding.tvPeerName.text = peerName
        Glide.with(this)
            .load(peerPic.ifBlank { "https://ui-avatars.com/api/?name=$peerName" })
            .circleCrop()
            .into(binding.ivPeerAvatar)

        binding.rvMessages.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        binding.rvMessages.adapter = adapter

        binding.btnBack.setOnClickListener { finish() }
        binding.btnVideoCall.setOnClickListener {
            startActivity(Intent(this, CallActivity::class.java).apply {
                putExtra(CallActivity.EXTRA_PEER_ID, peerId)
                putExtra(CallActivity.EXTRA_PEER_NAME, peerName)
            })
        }

        binding.btnSend.setOnClickListener { sendTextMessage() }
        binding.btnAttachImage.setOnClickListener { pickImage.launch("image/*") }
        binding.btnRecordAudio.setOnClickListener { checkMicAndRecord() }

        binding.tvTimerBadge.setOnClickListener { showTimerDialog() }
        binding.btnMoreActions.setOnClickListener { showMoreActionsDialog() }

        binding.chipTopicRoulette.setOnClickListener {
            val starter = Constants.TOPIC_STARTERS.random()
            binding.etMessage.setText("🎲 $starter")
        }
        binding.chipPolish.setOnClickListener { polishDraft() }
        binding.chipTranslate.setOnClickListener { translateDraft() }
        binding.chipSaveVocab.setOnClickListener { showSaveWordDialog(binding.etMessage.text?.toString().orEmpty()) }

        binding.etMessage.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (!s.isNullOrBlank()) SocketManager.emitTyping(peerId)
                else SocketManager.emitStopTyping(peerId)
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        observeSocketEvents()
        loadMessages()
    }

    private fun observeSocketEvents() {
        lifecycleScope.launch {
            SocketManager.onlineUsers.collectLatest { online ->
                val isOnline = online.contains(peerId)
                val isTyping = SocketManager.typingUsers.value.contains(peerId)
                binding.tvPeerStatus.text = when {
                    isTyping -> "Typing..."
                    isOnline -> "Online"
                    else -> "Offline"
                }
            }
        }
        lifecycleScope.launch {
            SocketManager.typingUsers.collectLatest { typing ->
                val isTyping = typing.contains(peerId)
                val isOnline = SocketManager.onlineUsers.value.contains(peerId)
                binding.tvPeerStatus.text = when {
                    isTyping -> "Typing..."
                    isOnline -> "Online"
                    else -> "Offline"
                }
            }
        }
        lifecycleScope.launch {
            SocketManager.newMessages.collectLatest { msg ->
                if ((msg.senderId == peerId && msg.receiverId == myId) ||
                    (msg.senderId == myId && msg.receiverId == peerId)
                ) {
                    if (messages.none { it.id == msg.id }) {
                        messages.add(msg)
                        adapter.notifyItemInserted(messages.size - 1)
                        binding.rvMessages.scrollToPosition(messages.size - 1)
                    }
                }
            }
        }
        lifecycleScope.launch {
            SocketManager.timerUpdates.collectLatest { endTime ->
                startCountdown(endTime)
            }
        }
        lifecycleScope.launch {
            SocketManager.incomingCalls.collectLatest { call ->
                MaterialAlertDialogBuilder(this@ChatActivity)
                    .setTitle("Incoming Video Call")
                    .setMessage("${call.name} is calling you...")
                    .setCancelable(false)
                    .setPositiveButton("Answer") { _, _ ->
                        startActivity(Intent(this@ChatActivity, CallActivity::class.java).apply {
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

    private fun loadMessages() {
        lifecycleScope.launch {
            val res = LearnovaRepository.getMessages(peerId)
            if (res is ApiResult.Success) {
                messages.clear()
                messages.addAll(res.data)
                adapter.notifyDataSetChanged()
                if (messages.isNotEmpty()) {
                    binding.rvMessages.scrollToPosition(messages.size - 1)
                }
            }
        }
    }

    private fun sendTextMessage() {
        val text = binding.etMessage.text?.toString()?.trim().orEmpty()
        if (text.isBlank()) return
        binding.etMessage.setText("")
        SocketManager.emitStopTyping(peerId)

        lifecycleScope.launch {
            when (val res = LearnovaRepository.sendMessage(peerId, text)) {
                is ApiResult.Success -> {
                    if (messages.none { it.id == res.data.id }) {
                        messages.add(res.data)
                        adapter.notifyItemInserted(messages.size - 1)
                        binding.rvMessages.scrollToPosition(messages.size - 1)
                    }
                }
                is ApiResult.Error -> Toast.makeText(this@ChatActivity, res.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun uploadAndSendImage(uri: Uri) {
        lifecycleScope.launch {
            val file = File(cacheDir, "chat_img_${System.currentTimeMillis()}.jpg")
            contentResolver.openInputStream(uri)?.use { inp ->
                FileOutputStream(file).use { out -> inp.copyTo(out) }
            }
            when (val up = LearnovaRepository.uploadImage(file)) {
                is ApiResult.Success -> {
                    val res = LearnovaRepository.sendMessage(peerId, text = null, image = up.data.imageUrl)
                    if (res is ApiResult.Success) {
                        messages.add(res.data)
                        adapter.notifyItemInserted(messages.size - 1)
                        binding.rvMessages.scrollToPosition(messages.size - 1)
                    }
                }
                is ApiResult.Error -> Toast.makeText(this@ChatActivity, up.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun checkMicAndRecord() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            toggleVoiceRecording()
        } else {
            requestMicPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun toggleVoiceRecording() {
        if (!isRecording) {
            try {
                audioFile = File(cacheDir, "voice_${System.currentTimeMillis()}.m4a")
                mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(this)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }.apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setOutputFile(audioFile!!.absolutePath)
                    prepare()
                    start()
                }
                isRecording = true
                binding.btnRecordAudio.setColorFilter(ContextCompat.getColor(this, R.color.tm_error))
                Toast.makeText(this, "Recording... tap mic again to send", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Recording failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        } else {
            try {
                mediaRecorder?.stop()
                mediaRecorder?.release()
            } catch (_: Exception) {}
            mediaRecorder = null
            isRecording = false
            binding.btnRecordAudio.clearColorFilter()

            val file = audioFile ?: return
            lifecycleScope.launch {
                when (val up = LearnovaRepository.uploadAudio(file)) {
                    is ApiResult.Success -> {
                        val res = LearnovaRepository.sendMessage(peerId, text = null, audioUrl = up.data.audioUrl)
                        if (res is ApiResult.Success) {
                            messages.add(res.data)
                            adapter.notifyItemInserted(messages.size - 1)
                            binding.rvMessages.scrollToPosition(messages.size - 1)
                        }
                    }
                    is ApiResult.Error -> Toast.makeText(this@ChatActivity, up.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun playAudioUrl(url: String) {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(url)
                prepareAsync()
                setOnPreparedListener { start() }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Cannot play audio", Toast.LENGTH_SHORT).show()
        }
    }

    private fun polishDraft() {
        val text = binding.etMessage.text?.toString()?.trim().orEmpty()
        if (text.isBlank()) {
            Toast.makeText(this, "Type a message first to polish", Toast.LENGTH_SHORT).show()
            return
        }
        val targetLang = LearnovaRepository.currentUser.value?.learningLanguage ?: "Spanish"
        lifecycleScope.launch {
            when (val res = LearnovaRepository.polishText(text, targetLang)) {
                is ApiResult.Success -> {
                    MaterialAlertDialogBuilder(this@ChatActivity)
                        .setTitle("✨ AI Polish")
                        .setMessage("${res.data.polishedText}\n\n${res.data.explanation}")
                        .setPositiveButton("Use This") { _, _ ->
                            binding.etMessage.setText(res.data.polishedText)
                        }
                        .setNegativeButton("Keep Original", null)
                        .show()
                }
                is ApiResult.Error -> Toast.makeText(this@ChatActivity, res.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun translateDraft() {
        val text = binding.etMessage.text?.toString()?.trim().orEmpty()
        if (text.isBlank()) {
            Toast.makeText(this, "Type text first to translate", Toast.LENGTH_SHORT).show()
            return
        }
        val targetLang = LearnovaRepository.currentUser.value?.learningLanguage ?: "Spanish"
        lifecycleScope.launch {
            when (val res = LearnovaRepository.translateText(text, targetLang)) {
                is ApiResult.Success -> {
                    MaterialAlertDialogBuilder(this@ChatActivity)
                        .setTitle("🌐 Translation (${res.data.detectedLanguage} → $targetLang)")
                        .setMessage(res.data.translatedText)
                        .setPositiveButton("Use Translation") { _, _ ->
                            binding.etMessage.setText(res.data.translatedText)
                        }
                        .setNegativeButton("Close", null)
                        .show()
                }
                is ApiResult.Error -> Toast.makeText(this@ChatActivity, res.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showMessageActionsDialog(text: String) {
        val options = arrayOf("🌐 Translate to my language", "📖 Save to Vocabulary Notebook")
        MaterialAlertDialogBuilder(this)
            .setTitle("Message Actions")
            .setItems(options) { _, which ->
                if (which == 0) {
                    val nativeLang = LearnovaRepository.currentUser.value?.nativeLanguage ?: "English"
                    lifecycleScope.launch {
                        when (val res = LearnovaRepository.translateText(text, nativeLang)) {
                            is ApiResult.Success -> {
                                MaterialAlertDialogBuilder(this@ChatActivity)
                                    .setTitle("Translation ($nativeLang)")
                                    .setMessage(res.data.translatedText)
                                    .setPositiveButton("OK", null)
                                    .show()
                            }
                            is ApiResult.Error -> Toast.makeText(this@ChatActivity, res.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    showSaveWordDialog(text)
                }
            }
            .show()
    }

    private fun showSaveWordDialog(initialWord: String) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val etWord = EditText(this).apply { setText(initialWord); hint = "Word or phrase" }
        val etTrans = EditText(this).apply { hint = "Translation (optional)" }
        container.addView(etWord)
        container.addView(etTrans)

        MaterialAlertDialogBuilder(this)
            .setTitle("Save to Vocabulary Notebook")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val w = etWord.text.toString().trim()
                if (w.isNotBlank()) {
                    lifecycleScope.launch {
                        when (val res = LearnovaRepository.addWord(w, etTrans.text.toString().trim(), "From chat with $peerName")) {
                            is ApiResult.Success -> Toast.makeText(this@ChatActivity, "Saved to Vocabulary!", Toast.LENGTH_SHORT).show()
                            is ApiResult.Error -> Toast.makeText(this@ChatActivity, res.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showTimerDialog() {
        val options = arrayOf("5 minutes", "15 minutes", "30 minutes")
        val mins = intArrayOf(5, 15, 30)
        MaterialAlertDialogBuilder(this)
            .setTitle("Start Synchronized Language Timer")
            .setItems(options) { _, which ->
                SocketManager.emitStartTimer(peerId, mins[which])
            }
            .show()
    }

    private fun startCountdown(endTimeMs: Long) {
        splitTimer?.cancel()
        val remaining = endTimeMs - System.currentTimeMillis()
        if (remaining <= 0) return
        splitTimer = object : CountDownTimer(remaining, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val secs = (millisUntilFinished / 1000).toInt()
                val m = secs / 60
                val s = secs % 60
                binding.tvTimerBadge.text = String.format("⏱ %02d:%02d", m, s)
            }

            override fun onFinish() {
                binding.tvTimerBadge.text = "⏱ Switch!"
                Toast.makeText(this@ChatActivity, "Language timer finished! Time to switch languages.", Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun showMoreActionsDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Session Tools")
            .setItems(arrayOf("🧠 Generate AI Session Summary")) { _, _ ->
                generateSummary()
            }
            .show()
    }

    private fun generateSummary() {
        val transcript = messages.takeLast(30)
            .filter { !it.text.isNullOrBlank() }
            .joinToString("\n") {
                val who = if (it.senderId == myId) "Me" else peerName
                "$who: ${it.text}"
            }
        lifecycleScope.launch {
            Toast.makeText(this@ChatActivity, "Generating AI session summary...", Toast.LENGTH_SHORT).show()
            val res = LearnovaRepository.generateSessionSummary(
                GenerateSummaryRequest(
                    peerId = peerId,
                    sessionType = "chat",
                    notesOrTranscript = transcript,
                    durationMinutes = 15,
                    consentGiven = true
                )
            )
            when (res) {
                is ApiResult.Success -> {
                    val s = res.data
                    val vocabStr = s.importantVocabulary.joinToString("\n") { "• ${it.word} (${it.translation})" }
                    MaterialAlertDialogBuilder(this@ChatActivity)
                        .setTitle("AI Session Summary")
                        .setMessage("Coaching Notes:\n${s.coachingNotes}\n\nKey Vocabulary:\n$vocabStr")
                        .setPositiveButton("OK", null)
                        .show()
                }
                is ApiResult.Error -> Toast.makeText(this@ChatActivity, res.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        splitTimer?.cancel()
        mediaPlayer?.release()
        mediaRecorder?.release()
    }
}
