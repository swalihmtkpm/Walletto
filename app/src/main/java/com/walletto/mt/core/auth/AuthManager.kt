package com.walletto.mt.core.auth

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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
import java.security.MessageDigest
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

data class SigningDiagnostics(
    val packageName: String,
    val sha1: String,
    val sha256: String
)

sealed interface GoogleSignInOutcome {
    data class Success(val user: SignedInGoogleUser) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Error(
        val message: String,
        val signingDiagnostics: SigningDiagnostics? = null
    ) : GoogleSignInOutcome
}

/**
 * Google Sign-In via Jetpack Credential Manager:
 * 1. Primary interactive flow: GetSignInWithGoogleOption (strictly 1 option per GetCredentialRequest).
 * 2. Secondary native fallback: GetGoogleIdOption(filterByAuthorizedAccounts = false) in its own
 *    separate GetCredentialRequest (handles OEM/Samsung devices where SiWG sheet rejects or hits cooldown).
 * 3. Browser fallback: Firebase OAuthProvider("google.com") via Chrome Custom Tab when Credential
 *    Manager cannot complete (e.g. emulator with no Google account, Play Services cooldown, or
 *    unregistered custom release APK SHA-1).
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

    /**
     * Reads the current APK's signing certificate SHA-1 and SHA-256 fingerprints
     * strictly for actionable diagnostics when Firebase rejects an unregistered release/debug key.
     */
    @Suppress("DEPRECATION")
    fun getSigningDiagnostics(context: Context): SigningDiagnostics? = runCatching {
        val pm = context.packageManager
        val pkg = context.packageName
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            val signatures = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
            signatures?.firstOrNull()?.toByteArray()
        } else {
            val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return@runCatching null

        val sha1 = MessageDigest.getInstance("SHA-1")
            .digest(certBytes)
            .joinToString(":") { "%02X".format(it) }
        val sha256 = MessageDigest.getInstance("SHA-256")
            .digest(certBytes)
            .joinToString(":") { "%02X".format(it) }
        SigningDiagnostics(packageName = pkg, sha1 = sha1, sha256 = sha256)
    }.getOrNull()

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
     * Recovers a completed Firebase OAuth browser sign-in if Android recreated the Activity
     * while the Chrome Custom Tab was open.
     */
    suspend fun consumePendingGoogleSignIn(context: Context): SignedInGoogleUser? {
        if (!ensureFirebaseInitialized(context)) return null
        val auth = runCatching { Firebase.auth }.getOrNull() ?: return null
        val pendingTask = auth.pendingAuthResult ?: return null
        return try {
            pendingTask.await().user?.toSignedInGoogleUser()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Pending Google Sign-In result discarded: ${e.message}")
            null
        }
    }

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
     * Firebase UID and google.com provider as Credential Manager and Desktop.
     */
    suspend fun signInWithGoogleProvider(
        activity: Activity,
        priorCredentialManagerError: String? = null
    ): GoogleSignInOutcome {
        if (!ensureFirebaseInitialized(activity)) {
            return GoogleSignInOutcome.Error(
                "Google Sign-In is not linked in this build yet. Add the GOOGLE_SERVICES_JSON secret in GitHub Settings -> Secrets -> Actions and rebuild."
            )
        }
        val startedAt = System.currentTimeMillis()
        isAuthInProgress = true
        return try {
            val auth = Firebase.auth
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
            val elapsedMs = System.currentTimeMillis() - startedAt
            val msg = e.localizedMessage.orEmpty()
            Log.w(TAG, "Firebase Google OAuth provider sign-in ended (${elapsedMs}ms): $msg", e)
            val looksCancelled = msg.contains("canceled", ignoreCase = true) ||
                msg.contains("cancelled", ignoreCase = true)
            if (looksCancelled && elapsedMs >= 1500L && priorCredentialManagerError.isNullOrBlank()) {
                GoogleSignInOutcome.Cancelled
            } else {
                buildDiagnosticOutcome(
                    context = activity,
                    cmError = priorCredentialManagerError,
                    browserError = msg.ifBlank { "Browser Google Sign-In could not complete." }
                )
            }
        } finally {
            isAuthInProgress = false
        }
    }

    private fun isPlayServicesRejection(rawMessage: String): Boolean {
        val raw = rawMessage.lowercase()
        return raw.contains("reauth") ||
            raw.contains("28436") ||
            raw.contains("[16]") ||
            raw.contains("16:") ||
            raw.contains("[10]") ||
            raw.contains("10:") ||
            raw.contains("blocked") ||
            raw.contains("developer") ||
            raw.contains("configuration") ||
            raw.contains("signature") ||
            raw.contains("certificate") ||
            raw.contains("cert") ||
            raw.contains("cannot find") ||
            raw.contains("no credential") ||
            raw.contains("unavailable") ||
            raw.contains("timeout") ||
            raw.contains("failed") ||
            raw.contains("error")
    }

    private fun shouldRetryOrFallback(e: GetCredentialCancellationException, elapsedMs: Long): Boolean {
        val raw = "${e.errorMessage ?: ""} ${e.message ?: ""}"
        return isPlayServicesRejection(raw) || elapsedMs < 2500L
    }

    private fun buildDiagnosticOutcome(
        context: Context,
        cmError: String?,
        browserError: String?
    ): GoogleSignInOutcome.Error {
        val combined = listOfNotNull(cmError, browserError).joinToString(" | ")
        val lower = combined.lowercase()
        val likelyShaMismatch = lower.contains("certificate") ||
            lower.contains("cert_hash") ||
            lower.contains("package certificate") ||
            lower.contains("10:") ||
            lower.contains("[10]") ||
            lower.contains("developer") ||
            lower.contains("reauth") ||
            lower.contains("[16]") ||
            lower.contains("16:") ||
            lower.contains("signature") ||
            lower.contains("configuration") ||
            lower.contains("not authorized")

        if (likelyShaMismatch) {
            val diag = getSigningDiagnostics(context)
            return GoogleSignInOutcome.Error(
                message = "This installed APK's signing certificate is not registered in Firebase Console (spr-madin-notifications -> Project Settings -> com.walletto.mt). Copy the SHA-1 & SHA-256 below and add them in Firebase Console (or install Walletto-mt-debug-apk).",
                signingDiagnostics = diag
            )
        }
        val msg = when {
            !browserError.isNullOrBlank() && !browserError.contains("canceled", ignoreCase = true) -> browserError
            !cmError.isNullOrBlank() -> "Google Sign-In failed: $cmError"
            else -> "Google Sign-In could not complete. Check your internet connection, ensure Chrome or a default browser is enabled, and retry."
        }
        return GoogleSignInOutcome.Error(
            message = msg,
            signingDiagnostics = getSigningDiagnostics(context)
        )
    }

    private suspend fun exchangeCredentialWithFirebase(
        cred: androidx.credentials.Credential
    ): GoogleSignInOutcome? {
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
            val authResult = Firebase.auth
                .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                .await()
            val user = authResult.user
            return if (user != null) {
                GoogleSignInOutcome.Success(user.toSignedInGoogleUser())
            } else {
                GoogleSignInOutcome.Error("Firebase authentication returned no user.")
            }
        }
        return null
    }

    /**
     * Interactive Sign-In with Google:
     * 1. Primary: GetSignInWithGoogleOption (strictly 1 option per GetCredentialRequest).
     * 2. Secondary: GetGoogleIdOption(filterByAuthorizedAccounts = false) in its own separate request.
     * 3. Fallback: Firebase OAuthProvider("google.com") browser flow via Chrome Custom Tab.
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
            return signInWithGoogleProvider(activity, priorCredentialManagerError = "default_web_client_id missing")
        }

        val credentialManager = CredentialManager.create(activity)
        var lastCmError: String? = null
        var userCancelledPrimary = false

        isAuthInProgress = true
        try {
            // Stage 1: Standard interactive GetSignInWithGoogleOption (strictly 1 option per request)
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            val primaryRequest = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val primaryStartedAt = System.currentTimeMillis()
            try {
                val cred = credentialManager.getCredential(activity, primaryRequest).credential
                exchangeCredentialWithFirebase(cred)?.let { return it }
            } catch (e: GetCredentialCancellationException) {
                val elapsedMs = System.currentTimeMillis() - primaryStartedAt
                val detail = (e.errorMessage?.toString() ?: e.message).orEmpty()
                Log.w(TAG, "Stage 1 Sign-In with Google cancelled (${elapsedMs}ms): $detail", e)
                if (!shouldRetryOrFallback(e, elapsedMs)) {
                    userCancelledPrimary = true
                } else {
                    lastCmError = detail.ifBlank { "Credential Manager auto-cancelled (${elapsedMs}ms)" }
                }
            } catch (e: NoCredentialException) {
                val detail = (e.errorMessage?.toString() ?: e.message).orEmpty()
                Log.w(TAG, "Stage 1 NoCredentialException: $detail", e)
                lastCmError = detail.ifBlank { "No Google account found on device" }
            } catch (e: GetCredentialException) {
                val detail = "${e.type}: ${e.errorMessage ?: e.message.orEmpty()}"
                Log.w(TAG, "Stage 1 GetCredentialException: $detail", e)
                lastCmError = detail
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Stage 1 Firebase/Credential error", e)
                return GoogleSignInOutcome.Error(
                    message = e.localizedMessage ?: "Google Sign-In failed. Check internet connection.",
                    signingDiagnostics = getSigningDiagnostics(activity)
                )
            }

            if (userCancelledPrimary) {
                return GoogleSignInOutcome.Cancelled
            }

            // Stage 2: Separate GetGoogleIdOption(filterByAuthorizedAccounts = false) request (strictly 1 option)
            val fallbackGoogleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build()
            val secondaryRequest = GetCredentialRequest.Builder()
                .addCredentialOption(fallbackGoogleIdOption)
                .build()

            val secondaryStartedAt = System.currentTimeMillis()
            try {
                val cred = credentialManager.getCredential(activity, secondaryRequest).credential
                exchangeCredentialWithFirebase(cred)?.let { return it }
            } catch (e: GetCredentialCancellationException) {
                val elapsedMs = System.currentTimeMillis() - secondaryStartedAt
                val detail = (e.errorMessage?.toString() ?: e.message).orEmpty()
                Log.w(TAG, "Stage 2 GetGoogleIdOption cancelled (${elapsedMs}ms): $detail", e)
                if (!shouldRetryOrFallback(e, elapsedMs)) {
                    return GoogleSignInOutcome.Cancelled
                }
                if (detail.isNotBlank()) lastCmError = detail
            } catch (e: NoCredentialException) {
                val detail = (e.errorMessage?.toString() ?: e.message).orEmpty()
                Log.w(TAG, "Stage 2 NoCredentialException: $detail", e)
                if (detail.isNotBlank()) lastCmError = detail
            } catch (e: GetCredentialException) {
                val detail = "${e.type}: ${e.errorMessage ?: e.message.orEmpty()}"
                Log.w(TAG, "Stage 2 GetCredentialException: $detail", e)
                lastCmError = detail
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Stage 2 Firebase/Credential error", e)
                return GoogleSignInOutcome.Error(
                    message = e.localizedMessage ?: "Google Sign-In failed. Check internet connection.",
                    signingDiagnostics = getSigningDiagnostics(activity)
                )
            }
        } finally {
            isAuthInProgress = false
        }

        // Stage 3: Automatic Chrome Custom Tab Google OAuth fallback
        Log.w(TAG, "Native Credential Manager could not complete ($lastCmError); launching Firebase Google OAuth provider.")
        return signInWithGoogleProvider(activity, priorCredentialManagerError = lastCmError)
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
