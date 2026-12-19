package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalAppThemeExtras
import kotlin.math.cos
import kotlin.math.sin

/**
 * Welcome / Get Started Screen for DNHA Academy.
 * Preserves the official DENSO logo ("Crafting the Core") while dynamically reflecting
 * the centralized global accent color and Light/Dark Mode.
 */
@Composable
fun WelcomeScreen(
    onGetStartedClick: () -> Unit,
    onVehiclesClick: () -> Unit = onGetStartedClick,
    onRostersClick: () -> Unit = onGetStartedClick,
    onHelpDeskClick: () -> Unit = onGetStartedClick,
    modifier: Modifier = Modifier
) {
    val themeExtras = LocalAppThemeExtras.current
    val isDark = themeExtras.isDarkMode
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val accentSwatch = themeExtras.accentColor.swatchColor

    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        isVisible = true
    }

    val infiniteTransition = rememberInfiniteTransition(label = "WelcomeScreenTransition")

    val gradientProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "GradientColorCycle"
    )

    val ambientPulse by infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "AmbientGlowPulse"
    )

    val pillBg = if (isDark) Color.Black.copy(alpha = 0.42f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
    val pillBorder = if (isDark) primaryColor.copy(alpha = 0.35f) else primaryColor.copy(alpha = 0.25f)
    val titleColor = if (isDark) Color.White else MaterialTheme.colorScheme.onBackground
    val subtitleColor = if (isDark) Color(0xFFE2E8F0) else MaterialTheme.colorScheme.onSurface
    val mutedTextColor = if (isDark) Color(0xFF94A3B8) else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                if (size.width <= 0f || size.height <= 0f) return@drawBehind

                val wave = 0.5f + 0.5f * sin(gradientProgress * 2f * Math.PI.toFloat())
                if (isDark) {
                    val topColor = lerp(Color(0xFF070A12), accentSwatch, 0.14f + 0.06f * wave)
                    val midColor = lerp(Color(0xFF0E1320), accentSwatch, 0.22f + 0.08f * (1f - wave))
                    val botColor = lerp(Color(0xFF131928), accentSwatch, 0.30f + 0.08f * wave)

                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(topColor, midColor, botColor),
                            start = Offset(0f, 0f),
                            end = Offset(size.width * 0.75f, size.height)
                        )
                    )
                } else {
                    val topColor = lerp(Color(0xFFFFFFFF), accentSwatch, 0.05f + 0.03f * wave)
                    val midColor = lerp(Color(0xFFF8FAFC), accentSwatch, 0.09f + 0.04f * (1f - wave))
                    val botColor = lerp(Color(0xFFF1F5F9), accentSwatch, 0.15f + 0.04f * wave)

                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(topColor, midColor, botColor),
                            start = Offset(0f, 0f),
                            end = Offset(size.width * 0.75f, size.height)
                        )
                    )
                }

                // Ambient Radial Glow 1
                val angle = gradientProgress * 2f * Math.PI.toFloat()
                val orbitX = size.width * (0.5f + 0.28f * cos(angle))
                val orbitY = size.height * (0.20f + 0.07f * sin(angle))
                val radius1 = (size.width * 0.75f * ambientPulse).coerceAtLeast(10f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentSwatch.copy(alpha = if (isDark) 0.22f else 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(orbitX, orbitY),
                        radius = radius1
                    )
                )

                // Ambient Radial Glow 2
                val radius2 = (size.width * 0.65f).coerceAtLeast(10f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = if (isDark) 0.18f else 0.11f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.85f),
                        radius = radius2
                    )
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Company Name Pill
            AnimatedVisibility(
                visible = isVisible,
                enter = fadeIn(animationSpec = tween(500)) + slideInVertically(
                    initialOffsetY = { -30 },
                    animationSpec = tween(500)
                )
            ) {
                Surface(
                    color = pillBg,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, pillBorder),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(primaryColor)
                        )
                        Text(
                            text = "Denso Haryana Private Limited",
                            color = subtitleColor,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Center Section (DENSO Logo + WELCOME + DNHA VIKAS)
            AnimatedVisibility(
                visible = isVisible,
                enter = fadeIn(animationSpec = tween(700, delayMillis = 150)) +
                    slideInVertically(
                        initialOffsetY = { 40 },
                        animationSpec = tween(700, delayMillis = 150)
                    )
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 440.dp)
                ) {
                    // Official DENSO Logo preserved untouched
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.denso_logo),
                            contentDescription = "DENSO - Crafting the Core",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .height(110.dp)
                                .testTag("denso_official_logo")
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = "WELCOME",
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Black,
                        color = titleColor,
                        letterSpacing = 6.sp,
                        textAlign = TextAlign.Center,
                        fontFamily = FontFamily.SansSerif,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("welcome_heading")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.55f else 0.90f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            primaryColor.copy(alpha = 0.45f)
                        )
                    ) {
                        Text(
                            text = "DNHA VIKAS",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            letterSpacing = 2.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                                .testTag("dnha_vikas_heading")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        color = if (isDark) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            0.8.dp,
                            if (isDark) Color.White.copy(alpha = 0.15f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        )
                    ) {
                        Text(
                            text = "DNHA Academy Create by Vikas Kumar",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = subtitleColor,
                            letterSpacing = 0.8.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Vehicle Search • Bus Routes • Transport Help Desk",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = mutedTextColor,
                        letterSpacing = 0.4.sp,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FeatureChip(
                            icon = Icons.Default.DirectionsCar,
                            label = "Vehicles",
                            isDark = isDark,
                            onClick = onVehiclesClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("welcome_option_vehicles")
                        )
                        FeatureChip(
                            icon = Icons.Default.DirectionsBus,
                            label = "Rosters",
                            isDark = isDark,
                            onClick = onRostersClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("welcome_option_rosters")
                        )
                        FeatureChip(
                            icon = Icons.Default.Phone,
                            label = "Help Desk",
                            isDark = isDark,
                            onClick = onHelpDeskClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("welcome_option_help_desk")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Bottom Section with Get Started Button
            AnimatedVisibility(
                visible = isVisible,
                enter = fadeIn(animationSpec = tween(700, delayMillis = 300)) +
                    slideInVertically(
                        initialOffsetY = { 50 },
                        animationSpec = tween(700, delayMillis = 300)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 440.dp)
                        .padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        onClick = onGetStartedClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .shadow(
                                elevation = 12.dp,
                                shape = RoundedCornerShape(18.dp),
                                spotColor = primaryColor.copy(alpha = 0.55f)
                            )
                            .testTag("get_started_button"),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent
                        ),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            primaryColor,
                                            lerp(primaryColor, accentSwatch, 0.5f)
                                        )
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    color = onPrimaryColor.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(18.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Get Started",
                                    fontSize = 17.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = onPrimaryColor,
                                    letterSpacing = 0.8.sp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Arrow Forward",
                                    tint = onPrimaryColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Tap to enter the official DNHA platform",
                        fontSize = 11.5.sp,
                        color = mutedTextColor,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureChip(
    icon: ImageVector,
    label: String,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (isDark) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (isDark) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
        ),
        shadowElevation = if (isDark) 0.dp else 2.dp,
        modifier = modifier
            .height(66.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isDark) Color(0xFFF1F5F9) else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
