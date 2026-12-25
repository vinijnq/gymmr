package com.gymmr.app.coach

import com.gymmr.app.auth.SessionStore

/** The AI this build can reach. With neither, the app asks its own questions. */
class Ai(val brain: Brain? = null, val voice: Voice? = null) {
    companion object {
        fun connect(session: SessionStore): Ai {
            val mistral = Mistral.connect(session) ?: return Ai()
            return Ai(MistralBrain(mistral), MistralVoice(mistral))
        }
    }
}
