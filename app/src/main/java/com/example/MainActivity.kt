package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.credentials.CredentialManager
import androidx.lifecycle.lifecycleScope
import com.example.data.cloud.CloudSyncManager
import com.example.data.local.AppDatabase
import com.example.data.repository.AuthRepository
import com.example.data.repository.VehicleRepository
import com.example.firebase.GoogleAuthManager
import com.example.firebase.configureAppCheck
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.EmailVerificationPendingScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.NormalUserDashboardScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.DNHATheme
import com.example.ui.theme.ThemePreferencesManager
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.AdminViewModelFactory
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.AuthViewModelFactory
import com.example.ui.viewmodel.VehicleSearchViewModel
import com.example.ui.viewmodel.VehicleSearchViewModelFactory
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check synchronously before edge-to-edge UI, ViewModels, or Firebase APIs
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val database = AppDatabase.getInstance(applicationContext)
        val cloudSyncManager = DNHAApp.getCloudSyncManager(applicationContext)
        val vehicleRepository = VehicleRepository(
            vehicleDao = database.vehicleDao(),
            cloudSyncManager = cloudSyncManager,
            masterDatasetDao = database.masterDatasetDao(),
            appDatabase = database
        )
        val authRepository = AuthRepository(database.userDao(), cloudSyncManager)
        val themePrefs = ThemePreferencesManager.getInstance(applicationContext)

        // Ensure all optional normal-user permissions remain disabled on first installation
        val prefs = applicationContext.getSharedPreferences("dnha_security_prefs", MODE_PRIVATE)
        val isFirstInstallConfigured = prefs.getBoolean("first_install_permissions_disabled_v3", false)
        if (!isFirstInstallConfigured) {
            lifecycleScope.launch(Dispatchers.IO) {
                authRepository.ensureDefaultUsers()
                database.userDao().updateGranularPermissions(
                    userId = "Denso",
                    showName = false,
                    showMemberNo = false,
                    showMobile = false,
                    showDepartment = false,
                    showBusRoute = false,
                    showTransportHelpDesk = false,
                    showAiAssistant = false,
                    showHamburgerMenu = false,
                    showAllTeamMembers = false,
                    showHelpMenu = false,
                    hasAllDetails = false
                )
                prefs.edit().putBoolean("first_install_permissions_disabled_v3", true).apply()
            }
        }

        setContent {
            val authViewModel: AuthViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                factory = AuthViewModelFactory(authRepository)
            )
            val authState by authViewModel.uiState.collectAsState()
            var showWelcomeScreen by rememberSaveable { mutableStateOf(true) }
            var initialUserTab by rememberSaveable { mutableStateOf("vehicles") }
            val credentialManager = remember { CredentialManager.create(this@MainActivity) }
            val appScope = rememberCoroutineScope()

            // Observe FirebaseAuth session changes & attempt silent Google Sign-In on startup
            DisposableEffect(Unit) {
                val authInstance = try {
                    Firebase.auth
                } catch (_: Exception) {
                    null
                }
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    val firebaseUser = auth.currentUser
                    val state = authViewModel.uiState.value
                    if (
                        firebaseUser != null &&
                        !state.isLoading &&
                        !state.isPendingEmailVerification &&
                        state.firebaseUid != firebaseUser.uid
                    ) {
                        authViewModel.onGoogleUserAuthenticated(firebaseUser)
                    }
                }
                authInstance?.addAuthStateListener(listener)

                GoogleAuthManager.attemptAutoSignIn(
                    context = this@MainActivity,
                    credentialManager = credentialManager,
                    onAuthSuccess = { user ->
                        val state = authViewModel.uiState.value
                        if (state.firebaseUid != user.uid && !state.isPendingEmailVerification) {
                            authViewModel.onGoogleUserAuthenticated(user)
                        }
                    },
                    onUnauthenticated = { },
                    scope = appScope
                )

                onDispose {
                    authInstance?.removeAuthStateListener(listener)
                }
            }

            // Load the active user's separate theme preferences
            LaunchedEffect(authState.currentUser?.userId) {
                authState.currentUser?.userId?.let { loggedInUserId ->
                    themePrefs.setActiveUser(loggedInUserId)
                }
            }

            DNHATheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Crossfade(
                        targetState = showWelcomeScreen,
                        animationSpec = tween(durationMillis = 450),
                        label = "WelcomeTransitionCrossfade"
                    ) { isWelcome ->
                        if (isWelcome) {
                            WelcomeScreen(
                                onGetStartedClick = {
                                    initialUserTab = "vehicles"
                                    showWelcomeScreen = false
                                },
                                onVehiclesClick = {
                                    initialUserTab = "vehicles"
                                    showWelcomeScreen = false
                                },
                                onRostersClick = {
                                    initialUserTab = "bus_routes"
                                    showWelcomeScreen = false
                                },
                                onHelpDeskClick = {
                                    initialUserTab = "help_desk"
                                    showWelcomeScreen = false
                                }
                            )
                        } else {
                            val activeUser = authState.currentUser
                            if (authState.isPendingEmailVerification) {
                                EmailVerificationPendingScreen(
                                    email = authState.pendingVerificationEmail,
                                    isLoading = authState.isLoading,
                                    resendSecondsRemaining = authState.verificationResendSecondsRemaining,
                                    infoMessage = authState.infoMessage,
                                    errorMessage = authState.errorMessage,
                                    onResendClick = { authViewModel.resendVerificationEmail() },
                                    onCheckVerifiedClick = {
                                        authViewModel.checkEmailVerificationStatus { loggedInUser ->
                                            authViewModel.observeUserPermissions(loggedInUser.userId)
                                        }
                                    },
                                    onBackToSignIn = { authViewModel.cancelPendingVerification() }
                                )
                            } else if (activeUser == null) {
                                LoginScreen(
                                    authViewModel = authViewModel,
                                    onLoginSuccess = { loggedInUser ->
                                        authViewModel.observeUserPermissions(loggedInUser.userId)
                                    }
                                )
                            } else {
                                // Scope ViewModels & UI tree strictly by UID / session key to prevent cross-account state leaks
                                val sessionKey = authState.firebaseUid ?: "offline_${activeUser.userId}"
                                key(sessionKey) {
                                    val searchViewModel: VehicleSearchViewModel =
                                        androidx.lifecycle.viewmodel.compose.viewModel(
                                            key = "search_$sessionKey",
                                            factory = VehicleSearchViewModelFactory(vehicleRepository)
                                        )
                                    val adminViewModel: AdminViewModel =
                                        androidx.lifecycle.viewmodel.compose.viewModel(
                                            key = "admin_$sessionKey",
                                            factory = AdminViewModelFactory(vehicleRepository, authRepository)
                                        )

                                    if (activeUser.role == "ADMIN") {
                                        AdminDashboardScreen(
                                            user = activeUser,
                                            adminViewModel = adminViewModel,
                                            searchViewModel = searchViewModel,
                                            onLogoutClick = { authViewModel.logout(credentialManager) }
                                        )
                                    } else {
                                        NormalUserDashboardScreen(
                                            user = activeUser,
                                            searchViewModel = searchViewModel,
                                            onLogoutClick = { authViewModel.logout(credentialManager) },
                                            initialTab = initialUserTab,
                                            permissionsLoaded = authState.permissionsLoaded
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
