package com.gymmr.app.coach

import com.gymmr.app.auth.SessionStore
import com.gymmr.app.training.GymBrain
import com.gymmr.app.training.MistralGymBrain
import com.gymmr.app.training.TrainingServer

/**
 * What this build can reach. Without a brain the app asks its own questions.
 *
 * @param trainer who is there during a workout.
 * @param server where the plans are made and kept, which only our own server can do.
 */
class Ai(val brain: Brain? = null, val voice: Voice? = null, val trainer: GymBrain? = null, val server: TrainingServer? = null) {
    companion object {
        fun connect(session: SessionStore): Ai {
            val mistral = Mistral.connect(session) ?: return Ai()
            return Ai(MistralBrain(mistral), MistralVoice(mistral), MistralGymBrain(mistral), TrainingServer.connect(session))
        }
    }
}
