package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.data.model.UserAccount
import com.example.firebase.GoogleAuthManager
import com.example.firebase.GoogleAuthManager.findActivity
import com.example.ui.components.EmailAuthForm
import com.example.ui.components.HelpGuideDialog
import com.example.ui.components.PhoneAuthForm
import com.example.ui.theme.LocalAppThemeExtras
import com.example.ui.viewmodel.AuthViewModel

private enum class AuthMethodTab(val label: String, val icon: ImageVector, val testTag: String) {
    GOOGLE("Google", Icons.Default.VerifiedUser, "auth_tab_google"),
    EMAIL("Email", Icons.Default.Email, "auth_tab_email"),
    PHONE("Phone", Icons.Default.Phone, "auth_tab_phone")
}

@Composable
fun LoginScreen(
    authViewModel: AuthViewModel,
    onLoginSuccess: (UserAccount) -> Unit
) {
    val uiState by authViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showHelpDialog by remember { mutableStateOf(false) }
    var isGoogleSignInLoading by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(AuthMethodTab.GOOGLE) }

    val configuration = LocalConfiguration.current
    val isNarrow = configuration.screenWidthDp < 360

    if (showHelpDialog) {
        HelpGuideDialog(
            onDismissRequest = { showHelpDialog = false },
            cloudSyncStateDescription = "Protected by Google, Email/Password & Phone OTP Sign-In"
        )
    }

    val themeExtras = LocalAppThemeExtras.current
    val busy = isGoogleSignInLoading || uiState.isLoading

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hero Branding Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isNarrow) 195.dp else 230.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                themeExtras.headerGradientStart,
                                themeExtras.headerGradientEnd,
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                IconButton(
                    onClick = { showHelpDialog = true },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = if (isNarrow) 16.dp else 28.dp, end = 8.dp)
                        .testTag("header_help_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier.size(if (isNarrow) 36.dp else 40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = "Help & Cloud Sync Guide",
                                tint = Color.White,
                                modifier = Modifier.size(if (isNarrow) 20.dp else 24.dp)
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = if (isNarrow) 12.dp else 18.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(2.dp, Color.White.copy(alpha = 0.85f)),
                        modifier = Modifier.size(if (isNarrow) 54.dp else 66.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.DirectionsCar,
                                contentDescription = "Academy Vehicle Search",
                                tint = Color.White,
                                modifier = Modifier.size(if (isNarrow) 28.dp else 34.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isNarrow) 8.dp else 10.dp))

                    Text(
                        text = "DNHA ACADEMY",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = if (isNarrow) 1.2.sp else 2.sp,
                            fontSize = if (isNarrow) 20.sp else 24.sp
                        ),
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "REAL-TIME VEHICLE REGISTER & SEARCH",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = if (isNarrow) 0.5.sp else 1.sp,
                            fontSize = if (isNarrow) 10.sp else 11.sp
                        ),
                        color = Color.White.copy(alpha = 0.9f),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Black.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                    ) {
                        Text(
                            text = "CREATED BY VIKAS KUMAR",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp,
                                fontSize = if (isNarrow) 9.sp else 10.sp
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Authenticated-Only Sign-In Card (Google, Email/Password, Phone OTP)
            Card(
                modifier = Modifier
                    .widthIn(max = 540.dp)
                    .fillMaxWidth()
                    .padding(horizontal = if (isNarrow) 14.dp else 24.dp)
                    .padding(top = 12.dp, bottom = 20.dp)
                    .shadow(6.dp, RoundedCornerShape(18.dp)),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(if (isNarrow) 16.dp else 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Sign In",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isNarrow) 18.sp else 22.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = "Sign in is required to access DNHA ACADEMY. Choose Google, Email/Password, or Phone OTP.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = if (isNarrow) 11.5.sp else 12.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
                    )

                    // 3-Provider Selector (Google / Email / Phone)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        TabRow(
                            selectedTabIndex = selectedTab.ordinal,
                            containerColor = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.primary
                        ) {
                            AuthMethodTab.entries.forEach { tab ->
                                Tab(
                                    selected = selectedTab == tab,
                                    onClick = {
                                        if (!busy) {
                                            authViewModel.clearError()
                                            selectedTab = tab
                                        }
                                    },
                                    enabled = !busy,
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = tab.icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Error / Info Feedback Banners
                    if (uiState.errorMessage != null) {
                        val msg = uiState.errorMessage ?: ""
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .testTag("login_error_banner"),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center
                                )
                                if (msg.contains("disabled", ignoreCase = true) && selectedTab != AuthMethodTab.GOOGLE) {
                                    androidx.compose.material3.TextButton(
                                        onClick = {
                                            authViewModel.clearError()
                                            selectedTab = AuthMethodTab.GOOGLE
                                        },
                                        modifier = Modifier.testTag("switch_to_google_button")
                                    ) {
                                        Text(
                                            text = "Switch to Google Sign-In",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.infoMessage != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .testTag("login_info_banner"),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = uiState.infoMessage ?: "",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    // Active Auth Provider Panel
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "AuthTabTransition"
                    ) { tab ->
                        when (tab) {
                            AuthMethodTab.GOOGLE -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Continue quickly using your verified Google account.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )

                                    Button(
                                        onClick = {
                                            authViewModel.clearError()
                                            isGoogleSignInLoading = true
                                            GoogleAuthManager.onGoogleSignInClicked(
                                                context = context,
                                                credentialManager = credentialManager,
                                                onAuthSuccess = { firebaseUser ->
                                                    isGoogleSignInLoading = false
                                                    authViewModel.onGoogleUserAuthenticated(firebaseUser, onLoginSuccess)
                                                },
                                                onAuthError = { msg ->
                                                    isGoogleSignInLoading = false
                                                    authViewModel.onAuthError(msg)
                                                },
                                                scope = scope,
                                                onAuthCancelled = {
                                                    isGoogleSignInLoading = false
                                                }
                                            )
                                        },
                                        enabled = !busy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("google_sign_in_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    ) {
                                        if (busy) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(22.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.5.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.VerifiedUser,
                                                contentDescription = "Sign in with Google",
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = "Sign in with Google",
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.Bold
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            AuthMethodTab.EMAIL -> {
                                EmailAuthForm(
                                    isLoading = busy,
                                    onSignIn = { email, password ->
                                        authViewModel.signInWithEmail(email, password, onLoginSuccess)
                                    },
                                    onRegister = { name, email, password ->
                                        authViewModel.registerWithEmail(name, email, password, onLoginSuccess)
                                    },
                                    onForgotPassword = { email ->
                                        authViewModel.sendPasswordReset(email)
                                    }
                                )
                            }

                            AuthMethodTab.PHONE -> {
                                PhoneAuthForm(
                                    isLoading = busy,
                                    isOtpSent = uiState.isOtpSent,
                                    pendingPhoneNumber = uiState.pendingPhoneNumber,
                                    otpSecondsRemaining = uiState.otpSecondsRemaining,
                                    onSendOtp = { phone, isResend ->
                                        authViewModel.sendPhoneOtp(
                                            activity = context.findActivity(),
                                            rawPhoneNumber = phone,
                                            isResend = isResend,
                                            onSuccess = onLoginSuccess
                                        )
                                    },
                                    onVerifyOtp = { otp ->
                                        authViewModel.verifyPhoneOtp(otp, onLoginSuccess)
                                    },
                                    onChangePhoneNumber = {
                                        authViewModel.resetPhoneVerification()
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Security Assurance Footer Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Protected by Firebase Authentication & App Check.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Verified sign-in is mandatory — guest bypass is disabled.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "DNHA ACADEMY • MANAGED BY VIKAS KUMAR",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(bottom = 24.dp)
            )
        }
    }
}
