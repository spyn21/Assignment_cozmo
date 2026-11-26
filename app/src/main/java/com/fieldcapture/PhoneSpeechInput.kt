package com.fieldcapture

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class PhoneSpeechInput(
    context: Context,
    private val onFinalResult: (String) -> Unit,
    private val onStatus: (String) -> Unit,
) : RecognitionListener {
    private val recognizer =
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context)
        else null
    private val handler = Handler(Looper.getMainLooper())
    private val restart = Runnable { listenOnce() }
    private var active = false
    private var destroyed = false
    private val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
    }

    init {
        recognizer?.setRecognitionListener(this)
    }

    fun start(): Boolean {
        if (recognizer == null) {
            onStatus("No Android speech-recognition service is installed; type the command instead.")
            return false
        }
        active = true
        onStatus("Phone microphone listening. This is the documented mock-mode audio fallback.")
        listenOnce()
        return true
    }

    fun stop() {
        active = false
        handler.removeCallbacks(restart)
        recognizer?.cancel()
        onStatus("Phone microphone stopped.")
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        active = false
        handler.removeCallbacks(restart)
        recognizer?.destroy()
    }

    private fun listenOnce() {
        if (!active || destroyed) return
        try {
            recognizer?.startListening(intent)
        } catch (error: IllegalStateException) {
            onStatus("Phone speech recognizer is busy: ${error.message ?: "try again"}")
            scheduleRestart(1_000)
        }
    }

    private fun scheduleRestart(delayMillis: Long = 350) {
        handler.removeCallbacks(restart)
        if (active && !destroyed) handler.postDelayed(restart, delayMillis)
    }

    override fun onResults(results: android.os.Bundle?) {
        val phrase = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
        if (!phrase.isNullOrBlank()) onFinalResult(phrase)
        scheduleRestart()
    }

    override fun onError(error: Int) {
        if (active) {
            onStatus("Speech recognition paused (code $error); listening will retry.")
            scheduleRestart(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1_000 else 600)
        }
    }

    override fun onReadyForSpeech(params: android.os.Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
    override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
}
