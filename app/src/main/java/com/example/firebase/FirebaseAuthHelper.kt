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

/**
 * Handles Email/Password and Phone OTP authentication flows via Firebase Authentication.
 * All validation errors and Firebase error codes are translated into clean user-facing messages.
 */
object FirebaseAuthHelper {

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean {
        val clean = email.trim()
        return clean.isNotEmpty() && clean.length <= 120 && EMAIL_REGEX.matches(clean)
    }

    /**
     * Normalizes user-entered phone numbers to E.164 format.
     * - 10-digit numbers default to India (+91).
     * - Leading "0" + 10 digits strips the 0 and prefixes +91.
     * - Explicit "+<countrycode><number>" values are cleaned and preserved.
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

    suspend fun registerWithEmail(
        displayName: String,
        email: String,
        password: String
    ): Result<Pair<FirebaseUser, Boolean>> {
        val cleanName = displayName.trim().take(80)
        val cleanEmail = email.trim()
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter your full name."))
        }
        if (!isValidEmail(cleanEmail)) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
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
                // Profile name update failure should not block account creation
            }
            var verificationEmailSent = false
            try {
                user.sendEmailVerification().await()
                verificationEmailSent = true
            } catch (_: Exception) {
            }
            Result.success(user to verificationEmailSent)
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
                "Password is too weak. Use at least 6 characters."
            is FirebaseAuthUserCollisionException ->
                "An account with this email already exists. Please sign in instead."
            is FirebaseAuthInvalidUserException ->
                "No account found with this email. Please create an account first."
            is FirebaseAuthInvalidCredentialsException -> {
                when (exception.errorCode) {
                    "ERROR_INVALID_VERIFICATION_CODE" -> "Invalid OTP code. Please check and try again."
                    "ERROR_SESSION_EXPIRED" -> "OTP expired. Please request a new OTP."
                    "ERROR_INVALID_EMAIL" -> "Please enter a valid email address."
                    "ERROR_INVALID_PHONE_NUMBER" -> "Please enter a valid phone number (e.g. +919876543210)."
                    else -> "Invalid email or password. Please check your credentials."
                }
            }
            is FirebaseTooManyRequestsException ->
                "Too many attempts. Please wait a few minutes and try again."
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
                                "India (+91) SMS region is blocked$projectSuffix. Firebase Console → Authentication → Settings → SMS region policy → Allow 'India (+91)'."
                            rawMsg.contains("billing", ignoreCase = true) ||
                                rawMsg.contains("quota", ignoreCase = true) ->
                                "Real SMS OTP requires the Firebase Blaze (pay-as-you-go) plan$projectSuffix. Upgrade in Firebase Console or add test phone numbers."
                            rawMsg.contains("disabled", ignoreCase = true) ->
                                "This sign-in method is disabled$projectSuffix. Enable it in Firebase Console → Authentication → Sign-in method, or use Google Sign-In."
                            rawMsg.isNotBlank() ->
                                "Firebase blocked this sign-in$projectSuffix: ${rawMsg.take(180)}"
                            else ->
                                "Phone/Email sign-in blocked$projectSuffix. Check Authentication → Settings → SMS region policy (allow India +91) and Firebase Blaze billing."
                        }
                    }
                    "ERROR_USER_DISABLED" ->
                        "This account has been disabled by the administrator."
                    "ERROR_QUOTA_EXCEEDED" ->
                        "SMS verification quota exceeded$projectSuffix. Upgrade to Blaze plan or use a test phone number."
                    "ERROR_APP_NOT_AUTHORIZED" ->
                        "This app signing key is not authorized$projectSuffix. Add SHA-1 & SHA-256 in Firebase Console."
                    "ERROR_CAPTCHA_CHECK_FAILED", "ERROR_MISSING_CLIENT_IDENTIFIER" ->
                        "Security verification failed$projectSuffix. Ensure SHA-256 and Play Integrity/reCAPTCHA are configured in Firebase."
                    "ERROR_INVALID_VERIFICATION_CODE" ->
                        "Invalid OTP code. Please try again."
                    "ERROR_SESSION_EXPIRED" ->
                        "OTP session expired. Please request a new code."
                    "ERROR_INTERNAL_ERROR" -> {
                        if (rawMsg.contains("billing", ignoreCase = true)) {
                            "Real SMS OTP requires the Firebase Blaze plan$projectSuffix. Upgrade in Firebase Console or add test numbers."
                        } else if (rawMsg.contains("region", ignoreCase = true)) {
                            "India (+91) SMS region is blocked$projectSuffix. Enable it under Authentication → Settings → SMS region policy."
                        } else {
                            "Firebase error$projectSuffix: ${rawMsg.ifBlank { "Please try again." }.take(180)}"
                        }
                    }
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
