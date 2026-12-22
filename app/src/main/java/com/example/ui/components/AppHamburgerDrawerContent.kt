package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserAccount
import com.example.ui.theme.LocalAppThemeExtras

data class HamburgerDrawerItem(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val subtitle: String = ""
)

@Composable
fun AppHamburgerDrawerContent(
    user: UserAccount?,
    activeRoute: String,
    onSelectItem: (String) -> Unit,
    onCloseDrawer: () -> Unit,
    permissionsLoaded: Boolean = true
) {
    val configuration = LocalConfiguration.current
    val isNarrow = configuration.screenWidthDp < 360
    val isAdmin = user?.role == "ADMIN"
    val themeExtras = LocalAppThemeExtras.current

    // Strict default-deny until per-UID permissions have loaded (Admin retains full access)
    val effectiveLoaded = isAdmin || permissionsLoaded
    val canSeeTeamMembers = isAdmin || (effectiveLoaded && user?.showAllTeamMembers == true)
    val canSeeBusRoute = isAdmin || (effectiveLoaded && user?.showBusRoute == true)
    val canSeeHelpDesk = isAdmin || (effectiveLoaded && user?.showTransportHelpDesk == true)
    val canSeeAiAssistant = isAdmin || (effectiveLoaded && user?.showAiAssistant == true)

    val menuItems = buildList {
        add(HamburgerDrawerItem("vehicles", "Vehicle Search", Icons.Default.DirectionsCar, "Search vehicles & members"))
        if (canSeeBusRoute) {
            add(HamburgerDrawerItem("bus_routes", "Bus Routes", Icons.Default.DirectionsBus, "Routes & stoppage timings"))
        }
        if (canSeeHelpDesk) {
            add(HamburgerDrawerItem("help_desk", "Help Desk", Icons.Default.ContactPhone, "Transport supervisor contacts"))
        }
        if (canSeeAiAssistant) {
            add(HamburgerDrawerItem("ai_assistant", "AI Assistant", Icons.Default.SmartToy, "Interactive AI transport voice"))
        }
        if (canSeeTeamMembers) {
            add(HamburgerDrawerItem("team_members", "All Team Members", Icons.Default.Group, "Search full team directory"))
        }
        add(HamburgerDrawerItem("help", "Help", Icons.Default.Help, "Support & admin contact"))
        add(HamburgerDrawerItem("theme_customization", "Theme Customization", Icons.Default.Palette, "Accent colors & Dark Mode"))
        add(HamburgerDrawerItem("settings", "Settings", Icons.Default.Settings, "Font size & UI scaling"))
    }

    ModalDrawerSheet(
        modifier = Modifier
            .width(if (isNarrow) 280.dp else 310.dp)
            .fillMaxHeight(),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerTonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                themeExtras.headerGradientStart,
                                themeExtras.headerGradientEnd
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "DNHA ACADEMY",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.sp,
                                    fontSize = 17.sp
                                ),
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color.White.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = if (isAdmin) "ADMIN" else "v2.0",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(
                            text = "CREATE BY VIKAS KUMAR",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.5.sp,
                                fontSize = 10.sp
                            ),
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }

                    IconButton(
                        onClick = onCloseDrawer,
                        modifier = Modifier.testTag("drawer_close_button")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close Menu",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Menu Items List
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                menuItems.forEach { item ->
                    val isSelected = activeRoute == item.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSelectItem(item.id)
                            }
                            .testTag("drawer_item_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.title,
                                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        fontSize = if (isNarrow) 13.sp else 14.sp
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.subtitle.isNotBlank()) {
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

            // Footer branding with authentic Firebase user profile name (never hardcoded "Denso")
            val resolvedRole = if (isAdmin) "ADMIN" else "USER"
            val resolvedUserName = user?.displayName
                ?.trim()
                ?.takeIf {
                    it.isNotBlank() &&
                        !it.equals("Denso", ignoreCase = true) &&
                        !it.equals("Denso User", ignoreCase = true)
                }
                ?: if (isAdmin) "Administrator" else "User"

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("drawer_footer_profile"),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "DNHA ACADEMY • VERSION 2.0",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Role: $resolvedRole",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "User: $resolvedUserName",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
