package com.gymmr.app.athlete

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.gymmr.app.coach.CoachHistory
import com.gymmr.app.coach.CoachVoice
import com.gymmr.app.coach.Conversation
import com.gymmr.app.coach.NOTICE
import com.gymmr.app.food.FoodHistory
import com.gymmr.app.food.Pantry
import com.gymmr.app.gym.Gym
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.rank.Climb
import com.gymmr.app.training.Athlete
import com.gymmr.app.training.Book
import com.gymmr.app.training.Going
import com.gymmr.app.training.Memory
import java.security.MessageDigest
import java.time.ZoneId
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * What one account keeps on this phone: the profile, the gym, the conversation, how far the onboarding went
 * and the workouts. Each is saved the moment it changes, so closing the app halfway loses nothing.
 */
class AthleteStore(context: Context, private val email: String) {
    private val app = context.applicationContext

    // Accounts sharing a phone must not see each other's health answers.
    private val prefs = context.getSharedPreferences("athlete-${email.lowercase().sha256()}", Context.MODE_PRIVATE)

    // A file is written whole every time, and months of workouts are much bigger than the rest.
    private val shelf = context.getSharedPreferences("training-${email.lowercase().sha256()}", Context.MODE_PRIVATE)
    private val all = mutableListOf<Saved<*>>()

    var profile by Saved("profile", Profile.serializer()) { Profile() }
    var gym by Saved("gym", Gym.serializer()) { Gym() }
    var conversation by Saved("conversation", Conversation.serializer()) { Conversation() }
    internal var coachHistory by Saved("coachHistory", CoachHistory.serializer()) { CoachHistory() }
    var stage by Saved("stage", Stage.serializer()) { Stage.Goal }
    var voice by Saved("voice", CoachVoice.serializer()) { CoachVoice.Female }
    var muted by Saved("muted", Boolean.serializer()) { false }

    /** The workout going on, if there is one. */
    var going by Saved("going", Going.serializer()) { Going() }

    /** What was said in it. Apart from the workout, which is written again with every tap. */
    var memory by Saved("memory", Memory.serializer()) { Memory() }
    var book by Saved("book", Book.serializer(), shelf) { Book() }

    /** Weight, meals and diet. */
    var pantry by Saved("pantry", Pantry.serializer(), shelf) { Pantry() }
    var foodHistory by Saved("foodHistory", FoodHistory.serializer(), shelf) { FoodHistory() }

    /** Their division, as the server last had it. */
    var climb by Saved("climb", Climb.serializer(), shelf) { Climb() }

    /** The server still has to forget this account. Nothing else goes there until it has. */
    var erasing by Saved("erasing", Boolean.serializer()) { false }

    /** The last [NOTICE] the person said yes to. */
    var noticed by Saved("noticed", Int.serializer()) { 0 }

    init {
        going.session?.let { old -> old.settled().let { if (it !== old) going = Going(it) } }
    }

    /** They said yes to the AI, but the data goes somewhere else now. */
    val outdated get() = noticed < NOTICE && (conversation.accepted || book.agreed || pantry.agreed)

    /** What the server gets to know about this person. */
    fun athlete() = Athlete(profile, gym, ZoneId.systemDefault().id, noticed)

    /** Takes back every yes, and keeps all there is. Each part of the app asks again when it is opened. */
    fun withoutAi() {
        conversation = conversation.copy(accepted = false)
        book = book.copy(agreed = false)
        pantry = pantry.copy(agreed = false)
        if (stage == Stage.Chat) stage = Stage.Notice
    }

    /** Leaves nothing here. What is on the server goes as soon as it can be reached. */
    fun eraseEverything() {
        val alsoThere = book.agreed || pantry.agreed || book.told.isNotEmpty() || erasing
        prefs.edit(commit = true) { clear() }
        shelf.edit(commit = true) { clear() }
        all.forEach { it.reset() }
        if (alsoThere) erasing = true
    }

    private inner class Saved<T : Any>(
        private val key: String,
        private val serializer: KSerializer<T>,
        private val file: SharedPreferences = prefs,
        private val fresh: () -> T,
    ) : ReadWriteProperty<Any?, T> {
        private var current by mutableStateOf(load() ?: fresh())

        init {
            all += this
        }

        override fun getValue(thisRef: Any?, property: KProperty<*>) = current

        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            current = value
            file.edit { putString(key, Stored.encodeToString(serializer, value)) }
        }

        fun reset() {
            current = fresh()
        }

        private fun load(): T? = try {
            file.getString(key, null)?.let { Stored.decodeFromString(serializer, it) }
        } catch (e: SerializationException) {
            Log.e("AthleteStore", "Unreadable $key, starting over", e)
            null
        }
    }

    companion object {
        private val Stored = Json { ignoreUnknownKeys = true }
        private var shared: AthleteStore? = null

        /**
         * The one that everything alive in this process goes by. The screens and the workout behind a locked phone
         * write to the same things, and with one each the last to write would undo the other.
         */
        fun shared(context: Context, email: String): AthleteStore =
            shared?.takeIf { it.app === context.applicationContext && it.email == email } ?: AthleteStore(context, email).also { shared = it }

        private fun String.sha256() = MessageDigest.getInstance("SHA-256").digest(toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
