package com.gymmr.app.coach

import android.content.Context
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.food.FoodServer
import com.gymmr.app.training.ChatGymBrain
import com.gymmr.app.training.GymBrain
import com.gymmr.app.training.TrainingServer
import java.io.File

/**
 * What happens to whatever goes to the AI, for the person to know before saying yes. It is about the models the
 * server uses unless told otherwise. The free ones only answer when the first does not.
 */
const val AI_NOTICE = "Responde o Muse Ember, da Meta, no Google ou na Microsoft, sem guardar nem treinar. " +
    "Se falhar, vai pra Agnes ou Particle, que podem guardar tudo e treinar com isso. " +
    "A voz passa pela Inworld ou pela Fish Audio. Teu nome e teu e-mail não vão. O que já foi não dá pra apagar."

/**
 * Which [AI_NOTICE] this is. Goes up whenever the data starts going somewhere else, and then whoever said yes
 * to the one before is asked again. The server keeps count too, in `server/src/data.ts`.
 */
const val NOTICE = 4

/**
 * What this build can reach. Without a brain the app asks its own questions.
 *
 * @param trainer who is there during a workout.
 * @param door whether the app opens for whoever is signed in, which only our own server says.
 * @param server where the plans are made and kept, which only our own server can do.
 */
class Ai(val brain: Brain? = null, val voice: Voice? = null, val trainer: GymBrain? = null, val server: TrainingServer? = null, val door: Door? = null) {
    /** The food goes to the same server. */
    val food = server?.let { FoodServer(it.backend) }

    companion object {
        fun connect(context: Context, session: SessionStore): Ai {
            val server = AiApi.server(session) ?: return Ai()
            val ai = AiApi(server)
            val speech = Speech(server, Shelf(File(context.cacheDir, "voice")), Loudspeaker(context))
            return Ai(ChatBrain(ai), CoachSenses(ai, speech), ChatGymBrain(ai), TrainingServer.connect(session), server)
        }
    }
}
