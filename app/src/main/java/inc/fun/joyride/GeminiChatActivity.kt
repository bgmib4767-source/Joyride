package inc.`fun`.joyride

import android.os.Bundle
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.result.contract.ActivityResultContracts
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/** A simple Gemini text-chat screen using the API key saved in GeminiKeyStore. */
class GeminiChatActivity : ComponentActivity() {
    private lateinit var transcript: TextView
    private lateinit var promptInput: EditText
    private lateinit var sendButton: Button
    private val history = mutableListOf<Pair<String, String>>()
    private val voiceInput = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                promptInput.setText(spoken)
                promptInput.setSelection(promptInput.text.length)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Gemini Assistant"
        val key = GeminiKeyStore(this).read()
        if (key.isNullOrBlank()) {
            Toast.makeText(this, "Save a Gemini API key first.", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        transcript = TextView(this).apply {
            text = "Gemini Assistant\nAsk a question to begin."
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val scroll = ScrollView(this).apply { addView(transcript) }
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        promptInput = EditText(this).apply {
            hint = "Type your message…"
            minLines = 2
            maxLines = 5
            gravity = Gravity.TOP
        }
        root.addView(promptInput, match())
        sendButton = Button(this).apply {
            text = "Send"
            setOnClickListener { send(key, scroll) }
        }
        root.addView(sendButton, match())
        root.addView(Button(this).apply {
            text = "Speak (తెలుగు / English)"
            setOnClickListener {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault().toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Gemini / Geminiతో మాట్లాడండి")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                try { voiceInput.launch(intent) }
                catch (_: Exception) { Toast.makeText(this@GeminiChatActivity, "Speech recognition is not available on this device.", Toast.LENGTH_LONG).show() }
            }
        }, match())
        root.addView(Button(this).apply {
            text = "Analyze a screenshot"
            setOnClickListener { startActivity(android.content.Intent(this@GeminiChatActivity, GeminiScreenAnalysisActivity::class.java)) }
        }, match())
        root.addView(Button(this).apply {
            text = "Gemini API settings"
            setOnClickListener { startActivity(android.content.Intent(this@GeminiChatActivity, GeminiSetupActivity::class.java)) }
        }, match())
        setContentView(root)
    }

    private fun send(key: String, scroll: ScrollView) {
        val prompt = promptInput.text.toString().trim()
        if (prompt.isBlank()) return
        promptInput.text.clear()
        sendButton.isEnabled = false
        append("You: $prompt\n\nGemini: Thinking…\n\n")
        lifecycleScope.launch {
            try {
                val context = buildString {
                    append("You are a helpful assistant. Reply in the same language as the user.\n")
                    history.takeLast(12).forEach { (q, a) ->
                        append("User: ").append(q).append("\nAssistant: ").append(a).append("\n")
                    }
                    append("User: ").append(prompt)
                }
                val answer = GeminiClient(key).generateText(context)
                history += prompt to answer
                transcript.text = transcript.text.toString().replace("Gemini: Thinking…", "Gemini: $answer")
                scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
            } catch (error: Exception) {
                append("Error: ${error.message ?: error.javaClass.simpleName}\n\n")
            } finally {
                sendButton.isEnabled = true
            }
        }
    }

    private fun append(value: String) { transcript.append(value) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun match() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
}
