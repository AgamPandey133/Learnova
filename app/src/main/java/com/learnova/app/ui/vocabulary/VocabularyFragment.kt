package com.learnova.app.ui.vocabulary

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.learnova.app.data.model.VocabularyDto
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.databinding.FragmentVocabularyBinding
import com.learnova.app.databinding.ItemVocabWordBinding
import com.learnova.app.util.ApiResult
import kotlinx.coroutines.launch
import java.util.Locale

class VocabularyFragment : Fragment(), TextToSpeech.OnInitListener {

    private var _binding: FragmentVocabularyBinding? = null
    private val binding get() = _binding!!

    private var allWords = listOf<VocabularyDto>()
    private var filteredWords = listOf<VocabularyDto>()
    private var isFlashcardMode = false
    private var cardIndex = 0
    private var isFlipped = false
    private var tts: TextToSpeech? = null

    private val adapter = object : RecyclerView.Adapter<VocabVH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VocabVH {
            val b = ItemVocabWordBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VocabVH(b)
        }

        override fun onBindViewHolder(holder: VocabVH, position: Int) {
            val item = filteredWords[position]
            val b = holder.binding
            b.tvWord.text = item.word
            b.tvTranslation.text = item.translation ?: ""
            if (!item.originalContext.isNullOrBlank()) {
                b.tvContext.text = item.originalContext
                b.tvContext.visibility = View.VISIBLE
            } else {
                b.tvContext.visibility = View.GONE
            }

            b.btnSpeak.setOnClickListener { speak(item.word) }
            b.btnDelete.setOnClickListener { deleteWord(item.id) }
        }

        override fun getItemCount(): Int = filteredWords.size
    }

    class VocabVH(val binding: ItemVocabWordBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentVocabularyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        tts = TextToSpeech(requireContext(), this)

        binding.rvVocabulary.layoutManager = LinearLayoutManager(requireContext())
        binding.rvVocabulary.adapter = adapter

        binding.etSearchVocab.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnAddWord.setOnClickListener { showAddWordDialog() }

        binding.btnToggleMode.setOnClickListener {
            if (allWords.isEmpty()) {
                Toast.makeText(requireContext(), "Add at least one word to study flashcards", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            isFlashcardMode = !isFlashcardMode
            binding.btnToggleMode.text = if (isFlashcardMode) "List View" else "Flashcards"
            binding.panelListMode.visibility = if (isFlashcardMode) View.GONE else View.VISIBLE
            binding.panelFlashcardMode.visibility = if (isFlashcardMode) View.VISIBLE else View.GONE
            if (isFlashcardMode) renderFlashcard()
        }

        binding.cardFlashcard.setOnClickListener {
            isFlipped = !isFlipped
            renderFlashcard()
        }
        binding.btnSpeakCard.setOnClickListener {
            allWords.getOrNull(cardIndex)?.let { speak(it.word) }
        }
        binding.btnNeedPractice.setOnClickListener { nextCard() }
        binding.btnGotIt.setOnClickListener { nextCard() }

        loadWords()
    }

    private fun loadWords() {
        viewLifecycleOwner.lifecycleScope.launch {
            val res = LearnovaRepository.getWords()
            if (!isAdded) return@launch
            if (res is ApiResult.Success) {
                allWords = res.data
                applyFilter()
                if (isFlashcardMode && allWords.isNotEmpty()) renderFlashcard()
            }
        }
    }

    private fun applyFilter() {
        val q = binding.etSearchVocab.text?.toString()?.trim()?.lowercase().orEmpty()
        filteredWords = if (q.isEmpty()) allWords else {
            allWords.filter {
                it.word.lowercase().contains(q) || (it.translation?.lowercase()?.contains(q) == true)
            }
        }
        binding.tvEmptyVocab.visibility = if (filteredWords.isEmpty()) View.VISIBLE else View.GONE
        adapter.notifyDataSetChanged()
    }

    private fun renderFlashcard() {
        if (allWords.isEmpty()) return
        if (cardIndex >= allWords.size) cardIndex = 0
        val card = allWords[cardIndex]
        binding.tvFlashcardProgress.text = "Card ${cardIndex + 1} of ${allWords.size}"
        if (!isFlipped) {
            binding.tvCardSideLabel.text = "WORD • TAP TO FLIP"
            binding.tvCardMainText.text = card.word
            binding.tvCardSubText.text = card.originalContext.orEmpty()
        } else {
            binding.tvCardSideLabel.text = "TRANSLATION • TAP TO FLIP"
            binding.tvCardMainText.text = card.translation?.ifBlank { "(No translation)" } ?: "(No translation)"
            binding.tvCardSubText.text = "Mastery: ${card.masteryLevel}/5"
        }
    }

    private fun nextCard() {
        if (allWords.isEmpty()) return
        isFlipped = false
        cardIndex = (cardIndex + 1) % allWords.size
        renderFlashcard()
    }

    private fun showAddWordDialog() {
        val ctx = requireContext()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val etWord = EditText(ctx).apply { hint = "Word or phrase" }
        val etTrans = EditText(ctx).apply { hint = "Translation" }
        val etCtx = EditText(ctx).apply { hint = "Example sentence / context (optional)" }
        container.addView(etWord)
        container.addView(etTrans)
        container.addView(etCtx)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("Add Vocabulary Word")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val word = etWord.text.toString().trim()
                if (word.isNotBlank()) {
                    viewLifecycleOwner.lifecycleScope.launch {
                        when (val res = LearnovaRepository.addWord(
                            word,
                            etTrans.text.toString().trim(),
                            etCtx.text.toString().trim()
                        )) {
                            is ApiResult.Success -> {
                                Toast.makeText(ctx, "Word saved!", Toast.LENGTH_SHORT).show()
                                loadWords()
                            }
                            is ApiResult.Error -> Toast.makeText(ctx, res.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteWord(id: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            if (LearnovaRepository.deleteWord(id) is ApiResult.Success) {
                loadWords()
            }
        }
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vocab_${System.currentTimeMillis()}")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        tts?.stop()
        tts?.shutdown()
        _binding = null
    }
}
