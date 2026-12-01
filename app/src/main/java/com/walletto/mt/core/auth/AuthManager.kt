package com.walletto.mt.core.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class SignedInGoogleUser(
    val uid: String,
    val displayName: String,
    val email: String,
    val photoUrl: String,
    val createdAtMillis: Long
)

sealed interface GoogleSignInOutcome {
    data class Success(val user: SignedInGoogleUser) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

/**
 * Google Sign-In via Jetpack Credential Manager exclusively (GetSignInWithGoogleOption for
 * interactive sign-in; separate GetGoogleIdOption for silent auto sign-in).
 * Never uses anonymous auth or email/password auth.
 */
object AuthManager {
    private const val TAG = "Auth"

    /**
     * Ensures FirebaseApp is initialized from generated google-services.json resources,
     * even on OEM ROMs where ContentProvider init may be deferred.
     */
    fun ensureFirebaseInitialized(context: Context): Boolean {
        val appCtx = context.applicationContext
        if (FirebaseApp.getApps(appCtx).isNotEmpty()) return true
        return runCatching {
            FirebaseApp.initializeApp(appCtx) != null || FirebaseApp.getApps(appCtx).isNotEmpty()
        }.getOrDefault(false)
    }

    /**
     * Resolves default_web_client_id generated from app/google-services.json.
     */
    private fun resolveDefaultWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun authStateFlow(auth: FirebaseAuth = Firebase.auth): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun currentFirebaseUser(): FirebaseUser? = try {
        Firebase.auth.currentUser
    } catch (_: Exception) {
        null
    }

    private fun FirebaseUser.toSignedInGoogleUser(): SignedInGoogleUser = SignedInGoogleUser(
        uid = uid,
        displayName = displayName.orEmpty().ifBlank { email?.substringBefore("@") ?: "Walletto User" },
        email = email.orEmpty(),
        photoUrl = photoUrl?.toString().orEmpty(),
        createdAtMillis = metadata?.creationTimestamp ?: System.currentTimeMillis()
    )

    /**
     * Silent startup check using a single GetGoogleIdOption per GetCredentialRequest.
     */
    suspend fun attemptSilentSignIn(context: Context): SignedInGoogleUser? {
        if (!ensureFirebaseInitialized(context)) return null
        val existing = currentFirebaseUser()
        if (existing != null) return existing.toSignedInGoogleUser()

        val clientId = resolveDefaultWebClientId(context) ?: return null

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val credentialManager = CredentialManager.create(context)
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                    .await()
                authResult.user?.toSignedInGoogleUser()
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Interactive Sign-In with Google using strictly one GetSignInWithGoogleOption per request.
     * Catches GetCredentialCancellationException separately for diagnostic observability.
     */
    suspend fun signInInteractive(activity: Activity): GoogleSignInOutcome {
        if (!ensureFirebaseInitialized(activity)) {
            return GoogleSignInOutcome.Error(
                "This APK was built without app/google-services.json. Add GOOGLE_SERVICES_JSON_BASE64 in GitHub Secrets (or commit app/google-services.json) and rebuild, or install the APK exported directly from AI Studio."
            )
        }
        val clientId = resolveDefaultWebClientId(activity)
            ?: return GoogleSignInOutcome.Error(
                "Google Sign-In OAuth client ID (default_web_client_id) is missing in this APK. Rebuild with app/google-services.json included."
            )

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        val credentialManager = CredentialManager.create(activity)
        return try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                    .await()
                val user = authResult.user
                if (user != null) {
                    GoogleSignInOutcome.Success(user.toSignedInGoogleUser())
                } else {
                    GoogleSignInOutcome.Error("Firebase authentication returned no user.")
                }
            } else {
                GoogleSignInOutcome.Error("Unexpected credential type received.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            GoogleSignInOutcome.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credential available on device: ${e.message}", e)
            GoogleSignInOutcome.Error("No Google account found on this device. Add a Google account in Android Settings and try again.")
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Credential Manager error during Google Sign-In", e)
            GoogleSignInOutcome.Error(e.errorMessage?.toString() ?: e.localizedMessage ?: "Google Sign-In failed. Ensure Google Play Services is updated.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            GoogleSignInOutcome.Error(e.localizedMessage ?: "Google Sign-In failed. Check internet connection.")
        }
    }

    /**
     * Safe Sign-Out inside NonCancellable context.
     * Detaches cloud resources first via onBeforeSignOut, clears Credential Manager state,
     * and signs out FirebaseAuth without touching local SQLite data.
     */
    suspend fun signOut(
        context: Context,
        onBeforeSignOut: suspend () -> Unit = {}
    ) {
        withContext(NonCancellable) {
            try {
                onBeforeSignOut()
            } catch (e: Exception) {
                Log.w(TAG, "Cleanup before sign-out warning: ${e.message}")
            }
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                try {
                    Firebase.auth.signOut()
                } catch (e: Exception) {
                    Log.w(TAG, "Firebase signOut warning: ${e.message}")
                }
            }
        }
    }
}
