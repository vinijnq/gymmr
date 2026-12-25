package com.gymmr.app.athlete

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.gymmr.app.coach.CoachVoice
import com.gymmr.app.coach.Conversation
import com.gymmr.app.gym.Gym
import com.gymmr.app.onboarding.Stage
import java.security.MessageDigest
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * What one account keeps on this phone: the profile, the gym, the conversation and how far the onboarding
 * went. Each is saved the moment it changes, so closing the app halfway loses nothing.
 */
class AthleteStore(context: Context, email: String) {
    // Accounts sharing a phone must not see each other's health answers.
    private val prefs = context.getSharedPreferences("athlete-${email.lowercase().sha256()}", Context.MODE_PRIVATE)
    private val all = mutableListOf<Saved<*>>()

    var profile by Saved("profile", Profile.serializer()) { Profile() }
    var gym by Saved("gym", Gym.serializer()) { Gym() }
    var conversation by Saved("conversation", Conversation.serializer()) { Conversation() }
    var stage by Saved("stage", Stage.serializer()) { Stage.Goal }
    var voice by Saved("voice", CoachVoice.serializer()) { CoachVoice.Female }
    var muted by Saved("muted", Boolean.serializer()) { false }

    fun eraseEverything() {
        prefs.edit(commit = true) { clear() }
        all.forEach { it.reset() }
    }

    private inner class Saved<T : Any>(
        private val key: String,
        private val serializer: KSerializer<T>,
        private val fresh: () -> T,
    ) : ReadWriteProperty<Any?, T> {
        private var current by mutableStateOf(load() ?: fresh())

        init {
            all += this
        }

        override fun getValue(thisRef: Any?, property: KProperty<*>) = current

        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            current = value
            prefs.edit { putString(key, Stored.encodeToString(serializer, value)) }
        }

        fun reset() {
            current = fresh()
        }

        private fun load(): T? = try {
            prefs.getString(key, null)?.let { Stored.decodeFromString(serializer, it) }
        } catch (e: SerializationException) {
            Log.e("AthleteStore", "Unreadable $key, starting over", e)
            null
        }
    }

    private companion object {
        val Stored = Json { ignoreUnknownKeys = true }

        fun String.sha256() = MessageDigest.getInstance("SHA-256").digest(toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
