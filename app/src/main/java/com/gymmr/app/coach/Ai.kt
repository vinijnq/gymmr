package com.gymmr.app.coach

import android.content.Context
import com.gymmr.app.auth.SessionStore
import java.io.File

/** The AI this build can reach. With neither, the app asks its own questions. */
class Ai(val brain: Brain? = null, val voice: Voice? = null) {
    companion object {
        fun connect(context: Context, session: SessionStore): Ai {
            val mistral = Mistral.connect(session) ?: return Ai()
            // Only our server has the key to the voice, so a build that goes straight to Mistral listens and does not speak.
            val speech = Mistral.server(session)?.let { Speech(it, Shelf(File(context.cacheDir, "voice")), Loudspeaker) }
            return Ai(MistralBrain(mistral), CoachSenses(mistral, speech))
        }
    }
}
