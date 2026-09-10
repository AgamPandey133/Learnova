package com.learnova.app.ui.ai

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.tabs.TabLayout
import com.learnova.app.R
import com.learnova.app.data.model.AIChatMessageDto
import com.learnova.app.data.model.QuizAnswerDto
import com.learnova.app.data.model.QuizQuestionDto
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.databinding.FragmentAiTutorBinding
import com.learnova.app.databinding.ItemMessageBinding
import com.learnova.app.util.ApiResult
import kotlinx.coroutines.launch

class AITutorFragment : Fragment() {

    private var _binding: FragmentAiTutorBinding? = null
    private val binding get() = _binding!!

    private val aiMessages = mutableListOf<AIChatMessageDto>()
    private var currentQuizQuestions = listOf<QuizQuestionDto>()
    private val quizOptionGroups = mutableMapOf<String, RadioGroup>()
    private val quizTextInputs = mutableMapOf<String, EditText>()

    private val chatAdapter = object : RecyclerView.Adapter<ChatVH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChatVH {
            val b = ItemMessageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ChatVH(b)
        }

        override fun onBindViewHolder(holder: ChatVH, position: Int) {
            val msg = aiMessages[position]
            val isUser = msg.sender == "user"
            val b = holder.binding
            b.messageRoot.gravity = if (isUser) Gravity.END else Gravity.START
            b.cardBubble.setCardBackgroundColor(
                ContextCompat.getColor(
                    requireContext(),
                    if (isUser) R.color.tm_chat_sent else R.color.tm_chat_received
                )
            )
            val color = ContextCompat.getColor(
                requireContext(),
                if (isUser) R.color.tm_on_primary else R.color.tm_on_surface
            )
            b.tvMessageText.setTextColor(color)
            b.tvMessageText.text = msg.text
            b.tvTime.visibility = View.GONE
        }

        override fun getItemCount(): Int = aiMessages.size
    }

    class ChatVH(val binding: ItemMessageBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAiTutorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.rvAiMessages.layoutManager = LinearLayoutManager(requireContext()).apply { stackFromEnd = true }
        binding.rvAiMessages.adapter = chatAdapter

        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                binding.panelChat.visibility = if (tab.position == 0) View.VISIBLE else View.GONE
                binding.panelQuiz.visibility = if (tab.position == 1) View.VISIBLE else View.GONE
                binding.panelMemory.visibility = if (tab.position == 2) View.VISIBLE else View.GONE
                if (tab.position == 2) loadMemoryAndSummaries()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        binding.btnSendAi.setOnClickListener { sendAiMessage() }
        binding.btnClearAiHistory.setOnClickListener { clearHistory() }
        binding.btnGenerateQuiz.setOnClickListener { generateQuiz() }
        binding.btnSubmitQuiz.setOnClickListener { submitQuiz() }

        loadAiHistory()
    }

    private fun loadAiHistory() {
        viewLifecycleOwner.lifecycleScope.launch {
            val res = LearnovaRepository.getAIHistory()
            if (!isAdded) return@launch
            if (res is ApiResult.Success) {
                aiMessages.clear()
                aiMessages.addAll(res.data)
                chatAdapter.notifyDataSetChanged()
                if (aiMessages.isNotEmpty()) {
                    binding.rvAiMessages.scrollToPosition(aiMessages.size - 1)
                }
            }
        }
    }

    private fun sendAiMessage() {
        val prompt = binding.etAiPrompt.text?.toString()?.trim().orEmpty()
        if (prompt.isBlank()) return

        binding.etAiPrompt.setText("")
        aiMessages.add(AIChatMessageDto("user", prompt))
        chatAdapter.notifyItemInserted(aiMessages.size - 1)
        binding.rvAiMessages.scrollToPosition(aiMessages.size - 1)

        binding.progressAiChat.visibility = View.VISIBLE
        binding.btnSendAi.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {
            val res = LearnovaRepository.chatWithAI(prompt, aiMessages.dropLast(1))
            if (!isAdded) return@launch
            binding.progressAiChat.visibility = View.GONE
            binding.btnSendAi.isEnabled = true

            when (res) {
                is ApiResult.Success -> {
                    aiMessages.add(AIChatMessageDto("ai", res.data.text))
                    chatAdapter.notifyItemInserted(aiMessages.size - 1)
                    binding.rvAiMessages.scrollToPosition(aiMessages.size - 1)
                }
                is ApiResult.Error -> {
                    Toast.makeText(requireContext(), res.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun clearHistory() {
        viewLifecycleOwner.lifecycleScope.launch {
            if (LearnovaRepository.clearAIHistory() is ApiResult.Success) {
                aiMessages.clear()
                chatAdapter.notifyDataSetChanged()
                Toast.makeText(requireContext(), "AI chat history cleared", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun generateQuiz() {
        binding.progressQuiz.visibility = View.VISIBLE
        binding.btnGenerateQuiz.isEnabled = false
        binding.tvQuizResult.visibility = View.GONE
        binding.quizQuestionsContainer.removeAllViews()
        quizOptionGroups.clear()
        quizTextInputs.clear()

        viewLifecycleOwner.lifecycleScope.launch {
            val res = LearnovaRepository.generateQuiz()
            if (!isAdded) return@launch
            binding.progressQuiz.visibility = View.GONE
            binding.btnGenerateQuiz.isEnabled = true

            when (res) {
                is ApiResult.Success -> {
                    val quiz = res.data
                    currentQuizQuestions = quiz.questions
                    binding.tvQuizTitle.text = "${quiz.quizTitle} (${quiz.targetLanguage})"
                    binding.tvQuizTitle.visibility = View.VISIBLE
                    binding.btnSubmitQuiz.visibility = if (quiz.questions.isNotEmpty()) View.VISIBLE else View.GONE
                    renderQuizQuestions(quiz.questions)
                }
                is ApiResult.Error -> {
                    Toast.makeText(requireContext(), res.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun renderQuizQuestions(questions: List<QuizQuestionDto>) {
        val ctx = requireContext()
        questions.forEachIndexed { idx, q ->
            val card = MaterialCardView(ctx).apply {
                radius = 32f
                setContentPadding(32, 28, 32, 28)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 24 }
                layoutParams = lp
            }
            val inner = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            val tvQ = TextView(ctx).apply {
                text = "${idx + 1}. ${q.question}"
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            inner.addView(tvQ)

            if (q.options.isNotEmpty()) {
                val rg = RadioGroup(ctx)
                q.options.forEach { opt ->
                    val rb = RadioButton(ctx).apply { text = opt }
                    rg.addView(rb)
                }
                quizOptionGroups[q.id] = rg
                inner.addView(rg)
            } else {
                val et = EditText(ctx).apply { hint = "Type your answer..." }
                quizTextInputs[q.id] = et
                inner.addView(et)
            }

            card.addView(inner)
            binding.quizQuestionsContainer.addView(card)
        }
    }

    private fun submitQuiz() {
        if (currentQuizQuestions.isEmpty()) return
        val answers = currentQuizQuestions.map { q ->
            val selected = quizOptionGroups[q.id]?.let { rg ->
                val checkedId = rg.checkedRadioButtonId
                if (checkedId != -1) rg.findViewById<RadioButton>(checkedId)?.text?.toString() else ""
            } ?: quizTextInputs[q.id]?.text?.toString()?.trim().orEmpty()

            val isCorrect = selected.equals(q.correctAnswer.trim(), ignoreCase = true)
            QuizAnswerDto(
                questionId = q.id,
                targetWord = q.targetWord,
                selectedAnswer = selected,
                isCorrect = isCorrect,
                explanation = q.explanation
            )
        }

        binding.btnSubmitQuiz.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val res = LearnovaRepository.submitQuiz(answers)
            if (!isAdded) return@launch
            binding.btnSubmitQuiz.isEnabled = true

            when (res) {
                is ApiResult.Success -> {
                    val r = res.data
                    val breakdown = currentQuizQuestions.mapIndexed { i, q ->
                        val ans = answers[i]
                        val mark = if (ans.isCorrect) "✅" else "❌ (Ans: ${q.correctAnswer})"
                        "${i + 1}. $mark — ${q.explanation}"
                    }.joinToString("\n\n")

                    binding.tvQuizResult.text = "Score: ${r.score}/${r.total} (${r.percentage}%)\n\n💡 ${r.coachingTip}\n\n$breakdown"
                    binding.tvQuizResult.visibility = View.VISIBLE
                }
                is ApiResult.Error -> Toast.makeText(requireContext(), res.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun loadMemoryAndSummaries() {
        viewLifecycleOwner.lifecycleScope.launch {
            val memRes = LearnovaRepository.getLearningProfile()
            val sumRes = LearnovaRepository.getMySessionSummaries()
            if (!isAdded) return@launch

            if (memRes is ApiResult.Success) {
                val m = memRes.data
                val p = m.profile
                val weakStr = if (m.weakWords.isEmpty()) "None" else m.weakWords.joinToString(", ") { it.word }
                binding.tvMemoryStats.text = buildString {
                    appendLine("Proficiency: ${p?.proficiencyLevel ?: "A1 - Beginner"}")
                    appendLine("Goals: ${p?.learningGoals?.joinToString(", ") ?: "-"}")
                    appendLine("Vocabulary: ${m.totalVocabulary} saved (${m.masteredWordsCount} mastered)")
                    appendLine("Quiz Accuracy: ${p?.quizStats?.accuracy ?: 0}% (${p?.quizStats?.totalQuizzes ?: 0} quizzes)")
                    append("Weak Words: $weakStr")
                }
            }

            if (sumRes is ApiResult.Success) {
                binding.tvSummariesList.text = if (sumRes.data.isEmpty()) {
                    "No session summaries yet. Generate one from any chat!"
                } else {
                    sumRes.data.joinToString("\n\n──────────\n\n") { s ->
                        val words = s.importantVocabulary.joinToString(", ") { it.word }
                        "📝 ${s.sessionType.uppercase()} (${s.durationMinutes}m)\nNotes: ${s.coachingNotes}\nVocab: $words"
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
