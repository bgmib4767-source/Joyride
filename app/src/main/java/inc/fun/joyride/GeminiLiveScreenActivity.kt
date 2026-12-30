package inc.`fun`.joyride

import android.app.Activity
import android.content.*
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.io.File

/** User-triggered, one-frame MediaProjection capture followed by optional Gemini analysis. */
class GeminiLiveScreenActivity : ComponentActivity() {
    private lateinit var status: TextView
    private lateinit var analyzeButton: Button
    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val service = Intent(this, GeminiScreenCaptureService::class.java).apply {
                putExtra(GeminiScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(GeminiScreenCaptureService.EXTRA_RESULT_DATA, result.data)
            }
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
            status.text = "Capturing one screen frame…"
        } else status.text = "Screen sharing permission was not granted."
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == GeminiScreenCaptureService.ACTION_CAPTURED) {
                status.text = "Screenshot captured. Tap Analyze with Gemini to send it."
                analyzeButton.isEnabled = true
            } else {
                status.text = "Could not capture the screen. Please try again."
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Gemini Live Screen"
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(20)) }
        root.addView(TextView(this).apply {
            text = "Capture one screen image using Android's screen-sharing consent. Nothing is captured until you approve. The image is sent to Gemini only when you tap Analyze."
            textSize = 16f
        }, match())
        root.addView(Button(this).apply {
            text = "Start screen capture"
            setOnClickListener {
                analyzeButton.isEnabled = false
                val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                consent.launch(manager.createScreenCaptureIntent())
            }
        }, match())
        analyzeButton = Button(this).apply { text = "Analyze captured screen with Gemini"; isEnabled = File(cacheDir, "gemini-latest-screen.jpg").exists(); setOnClickListener { analyze() } }
        root.addView(analyzeButton, match())
        status = TextView(this).apply { text = "Waiting for your permission…"; textSize = 15f }
        root.addView(status, match())
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply { addAction(GeminiScreenCaptureService.ACTION_CAPTURED); addAction(GeminiScreenCaptureService.ACTION_FAILED) }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED) else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
    }
    override fun onStop() { runCatching { unregisterReceiver(receiver) }; super.onStop() }

    private fun analyze() {
        val key = GeminiKeyStore(this).read()
        if (key.isNullOrBlank()) { status.text = "Save a Gemini API key first."; return }
        val file = File(cacheDir, "gemini-latest-screen.jpg")
        if (!file.exists()) { status.text = "Capture a screen first."; return }
        analyzeButton.isEnabled = false
        status.text = "Sending the approved screenshot to Gemini…"
        lifecycleScope.launch {
            try {
                val answer = GeminiClient(key).analyzeImage(
                    "Describe the visible screen and suggest a helpful next step. Do not claim to have interacted with the device or tapped anything.",
                    file.readBytes()
                )
                status.text = answer
            } catch (e: Exception) { status.text = "Gemini analysis failed: ${e.message ?: e.javaClass.simpleName}" }
            finally { analyzeButton.isEnabled = true }
        }
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun match() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
}
