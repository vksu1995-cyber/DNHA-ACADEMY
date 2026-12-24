package com.example.firebase

import android.app.Activity
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

data class EmailRegistrationOutcome(
    val user: FirebaseUser,
    val verificationEmailSent: Boolean,
    val verificationError: String? = null
)

/**
 * Handles Email/Password registration, mandatory Firebase Email Verification, reload checks,
 * password resets, and Phone OTP helpers.
 * All Firebase errors are mapped into clean user-facing messages with zero false success states.
 */
object FirebaseAuthHelper {

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidFullName(name: String): Boolean {
        val clean = name.trim()
        return clean.length in 2..80
    }

    fun isValidEmail(email: String): Boolean {
        val clean = email.trim()
        return clean.isNotEmpty() &&
            clean.length <= 120 &&
            !clean.contains(" ") &&
            EMAIL_REGEX.matches(clean)
    }

    /**
     * Validates password strength for NEW account registration only.
     * Existing users signing in are never blocked by this client check.
     */
    fun validatePasswordStrength(password: String): String? {
        if (password.length < 8) {
            return "Password must be at least 8 characters long."
        }
        val hasLetter = password.any { it.isLetter() }
        val hasDigit = password.any { it.isDigit() }
        if (!hasLetter || !hasDigit) {
            return "Password must include at least one letter and one number."
        }
        return null
    }

    /**
     * Normalizes user-entered phone numbers to E.164 format.
     */
    fun normalizePhoneToE164(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val cleaned = trimmed.replace("[\\s\\-()]".toRegex(), "")
        val e164 = when {
            cleaned.startsWith("+") -> cleaned
            cleaned.length == 10 && cleaned.all { it.isDigit() } -> "+91$cleaned"
            cleaned.length == 11 && cleaned.startsWith("0") && cleaned.drop(1).all { it.isDigit() } -> "+91${cleaned.drop(1)}"
            cleaned.length == 12 && cleaned.startsWith("91") && cleaned.all { it.isDigit() } -> "+$cleaned"
            else -> return null
        }
        val digits = e164.drop(1)
        if (digits.length !in 10..15 || !digits.all { it.isDigit() }) return null
        return e164
    }

    suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser> {
        val cleanEmail = email.trim()
        if (!isValidEmail(cleanEmail)) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter your password."))
        }
        return try {
            val result = Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
            val user = result.user ?: Firebase.auth.currentUser
                ?: return Result.failure(IllegalStateException("Sign-in did not return an active account."))
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapAuthErrorMessage(e)))
        }
    }

    /**
     * Creates a new Firebase Auth account and immediately sends an official Firebase verification
     * email. Does NOT treat account creation as activation.
     */
    suspend fun registerWithEmail(
        displayName: String,
        email: String,
        password: String
    ): Result<EmailRegistrationOutcome> {
        val cleanName = displayName.trim().take(80)
        val cleanEmail = email.trim()
        if (!isValidFullName(cleanName)) {
            return Result.failure(IllegalArgumentException("Please enter your full name (at least 2 characters)."))
        }
        if (!isValidEmail(cleanEmail)) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        val passwordError = validatePasswordStrength(password)
        if (passwordError != null) {
            return Result.failure(IllegalArgumentException(passwordError))
        }
        return try {
            val result = Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = result.user ?: Firebase.auth.currentUser
                ?: return Result.failure(IllegalStateException("Account creation failed. Please try again."))
            try {
                val profileUpdate = UserProfileChangeRequest.Builder()
                    .setDisplayName(cleanName)
                    .build()
                user.updateProfile(profileUpdate).await()
            } catch (_: Exception) {
                // Display name update failure must not block verification email delivery
            }

            var verificationSent = false
            var verificationError: String? = null
            try {
                user.sendEmailVerification().await()
                verificationSent = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                verificationError = mapAuthErrorMessage(e)
            }
            Result.success(
                EmailRegistrationOutcome(
                    user = user,
                    verificationEmailSent = verificationSent,
                    verificationError = verificationError
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapAuthErrorMessage(e)))
        }
    }

    /**
     * Forces a fresh server reload of the Firebase Auth user so `isEmailVerified`
     * reflects the real activation status from Firebase (never stale cached state).
     */
    suspend fun reloadAndCheckEmailVerified(user: FirebaseUser? = null): Result<Pair<FirebaseUser, Boolean>> {
        val target = user ?: try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        } ?: return Result.failure(IllegalStateException("No signed-in session found. Please sign in again."))

        return try {
            target.reload().await()
            val refreshed = Firebase.auth.currentUser ?: target
            if (refreshed.isEmailVerified) {
                try {
                    refreshed.getIdToken(true).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Proceed with reloaded user if token refresh fails momentarily offline
                }
            }
            Result.success(refreshed to refreshed.isEmailVerified)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapAuthErrorMessage(e)))
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> {
        val cleanEmail = email.trim()
        if (!isValidEmail(cleanEmail)) {
            return Result.failure(IllegalArgumentException("Enter a valid email address to reset your password."))
        }
        return try {
            Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapAuthErrorMessage(e)))
        }
    }

    suspend fun sendEmailVerification(user: FirebaseUser): Result<Unit> {
        return try {
            user.sendEmailVerification().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapAuthErrorMessage(e)))
        }
    }

    fun startPhoneVerification(
        activity: Activity,
        e164PhoneNumber: String,
        callbacks: PhoneAuthProvider.OnVerificationStateChangedCallbacks,
        forceResendingToken: PhoneAuthProvider.ForceResendingToken? = null
    ) {
        val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(e164PhoneNumber)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (forceResendingToken != null) {
            builder.setForceResendingToken(forceResendingToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    suspend fun verifyPhoneOtp(verificationId: String, otpCode: String): Result<FirebaseUser> {
        val cleanOtp = otpCode.trim()
        if (cleanOtp.length != 6 || !cleanOtp.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("Please enter the 6-digit OTP code."))
        }
        return try {
            val credential = PhoneAuthProvider.getCredential(verificationId, cleanOtp)
            signInWithPhoneCredential(credential)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapAuthErrorMessage(e)))
        }
    }

    suspend fun signInWithPhoneCredential(credential: PhoneAuthCredential): Result<FirebaseUser> {
        return try {
            val authResult = Firebase.auth.signInWithCredential(credential).await()
            val user = authResult.user ?: Firebase.auth.currentUser
                ?: return Result.failure(IllegalStateException("Phone verification completed without a session."))
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapAuthErrorMessage(e)))
        }
    }

    fun mapAuthErrorMessage(exception: Throwable): String {
        return when (exception) {
            is FirebaseAuthWeakPasswordException ->
                "Password is too weak. Use at least 8 characters with letters and numbers."
            is FirebaseAuthUserCollisionException ->
                "An account with this email already exists. Please sign in instead."
            is FirebaseAuthInvalidUserException ->
                "No account found with this email. Please create an account first."
            is FirebaseAuthInvalidCredentialsException -> {
                when (exception.errorCode) {
                    "ERROR_INVALID_VERIFICATION_CODE" -> "Invalid OTP code. Please check and try again."
                    "ERROR_SESSION_EXPIRED" -> "Verification link or session expired. Please request a new link."
                    "ERROR_INVALID_EMAIL" -> "Please enter a valid email address."
                    "ERROR_INVALID_PHONE_NUMBER" -> "Please enter a valid mobile number with country code."
                    else -> "Invalid email or password. Please check your credentials."
                }
            }
            is FirebaseTooManyRequestsException ->
                "Too many verification requests. Please wait a few minutes and try again."
            is FirebaseNetworkException ->
                "Network error. Please check your internet connection."
            is FirebaseAuthException -> {
                val activeProjectId = try {
                    com.google.firebase.FirebaseApp.getInstance().options.projectId
                } catch (_: Exception) {
                    null
                }
                val projectSuffix = if (!activeProjectId.isNullOrBlank()) {
                    " (project: $activeProjectId)"
                } else ""
                val rawMsg = exception.message.orEmpty()
                when (exception.errorCode) {
                    "ERROR_OPERATION_NOT_ALLOWED" -> {
                        when {
                            rawMsg.contains("region", ignoreCase = true) ->
                                "SMS region is blocked$projectSuffix. Check Firebase Console → Authentication → Settings."
                            rawMsg.contains("disabled", ignoreCase = true) ->
                                "This sign-in method is disabled$projectSuffix. Enable it in Firebase Console → Authentication → Sign-in method."
                            rawMsg.isNotBlank() ->
                                "Firebase blocked this request$projectSuffix: ${rawMsg.take(180)}"
                            else ->
                                "This operation is not enabled in Firebase Authentication$projectSuffix."
                        }
                    }
                    "ERROR_INVALID_ACTION_CODE", "ERROR_EXPIRED_ACTION_CODE" ->
                        "Verification link is invalid or expired. Please tap Resend Verification Email."
                    "ERROR_USER_TOKEN_EXPIRED" ->
                        "Your session expired. Please go back and sign in again."
                    "ERROR_USER_DISABLED" ->
                        "This account has been disabled by the administrator."
                    "ERROR_APP_NOT_AUTHORIZED" ->
                        "This app signing key is not authorized$projectSuffix. Add SHA-1 & SHA-256 in Firebase Console."
                    "ERROR_INTERNAL_ERROR" ->
                        "Firebase error$projectSuffix: ${rawMsg.ifBlank { "Please try again." }.take(180)}"
                    else -> {
                        val detail = if (rawMsg.isNotBlank()) " — ${rawMsg.take(140)}" else ""
                        "Authentication failed (${exception.errorCode})$projectSuffix$detail"
                    }
                }
            }
            else -> exception.message?.takeIf { it.isNotBlank() && it.length <= 160 }
                ?: "Authentication failed. Please try again."
        }
    }
}
