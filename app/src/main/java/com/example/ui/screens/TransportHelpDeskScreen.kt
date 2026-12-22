package com.example.ui.screens

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.TransportHelpDeskContact
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.TransportHelpDeskViewModel
import com.example.ui.viewmodel.TransportHelpDeskViewModelFactory

@Composable
fun TransportHelpDeskScreen(
    isAdmin: Boolean = false,
    onBack: (() -> Unit)? = null,
    viewModel: TransportHelpDeskViewModel = viewModel(
        factory = TransportHelpDeskViewModelFactory(
            LocalContext.current.applicationContext as Application
        )
    )
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val contacts by viewModel.filteredContacts.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val configuration = LocalConfiguration.current
    val isNarrow = configuration.screenWidthDp < 360

    LaunchedEffect(uiState.actionMessage) {
        uiState.actionMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessages()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar("Error: $it")
            viewModel.clearMessages()
        }
    }

    val listState = rememberLazyListState()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (isAdmin) {
                FloatingActionButton(
                    onClick = { if (!uiState.isSaving) viewModel.startCreateNewContact() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_add_transport_contact")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Contact")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 0.dp,
                end = 0.dp,
                top = 0.dp,
                bottom = 88.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(MaterialTheme.colorScheme.background)
                .testTag("helpdesk_contacts_list")
        ) {
            // 1. Compact & Slim Header (Scrolls naturally with page content)
            item(key = "helpdesk_header") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = if (isNarrow) 10.dp else 14.dp,
                            vertical = if (isNarrow) 6.dp else 8.dp
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (onBack != null) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier.testTag("helpdesk_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(if (isNarrow) 18.dp else 20.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(if (isNarrow) 28.dp else 34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContactPhone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(if (isNarrow) 16.dp else 19.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(if (isNarrow) 6.dp else 10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Transport Help Desk",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (isNarrow) 14.sp else 15.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "Supervisor & office contact numbers",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = if (isNarrow) 10.sp else 11.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isAdmin) {
                                IconButton(
                                    onClick = { if (!uiState.isSaving) viewModel.resetToDefaults() },
                                    enabled = !uiState.isSaving,
                                    modifier = Modifier.testTag("helpdesk_reset_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Reset Defaults",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(if (isNarrow) 16.dp else 18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(if (isNarrow) 4.dp else 6.dp))

                        // Compact Search Field
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = { viewModel.onSearchQueryChanged(it) },
                            placeholder = {
                                Text(
                                    "Search company, supervisor, or mobile number...",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = if (isNarrow) 11.sp else 12.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(if (isNarrow) 16.dp else 18.dp)
                                )
                            },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { viewModel.clearSearchQuery() }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Clear search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(if (isNarrow) 14.dp else 16.dp)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Search
                            ),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    keyboardController?.hide()
                                }
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("helpdesk_search_input")
                        )
                    }
                }
            }

            // 2. Contacts List / Empty State
            if (contacts.isEmpty()) {
                item(key = "helpdesk_empty_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.SupportAgent,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (uiState.searchQuery.isEmpty()) "No help desk contacts available" else "No matching contacts found",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isAdmin && uiState.searchQuery.isEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = { viewModel.resetToDefaults() },
                                    modifier = Modifier.testTag("empty_state_restore_defaults")
                                ) {
                                    Text("Restore Default Contacts")
                                }
                            }
                        }
                    }
                }
            } else {
                items(contacts, key = { it.id }) { contact ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (isNarrow) 10.dp else 14.dp)
                    ) {
                        TransportContactCard(
                            contact = contact,
                            isAdmin = isAdmin,
                            onCall = { number -> callPhoneNumber(context, number) },
                            onEdit = { viewModel.startEditContact(contact) },
                            onDelete = { viewModel.promptDeleteContact(contact) }
                        )
                    }
                }
            }
        }
    }

    // Admin Add / Edit Dialog
    if (uiState.editingContact != null) {
        AddEditContactDialog(
            contact = uiState.editingContact!!,
            isNew = uiState.isCreatingNew,
            isSaving = uiState.isSaving,
            onDismiss = { if (!uiState.isSaving) viewModel.dismissEditDialog() },
            onSave = { updatedContact -> viewModel.saveContact(updatedContact) }
        )
    }

    // Delete Confirmation Dialog
    if (uiState.contactToDelete != null) {
        AlertDialog(
            onDismissRequest = { if (!uiState.isSaving) viewModel.dismissDeleteDialog() },
            title = { Text("Delete Transport Contact") },
            text = {
                Text("Are you sure you want to delete '${uiState.contactToDelete?.companyName}'? This will remove it from the Transport Help Desk.")
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmDeleteContact() },
                    enabled = !uiState.isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_contact_button")
                ) {
                    if (uiState.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Syncing...")
                    } else {
                        Text("Delete")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissDeleteDialog() },
                    enabled = !uiState.isSaving
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun TransportContactCard(
    contact: TransportHelpDeskContact,
    isAdmin: Boolean,
    onCall: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_card_${contact.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Card Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsBus,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = contact.companyName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (isAdmin) {
                    Row {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("edit_contact_${contact.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit Contact",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_contact_${contact.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Contact",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(modifier = Modifier.height(10.dp))

            // 1. Supervisor Contact Section
            if (contact.supervisorMobile.isNotBlank() || contact.supervisorName.isNotBlank()) {
                ContactPersonSection(
                    sectionLabel = "SUPERVISOR",
                    personName = contact.supervisorName,
                    phoneNumber = contact.supervisorMobile,
                    icon = Icons.Default.Person,
                    onCall = { onCall(contact.supervisorMobile) }
                )
            }

            // 2. Office Contact Section
            if (contact.officeMobile.isNotBlank()) {
                if (contact.supervisorMobile.isNotBlank() || contact.supervisorName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    Spacer(modifier = Modifier.height(10.dp))
                }
                ContactPersonSection(
                    sectionLabel = "OFFICE",
                    personName = null,
                    phoneNumber = contact.officeMobile,
                    icon = Icons.Default.Business,
                    onCall = { onCall(contact.officeMobile) }
                )
            }

            // 3. Office Side Incharge Section
            if (contact.officeInchargeMobile.isNotBlank() || contact.officeInchargeName.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(10.dp))

                ContactPersonSection(
                    sectionLabel = "OFFICE SIDE INCHARGE",
                    personName = contact.officeInchargeName,
                    phoneNumber = contact.officeInchargeMobile,
                    icon = Icons.Default.SupportAgent,
                    onCall = { onCall(contact.officeInchargeMobile) }
                )
            }

            // 4. Additional Contact Section (if configured by Admin)
            if (contact.additionalContactMobile.isNotBlank() || contact.additionalContactName.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(10.dp))

                ContactPersonSection(
                    sectionLabel = contact.additionalContactType.ifBlank { "ADDITIONAL CONTACT" }.uppercase(),
                    personName = contact.additionalContactName,
                    phoneNumber = contact.additionalContactMobile,
                    icon = Icons.Default.Call,
                    onCall = { onCall(contact.additionalContactMobile) }
                )
            }

            // Notes Section
            if (contact.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = contact.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
fun ContactPersonSection(
    sectionLabel: String,
    personName: String?,
    phoneNumber: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onCall: () -> Unit
) {
    Column {
        // Tag badge
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
        ) {
            Text(
                text = sectionLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.6.sp
                ),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    if (!personName.isNullOrBlank()) {
                        Text(
                            text = personName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (phoneNumber.isNotBlank()) {
                        Text(
                            text = phoneNumber,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (personName.isNullOrBlank()) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (phoneNumber.isNotBlank()) {
                Button(
                    onClick = onCall,
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("call_button_${phoneNumber.filter { it.isDigit() }}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = "Call",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Call",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun AddEditContactDialog(
    contact: TransportHelpDeskContact,
    isNew: Boolean,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (TransportHelpDeskContact) -> Unit
) {
    var companyName by remember { mutableStateOf(contact.companyName) }
    var supervisorName by remember { mutableStateOf(contact.supervisorName) }
    var supervisorMobile by remember { mutableStateOf(contact.supervisorMobile) }
    var officeMobile by remember { mutableStateOf(contact.officeMobile) }
    var officeInchargeName by remember { mutableStateOf(contact.officeInchargeName) }
    var officeInchargeMobile by remember { mutableStateOf(contact.officeInchargeMobile) }
    var additionalContactType by remember { mutableStateOf(contact.additionalContactType) }
    var additionalContactName by remember { mutableStateOf(contact.additionalContactName) }
    var additionalContactMobile by remember { mutableStateOf(contact.additionalContactMobile) }
    var notes by remember { mutableStateOf(contact.notes) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                text = if (isNew) "Add Transport Company" else "Edit Transport Contact",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = companyName,
                    onValueChange = { companyName = it },
                    label = { Text("Company / Operator Name *") },
                    placeholder = { Text("e.g. Sea Hawk, Rajeev Travels") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_company_name")
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Supervisor Details",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = supervisorName,
                    onValueChange = { supervisorName = it },
                    label = { Text("Supervisor Name") },
                    placeholder = { Text("e.g. Rajeev Kumar") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_supervisor_name")
                )

                OutlinedTextField(
                    value = supervisorMobile,
                    onValueChange = { supervisorMobile = it },
                    label = { Text("Supervisor Mobile Number") },
                    placeholder = { Text("e.g. +91 9899610285") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_supervisor_mobile")
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Office Desk Details",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = officeMobile,
                    onValueChange = { officeMobile = it },
                    label = { Text("Office Mobile Number") },
                    placeholder = { Text("e.g. +91 9999644915") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_office_mobile")
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Office Side Incharge",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = officeInchargeName,
                    onValueChange = { officeInchargeName = it },
                    label = { Text("Office Side Incharge Name") },
                    placeholder = { Text("e.g. Vikaram") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_incharge_name")
                )

                OutlinedTextField(
                    value = officeInchargeMobile,
                    onValueChange = { officeInchargeMobile = it },
                    label = { Text("Office Side Incharge Mobile") },
                    placeholder = { Text("e.g. +91 8750696286") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_incharge_mobile")
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Additional Contact (Optional)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = additionalContactType,
                    onValueChange = { additionalContactType = it },
                    label = { Text("Contact Role / Type") },
                    placeholder = { Text("e.g. Night Helpline, Area Manager") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = additionalContactName,
                    onValueChange = { additionalContactName = it },
                    label = { Text("Additional Contact Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = additionalContactMobile,
                    onValueChange = { additionalContactMobile = it },
                    label = { Text("Additional Contact Mobile") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        contact.copy(
                            companyName = companyName.trim(),
                            supervisorName = supervisorName.trim(),
                            supervisorMobile = supervisorMobile.trim(),
                            officeMobile = officeMobile.trim(),
                            officeInchargeName = officeInchargeName.trim(),
                            officeInchargeMobile = officeInchargeMobile.trim(),
                            additionalContactType = additionalContactType.trim(),
                            additionalContactName = additionalContactName.trim(),
                            additionalContactMobile = additionalContactMobile.trim(),
                            notes = notes.trim()
                        )
                    )
                },
                enabled = !isSaving && companyName.isNotBlank(),
                modifier = Modifier.testTag("save_contact_dialog_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Syncing...")
                } else {
                    Text("Save Changes")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Cancel")
            }
        }
    )
}

fun callPhoneNumber(context: Context, rawNumber: String) {
    if (rawNumber.isBlank()) return
    try {
        val cleanNumber = rawNumber.trim().replace(" ", "").replace("-", "")
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$cleanNumber")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Unable to launch phone dialer: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}
