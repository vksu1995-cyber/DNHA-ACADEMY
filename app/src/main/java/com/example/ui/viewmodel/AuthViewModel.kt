package com.example.ui.viewmodel

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.UserAccount
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthResult
import com.example.firebase.FirebaseAuthHelper
import com.example.firebase.GoogleAuthManager
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val currentUser: UserAccount? = null,
    val firebaseUid: String? = null,
    val firebaseEmail: String? = null,
    val isCloudAuthenticated: Boolean = false,
    val permissionsLoaded: Boolean = false,
    val isOtpSent: Boolean = false,
    val phoneVerificationId: String? = null,
    val pendingPhoneNumber: String = "",
    val otpSecondsRemaining: Int = 0,
    val isPendingEmailVerification: Boolean = false,
    val pendingVerificationEmail: String = "",
    val pendingVerificationName: String = "",
    val verificationResendSecondsRemaining: Int = 0
)

class AuthViewModel(private val authRepository: AuthRepository) : ViewModel() {

    companion object {
        const val VERIFICATION_EMAIL_SENT_MESSAGE =
            "Verification email sent successfully. Please open your email inbox and click the activation link to activate your DNHA ACADEMY account."
        const val EMAIL_NOT_VERIFIED_MESSAGE =
            "Your email address is not verified yet. Please open your inbox and click the verification link."
    }

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var resolveSessionJob: Job? = null
    private var resolvingUid: String? = null
    private var permissionObserverJob: Job? = null
    private var otpCountdownJob: Job? = null
    private var verificationResendJob: Job? = null
    private var pendingVerificationRequireAdmin: Boolean = false
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null

    init {
        viewModelScope.launch {
            authRepository.ensureDefaultUsers()
        }
    }

    fun onGoogleUserAuthenticated(
        firebaseUser: FirebaseUser,
        onSuccess: (UserAccount) -> Unit = {}
    ) {
        resolveSession(firebaseUser, onSuccess = onSuccess)
    }

    private fun resolveSession(
        firebaseUser: FirebaseUser,
        successNotice: String? = null,
        requireAdmin: Boolean = false,
        onSuccess: (UserAccount) -> Unit = {}
    ) {
        if (resolveSessionJob?.isActive == true && resolvingUid == firebaseUser.uid && !requireAdmin) {
            return
        }
        resolveSessionJob?.cancel()
        resolvingUid = firebaseUser.uid
        resolveSessionJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = successNotice) }
            try {
                when (val result = authRepository.resolveFirebaseSession(firebaseUser, requireAdmin = requireAdmin)) {
                    is AuthResult.Success -> {
                        otpCountdownJob?.cancel()
                        verificationResendJob?.cancel()
                        pendingVerificationRequireAdmin = false
                        val initialLoaded = authRepository.permissionsLoadedFlow.value
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                currentUser = result.user,
                                firebaseUid = firebaseUser.uid,
                                firebaseEmail = firebaseUser.email,
                                isCloudAuthenticated = true,
                                permissionsLoaded = initialLoaded,
                                errorMessage = null,
                                infoMessage = successNotice,
                                isOtpSent = false,
                                phoneVerificationId = null,
                                otpSecondsRemaining = 0,
                                isPendingEmailVerification = false,
                                pendingVerificationEmail = "",
                                pendingVerificationName = "",
                                verificationResendSecondsRemaining = 0
                            )
                        }
                        observeUserPermissions(firebaseUser.uid)
                        onSuccess(result.user)
                    }
                    is AuthResult.EmailVerificationRequired -> {
                        pendingVerificationRequireAdmin = requireAdmin
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                currentUser = null,
                                firebaseUid = null,
                                firebaseEmail = result.email,
                                isCloudAuthenticated = false,
                                permissionsLoaded = false,
                                isPendingEmailVerification = true,
                                pendingVerificationEmail = result.email,
                                pendingVerificationName = result.displayName,
                                infoMessage = null,
                                errorMessage = EMAIL_NOT_VERIFIED_MESSAGE
                            )
                        }
                    }
                    is AuthResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = result.message
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Authentication failed. Please try again."
                    )
                }
            }
        }
    }

    fun signInWithEmail(
        email: String,
        password: String,
        onSuccess: (UserAccount) -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            val authResult = FirebaseAuthHelper.signInWithEmail(email, password)
            authResult.fold(
                onSuccess = { user ->
                    val checkResult = FirebaseAuthHelper.reloadAndCheckEmailVerified(user)
                    checkResult.fold(
                        onSuccess = { (refreshedUser, isVerified) ->
                            if (!isVerified) {
                                authRepository.stopCloudSync()
                                pendingVerificationRequireAdmin = false
                                _uiState.update {
                                    it.copy(
                                        isLoading = false,
                                        currentUser = null,
                                        firebaseUid = null,
                                        firebaseEmail = refreshedUser.email ?: email.trim(),
                                        isCloudAuthenticated = false,
                                        isPendingEmailVerification = true,
                                        pendingVerificationEmail = refreshedUser.email ?: email.trim(),
                                        pendingVerificationName = refreshedUser.displayName.orEmpty(),
                                        infoMessage = null,
                                        errorMessage = EMAIL_NOT_VERIFIED_MESSAGE
                                    )
                                }
                            } else {
                                resolveSession(refreshedUser, onSuccess = onSuccess)
                            }
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    errorMessage = err.message ?: "Unable to verify email status. Please try again."
                                )
                            }
                        }
                    )
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Email sign-in failed."
                        )
                    }
                }
            )
        }
    }

    /**
     * Authenticates via Firebase Email/Password and strictly enforces email verification
     * and backend Admin verification. Non-admin accounts are signed out immediately.
     */
    fun signInAsAdmin(
        email: String,
        password: String,
        onSuccess: (UserAccount) -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            val authResult = FirebaseAuthHelper.signInWithEmail(email, password)
            authResult.fold(
                onSuccess = { user ->
                    resolveSession(user, requireAdmin = true, onSuccess = onSuccess)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Admin sign-in failed."
                        )
                    }
                }
            )
        }
    }

    fun registerWithEmail(
        displayName: String,
        email: String,
        password: String,
        onSuccess: (UserAccount) -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            val result = FirebaseAuthHelper.registerWithEmail(displayName, email, password)
            result.fold(
                onSuccess = { outcome ->
                    authRepository.stopCloudSync()
                    pendingVerificationRequireAdmin = false
                    val registeredEmail = outcome.user.email ?: email.trim()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            currentUser = null,
                            firebaseUid = null,
                            firebaseEmail = registeredEmail,
                            isCloudAuthenticated = false,
                            permissionsLoaded = false,
                            isPendingEmailVerification = true,
                            pendingVerificationEmail = registeredEmail,
                            pendingVerificationName = displayName.trim(),
                            infoMessage = if (outcome.verificationEmailSent) VERIFICATION_EMAIL_SENT_MESSAGE else null,
                            errorMessage = if (!outcome.verificationEmailSent) {
                                outcome.verificationError
                                    ?: "Account created, but verification email could not be sent. Tap Resend Verification Email."
                            } else null
                        )
                    }
                    if (outcome.verificationEmailSent) {
                        startVerificationResendCountdown(60)
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Account creation failed."
                        )
                    }
                }
            )
        }
    }

    fun resendVerificationEmail() {
        if (_uiState.value.verificationResendSecondsRemaining > 0) return
        val currentUser = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        }
        if (currentUser == null) {
            _uiState.update {
                it.copy(
                    errorMessage = "Your session expired. Please go back and sign in again to resend the link.",
                    infoMessage = null
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            val result = FirebaseAuthHelper.sendEmailVerification(currentUser)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            infoMessage = VERIFICATION_EMAIL_SENT_MESSAGE,
                            errorMessage = null
                        )
                    }
                    startVerificationResendCountdown(60)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            infoMessage = null,
                            errorMessage = error.message ?: "Could not resend verification email. Please try again."
                        )
                    }
                }
            )
        }
    }

    fun checkEmailVerificationStatus(onSuccess: (UserAccount) -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            val result = FirebaseAuthHelper.reloadAndCheckEmailVerified()
            result.fold(
                onSuccess = { (refreshedUser, isVerified) ->
                    if (isVerified) {
                        val requireAdmin = pendingVerificationRequireAdmin
                        resolveSession(refreshedUser, requireAdmin = requireAdmin, onSuccess = onSuccess)
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isPendingEmailVerification = true,
                                infoMessage = null,
                                errorMessage = EMAIL_NOT_VERIFIED_MESSAGE
                            )
                        }
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Could not verify email status. Please try again."
                        )
                    }
                }
            )
        }
    }

    fun cancelPendingVerification() {
        verificationResendJob?.cancel()
        verificationResendJob = null
        pendingVerificationRequireAdmin = false
        authRepository.stopCloudSync()
        try {
            Firebase.auth.signOut()
        } catch (_: Exception) {
        }
        _uiState.value = AuthUiState()
    }

    private fun startVerificationResendCountdown(seconds: Int) {
        verificationResendJob?.cancel()
        verificationResendJob = viewModelScope.launch {
            for (remaining in seconds downTo 0) {
                _uiState.update { it.copy(verificationResendSecondsRemaining = remaining) }
                if (remaining > 0) delay(1000L)
            }
        }
    }

    fun sendPasswordReset(email: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            val result = FirebaseAuthHelper.sendPasswordReset(email)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            infoMessage = "Password reset link sent to ${email.trim()}."
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Could not send password reset email."
                        )
                    }
                }
            )
        }
    }

    fun sendPhoneOtp(
        activity: Activity?,
        rawPhoneNumber: String,
        isResend: Boolean = false,
        onSuccess: (UserAccount) -> Unit = {}
    ) {
        if (activity == null) {
            _uiState.update {
                it.copy(errorMessage = "Unable to start phone verification without an active screen.")
            }
            return
        }
        val e164 = FirebaseAuthHelper.normalizePhoneToE164(rawPhoneNumber)
        if (e164 == null) {
            _uiState.update {
                it.copy(errorMessage = "Enter a valid mobile number with country code.")
            }
            return
        }

        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                infoMessage = null,
                pendingPhoneNumber = e164
            )
        }

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                viewModelScope.launch {
                    val result = FirebaseAuthHelper.signInWithPhoneCredential(credential)
                    result.fold(
                        onSuccess = { user -> resolveSession(user, onSuccess = onSuccess) },
                        onFailure = { error ->
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    errorMessage = error.message ?: "Phone verification failed."
                                )
                            }
                        }
                    )
                }
            }

            override fun onVerificationFailed(e: FirebaseException) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = FirebaseAuthHelper.mapAuthErrorMessage(e)
                    )
                }
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                resendToken = token
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isOtpSent = true,
                        phoneVerificationId = verificationId,
                        infoMessage = "6-digit OTP sent to $e164."
                    )
                }
                startOtpCountdown(60)
            }
        }

        try {
            FirebaseAuthHelper.startPhoneVerification(
                activity = activity,
                e164PhoneNumber = e164,
                callbacks = callbacks,
                forceResendingToken = if (isResend) resendToken else null
            )
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = FirebaseAuthHelper.mapAuthErrorMessage(e)
                )
            }
        }
    }

    fun verifyPhoneOtp(
        otpCode: String,
        onSuccess: (UserAccount) -> Unit = {}
    ) {
        val verificationId = _uiState.value.phoneVerificationId
        if (verificationId.isNullOrBlank()) {
            _uiState.update { it.copy(errorMessage = "Please request an OTP first.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            val result = FirebaseAuthHelper.verifyPhoneOtp(verificationId, otpCode)
            result.fold(
                onSuccess = { user -> resolveSession(user, onSuccess = onSuccess) },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "OTP verification failed."
                        )
                    }
                }
            )
        }
    }

    fun resetPhoneVerification() {
        otpCountdownJob?.cancel()
        _uiState.update {
            it.copy(
                isOtpSent = false,
                phoneVerificationId = null,
                otpSecondsRemaining = 0,
                errorMessage = null,
                infoMessage = null
            )
        }
    }

    private fun startOtpCountdown(seconds: Int) {
        otpCountdownJob?.cancel()
        otpCountdownJob = viewModelScope.launch {
            for (remaining in seconds downTo 0) {
                _uiState.update { it.copy(otpSecondsRemaining = remaining) }
                if (remaining > 0) delay(1000L)
            }
        }
    }

    fun onAuthError(message: String) {
        _uiState.update { it.copy(isLoading = false, errorMessage = message, infoMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun logout(credentialManager: CredentialManager? = null) {
        resolveSessionJob?.cancel()
        resolveSessionJob = null
        resolvingUid = null
        permissionObserverJob?.cancel()
        permissionObserverJob = null
        otpCountdownJob?.cancel()
        otpCountdownJob = null
        verificationResendJob?.cancel()
        verificationResendJob = null
        pendingVerificationRequireAdmin = false
        resendToken = null
        if (credentialManager != null) {
            GoogleAuthManager.signOut(
                credentialManager = credentialManager,
                scope = viewModelScope,
                onBeforeSignOut = { authRepository.stopCloudSync() },
                onSignOutComplete = {
                    _uiState.value = AuthUiState()
                }
            )
        } else {
            authRepository.stopCloudSync()
            _uiState.value = AuthUiState()
        }
    }

    /**
     * Subscribes to the single live Firestore `/userPermissions/{uid}` listener exposed by
     * CloudSyncManager so Admin changes apply immediately and revoked access disappears live.
     */
    fun observeUserPermissions(expectedUid: String) {
        permissionObserverJob?.cancel()
        permissionObserverJob = viewModelScope.launch {
            launch {
                authRepository.permissionsLoadedFlow.collect { loaded ->
                    _uiState.update { state ->
                        if (state.firebaseUid == expectedUid) state.copy(permissionsLoaded = loaded) else state
                    }
                }
            }
            launch {
                authRepository.currentPermissionProfileFlow.collect { profile ->
                    if (profile != null && profile.uid == expectedUid) {
                        _uiState.update { state ->
                            if (state.firebaseUid == expectedUid) {
                                val projected = profile.toUserAccountProjection()
                                // Never downgrade a verified active admin session via stale snapshot
                                val effectiveRole = if (state.currentUser?.role == "ADMIN") "ADMIN" else projected.role
                                state.copy(
                                    currentUser = projected.copy(role = effectiveRole),
                                    permissionsLoaded = true
                                )
                            } else {
                                state
                            }
                        }
                    }
                }
            }
        }
    }
}

class AuthViewModelFactory(private val repository: AuthRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AuthViewModel(repository) as T
    }
}
