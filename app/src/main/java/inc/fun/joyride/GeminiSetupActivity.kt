package inc.`fun`.joyride

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/** Gemini API key setup. MainActivity routes first launch here instead of legacy sign-in. */
class GeminiSetupActivity : ComponentActivity() {
    private lateinit var keyStore: GeminiKeyStore
    private lateinit var keyInput: EditText
    private lateinit var status: TextView
    private lateinit var testButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keyStore = GeminiKeyStore(this)
        title = "Gemini API setup"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(24))
            gravity = Gravity.TOP
        }
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)

        root.addView(TextView(this).apply {
            text = "Connect Gemini AI"
            textSize = 25f
            setTextColor(0xFFFFFFFF.toInt())
        }, match())
        root.addView(TextView(this).apply {
            text = "Create an API key in Google AI Studio, paste it below, then test the connection. The key is encrypted with Android Keystore on this device."
            textSize = 15f
            setPadding(0, dp(12), 0, dp(18))
        }, match())
        keyInput = EditText(this).apply {
            hint = "Gemini API key"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            singleLine = true
            setText(keyStore.read().orEmpty())
        }
        root.addView(keyInput, match())
        val save = Button(this).apply {
            text = "Save API key"
            setOnClickListener {
                val value = keyInput.text.toString().trim()
                if (value.isBlank()) {
                    status.text = "Enter an API key first."
                } else runCatching { keyStore.save(value) }
                    .onSuccess { status.text = "API key saved securely on this device." }
                    .onFailure { status.text = "Could not save key: ${it.message}" }
            }
        }
        root.addView(save, match())
        testButton = Button(this).apply {
            text = "Test Gemini connection"
            setOnClickListener { testConnection() }
        }
        root.addView(testButton, match())
        root.addView(Button(this).apply {
            text = "Open Gemini Assistant"
            setOnClickListener {
                if (keyStore.hasKey()) startActivity(android.content.Intent(this@GeminiSetupActivity, GeminiChatActivity::class.java))
                else status.text = "Save a Gemini API key first."
            }
        }, match())
        root.addView(Button(this).apply {
            text = "Clear saved key"
            setOnClickListener {
                keyStore.clear()
                keyInput.text.clear()
                status.text = "Saved Gemini API key cleared."
            }
        }, match())
        status = TextView(this).apply {
            text = if (keyStore.hasKey()) "A Gemini API key is saved." else "No Gemini API key saved yet."
            textSize = 14f
            setPadding(0, dp(18), 0, 0)
        }
        root.addView(status, match())
    }

    private fun testConnection() {
        val value = keyInput.text.toString().trim().ifBlank { keyStore.read().orEmpty() }
        if (value.isBlank()) {
            status.text = "Enter an API key first."
            return
        }
        testButton.isEnabled = false
        status.text = "Connecting to Gemini…"
        lifecycleScope.launch {
            try {
                val answer = GeminiClient(value).generateText("Reply with exactly: Gemini connection successful")
                keyStore.save(value)
                status.text = "Connection successful. Gemini replied: $answer"
            } catch (error: Exception) {
                status.text = "Connection failed: ${error.message ?: error.javaClass.simpleName}"
            } finally {
                testButton.isEnabled = true
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun match() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
}
