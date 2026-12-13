package com.ceu.arquivos

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Narração de texto (voz do próprio Android, em português do Brasil). */
class Tts(context: Context, private val rate: () -> Float, private val msg: (String) -> Unit) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var ready = false
    private var pending: (() -> Unit)? = null
    private var chunks: List<String> = emptyList()
    private var idx = 0
    private var paused = false

    /** Verdadeiro enquanto há narração em andamento (ou pausada). */
    var active by mutableStateOf(false)
        private set

    private fun ensure(then: () -> Unit) {
        if (ready) {
            then()
            return
        }
        pending = then
        if (engine != null) return
        engine = TextToSpeech(app) { status ->
            main.post {
                if (status == TextToSpeech.SUCCESS) {
                    ready = true
                    engine?.setLanguage(Locale("pt", "BR"))
                    engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            main.post { next() }
                        }

                        @Suppress("OVERRIDE_DEPRECATION")
                        override fun onError(utteranceId: String?) {
                            main.post { next() }
                        }
                    })
                    val p = pending
                    pending = null
                    p?.invoke()
                } else {
                    msg("Narração indisponível neste aparelho")
                    engine = null
                    pending = null
                    active = false
                }
            }
        }
    }

    private fun next() {
        idx++
        if (active && !paused) speakNext()
    }

    private fun speakNext() {
        if (!active || idx >= chunks.size) {
            stop()
            msg("Narração concluída")
            return
        }
        val e = engine ?: return
        e.setSpeechRate(rate())
        e.speak(chunks[idx], TextToSpeech.QUEUE_FLUSH, null, "u$idx")
    }

    fun toggle(text: String) {
        if (active) {
            if (paused) {
                paused = false
                msg("Narração retomada")
                ensure { speakNext() }
            } else {
                paused = true
                engine?.stop()
                msg("Narração pausada")
            }
            return
        }
        val t = text.trim()
        if (t.isEmpty()) {
            msg("Nenhum texto para narrar")
            return
        }
        chunks = Fs.splitText(t)
        idx = 0
        paused = false
        active = true
        ensure { speakNext() }
    }

    fun stop() {
        engine?.stop()
        active = false
        paused = false
        chunks = emptyList()
        idx = 0
    }

    fun shutdown() {
        stop()
        engine?.shutdown()
        engine = null
        ready = false
    }
}
