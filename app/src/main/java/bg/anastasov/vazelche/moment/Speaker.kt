package bg.anastasov.vazelche.moment

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Says a reminder out loud with the phone's Bulgarian voice; music gets quieter meanwhile. */
object Speaker {
    private var tts: TextToSpeech? = null

    fun say(ctx: Context, text: String) {
        val app = ctx.applicationContext
        runCatching { tts?.shutdown() }
        var t: TextToSpeech? = null
        t = TextToSpeech(app) { status -> Handler(Looper.getMainLooper()).post { t?.let { start(app, it, status, text) } } }
        tts = t
    }

    private fun start(app: Context, t: TextToSpeech, status: Int, text: String) {
        if (status != TextToSpeech.SUCCESS || t.setLanguage(Locale("bg", "BG")) < TextToSpeech.LANG_AVAILABLE) { t.shutdown(); return }
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        t.setAudioAttributes(attrs)
        val am = app.getSystemService(AudioManager::class.java)
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attrs).build()
        fun end() { am.abandonAudioFocusRequest(focus); t.shutdown() }
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) = end()
            @Deprecated("Deprecated in Java") override fun onError(id: String?) = end()
        })
        am.requestAudioFocus(focus)
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vazelche")
    }
}
