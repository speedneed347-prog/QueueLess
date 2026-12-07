package com.example.core.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Manages Firebase Authentication via Jetpack Credential Manager (primary Google Sign-In)
 * with Firebase Google OAuth Custom Tab fallback when Play Services rejects temporary CI SHA-1 keys.
 * Uses strictly one credential option per GetCredentialRequest for Android 16 (API 36) reliability.
 */
object AuthManager {
    private const val TAG = "Auth"

    fun authStateFlow(auth: FirebaseAuth = Firebase.auth): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun isFirebaseInitialized(context: Context): Boolean = runCatching {
        FirebaseApp.getApps(context.applicationContext).isNotEmpty() ||
            FirebaseApp.initializeApp(context.applicationContext) != null
    }.getOrDefault(false)

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: (FirebaseUser) -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        if (!isFirebaseInitialized(context)) {
            onUnauthenticated()
            return
        }
        val existing = Firebase.auth.currentUser
        if (existing != null) {
            onAuthSuccess(existing)
            return
        }

        // Recover any pending web OAuth result if the Activity was recreated during sign-in
        val pendingTask = Firebase.auth.pendingAuthResult
        if (pendingTask != null) {
            scope.launch {
                try {
                    val pendingUser = pendingTask.await().user
                    if (pendingUser != null) {
                        onAuthSuccess(pendingUser)
                    } else {
                        onUnauthenticated()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    onUnauthenticated()
                }
            }
            return
        }

        val clientId = resolveDefaultWebClientId(context)
        if (clientId == null) {
            onUnauthenticated()
            return
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        scope.launch {
            try {
                val activityContext = context.findActivity() ?: context
                val result = credentialManager.getCredential(activityContext, request)
                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authResult = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                        .await()
                    val user = authResult.user
                    if (user != null) onAuthSuccess(user) else onUnauthenticated()
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun signInWithGoogleInteractive(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: (FirebaseUser) -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: (String?) -> Unit
    ) {
        if (!isFirebaseInitialized(context)) {
            onAuthError("Firebase is not configured in this APK (missing app/google-services.json). Add google-services.json and rebuild, or export the APK from AI Studio.")
            return
        }
        val clientId = resolveDefaultWebClientId(context)
        if (clientId == null) {
            onAuthError("Google Sign-In configuration missing (default_web_client_id not found). Add app/google-services.json and rebuild.")
            return
        }
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            val activity = context.findActivity()
            val startTimeMs = System.currentTimeMillis()
            try {
                val result = credentialManager.getCredential(activity ?: context, request)
                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authResult = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                        .await()
                    val user = authResult.user
                    if (user != null) {
                        onAuthSuccess(user)
                    } else {
                        onAuthError("Authentication succeeded but user profile could not be loaded.")
                    }
                } else {
                    onAuthError("Unexpected credential type returned by Credential Manager.")
                }
            } catch (e: GetCredentialCancellationException) {
                val elapsedMs = System.currentTimeMillis() - startTimeMs
                Log.w(TAG, "Google Sign-In cancelled or dismissed after ${elapsedMs}ms: ${e.message}", e)
                val msgLower = e.message.orEmpty().lowercase()
                val looksLikeConfigRejection =
                    msgLower.contains("developer console") ||
                        msgLower.contains("28444") ||
                        msgLower.contains("10:") ||
                        elapsedMs < 800L
                if (looksLikeConfigRejection && activity != null) {
                    // Play Services often rejects temporary GitHub debug SHA-1 instantly as a cancellation.
                    // Seamlessly open Firebase Google Web OAuth so the user gets the Google login page.
                    launchGoogleWebOAuth(
                        activity = activity,
                        onAuthSuccess = onAuthSuccess,
                        onAuthError = onAuthError,
                        onAuthCancelled = { onAuthCancelled(null) }
                    )
                } else {
                    onAuthCancelled("Google Sign-In sheet was closed. If no account picker appeared, tap 'Sign in via Google Browser' below.")
                }
            } catch (e: NoCredentialException) {
                Log.w(TAG, "No Google credential returned by Credential Manager: ${e.message}", e)
                if (activity != null) {
                    launchGoogleWebOAuth(
                        activity = activity,
                        onAuthSuccess = onAuthSuccess,
                        onAuthError = onAuthError,
                        onAuthCancelled = { onAuthCancelled(null) }
                    )
                } else {
                    onAuthError(e.localizedMessage ?: "No Google account available on this device.")
                }
            } catch (e: GetCredentialException) {
                Log.w(TAG, "Credential Manager error (${e.type}): ${e.message}", e)
                if (activity != null) {
                    launchGoogleWebOAuth(
                        activity = activity,
                        onAuthSuccess = onAuthSuccess,
                        onAuthError = onAuthError,
                        onAuthCancelled = { onAuthCancelled(null) }
                    )
                } else {
                    onAuthError(e.localizedMessage ?: "Google Sign-In failed. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Sign-in failed. Please try again.")
            }
        }
    }

    fun signInWithGoogleBrowser(
        context: Context,
        scope: CoroutineScope,
        onAuthSuccess: (FirebaseUser) -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit
    ) {
        if (!isFirebaseInitialized(context)) {
            onAuthError("Firebase is not configured in this APK (missing app/google-services.json).")
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            onAuthError("Unable to open Google sign-in window from this screen.")
            return
        }
        scope.launch {
            launchGoogleWebOAuth(
                activity = activity,
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                onAuthCancelled = onAuthCancelled
            )
        }
    }

    private suspend fun launchGoogleWebOAuth(
        activity: Activity,
        onAuthSuccess: (FirebaseUser) -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit
    ) {
        try {
            val provider = OAuthProvider.newBuilder("google.com")
                .addCustomParameter("prompt", "select_account")
                .build()
            val pending = Firebase.auth.pendingAuthResult
            val authResult = if (pending != null) {
                pending.await()
            } else {
                Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
            }
            val user = authResult.user
            if (user != null) {
                onAuthSuccess(user)
            } else {
                onAuthError("Google sign-in completed, but no user session was returned.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            Log.w(TAG, "Google Web OAuth failed: $msg", e)
            if (msg.contains("canceled", ignoreCase = true) || msg.contains("cancelled", ignoreCase = true)) {
                onAuthCancelled()
            } else {
                onAuthError(
                    msg.ifBlank {
                        "Google Sign-In failed. Check internet connection or add this APK's SHA-1 in Firebase Console."
                    }
                )
            }
        }
    }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onBeforeSignOut: suspend () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    onBeforeSignOut()
                } catch (e: Exception) {
                    Log.w(TAG, "Pre-sign-out cleanup warning: ${e.message}")
                }
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    runCatching { Firebase.auth.signOut() }
                    onComplete()
                }
            }
        }
    }

    suspend fun deleteCurrentAuthAccount(credentialManager: CredentialManager): Result<Unit> {
        return withContext(NonCancellable) {
            try {
                val user = Firebase.auth.currentUser
                    ?: return@withContext Result.failure(IllegalStateException("Not signed in."))
                user.delete().await()
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state after deletion: ${e.message}")
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete Firebase Auth account", e)
                Result.failure(e)
            }
        }
    }

    fun resolveDefaultWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        ).takeIf { it != 0 } ?: context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            "com.example"
        )
        if (resId == 0) return null
        return runCatching { context.getString(resId) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
