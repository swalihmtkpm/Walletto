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
import com.google.firebase.auth.OAuthProvider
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
 * Google Sign-In via Jetpack Credential Manager (GetSignInWithGoogleOption for interactive
 * sign-in; separate GetGoogleIdOption for silent auto sign-in), with automatic Firebase
 * OAuthProvider("google.com") browser fallback when Credential Manager is unavailable,
 * on Play Services cooldown ([28436]), missing SHA-1 ([16]), or emulator has no device account.
 * Never uses anonymous auth or email/password auth.
 */
object AuthManager {
    private const val TAG = "Auth"

    @Volatile
    var isAuthInProgress: Boolean = false
        private set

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
     * Resolves default_web_client_id generated from app/google-services.json via R.string.
     */
    private fun resolveDefaultWebClientId(context: Context): String? {
        return runCatching {
            context.getString(com.example.R.string.default_web_client_id)
        }.getOrNull()?.takeIf { it.isNotBlank() }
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
     * Direct Firebase Google OAuth provider flow via Chrome Custom Tab
     * (https://<project>.firebaseapp.com/__/auth/handler). Produces the exact same
     * Firebase UID and google.com provider as Credential Manager and Desktop, without
     * requiring a pre-signed-in Play Services account or being blocked by Credential Manager cooldowns.
     */
    suspend fun signInWithGoogleProvider(activity: Activity): GoogleSignInOutcome {
        if (!ensureFirebaseInitialized(activity)) {
            return GoogleSignInOutcome.Error(
                "Google Sign-In is not linked in this build yet. Add the GOOGLE_SERVICES_JSON secret in GitHub Settings -> Secrets -> Actions and rebuild."
            )
        }
        isAuthInProgress = true
        return try {
            val auth = Firebase.auth
            // Safely consume any pending result; if a prior attempt was cancelled/failed,
            // ignore that stale error and start a fresh Google OAuth sign-in flow.
            val pendingResult = auth.pendingAuthResult?.let { pendingTask ->
                runCatching { pendingTask.await() }.getOrNull()
            }
            val authResult = pendingResult ?: run {
                val provider = OAuthProvider.newBuilder("google.com")
                    .setScopes(listOf("email", "profile"))
                    .addCustomParameter("prompt", "select_account")
                    .build()
                auth.startActivityForSignInWithProvider(activity, provider).await()
            }
            val user = authResult.user
            if (user != null) {
                GoogleSignInOutcome.Success(user.toSignedInGoogleUser())
            } else {
                GoogleSignInOutcome.Error("Google Sign-In completed without a user profile.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            Log.w(TAG, "Firebase Google OAuth provider sign-in ended: $msg", e)
            if (msg.contains("canceled", ignoreCase = true) || msg.contains("cancelled", ignoreCase = true)) {
                GoogleSignInOutcome.Cancelled
            } else {
                GoogleSignInOutcome.Error(msg.ifBlank { "Google Sign-In failed. Check your internet connection and retry." })
            }
        } finally {
            isAuthInProgress = false
        }
    }

    private fun shouldFallbackToGoogleBrowser(e: GetCredentialCancellationException, elapsedMs: Long): Boolean {
        val raw = "${e.errorMessage ?: ""} ${e.message ?: ""}".lowercase()
        val isPlayServicesFailure = raw.contains("reauth") ||
            raw.contains("28436") ||
            raw.contains("[16]") ||
            raw.contains("16:") ||
            raw.contains("blocked") ||
            raw.contains("developer") ||
            raw.contains("configuration") ||
            raw.contains("signature") ||
            raw.contains("cannot find") ||
            raw.contains("no credential") ||
            raw.contains("unavailable") ||
            raw.contains("timeout") ||
            raw.contains("failed") ||
            raw.contains("error")
        // Fast (<2500ms) cancellation or Play Services rejection indicates Credential Manager
        // auto-dismissed (e.g., SHA-1 mismatch on custom release APK, emulator without account, or cooldown).
        return isPlayServicesFailure || elapsedMs < 2500L
    }

    /**
     * Interactive Sign-In with Google using strictly one GetSignInWithGoogleOption per request,
     * with automatic fallback to Firebase Google OAuthProvider when Credential Manager cannot complete.
     */
    suspend fun signInInteractive(activity: Activity): GoogleSignInOutcome {
        if (!ensureFirebaseInitialized(activity)) {
            return GoogleSignInOutcome.Error(
                "Google Sign-In is not linked in this GitHub build yet. Add the GOOGLE_SERVICES_JSON secret in GitHub Settings -> Secrets -> Actions and rebuild, or install the APK exported directly from AI Studio."
            )
        }
        val clientId = resolveDefaultWebClientId(activity)
        if (clientId == null) {
            Log.w(TAG, "default_web_client_id missing; using Firebase Google OAuth provider flow.")
            return signInWithGoogleProvider(activity)
        }

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        val credentialManager = CredentialManager.create(activity)
        val startedAt = System.currentTimeMillis()
        isAuthInProgress = true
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
                signInWithGoogleProvider(activity)
            }
        } catch (e: GetCredentialCancellationException) {
            val elapsedMs = System.currentTimeMillis() - startedAt
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed (${elapsedMs}ms): ${e.errorMessage ?: e.message}", e)
            if (shouldFallbackToGoogleBrowser(e, elapsedMs)) {
                Log.w(TAG, "Falling back to Firebase Google OAuth provider after CredentialManager auto-cancel.")
                signInWithGoogleProvider(activity)
            } else {
                GoogleSignInOutcome.Cancelled
            }
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credential on device (${e.message}); falling back to Google browser sign-in.", e)
            signInWithGoogleProvider(activity)
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Credential Manager error (${e.type}: ${e.errorMessage}); falling back to Google browser sign-in.", e)
            signInWithGoogleProvider(activity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            GoogleSignInOutcome.Error(e.localizedMessage ?: "Google Sign-In failed. Check internet connection.")
        } finally {
            isAuthInProgress = false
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
