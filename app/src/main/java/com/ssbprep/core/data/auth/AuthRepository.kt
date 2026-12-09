package com.ssbprep.core.data.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.ssbprep.R
import com.ssbprep.core.model.AppUser
import com.ssbprep.core.model.StaffRole
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState
    data class NeedsVerification(val user: AppUser) : AuthState
    data class SignedIn(val user: AppUser) : AuthState
}

/** A user-facing message; never leaks raw exception text. */
class AuthException(message: String) : Exception(message)

@Singleton
class AuthRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val credentialManager: CredentialManager,
) {
    // FirebaseAuth doesn't notify on reload()/profile changes, so we bump this after those calls.
    private val refresh = MutableStateFlow(0)

    val authState: Flow<AuthState> = combine(firebaseUserFlow(), refresh) { user, _ ->
        when {
            user == null -> AuthState.SignedOut
            else -> {
                val u = user.toAppUser()
                if (u.emailVerified) AuthState.SignedIn(u) else AuthState.NeedsVerification(u)
            }
        }
    }.distinctUntilChanged()

    val currentUser: AppUser? get() = auth.currentUser?.toAppUser()

    private fun firebaseUserFlow(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signIn(email: String, password: String) = guard {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        bump()
    }

    suspend fun signUp(name: String, email: String, password: String) = guard {
        val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = result.user ?: throw AuthException("Couldn't create your account. Please try again.")
        user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()).await()
        user.sendEmailVerification().await()
        bump()
    }

    suspend fun resendVerification() = guard {
        auth.currentUser?.sendEmailVerification()?.await()
    }

    /** Reloads the user; returns true once the email is verified (and refreshes the ID token claims). */
    suspend fun checkVerified(): Boolean = guard {
        val user = auth.currentUser ?: return@guard false
        user.reload().await()
        val verified = auth.currentUser?.isEmailVerified == true
        if (verified) auth.currentUser?.getIdToken(true)?.await()
        bump()
        verified
    }

    suspend fun sendPasswordReset(email: String) = guard {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    /** Google sign-in via Credential Manager; also handles first-time registration. */
    suspend fun signInWithGoogle(activityContext: Context) = guard {
        val option = GetSignInWithGoogleOption.Builder(activityContext.getString(R.string.default_web_client_id)).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = try {
            credentialManager.getCredential(activityContext, request).credential
        } catch (e: GetCredentialCancellationException) {
            throw AuthException("Sign-in cancelled.")
        } catch (e: NoCredentialException) {
            throw AuthException("No Google account found on this device.")
        }
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw AuthException("Unsupported sign-in method.")
        }
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        bump()
    }

    suspend fun signOut() {
        auth.signOut()
        runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
        bump()
    }

    suspend fun updateDisplayName(name: String) = guard {
        auth.currentUser?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build())?.await()
        bump()
    }

    /**
     * Permanently deletes the Firebase Auth account. Needs a recent sign-in: throws
     * [FirebaseAuthRecentLoginRequiredException] otherwise.
     */
    suspend fun deleteUser() {
        auth.currentUser?.delete()?.await()
        runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
        bump()
    }

    /** Staff role from custom claims (set server-side by an admin script). */
    suspend fun staffRole(forceRefresh: Boolean = false): StaffRole {
        val user = auth.currentUser ?: return StaffRole.None
        val claims = runCatching { user.getIdToken(forceRefresh).await().claims }.getOrNull() ?: return StaffRole.None
        val role = claims["role"] as? String
        val assessorId = claims["assessorId"] as? String
        return StaffRole(isAdmin = role == "admin", assessorId = if (role == "assessor" || role == "admin") assessorId else null)
    }

    /** True if the last sign-in was recent enough for sensitive actions (account deletion). */
    suspend fun isRecentLogin(maxAgeSeconds: Long = 9 * 60): Boolean {
        val token = auth.currentUser?.getIdToken(false)?.await() ?: return false
        return System.currentTimeMillis() / 1000 - token.authTimestamp < maxAgeSeconds
    }

    private fun bump() { refresh.value++ }

    private suspend fun <T> guard(block: suspend () -> T): T = try {
        block()
    } catch (e: AuthException) {
        throw e
    } catch (e: FirebaseAuthWeakPasswordException) {
        throw AuthException("Choose a stronger password (at least 8 characters, mixing letters and numbers).")
    } catch (e: FirebaseAuthUserCollisionException) {
        throw AuthException("An account already exists with this email. Try signing in, or use Google.")
    } catch (e: FirebaseAuthInvalidUserException) {
        throw AuthException("We couldn't find an active account with that email.")
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        throw AuthException("Email or password is incorrect.")
    } catch (e: FirebaseTooManyRequestsException) {
        throw AuthException("Too many attempts. Please wait a few minutes and try again.")
    } catch (e: FirebaseNetworkException) {
        throw AuthException("No internet connection. Please check your network.")
    } catch (e: Exception) {
        throw AuthException("Something went wrong. Please try again.")
    }
}

private fun FirebaseUser.toAppUser(): AppUser {
    val google = providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }
    return AppUser(
        uid = uid,
        name = displayName.orEmpty(),
        email = email.orEmpty(),
        photoUrl = photoUrl?.toString(),
        emailVerified = isEmailVerified || google,
        signedInWithGoogle = google,
    )
}
