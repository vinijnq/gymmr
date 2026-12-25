package com.gymmr.app.auth

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.gymmr.app.BuildConfig

sealed interface SignInResult {
    class Success(val account: Account, val idToken: String) : SignInResult
    data class Failure(val message: String) : SignInResult
    data object Cancelled : SignInResult
}

/**
 * Sign in with Google through Credential Manager.
 *
 * On the phone the ID token is only read. Our server is the one that verifies it, see `server/src/session.ts`.
 */
class GoogleAuth(private val webClientId: String = BuildConfig.GOOGLE_WEB_CLIENT_ID) {

    /** [context] must be an Activity: the account picker opens on top of it. */
    suspend fun signIn(context: Context): SignInResult {
        if (webClientId.isBlank()) {
            return SignInResult.Failure("Falta configurar o login com Google. O passo a passo está no README.")
        }
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
            .build()
        return try {
            val credential = CredentialManager.create(context).getCredential(context, request).credential
            val google = GoogleIdTokenCredential.createFrom(credential.data)
            SignInResult.Success(Account(name = google.displayName.orEmpty(), email = google.id), google.idToken)
        } catch (e: GetCredentialCancellationException) {
            SignInResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google account available", e)
            SignInResult.Failure("Nenhuma conta Google neste celular. Adiciona uma nos ajustes e tenta de novo.")
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Google sign-in failed", e)
            SignInResult.Failure("Não deu pra conectar com o Google. Confere a internet e tenta de novo.")
        } catch (e: GoogleIdTokenParsingException) {
            Log.e(TAG, "Unreadable Google ID token", e)
            SignInResult.Failure("O Google respondeu algo inesperado. Tenta de novo.")
        }
    }

    suspend fun signOut(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            Log.w(TAG, "Could not clear credential state", e)
        }
    }

    private companion object {
        const val TAG = "GoogleAuth"
    }
}
