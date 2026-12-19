package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ModuleAccess
import com.example.data.model.SimpleModuleAccess
import com.example.data.model.UserPermissionProfile
import com.example.ui.theme.SuccessGreen

@Composable
fun AdminUserPermissionsSection(
    profiles: List<UserPermissionProfile>,
    isProcessing: Boolean,
    savingUid: String?,
    onSavePermissions: (UserPermissionProfile) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    val filteredProfiles = remember(profiles, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) {
            profiles
        } else {
            profiles.filter { p ->
                p.displayName.lowercase().contains(q) ||
                    p.uid.lowercase().contains(q) ||
                    p.email.lowercase().contains(q) ||
                    p.phoneNumber.lowercase().contains(q) ||
                    p.role.lowercase().contains(q)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "USER ACCESS & PERMISSIONS",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Manage individual Firebase UID permissions. Vehicle Search stays permanently enabled for authenticated users; all other modules are disabled by default until granted and saved.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search by Name, Email, Phone or Firebase UID...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Users") },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.testTag("clear_user_search_button")
                    ) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear Search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_user_search_input")
        )

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Showing ${filteredProfiles.size} of ${profiles.size} authenticated Firebase accounts • Changes sync in real time",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        if (filteredProfiles.isEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = if (profiles.isEmpty()) {
                            "No user permission records found yet."
                        } else {
                            "No users match \"$searchQuery\"."
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Users automatically appear here after their first Firebase sign-in with default-deny permissions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            filteredProfiles.forEach { profile ->
                UserPermissionCard(
                    profile = profile,
                    isSaving = savingUid == profile.uid,
                    disableActions = isProcessing && savingUid != profile.uid,
                    onSave = onSavePermissions
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserPermissionCard(
    profile: UserPermissionProfile,
    isSaving: Boolean,
    disableActions: Boolean,
    onSave: (UserPermissionProfile) -> Unit
) {
    var draft by remember(profile.uid) { mutableStateOf(profile) }

    // Keep draft synced when Firestore pushes updates and user isn't actively editing this card
    LaunchedEffect(profile) {
        if (!isSaving) {
            draft = profile
        }
    }

    val hasChanges = draft != profile
    val isAdminAccount = profile.isAdmin

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (hasChanges) 1.5.dp else 1.dp,
            color = if (hasChanges) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("user_perm_card_${profile.uid}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Avatar, Name, Role & Status badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isAdminAccount) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isAdminAccount) Icons.Default.AdminPanelSettings else Icons.Default.Person,
                            contentDescription = null,
                            tint = if (isAdminAccount) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = profile.displayName.ifBlank { if (isAdminAccount) "Administrator" else "Verified User" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val contact = buildList {
                        if (profile.email.isNotBlank()) add(profile.email)
                        if (profile.phoneNumber.isNotBlank()) add(profile.phoneNumber)
                    }.joinToString(" • ").ifBlank { "No email or phone recorded" }
                    Text(
                        text = contact,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "UID: ${profile.uid}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Role, Status & Active Permission Badges
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(
                    label = "Role: ${profile.role}",
                    containerColor = if (isAdminAccount) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (isAdminAccount) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatusPill(
                    label = profile.accountStatus,
                    containerColor = if (profile.isActive) SuccessGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer,
                    contentColor = if (profile.isActive) SuccessGreen else MaterialTheme.colorScheme.onErrorContainer
                )
                if (!isAdminAccount) {
                    if (profile.modules.busRoutes.view) StatusPill("Bus Routes", SuccessGreen.copy(alpha = 0.12f), SuccessGreen)
                    if (profile.modules.helpDesk.view) StatusPill("Help Desk", SuccessGreen.copy(alpha = 0.12f), SuccessGreen)
                    if (profile.modules.aiAssistant.view) StatusPill("AI Assistant", SuccessGreen.copy(alpha = 0.12f), SuccessGreen)
                    if (profile.modules.teamMembers.view) StatusPill("Team Members", SuccessGreen.copy(alpha = 0.12f), SuccessGreen)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))

            // Permanently locked ON Vehicle Search row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.DirectionsCar,
                        contentDescription = null,
                        tint = SuccessGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Vehicle Search (View & Search)",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Permanently enabled for authenticated users",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    label = "ALWAYS ON",
                    containerColor = SuccessGreen.copy(alpha = 0.14f),
                    contentColor = SuccessGreen
                )
            }

            if (isAdminAccount) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Authorized Administrator — full access preserved. Module restrictions apply to standard USER accounts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                Text(
                    text = "MODULE ACCESS",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                    color = MaterialTheme.colorScheme.primary
                )

                PermissionToggleRow(
                    title = "Bus Routes",
                    subtitle = "View & search employee bus routes and timings",
                    icon = Icons.Default.DirectionsBus,
                    checked = draft.modules.busRoutes.view,
                    enabled = !isSaving && !disableActions,
                    testTag = "perm_bus_${profile.uid}",
                    onCheckedChange = { enabled ->
                        draft = draft.copy(
                            modules = draft.modules.copy(busRoutes = ModuleAccess(view = enabled, search = enabled))
                        )
                    }
                )
                PermissionToggleRow(
                    title = "Help Desk",
                    subtitle = "View transport supervisor & helpline contacts",
                    icon = Icons.Default.ContactPhone,
                    checked = draft.modules.helpDesk.view,
                    enabled = !isSaving && !disableActions,
                    testTag = "perm_helpdesk_${profile.uid}",
                    onCheckedChange = { enabled ->
                        draft = draft.copy(
                            modules = draft.modules.copy(helpDesk = SimpleModuleAccess(view = enabled))
                        )
                    }
                )
                PermissionToggleRow(
                    title = "AI Assistant",
                    subtitle = "Enable read-only voice transport assistant",
                    icon = Icons.Default.SmartToy,
                    checked = draft.modules.aiAssistant.view,
                    enabled = !isSaving && !disableActions,
                    testTag = "perm_ai_${profile.uid}",
                    onCheckedChange = { enabled ->
                        draft = draft.copy(
                            modules = draft.modules.copy(aiAssistant = SimpleModuleAccess(view = enabled))
                        )
                    }
                )
                PermissionToggleRow(
                    title = "All Team Members",
                    subtitle = "View & search full team member directory",
                    icon = Icons.Default.Group,
                    checked = draft.modules.teamMembers.view,
                    enabled = !isSaving && !disableActions,
                    testTag = "perm_team_${profile.uid}",
                    onCheckedChange = { enabled ->
                        draft = draft.copy(
                            modules = draft.modules.copy(teamMembers = ModuleAccess(view = enabled, search = enabled))
                        )
                    }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))

                Text(
                    text = "VEHICLE RESULT COLUMNS",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                    color = MaterialTheme.colorScheme.primary
                )

                PermissionToggleRow(
                    title = "Member Name",
                    subtitle = "Show driver / employee name on vehicle cards",
                    icon = Icons.Default.Badge,
                    checked = draft.showName,
                    enabled = !isSaving && !disableActions,
                    testTag = "perm_col_name_${profile.uid}",
                    onCheckedChange = { draft = draft.copy(showName = it) }
                )
                PermissionToggleRow(
                    title = "Member / Employee No",
                    subtitle = "Show employee badge number",
                    icon = Icons.Default.Numbers,
                    checked = draft.showMemberNo,
                    enabled = !isSaving && !disableActions,
                    testTag = "perm_col_memno_${profile.uid}",
                    onCheckedChange = { draft = draft.copy(showMemberNo = it) }
                )
                PermissionToggleRow(
                    title = "Mobile Number",
                    subtitle = "Show contact phone & click-to-call button",
                    icon = Icons.Default.Call,
                    checked = draft.showMobile,
                    enabled = !isSaving && !disableActions,
                    testTag = "perm_col_mobile_${profile.uid}",
                    onCheckedChange = { draft = draft.copy(showMobile = it) }
                )
                PermissionToggleRow(
                    title = "Department",
                    subtitle = "Show team department / section",
                    icon = Icons.Default.Business,
                    checked = draft.showDepartment,
                    enabled = !isSaving && !disableActions,
                    testTag = "perm_col_dept_${profile.uid}",
                    onCheckedChange = { draft = draft.copy(showDepartment = it) }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasChanges) {
                        OutlinedButton(
                            onClick = { draft = profile },
                            enabled = !isSaving,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("discard_perm_${profile.uid}")
                        ) {
                            Text("Discard")
                        }
                    }
                    Button(
                        onClick = { onSave(draft) },
                        enabled = hasChanges && !isSaving && !disableActions,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_perm_${profile.uid}")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isSaving) "Saving..." else if (hasChanges) "Save Permissions" else "Saved")
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionToggleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SuccessGreen
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun StatusPill(
    label: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
