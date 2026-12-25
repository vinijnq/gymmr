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

    val seenLanding get() = prefs.getBoolean("seenLanding", false)

    fun markLandingSeen() = prefs.edit { putBoolean("seenLanding", true) }

    fun signIn(account: Account) {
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
        }
        account = null
    }
}
