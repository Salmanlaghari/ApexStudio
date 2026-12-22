package com.apexstudio.app.data.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.FacebookSdk
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult
import com.google.firebase.auth.FacebookAuthProvider
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * ApexStudio account (Prince, 11 Dec 2026): Community needs a real
 * sign-in — no guest access. CapCut-style options (Prince, 21 Dec
 * 2026): Google via Credential Manager, email/password, and Facebook
 * via the Facebook Android SDK (Firebase forbids the generic OAuth
 * browser flow for facebook.com — it throws IllegalArgumentException,
 * which crashed build 1.0.3 on 21 Dec 2026). The user always signs
 * in himself, nothing is automated. All backed by Firebase Auth
 * (project `apexstudio-91b12`).
 *
 * Server-side prerequisites (Firebase console, one time):
 * 1. Authentication → Sign-in method → enable Google, Email/Password
 *    and Facebook. Facebook also needs a Meta developer app: App ID +
 *    App secret in Firebase, and the public App ID + client token in
 *    `res/values/strings.xml` (`facebook_app_id`,
 *    `facebook_client_token`, `fb_login_protocol_scheme` = fb<App ID>).
 *    See docs/community-backend-setup.md. Until that config exists
 *    the Facebook button honestly says setup is pending and never
 *    starts the SDK (no crash, no fake success). The App secret must
 *    never be committed — it lives only in Firebase/Meta consoles.
 * 2. Project settings → Android app → add the signing SHA-1
 *    (debug keystore is committed at repo root so it never changes;
 *    release/Play fingerprints must be added too before release).
 * 3. Re-download google-services.json so it carries the web OAuth
 *    client — the google-services plugin then generates the
 *    `default_web_client_id` string this code reads at runtime.
 * Until then sign-in reports that plainly instead of failing silently.
 */
data class AccountUser(
    val uid: String,
    val displayName: String,
    val email: String?,
    val photoUrl: String?,
    val isAnonymous: Boolean
) {
    /** A real account (Google), not the old anonymous install id. */
    val isSignedIn: Boolean get() = !isAnonymous
}

sealed class DeleteAccountResult {
    data object Ok : DeleteAccountResult()
    data class Error(val message: String) : DeleteAccountResult()
}

sealed class SignInResult {
    data class Ok(val user: AccountUser) : SignInResult()
    data class Error(val message: String) : SignInResult()
    data object Cancelled : SignInResult()
}

/** Plain-language Firebase Auth errors; pure so it is unit-testable. */
object AuthErrorMessages {
    fun messageForCode(errorCode: String?, provider: String): String =
        when (errorCode) {
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "$provider sign-in is still being set up in Firebase. " +
                    "Please try Google, or try again soon."
            "ERROR_INVALID_EMAIL" -> "That email address does not look right."
            "ERROR_USER_NOT_FOUND", "ERROR_WRONG_PASSWORD",
            "ERROR_INVALID_CREDENTIAL" ->
                "Email or password is wrong. Check both and try again, " +
                    "or use Forgot password."
            "ERROR_EMAIL_ALREADY_IN_USE" ->
                "This email already has an ApexStudio account. " +
                    "Use Sign in instead of Create account."
            "ERROR_WEAK_PASSWORD" ->
                "Password is too weak. Use at least 6 characters."
            "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
                "This email already signed in with another option " +
                    "(for example Google). Use that option instead."
            "ERROR_USER_DISABLED" ->
                "This account has been disabled. Contact support."
            "ERROR_TOO_MANY_REQUESTS" ->
                "Too many tries. Wait a few minutes and try again."
            "ERROR_NETWORK_REQUEST_FAILED" ->
                "No internet connection. Check your internet and try again."
            "ERROR_REQUIRES_RECENT_LOGIN" ->
                "For your security, sign in again and retry straight away."
            else -> "$provider sign-in failed. Check your internet and try again."
        }
}

/** Pure input/config checks so the UI can fail visibly, never silently. */
object AuthValidation {
    fun emailPasswordError(
        email: String,
        password: String,
        createAccount: Boolean
    ): String? {
        val clean = email.trim()
        if (clean.isEmpty()) return "Pehle apna email likho."
        val domain = clean.substringAfter('@', "")
        if (!clean.contains('@') || clean.startsWith("@") ||
            domain.isEmpty() || !domain.contains('.') ||
            domain.startsWith(".") || domain.endsWith(".")
        ) {
            return "Email sahi likho, masalan name@example.com"
        }
        if (password.isEmpty()) return "Password likho."
        if (createAccount && password.length < 6) {
            return AuthErrorMessages.messageForCode(
                "ERROR_WEAK_PASSWORD", "Email"
            )
        }
        return null
    }

    fun emailError(email: String): String? {
        val clean = email.trim()
        if (clean.isEmpty()) return "Pehle apna email likho."
        val domain = clean.substringAfter('@', "")
        return if (!clean.contains('@') || clean.startsWith("@") ||
            domain.isEmpty() || !domain.contains('.') ||
            domain.startsWith(".") || domain.endsWith(".")
        ) {
            "Email sahi likho, masalan name@example.com"
        } else {
            null
        }
    }

    /**
     * Facebook Login only starts when the Meta app config is really
     * present: numeric App ID, client token, and the fb<App ID>
     * return scheme the Custom Tab comes back on.
     */
    fun facebookConfigReady(
        appId: String?,
        clientToken: String?,
        protocolScheme: String?
    ): Boolean {
        val id = appId?.trim().orEmpty()
        return id.length >= 5 && id.all { it.isDigit() } &&
            !clientToken.isNullOrBlank() &&
            protocolScheme?.trim() == "fb$id"
    }
}

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    companion object { private const val TAG = "AuthRepository" }

    fun currentUser(): AccountUser? = auth.currentUser?.let { u ->
        AccountUser(
            uid = u.uid,
            displayName = u.displayName?.takeIf { it.isNotBlank() }
                ?: u.email?.substringBefore('@') ?: "Creator",
            email = u.email,
            photoUrl = u.photoUrl?.toString(),
            isAnonymous = u.isAnonymous
        )
    }

    /** Emits the account whenever Firebase Auth state changes. */
    fun accountFlow(): Flow<AccountUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(currentUser()) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /**
     * The web OAuth client id generated by the google-services plugin.
     * Looked up by name so the app still builds before the console
     * steps above are done (the resource simply does not exist yet).
     */
    private fun webClientId(context: Context): String? {
        val id = context.resources.getIdentifier(
            "default_web_client_id", "string", context.packageName
        )
        if (id == 0) return null
        return runCatching { context.getString(id) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    suspend fun signInWithGoogle(activity: Activity): SignInResult {
        val clientId = webClientId(activity) ?: return SignInResult.Error(
            "Google sign-in is still being set up. Please try again soon."
        )
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        val credential = try {
            CredentialManager.create(activity).getCredential(activity, request).credential
        } catch (e: GetCredentialCancellationException) {
            return SignInResult.Cancelled
        } catch (e: NoCredentialException) {
            return SignInResult.Error(
                "No Google account found on this phone. Add one in phone Settings, then try again."
            )
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Google sign-in credential error: ${e.type}", e)
            return SignInResult.Error(
                "Google sign-in could not start. Check your internet and try again."
            )
        }
        val custom = credential as? CustomCredential
        if (custom == null ||
            custom.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            Log.w(TAG, "Unexpected credential type: ${credential.type}")
            return SignInResult.Error("Google sign-in did not finish. Please try again.")
        }
        val idToken = try {
            GoogleIdTokenCredential.createFrom(custom.data).idToken
        } catch (e: Exception) {
            Log.w(TAG, "Could not read Google ID token", e)
            return SignInResult.Error("Google sign-in did not finish. Please try again.")
        }
        val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
        return signInOrLink(firebaseCredential, "Google")
    }

    /**
     * If this install already has an anonymous id (uploads/likes from
     * before accounts existed), link the real credential to it so
     * nothing is lost; if that account already exists, sign in to it.
     */
    private suspend fun signInOrLink(
        credential: AuthCredential,
        provider: String
    ): SignInResult {
        val existing = auth.currentUser
        if (existing != null && existing.isAnonymous) {
            try {
                existing.linkWithCredential(credential).await()
                return currentUser()?.let { SignInResult.Ok(it) }
                    ?: SignInResult.Error("Sign-in did not finish. Please try again.")
            } catch (e: FirebaseAuthUserCollisionException) {
                // Account already exists — fall through, sign in directly.
            } catch (e: FirebaseAuthException) {
                if (e.errorCode == "ERROR_OPERATION_NOT_ALLOWED" ||
                    e.errorCode == "ERROR_INVALID_CREDENTIAL" ||
                    e.errorCode == "ERROR_USER_NOT_FOUND" ||
                    e.errorCode == "ERROR_WRONG_PASSWORD" ||
                    e.errorCode == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL"
                ) {
                    return SignInResult.Error(
                        AuthErrorMessages.messageForCode(e.errorCode, provider)
                    )
                }
                Log.w(TAG, "Anonymous link failed, signing in directly", e)
            } catch (e: Exception) {
                Log.w(TAG, "Anonymous link failed, signing in directly", e)
            }
        }
        return try {
            auth.signInWithCredential(credential).await()
            currentUser()?.let { SignInResult.Ok(it) }
                ?: SignInResult.Error("Sign-in did not finish. Please try again.")
        } catch (e: FirebaseAuthException) {
            Log.w(TAG, "$provider sign-in failed: ${e.errorCode}", e)
            SignInResult.Error(AuthErrorMessages.messageForCode(e.errorCode, provider))
        } catch (e: Exception) {
            Log.w(TAG, "$provider sign-in failed", e)
            SignInResult.Error(AuthErrorMessages.messageForCode(null, provider))
        }
    }

    suspend fun signInWithEmail(email: String, password: String): SignInResult {
        AuthValidation.emailPasswordError(email, password, false)?.let {
            return SignInResult.Error(it)
        }
        return try {
            signInOrLink(
                EmailAuthProvider.getCredential(email.trim(), password), "Email"
            )
        } catch (e: Exception) {
            Log.w(TAG, "Email sign-in could not start", e)
            SignInResult.Error(AuthErrorMessages.messageForCode(null, "Email"))
        }
    }

    suspend fun createAccountWithEmail(
        email: String,
        password: String
    ): SignInResult {
        AuthValidation.emailPasswordError(email, password, true)?.let {
            return SignInResult.Error(it)
        }
        val cleanEmail = email.trim()
        val credential = try {
            EmailAuthProvider.getCredential(cleanEmail, password)
        } catch (e: Exception) {
            Log.w(TAG, "Email create-account could not start", e)
            return SignInResult.Error(
                AuthErrorMessages.messageForCode(null, "Email")
            )
        }
        val existing = auth.currentUser
        return try {
            if (existing != null && existing.isAnonymous) {
                // Linking an email credential to the anonymous id is
                // what creates the account without losing its data.
                existing.linkWithCredential(credential).await()
            } else {
                auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            }
            currentUser()?.let { SignInResult.Ok(it) }
                ?: SignInResult.Error("Account did not finish. Please try again.")
        } catch (e: FirebaseAuthUserCollisionException) {
            SignInResult.Error(
                AuthErrorMessages.messageForCode(
                    "ERROR_EMAIL_ALREADY_IN_USE", "Email"
                )
            )
        } catch (e: FirebaseAuthException) {
            Log.w(TAG, "Email create-account failed: ${e.errorCode}", e)
            SignInResult.Error(AuthErrorMessages.messageForCode(e.errorCode, "Email"))
        } catch (e: Exception) {
            Log.w(TAG, "Email create-account failed", e)
            SignInResult.Error(AuthErrorMessages.messageForCode(null, "Email"))
        }
    }

    /** Null on success, otherwise a plain-language error message. */
    suspend fun sendPasswordReset(email: String): String? {
        val cleanEmail = email.trim()
        AuthValidation.emailError(cleanEmail)?.let { return it }
        return try {
            auth.sendPasswordResetEmail(cleanEmail).await()
            null
        } catch (e: FirebaseAuthException) {
            // Do not reveal whether the account exists.
            if (e.errorCode == "ERROR_USER_NOT_FOUND") null
            else AuthErrorMessages.messageForCode(e.errorCode, "Email")
        } catch (e: Exception) {
            Log.w(TAG, "Password reset failed", e)
            AuthErrorMessages.messageForCode(null, "Email")
        }
    }

    /**
     * Facebook via the Facebook Android SDK, as Firebase requires:
     * LoginManager gets a Facebook access token (the user signs in
     * himself in the Facebook app / Custom Tab), then
     * FacebookAuthProvider exchanges it for a Firebase credential.
     * The generic OAuthProvider("facebook.com") browser flow must
     * never be used here — Firebase throws IllegalArgumentException
     * for it (the 21 Dec 2026 crash).
     *
     * Until the Meta app config is filled in strings.xml this
     * returns an honest setup-pending error and does not touch the
     * SDK at all, so the button can never crash the app.
     */
    suspend fun signInWithFacebook(activity: Activity): SignInResult {
        val appId = stringResource(activity, "facebook_app_id")?.trim()
        val clientToken =
            stringResource(activity, "facebook_client_token")?.trim()
        val scheme = stringResource(activity, "fb_login_protocol_scheme")
        if (appId.isNullOrEmpty() || clientToken.isNullOrEmpty() ||
            !AuthValidation.facebookConfigReady(appId, clientToken, scheme)
        ) {
            return SignInResult.Error(
                "Facebook sign-in is still being set up. " +
                    "Please use Google or email for now."
            )
        }
        val componentActivity = activity as? ComponentActivity
            ?: return SignInResult.Error(
                "Facebook sign-in could not start. Please try again."
            )
        val accessToken = try {
            facebookAccessToken(componentActivity, appId, clientToken)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Facebook Login SDK failed", e)
            return SignInResult.Error(
                "Facebook sign-in did not finish. Check your internet " +
                    "and try again, or use Google/email."
            )
        } ?: return SignInResult.Cancelled
        return try {
            signInOrLink(
                FacebookAuthProvider.getCredential(accessToken), "Facebook"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Facebook Firebase sign-in failed", e)
            SignInResult.Error(
                AuthErrorMessages.messageForCode(null, "Facebook")
            )
        }
    }

    private fun stringResource(context: Context, name: String): String? {
        val id = context.resources.getIdentifier(
            name, "string", context.packageName
        )
        if (id == 0) return null
        return runCatching { context.getString(id) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    /** Null means the user cancelled in the Facebook flow. */
    private suspend fun facebookAccessToken(
        activity: ComponentActivity,
        appId: String,
        clientToken: String
    ): String? = suspendCancellableCoroutine { cont ->
        val callbackManager = CallbackManager.Factory.create()
        val loginManager = LoginManager.getInstance()
        var launcher: ActivityResultLauncher<Collection<String>>? = null
        fun cleanup() {
            runCatching { loginManager.unregisterCallback(callbackManager) }
            runCatching { launcher?.unregister() }
        }
        try {
            FacebookSdk.setApplicationId(appId)
            FacebookSdk.setClientToken(clientToken)
            if (!FacebookSdk.isInitialized()) {
                @Suppress("DEPRECATION")
                FacebookSdk.sdkInitialize(activity.applicationContext)
            }
            loginManager.registerCallback(
                callbackManager,
                object : FacebookCallback<LoginResult> {
                    override fun onSuccess(result: LoginResult) {
                        cleanup()
                        if (cont.isActive) cont.resume(result.accessToken.token)
                    }

                    override fun onCancel() {
                        cleanup()
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onError(error: FacebookException) {
                        cleanup()
                        if (cont.isActive) cont.resumeWithException(error)
                    }
                }
            )
            val contract =
                loginManager.createLogInActivityResultContract(callbackManager)
            val registeredLauncher =
                activity.activityResultRegistry.register(
                    "apex-facebook-login-${System.nanoTime()}", contract
                ) { params ->
                    callbackManager.onActivityResult(
                        params.requestCode, params.resultCode, params.data
                    )
                }
            launcher = registeredLauncher
            cont.invokeOnCancellation { cleanup() }
            registeredLauncher.launch(listOf("email", "public_profile"))
        } catch (e: Exception) {
            cleanup()
            if (cont.isActive) cont.resumeWithException(e)
        }
    }

    /**
     * Play account-deletion requirement: deletes the signed-in user's
     * Community data (uploads, likes, blocks, reports) and then the
     * Firebase account itself. Local projects/exports on the device are
     * not account data and stay until the user deletes them or clears
     * app data — the UI says so plainly before confirming.
     */
    suspend fun deleteAccount(context: Context): DeleteAccountResult {
        val user = auth.currentUser
        if (user == null || user.isAnonymous) {
            return DeleteAccountResult.Error(
                "No Community account is signed in on this phone. " +
                    "Sign in from the Community tab first, then delete the account here."
            )
        }
        val uid = user.uid
        val db = FirebaseFirestore.getInstance()
        return try {
            // Firestore batches cap at 500 writes; page through each
            // collection until nothing of this user's remains.
            val owned = listOf(
                "community_items" to "authorId",
                "community_likes" to "userId",
                "community_blocks" to "userId",
                "community_reports" to "reporterId"
            )
            for ((collection, field) in owned) {
                while (true) {
                    val snapshot = db.collection(collection)
                        .whereEqualTo(field, uid).limit(400).get().await()
                    if (snapshot.isEmpty) break
                    val batch = db.batch()
                    snapshot.documents.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                    if (snapshot.size() < 400) break
                }
            }
            try {
                user.delete().await()
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                return DeleteAccountResult.Error(
                    "Your Community uploads, likes, blocks and reports have " +
                        "been deleted. To remove the account itself, sign " +
                        "out, sign in again from the Community tab, then " +
                        "tap Delete account straight away."
                )
            } catch (e: Exception) {
                // Community data above is already deleted; say so
                // plainly instead of implying nothing happened.
                Log.w(TAG, "Auth delete failed after data deletion", e)
                return DeleteAccountResult.Error(
                    "Your Community uploads, likes, blocks and reports have " +
                        "been deleted, but the account itself could not be " +
                        "removed yet. Check your internet and tap Delete " +
                        "account again to finish, or email " +
                        "laghariprince2@gmail.com."
                )
            }
            runCatching {
                CredentialManager.create(context)
                    .clearCredentialState(ClearCredentialStateRequest())
            }
            DeleteAccountResult.Ok
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            DeleteAccountResult.Error(
                "For your security, sign out, sign in again from the Community tab, " +
                    "then delete the account straight away."
            )
        } catch (e: Exception) {
            Log.w(TAG, "Account deletion failed", e)
            DeleteAccountResult.Error(
                "Account could not be deleted. Check your internet and try again, " +
                    "or email laghariprince2@gmail.com to request deletion."
            )
        }
    }

    suspend fun signOut(context: Context) {
        auth.signOut()
        runCatching {
            if (FacebookSdk.isInitialized()) LoginManager.getInstance().logOut()
        }
        runCatching {
            CredentialManager.create(context)
                .clearCredentialState(ClearCredentialStateRequest())
        }
    }
}
