package com.gymmr.app.auth

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

data class Account(val name: String, val email: String)

/** Who is signed in on this phone, and whether they have been past the landing screen. */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    var account by mutableStateOf(
        prefs.getString("email", null)?.let { Account(prefs.getString("name", null).orEmpty(), it) },
    )
        private set

    /** Proof of who this is, for the server to check. Google makes it last an hour, so it is not worth keeping. */
    var googleIdToken: String? = null
        private set

    /** What our server gave in return. */
    var serverToken: String?
        get() = prefs.getString("serverToken", null)
        set(value) = prefs.edit { putString("serverToken", value) }

    init {
        // Remove sessions saved by older builds that allowed skipping Google sign-in.
        if (account == Account("Teste", "teste@gymmr.app")) signOut()
    }

    val seenLanding get() = prefs.getBoolean("seenLanding", false)

    fun markLandingSeen() = prefs.edit { putBoolean("seenLanding", true) }

    fun signIn(account: Account, googleIdToken: String? = null) {
        this.googleIdToken = googleIdToken
        prefs.edit {
            putString("name", account.name)
            putString("email", account.email)
        }
        this.account = account
    }

    fun signOut() {
        prefs.edit {
            remove("name")
            remove("email")
            remove("serverToken")
        }
        googleIdToken = null
        account = null
    }
}
