package im.voai.twinkeys

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.inputmethod.InputConnection
import java.util.Locale

/** Speech to text through the phone's own speech service. */
class Dictation(private val context: Context, private val connection: () -> InputConnection?, private val changed: (Boolean, String?) -> Unit) {
    private var recognizer: SpeechRecognizer? = null
    val on get() = recognizer != null

    fun allowed() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun possible() = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(lang: Lang) {
        val r = SpeechRecognizer.createSpeechRecognizer(context); recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            private fun best(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
            override fun onPartialResults(b: Bundle?) { if (recognizer === r) best(b).let { if (it.isNotEmpty()) connection()?.setComposingText(gap() + it, 1) } }
            override fun onResults(b: Bundle?) { if (recognizer !== r) return; best(b).let { if (it.isNotEmpty()) connection()?.commitText(gap() + it, 1) }; close(null) }
            override fun onError(error: Int) {
                if (recognizer !== r) return
                close(when (error) { SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_CLIENT -> null
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Dictation needs an internet connection"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Allow the microphone for iKeyboard and for your phone's speech service"
                    else -> "Dictation stopped (error $error)" })
            }
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(t: Int, b: Bundle?) {}
        })
        space = if (lang.converts || lang.thai) false else connection()?.getTextBeforeCursor(1, 0)?.lastOrNull()?.let { !it.isWhitespace() } ?: false
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.speech).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        changed(true, null)
        if (!lang.thai || Build.VERSION.SDK_INT < 33) return r.startListening(intent)

        var started = false
        fun listen(offline: Boolean) {
            if (started || recognizer !== r) return
            started = true
            if (offline) intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            r.startListening(intent)
        }
        // Some speech services never answer the support query.
        Handler(context.mainLooper).postDelayed({ listen(false) }, 500)
        r.checkRecognitionSupport(intent, context.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                listen(support.installedOnDeviceLanguages.any { Locale.forLanguageTag(it.replace('_', '-')).language == "th" })
            }
            override fun onError(error: Int) = listen(false)
        })
    }
    private var space = false
    private fun gap() = if (space) " " else ""

    /** Stop and keep what has been heard so far. */
    fun stop() { if (on) { connection()?.finishComposingText(); close(null) } }
    private fun close(message: String?) { connection()?.finishComposingText(); recognizer?.destroy(); recognizer = null; changed(false, message) }
}
