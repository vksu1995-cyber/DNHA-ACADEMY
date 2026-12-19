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
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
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
    val otpSecondsRemaining: Int = 0
)

class AuthViewModel(private val authRepository: AuthRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var permissionObserverJob: Job? = null
    private var otpCountdownJob: Job? = null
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
        onSuccess: (UserAccount) -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = successNotice) }
            try {
                when (val result = authRepository.resolveFirebaseSession(firebaseUser)) {
                    is AuthResult.Success -> {
                        otpCountdownJob?.cancel()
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
                                otpSecondsRemaining = 0
                            )
                        }
                        observeUserPermissions(firebaseUser.uid)
                        onSuccess(result.user)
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
                    val notice = if (
                        GoogleAuthManager.isBootstrappedAdminEmail(user.email) &&
                        !user.isEmailVerified
                    ) {
                        "Verify your email link to enable Admin access."
                    } else null
                    resolveSession(user, successNotice = notice, onSuccess = onSuccess)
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
                onSuccess = { (user, verificationSent) ->
                    val notice = if (verificationSent) {
                        "Account created! Verification link sent to ${user.email ?: "your email"}."
                    } else {
                        "Account created successfully."
                    }
                    resolveSession(user, successNotice = notice, onSuccess = onSuccess)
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
                it.copy(errorMessage = "Enter a valid mobile number (e.g. 9876543210 or +919876543210).")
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
        permissionObserverJob?.cancel()
        permissionObserverJob = null
        otpCountdownJob?.cancel()
        otpCountdownJob = null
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
