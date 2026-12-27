package com.gymmr.app.auth

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

data class Account(val name: String, val email: String)

/**
 * What somebody still has to do on the site before the app opens for them.
 *
 * @param why how the server says it, see `server/src/accounts.ts`.
 * @param page where on the site it is done.
 */
enum class Gate(val why: String, val page: String) {
    NoAccount("no_account", "cadastro"),
    NoPlan("no_plan", "plano"),
}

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

    /** Only the server closes it or opens it again, so that nobody is kept out for being offline. */
    var gate by mutableStateOf(gateOf(prefs.getString("gate", null)))
        private set

    /** @param why what the server said is missing, or null if it opened. Anything else it may say changes nothing. */
    fun gated(why: String?) {
        // An answer to somebody who has just signed out is about nobody here.
        val next = gateOf(why.takeIf { serverToken != null })
        if (next == gate || (why != null && next == null)) return
        prefs.edit { putString("gate", next?.why) }
        gate = next
    }

    private fun gateOf(why: String?) = Gate.entries.find { it.why == why }

    init {
        // Remove sessions saved by older builds that allowed skipping Google sign-in.
        if (account == Account("Teste", "teste@gymmr.app")) signOut()
    }

    val seenLanding get() = prefs.getBoolean("seenLanding", false)

    fun markLandingSeen() = prefs.edit { putBoolean("seenLanding", true) }

    /** Somebody is on their way in, and the server can already say whether the app opens for them. */
    fun arriving(googleIdToken: String) {
        // Another account may have been left halfway.
        serverToken = null
        gated(null)
        this.googleIdToken = googleIdToken
    }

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
        gated(null)
        googleIdToken = null
        account = null
    }
}
