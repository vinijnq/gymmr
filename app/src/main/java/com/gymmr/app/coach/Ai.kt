package com.gymmr.app.coach

import android.content.Context
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.food.FoodServer
import com.gymmr.app.training.GymBrain
import com.gymmr.app.training.MistralGymBrain
import com.gymmr.app.training.TrainingServer
import java.io.File

/**
 * What this build can reach. Without a brain the app asks its own questions.
 *
 * @param trainer who is there during a workout.
 * @param server where the plans are made and kept, which only our own server can do.
 */
class Ai(val brain: Brain? = null, val voice: Voice? = null, val trainer: GymBrain? = null, val server: TrainingServer? = null) {
    /** The food goes to the same server. */
    val food = server?.let { FoodServer(it.backend) }

    companion object {
        fun connect(context: Context, session: SessionStore): Ai {
            val mistral = Mistral.connect(session) ?: return Ai()
            // Only our server has the key to the voice, so a build that goes straight to Mistral listens and does not speak.
            val speech = Mistral.server(session)?.let { Speech(it, Shelf(File(context.cacheDir, "voice")), Loudspeaker) }
            return Ai(MistralBrain(mistral), CoachSenses(mistral, speech), MistralGymBrain(mistral), TrainingServer.connect(session))
        }
    }
}
