package inc.`fun`.joyride

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

/** User-selected screenshot analysis. This does not capture or control the screen silently. */
class GeminiScreenAnalysisActivity : ComponentActivity() {
    private lateinit var status: TextView
    private val pickImage = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) analyze(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Gemini Screen Analysis"
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        root.addView(TextView(this).apply {
            text = "Choose a screenshot to let Gemini explain what is on the screen. Only the image you select is sent."
            textSize = 16f
        }, match())
        root.addView(Button(this).apply {
            text = "Choose screenshot"
            setOnClickListener { pickImage.launch("image/*") }
        }, match())
        status = TextView(this).apply { text = "Waiting for a screenshot…"; textSize = 15f }
        root.addView(status, match())
        setContentView(root)
    }

    private fun analyze(uri: Uri) {
        val key = GeminiKeyStore(this).read()
        if (key.isNullOrBlank()) { status.text = "Save a Gemini API key first."; return }
        status.text = "Sending selected screenshot to Gemini…"
        lifecycleScope.launch {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { input ->
                    val bitmap = BitmapFactory.decodeStream(input) ?: error("Selected file is not a supported image")
                    val output = ByteArrayOutputStream()
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, output)
                    bitmap.recycle()
                    output.toByteArray()
                } ?: error("Could not read selected image")
                val answer = GeminiClient(key).analyzeImage(
                    "Describe the visible screen in simple terms. Identify buttons or messages and suggest the next step, but do not claim to have tapped anything.",
                    bytes
                )
                status.text = answer
            } catch (e: Exception) {
                status.text = "Analysis failed: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun match() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
}
