package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserAccount
import com.example.data.model.VehicleRecord
import com.example.data.repository.ParsedRecordPreview
import com.example.ui.components.AppTopBar
import com.example.ui.components.VehicleCard
import com.example.ui.dialogs.ConfirmDeleteDialog
import com.example.ui.dialogs.EditRecordDialog
import androidx.compose.material.icons.filled.CloudSync
import com.example.ui.components.HelpGuideDialog
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.VehicleSearchViewModel
import androidx.compose.ui.platform.LocalContext
import com.example.DNHAApp
import com.example.data.local.AppDatabase
import com.example.ui.viewmodel.AiAssistantViewModel
import com.example.ui.viewmodel.AiAssistantViewModelFactory
import com.example.ui.viewmodel.BusRouteViewModel
import com.example.ui.viewmodel.BusRouteViewModelFactory
import com.example.ui.viewmodel.SyncIndicatorState
import com.example.ui.viewmodel.TeamMemberViewModel
import com.example.ui.viewmodel.TeamMemberViewModelFactory
import com.example.data.repository.TeamMemberRepository
import com.example.ui.components.AppHamburgerDrawerContent
import com.example.ui.dialogs.SettingsAppearanceDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.local.TmsVehVikas1MasterData
import com.example.data.model.DatasetImportHistory
import com.example.data.model.VehicleDatasetBackup
import com.example.ui.components.BackupsAndHistorySection
import com.example.ui.components.ImportValidationReportCard
import com.example.ui.components.ReplacementCompletionReportCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    user: UserAccount?,
    adminViewModel: AdminViewModel,
    searchViewModel: VehicleSearchViewModel,
    onLogoutClick: () -> Unit
) {
    val adminState by adminViewModel.uiState.collectAsState()
    val searchState by searchViewModel.searchState.collectAsState()
    val searchResults by searchViewModel.searchResults.collectAsState()
    val normalUsers by adminViewModel.normalUsers.collectAsState()
    val allUserPermissions by adminViewModel.allUserPermissions.collectAsState()
    val backups by adminViewModel.backups.collectAsState()
    val importHistory by adminViewModel.importHistory.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    // Dialog & Sub-screen States
    var showHelpDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showThemeCustomization by remember { mutableStateOf(false) }
    var showAddEditDialog by remember { mutableStateOf(false) }
    var recordToEdit by remember { mutableStateOf<VehicleRecord?>(null) }
    var recordToDelete by remember { mutableStateOf<VehicleRecord?>(null) }
    var showResetDbDialog by remember { mutableStateOf(false) }
    var showClearDbDialog by remember { mutableStateOf(false) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    if (showHelpDialog) {
        HelpGuideDialog(
            onDismissRequest = { showHelpDialog = false },
            cloudSyncStateDescription = searchState.syncStatus
        )
    }

    if (showSettingsDialog) {
        SettingsAppearanceDialog(
            onDismissRequest = { showSettingsDialog = false }
        )
    }

    // Search scope for Admin is full (all fields)
    LaunchedEffect(Unit) {
        searchViewModel.setSearchScope(false)
    }

    LaunchedEffect(adminState.actionMessage, adminState.errorMessage) {
        adminState.actionMessage?.let {
            snackbarHostState.showSnackbar(it)
            adminViewModel.clearMessages()
        }
        adminState.errorMessage?.let {
            snackbarHostState.showSnackbar("Error: $it")
            adminViewModel.clearMessages()
        }
    }

    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp
    val isNarrow = screenWidth < 360

    var topBarHeightPx by remember { mutableFloatStateOf(0f) }
    var topBarOffsetPx by remember { mutableFloatStateOf(0f) }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta < 0f && topBarOffsetPx > -topBarHeightPx && topBarHeightPx > 0f) {
                    val newOffset = (topBarOffsetPx + delta).coerceIn(-topBarHeightPx, 0f)
                    val consumed = newOffset - topBarOffsetPx
                    topBarOffsetPx = newOffset
                    return Offset(0f, consumed)
                }
                if (delta > 0f && topBarOffsetPx < 0f && topBarHeightPx > 0f) {
                    val newOffset = (topBarOffsetPx + delta).coerceIn(-topBarHeightPx, 0f)
                    val consumed = newOffset - topBarOffsetPx
                    topBarOffsetPx = newOffset
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(adminState.selectedTab) {
        topBarOffsetPx = 0f
    }

    if (showThemeCustomization) {
        ThemeCustomizationScreen(
            user = user,
            onBack = { showThemeCustomization = false }
        )
        return
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            AppHamburgerDrawerContent(
                user = user,
                activeRoute = if (showThemeCustomization) {
                    "theme_customization"
                } else when (adminState.selectedTab) {
                    0 -> "vehicles"
                    2 -> "bus_routes"
                    3 -> "help_desk"
                    5 -> "ai_assistant"
                    6 -> "team_members"
                    else -> "vehicles"
                },
                onSelectItem = { itemId ->
                    coroutineScope.launch { drawerState.close() }
                    when (itemId) {
                        "vehicles" -> adminViewModel.setSelectedTab(0)
                        "bus_routes" -> adminViewModel.setSelectedTab(2)
                        "help_desk" -> adminViewModel.setSelectedTab(3)
                        "ai_assistant" -> adminViewModel.setSelectedTab(5)
                        "team_members" -> adminViewModel.setSelectedTab(6)
                        "theme_customization" -> showThemeCustomization = true
                        "help" -> showHelpDialog = true
                        "settings" -> showSettingsDialog = true
                    }
                },
                onCloseDrawer = {
                    coroutineScope.launch { drawerState.close() }
                }
            )
        }
    ) {
    Scaffold(
        modifier = Modifier.nestedScroll(nestedScrollConnection),
        contentWindowInsets = WindowInsets.navigationBars,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        val syncDotColor = when (searchState.syncIndicatorState) {
            SyncIndicatorState.LIVE -> SuccessGreen
            SyncIndicatorState.SYNCING -> MaterialTheme.colorScheme.primary
            SyncIndicatorState.OFFLINE -> Color(0xFFF59E0B)
            SyncIndicatorState.ERROR -> MaterialTheme.colorScheme.error
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Opaque fixed status-bar safe area: prevents header/scroll content overlapping status bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .windowInsetsTopHeight(WindowInsets.statusBars)
            )

            // Collapsible Top Header (App Top Bar + Admin Function Tabs) that scrolls cleanly below status bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .onGloballyPositioned { coordinates ->
                        if (coordinates.size.height > 0 && topBarOffsetPx == 0f) {
                            topBarHeightPx = coordinates.size.height.toFloat()
                        }
                    }
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        if (topBarHeightPx == 0f && placeable.height > 0) {
                            topBarHeightPx = placeable.height.toFloat()
                        }
                        val currentHeight = (placeable.height + topBarOffsetPx.roundToInt()).coerceAtLeast(0)
                        layout(placeable.width, currentHeight) {
                            placeable.place(0, topBarOffsetPx.roundToInt())
                        }
                    }
            ) {
                AppTopBar(
                    user = user,
                    syncStatus = searchState.syncStatus,
                    syncIndicatorColor = syncDotColor,
                    onMenuClick = { coroutineScope.launch { drawerState.open() } },
                    onSyncClick = { searchViewModel.triggerManualSync() },
                    onHelpClick = { showHelpDialog = true },
                    onLogoutClick = onLogoutClick
                )

                // Admin Function Tabs
                val tabs = listOf(
                    Pair("Search & Edit", Icons.Default.Search),
                    Pair("Upload Data", Icons.Default.CloudUpload),
                    Pair("Bus Route", Icons.Default.DirectionsBus),
                    Pair("Help Desk", Icons.Default.ContactPhone),
                    Pair("User Access", Icons.Default.ManageAccounts),
                    Pair("AI Assistant", Icons.Default.SmartToy),
                    Pair("Team Members", Icons.Default.Group),
                    Pair("Database", Icons.Default.Storage)
                )

                ScrollableTabRow(
                    selectedTabIndex = adminState.selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    edgePadding = if (isNarrow) 4.dp else 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    tabs.forEachIndexed { index, (title, icon) ->
                        Tab(
                            selected = adminState.selectedTab == index,
                            onClick = { adminViewModel.setSelectedTab(index) },
                            icon = { Icon(icon, contentDescription = title, modifier = Modifier.size(if (isNarrow) 16.dp else 18.dp)) },
                            text = {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (isNarrow) 10.sp else 11.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("admin_tab_$index")
                        )
                    }
                }
            }

            // Tab Content
            when (adminState.selectedTab) {
                0 -> {
                    // TAB 0: SEARCH & INSPECT / QUICK ACTIONS
                    AdminSearchTab(
                        searchState = searchState,
                        searchResults = searchResults,
                        onQueryChanged = { searchViewModel.onQueryChanged(it) },
                        onClearQuery = { searchViewModel.clearQuery() },
                        onAddNewClick = {
                            recordToEdit = null
                            showAddEditDialog = true
                        },
                        onEditRecord = {
                            recordToEdit = it
                            showAddEditDialog = true
                        },
                        onDeleteRecord = {
                            recordToDelete = it
                        }
                    )
                }
                1 -> {
                    // TAB 1: PDF DATA MANAGEMENT & MASTER DATASET REPLACEMENT
                    AdminUploadTab(
                        adminViewModel = adminViewModel,
                        adminState = adminState,
                        backups = backups,
                        importHistory = importHistory
                    )
                }
                2 -> {
                    // TAB 2: BUS ROUTE & STOPPAGE TIMING FEATURE
                    val app = LocalContext.current.applicationContext as android.app.Application
                    val busViewModel: BusRouteViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                        factory = BusRouteViewModelFactory(DNHAApp.getCloudSyncManager(app))
                    )
                    BusRouteScreen(
                        isAdmin = true,
                        onBack = { adminViewModel.setSelectedTab(0) },
                        viewModel = busViewModel
                    )
                }
                3 -> {
                    // TAB 3: TRANSPORT HELP DESK SUPERVISOR & OFFICE HELPLINE CONTACTS
                    TransportHelpDeskScreen(
                        isAdmin = true,
                        onBack = { adminViewModel.setSelectedTab(0) }
                    )
                }
                4 -> {
                    // TAB 4: PER-UID FIREBASE USER ACCESS & PERMISSIONS
                    com.example.ui.components.AdminUserPermissionsSection(
                        profiles = allUserPermissions,
                        isProcessing = adminState.isProcessing,
                        savingUid = adminState.savingPermissionUid,
                        onSavePermissions = { updatedProfile ->
                            adminViewModel.saveUserPermissions(updatedProfile)
                        }
                    )
                }
                5 -> {
                    // TAB 5: AI ASSISTANT (ADMIN PREVIEW & TESTING)
                    if (user != null) {
                        val app = LocalContext.current.applicationContext as android.app.Application
                        val db = remember { AppDatabase.getInstance(app) }
                        val aiViewModel: AiAssistantViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                            factory = AiAssistantViewModelFactory(app, db)
                        )
                        AiAssistantScreen(
                            user = user,
                            aiViewModel = aiViewModel
                        )
                    }
                }
                6 -> {
                    // TAB 6: ALL TEAM MEMBERS (ADMIN MANAGEMENT: ADD, EDIT, DELETE)
                    val app = LocalContext.current.applicationContext as android.app.Application
                    val db = remember { AppDatabase.getInstance(app) }
                    val teamRepo = remember {
                        TeamMemberRepository(
                            db.teamMemberDao(),
                            app,
                            DNHAApp.getCloudSyncManager(app)
                        )
                    }
                    val teamViewModel: TeamMemberViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                        factory = TeamMemberViewModelFactory(teamRepo)
                    )
                    AllTeamMembersScreen(
                        viewModel = teamViewModel,
                        isAdmin = true,
                        onBack = { adminViewModel.setSelectedTab(0) }
                    )
                }
                7 -> {
                    // TAB 7: DATABASE CONTROLS, BACKUPS & IMPORT HISTORY
                    AdminDatabaseTab(
                        totalRecords = searchState.totalRecordsCount,
                        syncStatus = searchState.syncStatus,
                        isProcessing = adminState.isProcessing,
                        backups = backups,
                        importHistory = importHistory,
                        onSyncCloudClick = { adminViewModel.syncAllRecordsToCloud() },
                        onHelpClick = { showHelpDialog = true },
                        onResetDbClick = { showResetDbDialog = true },
                        onCreateBackupClick = { adminViewModel.createManualBackup() },
                        onRestoreBackupClick = { adminViewModel.restoreFromBackup(it) }
                    )
                }
            }
        }
    }

    // Add / Edit Record Dialog
    if (showAddEditDialog) {
        EditRecordDialog(
            initialRecord = recordToEdit,
            isSaving = adminState.isProcessing,
            onDismiss = { if (!adminState.isProcessing) showAddEditDialog = false },
            onSave = { updatedRecord ->
                if (adminState.isProcessing) return@EditRecordDialog
                if (recordToEdit != null) {
                    adminViewModel.updateRecord(updatedRecord) {
                        showAddEditDialog = false
                    }
                } else {
                    adminViewModel.addSingleRecord(
                        updatedRecord.pageNumber,
                        updatedRecord.rawVehicleNumber,
                        updatedRecord.teamMemberNumber,
                        updatedRecord.teamMemberName,
                        updatedRecord.mobileNumber,
                        updatedRecord.department
                    ) {
                        showAddEditDialog = false
                    }
                }
            }
        )
    }

    // Delete Confirmation Dialog
    if (recordToDelete != null) {
        ConfirmDeleteDialog(
            title = "Delete Vehicle Record",
            message = "Are you sure you want to delete vehicle '${recordToDelete?.rawVehicleNumber}' on Page ${recordToDelete?.pageNumber} (${recordToDelete?.teamMemberName})?",
            onDismiss = { recordToDelete = null },
            onConfirm = {
                recordToDelete?.let { adminViewModel.deleteRecord(it) }
                recordToDelete = null
            }
        )
    }

    // Reset Database Dialog
    if (showResetDbDialog) {
        ConfirmDeleteDialog(
            title = "Restore Official TMS VEH VIKAS 1.pdf Dataset",
            message = "This creates a verified backup of current records first, then safely restores all 459 verified records (Pages 1–155, all 6 blocks) from TMS VEH VIKAS 1.pdf. Proceed?",
            onDismiss = { showResetDbDialog = false },
            onConfirm = {
                adminViewModel.resetToDefaultDataset()
                showResetDbDialog = false
            }
        )
    }

    // Clear All Records Dialog
    if (showClearDbDialog) {
        ConfirmDeleteDialog(
            title = "Clear Entire Database",
            message = "Warning: This will delete ALL vehicle records. Proceed with caution.",
            onDismiss = { showClearDbDialog = false },
            onConfirm = {
                adminViewModel.resetToDefaultDataset()
                showClearDbDialog = false
            }
        )
    }
    }
}

// -------------------------------------------------------------------------------------------------
// TAB 0: SEARCH & INSPECT
// -------------------------------------------------------------------------------------------------
@Composable
private fun AdminSearchTab(
    searchState: com.example.ui.viewmodel.SearchUiState,
    searchResults: List<VehicleRecord>,
    onQueryChanged: (String) -> Unit,
    onClearQuery: () -> Unit,
    onAddNewClick: () -> Unit,
    onEditRecord: (VehicleRecord) -> Unit,
    onDeleteRecord: (VehicleRecord) -> Unit
) {
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp
    val isNarrow = screenWidth < 360
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    LaunchedEffect(searchResults.size, searchState.query) {
        if (searchResults.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (isNarrow) 10.dp else 14.dp,
                        vertical = if (isNarrow) 6.dp else 8.dp
                    )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Admin Search & Inspect",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isNarrow) 14.sp else 15.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            text = "Search by Vehicle No, Name, Member No, or Dept",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = if (isNarrow) 10.sp else 11.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Button(
                        onClick = onAddNewClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = if (isNarrow) 8.dp else 12.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(if (isNarrow) 34.dp else 38.dp)
                            .testTag("admin_add_new_record_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = searchState.query,
                    onValueChange = onQueryChanged,
                    placeholder = {
                        Text(
                            "Search vehicle or member...",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = if (isNarrow) 12.sp else 13.sp
                            )
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(if (isNarrow) 18.dp else 20.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchState.query.isNotEmpty()) {
                            IconButton(
                                onClick = onClearQuery,
                                modifier = Modifier.size(if (isNarrow) 32.dp else 36.dp)
                            ) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = "Clear",
                                    modifier = Modifier.size(if (isNarrow) 16.dp else 18.dp)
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
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_search_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    )
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Showing ${searchResults.size} of ${searchState.totalRecordsCount} records",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isNarrow) 10.sp else 11.sp
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (searchResults.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                if (searchState.query.isNotBlank()) {
                    com.example.ui.components.VehicleNotFoundCard(
                        query = searchState.query
                    )
                } else {
                    Text(
                        text = "No vehicle records found",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = if (isNarrow) 12.sp else 13.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("admin_records_list"),
                contentPadding = PaddingValues(top = 2.dp, bottom = 40.dp)
            ) {
                items(searchResults, key = { it.id }) { record ->
                    VehicleCard(
                        record = record,
                        showAllDetails = true,
                        isAdmin = true,
                        onEditClick = { onEditRecord(record) },
                        onDeleteClick = { onDeleteRecord(record) }
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// TAB 1: DATA UPLOAD & FILE IMPORT SELECTOR
// -------------------------------------------------------------------------------------------------
@Composable
private fun AdminUploadTab(
    adminViewModel: AdminViewModel,
    adminState: com.example.ui.viewmodel.AdminUiState,
    backups: List<VehicleDatasetBackup>,
    importHistory: List<DatasetImportHistory>
) {
    val context = LocalContext.current
    var rawInputText by remember { mutableStateOf("") }
    var updateDuplicates by remember { mutableStateOf(false) }
    var showManualInput by remember { mutableStateOf(false) }

    // File picker launcher supporting PDF, Excel (.xlsx/.xls), CSV, TSV, TXT
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { selectedUri ->
            try {
                // Extract file name
                var displayName = "uploaded_register_file"
                context.contentResolver.query(selectedUri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1 && cursor.moveToFirst()) {
                        displayName = cursor.getString(nameIndex)
                    }
                }

                // Read binary bytes with a 25 MB safety limit to prevent memory exhaustion
                val maxUploadBytes = 25 * 1024 * 1024
                val readResult = context.contentResolver.openInputStream(selectedUri)?.use { input ->
                    val buffer = ByteArray(8192)
                    val out = java.io.ByteArrayOutputStream()
                    var totalRead = 0
                    var exceeded = false
                    while (true) {
                        val n = input.read(buffer)
                        if (n <= 0) break
                        totalRead += n
                        if (totalRead > maxUploadBytes) {
                            exceeded = true
                            break
                        }
                        out.write(buffer, 0, n)
                    }
                    if (exceeded) null else out.toByteArray()
                }
                if (readResult == null) {
                    adminViewModel.reportFileError("Selected file exceeds the 25 MB limit or could not be opened.")
                } else if (readResult.isNotEmpty()) {
                    adminViewModel.processUploadedFile(displayName, readResult)
                }
            } catch (e: Exception) {
                adminViewModel.reportFileError("Unable to read selected file safely.")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Main File Upload Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Bulk Vehicle Register Import",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Upload or select a register file (.xlsx, .pdf, .csv, .tsv, .txt). The smart parser automatically analyzes every row, classifies data into its correct column (Vehicle No, Mobile, Name, Emp ID, Dept), and fixes mixed formats seamlessly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
                )

                // Drag & Drop / File Select Zone
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.5.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (adminState.isParsing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(28.dp),
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 3.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.CloudUpload,
                                        contentDescription = "Upload",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = if (adminState.isParsing)
                                "Parsing Document..."
                            else if (adminState.uploadedFileName != null)
                                "Selected: ${adminState.uploadedFileName}"
                            else
                                "Choose Vehicle Register Document",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = if (adminState.isParsing)
                                (adminState.parsingStatus ?: "Extracting tables and records...")
                            else if (adminState.fileTypeDetected != null)
                                "Format detected: ${adminState.fileTypeDetected} • ${adminState.parsedPreviewRows.size} records extracted"
                            else
                                "Supports Excel (.xlsx), PDF (.pdf), CSV, TSV, and text files",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (adminState.isParsing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    filePickerLauncher.launch("*/*")
                                },
                                enabled = !adminState.isParsing && !adminState.isProcessing,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.testTag("choose_file_button")
                            ) {
                                Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (adminState.uploadedFileName != null) "Upload New PDF" else "Upload New PDF")
                            }

                            if (adminState.uploadedFileName != null) {
                                OutlinedButton(
                                    onClick = { adminViewModel.clearUploadedFile() },
                                    enabled = !adminState.isParsing && !adminState.isProcessing,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("clear_uploaded_file_button")
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Clear")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = {
                                try {
                                    val bytes = context.assets.open("TMS_VEH_VIKAS_1.pdf").use { it.readBytes() }
                                    adminViewModel.processUploadedFile(TmsVehVikas1MasterData.SOURCE_FILE_NAME, bytes)
                                } catch (_: Exception) {
                                    // Fallback handled cleanly
                                }
                            },
                            enabled = !adminState.isParsing && !adminState.isProcessing,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("load_official_pdf_button")
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Preview & Validate Official TMS VEH VIKAS 1.pdf", fontSize = 12.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Duplicate handling checkbox
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = updateDuplicates,
                        onCheckedChange = { updateDuplicates = it },
                        modifier = Modifier.testTag("checkbox_update_duplicates")
                    )
                    Text(
                        text = "Update existing duplicate records instead of skipping",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // If file is selected and has preview rows
                if (adminState.parsedRecordsToImport.isNotEmpty() || adminState.parsedPreviewRows.isNotEmpty()) {
                    val count = if (adminState.parsedRecordsToImport.isNotEmpty())
                        adminState.parsedRecordsToImport.size
                    else
                        adminState.parsedPreviewRows.size

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (adminState.parsedRecordsToImport.isNotEmpty()) {
                                adminViewModel.importParsedRecords(updateDuplicates)
                            } else if (adminState.uploadedFileContent != null) {
                                adminViewModel.importRawData(adminState.uploadedFileContent, updateDuplicates)
                            }
                        },
                        enabled = !adminState.isProcessing && !adminState.isParsing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("execute_file_import_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                    ) {
                        if (adminState.isProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("IMPORTING RECORDS...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("IMPORT $count PARSED RECORDS", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Toggle manual text paste
                TextButton(
                    onClick = { showManualInput = !showManualInput },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(if (showManualInput) "Hide Manual Text Paste" else "Or Paste Text / CSV Manually")
                }

                if (showManualInput) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = rawInputText,
                        onValueChange = { rawInputText = it },
                        placeholder = {
                            Text("Example:\n1, 5866, 345, Sunil Singh Panwar, 9810446529, BPD\n1, 2350/7076, 2751, Vivek Mishra, 9999099333, BPD\n73, 6673 BIKE, 3609, Kunal Sharma, 8118850783, PRD ECU")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .testTag("bulk_upload_text_field"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                adminViewModel.setUploadedFile("Pasted_Data.txt", rawInputText)
                            },
                            enabled = !adminState.isProcessing && rawInputText.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("preview_manual_text_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Smart Preview")
                        }

                        Button(
                            onClick = {
                                adminViewModel.importRawData(rawInputText, updateDuplicates)
                            },
                            enabled = !adminState.isProcessing && rawInputText.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("execute_manual_import_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Import Directly")
                        }
                    }
                }
            }
        }

        // Live Preview Table (Before Import)
        if (adminState.parsedPreviewRows.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Smart Column Preview",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            adminState.fileTypeDetected?.let { fType ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = fType,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "${adminState.parsedPreviewRows.size} Rows",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Scrollable Table View
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                    ) {
                        Column {
                            // Table Header
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("#", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(36.dp))
                                Text("Page", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(46.dp))
                                Text("Cat/Blk", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(68.dp))
                                Text("Vehicle No", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(110.dp))
                                Text("Emp No", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(80.dp))
                                Text("Member Name", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(140.dp))
                                Text("Contact No", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(110.dp))
                                Text("Department", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(100.dp))
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                            // Table Rows (showing up to 50 rows for smooth rendering)
                            adminState.parsedPreviewRows.take(50).forEachIndexed { idx, row ->
                                Row(
                                    modifier = Modifier
                                        .background(
                                            when {
                                                row.needsReview -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                                                idx % 2 == 0 -> MaterialTheme.colorScheme.surface
                                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                            }
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${row.lineIndex}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(36.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${row.pageNumber}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(46.dp))
                                    Text(
                                        text = if (row.vehicleCategory.isNotBlank()) "${row.vehicleCategory} B${row.sourceBlock}" else "-",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.width(68.dp),
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(row.rawVehicleNumber, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace), modifier = Modifier.width(110.dp), color = MaterialTheme.colorScheme.primary)
                                    Text(row.teamMemberNumber.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(80.dp))
                                    Text(row.teamMemberName.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(140.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(row.mobileNumber.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(110.dp))
                                    Text(row.department.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(100.dp))
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                            }
                        }
                    }

                    if (adminState.parsedPreviewRows.size > 50) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "+ ${adminState.parsedPreviewRows.size - 50} more rows staged and validated",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Old-vs-New PDF Employee & Vehicle Reconciliation Report
        adminState.reconciliationReport?.let { recReport ->
            com.example.ui.components.ReconciliationReportCard(report = recReport)
        }

        // Pre-Import Validation & Safe Replacement Card
        adminState.validationReport?.let { report ->
            ImportValidationReportCard(
                report = report,
                isProcessing = adminState.isProcessing,
                onValidateClick = { adminViewModel.revalidateStagedRecords() },
                onBackupClick = { adminViewModel.createManualBackup() },
                onReplaceConfirmClick = { adminViewModel.replaceExistingDatasetWithStaged() }
            )
        }

        // Final Verified Replacement Completion Report
        adminState.lastReplacementReport?.let { completion ->
            ReplacementCompletionReportCard(report = completion)
        }

        // Append Summary Card
        if (adminState.lastImportSummary != null) {
            val summary = adminState.lastImportSummary
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Append Import Summary",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = SuccessGreen
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("• Total Lines Processed: ${summary.totalProcessed}", style = MaterialTheme.typography.bodySmall)
                    Text("• Successfully Added: ${summary.addedCount}", style = MaterialTheme.typography.bodySmall)
                    Text("• Updated Existing: ${summary.updatedCount}", style = MaterialTheme.typography.bodySmall)
                    Text("• Duplicates / Skipped: ${summary.skippedDuplicates}", style = MaterialTheme.typography.bodySmall)

                    if (summary.warnings.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Warnings:", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.error)
                        summary.warnings.take(5).forEach {
                            Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // Backups, Restore & Import History directly in PDF Data Management
        BackupsAndHistorySection(
            backups = backups,
            history = importHistory,
            isProcessing = adminState.isProcessing,
            onCreateBackupClick = { adminViewModel.createManualBackup() },
            onRestoreBackupClick = { adminViewModel.restoreFromBackup(it) }
        )
    }
}

// -------------------------------------------------------------------------------------------------
// TAB 2: GRANULAR COLUMN-BY-COLUMN PERMISSION MANAGEMENT
// -------------------------------------------------------------------------------------------------
@Composable
private fun AdminPermissionsTab(
    users: List<UserAccount>,
    isProcessing: Boolean,
    onSetColumnPermission: (UserAccount, String, Boolean) -> Unit,
    onSetAllPermissions: (String, Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Granular Column Permissions",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Configure field-level visibility permissions for each user role independently. When a toggle is OFF, that specific field is hidden or masked for that user.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(4.dp))

        if (users.isEmpty()) {
            Text(text = "No normal users registered yet.", style = MaterialTheme.typography.bodyMedium)
        } else {
            users.forEach { userAccount ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        // User Header
                        val isNarrowCard = LocalConfiguration.current.screenWidthDp < 360
                        if (isNarrowCard) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "User: ${userAccount.userId}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Role: ${userAccount.role} • ${userAccount.displayName.ifBlank { "Regular User" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = { onSetAllPermissions(userAccount.userId, true) },
                                        enabled = !isProcessing,
                                        modifier = Modifier.testTag("grant_all_${userAccount.userId}")
                                    ) {
                                        Text("Grant All", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = SuccessGreen)
                                    }
                                    TextButton(
                                        onClick = { onSetAllPermissions(userAccount.userId, false) },
                                        enabled = !isProcessing,
                                        modifier = Modifier.testTag("restrict_all_${userAccount.userId}")
                                    ) {
                                        Text("Restrict All", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "User: ${userAccount.userId}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Role: ${userAccount.role} • ${userAccount.displayName.ifBlank { "Regular User" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Quick Action Buttons (Grant All / Restrict All)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(
                                        onClick = { onSetAllPermissions(userAccount.userId, true) },
                                        enabled = !isProcessing,
                                        modifier = Modifier.testTag("grant_all_${userAccount.userId}")
                                    ) {
                                        Text("Grant All", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = SuccessGreen)
                                    }
                                    TextButton(
                                        onClick = { onSetAllPermissions(userAccount.userId, false) },
                                        enabled = !isProcessing,
                                        modifier = Modifier.testTag("restrict_all_${userAccount.userId}")
                                    ) {
                                        Text("Restrict All", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "FIELD-LEVEL ACCESS SWITCHES",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // 1. Member Name Toggle
                        PermissionRow(
                            title = "Member Name (showName)",
                            description = "Allows viewing the team member's full name",
                            isChecked = userAccount.showName,
                            icon = Icons.Default.Badge,
                            isEnabled = !isProcessing,
                            testTag = "perm_switch_name_${userAccount.userId}",
                            onCheckedChange = { onSetColumnPermission(userAccount, "showName", it) }
                        )

                        // 2. Member / Employee Number Toggle
                        PermissionRow(
                            title = "Member / Employee No (showMemberNo)",
                            description = "Allows viewing employee / badge number",
                            isChecked = userAccount.showMemberNo,
                            icon = Icons.Default.Numbers,
                            isEnabled = !isProcessing,
                            testTag = "perm_switch_member_no_${userAccount.userId}",
                            onCheckedChange = { onSetColumnPermission(userAccount, "showMemberNo", it) }
                        )

                        // 3. Mobile Number Toggle
                        PermissionRow(
                            title = "Mobile Number (showMobile)",
                            description = "Allows viewing contact number and click-to-call action",
                            isChecked = userAccount.showMobile,
                            icon = Icons.Default.Call,
                            isEnabled = !isProcessing,
                            testTag = "perm_switch_mobile_${userAccount.userId}",
                            onCheckedChange = { onSetColumnPermission(userAccount, "showMobile", it) }
                        )

                        // 4. Department Toggle
                        PermissionRow(
                            title = "Department (showDepartment)",
                            description = "Allows viewing team department / section",
                            isChecked = userAccount.showDepartment,
                            icon = Icons.Default.Business,
                            isEnabled = !isProcessing,
                            testTag = "perm_switch_dept_${userAccount.userId}",
                            onCheckedChange = { onSetColumnPermission(userAccount, "showDepartment", it) }
                        )

                        // 5. Bus Route Access (showBusRoute)
                        PermissionRow(
                            title = "Bus Route Access (showBusRoute)",
                            description = "Allows member to access employee bus routes & stoppage schedules",
                            isChecked = userAccount.showBusRoute,
                            icon = Icons.Default.DirectionsBus,
                            isEnabled = !isProcessing,
                            testTag = "perm_switch_bus_${userAccount.userId}",
                            onCheckedChange = { onSetColumnPermission(userAccount, "showBusRoute", it) }
                        )

                        // 6. Transport Help Desk Access (showTransportHelpDesk)
                        PermissionRow(
                            title = "Transport Help Desk",
                            description = "Allows access to transport supervisor and office helpline contacts",
                            isChecked = userAccount.showTransportHelpDesk,
                            icon = Icons.Default.ContactPhone,
                            isEnabled = !isProcessing,
                            testTag = "perm_switch_helpdesk_${userAccount.userId}",
                            onCheckedChange = { onSetColumnPermission(userAccount, "showTransportHelpDesk", it) }
                        )

                        // 7. 🤖 AI Assistant Access (showAiAssistant)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (userAccount.showAiAssistant) 
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) 
                            else 
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (userAccount.showAiAssistant) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SmartToy,
                                            contentDescription = null,
                                            tint = if (userAccount.showAiAssistant) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = "🤖 AI Assistant Access",
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = if (userAccount.showAiAssistant) SuccessGreen.copy(alpha = 0.18f) else MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                                                ) {
                                                    Text(
                                                        text = if (userAccount.showAiAssistant) "ON" else "OFF",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = if (userAccount.showAiAssistant) SuccessGreen else MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "AI Assistant for Normal Users",
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "Read-only voice & smart search with Natural Indian Female Voice",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Switch(
                                        checked = userAccount.showAiAssistant,
                                        onCheckedChange = { onSetColumnPermission(userAccount, "showAiAssistant", it) },
                                        enabled = !isProcessing,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = SuccessGreen
                                        ),
                                        modifier = Modifier.testTag("perm_switch_ai_${userAccount.userId}")
                                    )
                                }
                            }
                        }

                        // 8. Hamburger Menu Permission (showHamburgerMenu)
                        PermissionRow(
                            title = "Hamburger Menu (showHamburgerMenu)",
                            description = "Allows normal user to view and open the hamburger navigation drawer (≡)",
                            isChecked = userAccount.showHamburgerMenu,
                            icon = Icons.Default.Menu,
                            isEnabled = !isProcessing,
                            testTag = "perm_switch_hamburger_${userAccount.userId}",
                            onCheckedChange = { onSetColumnPermission(userAccount, "showHamburgerMenu", it) }
                        )

                        // 9. All Team Members Permission (showAllTeamMembers)
                        PermissionRow(
                            title = "All Team Members (showAllTeamMembers)",
                            description = "Allows normal user to view, search and browse the full Team Member directory",
                            isChecked = userAccount.showAllTeamMembers,
                            icon = Icons.Default.Group,
                            isEnabled = !isProcessing,
                            testTag = "perm_switch_members_${userAccount.userId}",
                            onCheckedChange = { onSetColumnPermission(userAccount, "showAllTeamMembers", it) }
                        )

                        // 10. Help Menu Permission (showHelpMenu)
                        PermissionRow(
                            title = "Help Menu (showHelpMenu)",
                            description = "Allows normal user to view Help & Support dialog with admin contact",
                            isChecked = userAccount.showHelpMenu,
                            icon = Icons.Default.Help,
                            isEnabled = !isProcessing,
                            testTag = "perm_switch_help_${userAccount.userId}",
                            onCheckedChange = { onSetColumnPermission(userAccount, "showHelpMenu", it) }
                        )

                        // 11. Vehicle No & Page No (Always Enabled - Base Access)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DirectionsCar,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Vehicle No & Page No",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Base search capability for vehicle register lookup",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SuccessGreen.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "ALWAYS ACTIVE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = SuccessGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    isChecked: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isEnabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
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
                tint = if (isChecked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Switch(
            checked = isChecked,
            onCheckedChange = onCheckedChange,
            enabled = isEnabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

// -------------------------------------------------------------------------------------------------
// TAB 3: DATABASE OPERATIONS
// -------------------------------------------------------------------------------------------------
@Composable
private fun AdminDatabaseTab(
    totalRecords: Int,
    syncStatus: String,
    isProcessing: Boolean,
    backups: List<VehicleDatasetBackup>,
    importHistory: List<DatasetImportHistory>,
    onSyncCloudClick: () -> Unit,
    onHelpClick: () -> Unit,
    onResetDbClick: () -> Unit,
    onCreateBackupClick: () -> Unit,
    onRestoreBackupClick: (Long) -> Unit
) {
    val latestImport = importHistory.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Real-Time Cloud Firestore Sync Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.CloudSync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Centralized Cloud Database Sync",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = syncStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Push local records to Firebase Cloud Firestore so that updates instantly synchronize in real time to all connected user devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onSyncCloudClick,
                        enabled = !isProcessing,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("push_cloud_sync_button")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Push to Cloud", fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = onHelpClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("setup_guide_button")
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Setup Guide", fontSize = 13.sp)
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Active Master Dataset Status",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Active Source PDF:", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = latestImport?.sourceFileName ?: TmsVehVikas1MasterData.SOURCE_FILE_NAME,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Total Active Records:", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "$totalRecords",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Coverage:", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = latestImport?.pageCoverage ?: "Pages 1–155 (6 Blocks)",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Official Master Dataset Maintenance",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onResetDbClick,
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("reset_official_dataset_button")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Restore Official TMS VEH VIKAS 1.pdf (459)")
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Creates a verified backup first, then restores all 459 verified records (Pages 1–155, all 6 blocks) from TMS VEH VIKAS 1.pdf.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        BackupsAndHistorySection(
            backups = backups,
            history = importHistory,
            isProcessing = isProcessing,
            onCreateBackupClick = onCreateBackupClick,
            onRestoreBackupClick = onRestoreBackupClick
        )
    }
}
