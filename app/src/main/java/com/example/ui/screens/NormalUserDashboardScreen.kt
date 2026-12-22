package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import com.example.ui.viewmodel.VehicleSearchMode
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.DNHAApp
import com.example.data.local.AppDatabase
import com.example.ui.viewmodel.AiAssistantViewModel
import com.example.ui.viewmodel.AiAssistantViewModelFactory
import androidx.compose.ui.unit.sp
import com.example.data.model.UserAccount
import com.example.ui.components.AppTopBar
import com.example.ui.components.VehicleCard
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.BusRouteViewModel
import com.example.ui.viewmodel.BusRouteViewModelFactory
import com.example.ui.viewmodel.SyncIndicatorState
import com.example.ui.viewmodel.VehicleSearchViewModel

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.ui.components.HelpGuideDialog
import com.example.ui.components.AppHamburgerDrawerContent
import com.example.ui.dialogs.SettingsAppearanceDialog
import com.example.ui.screens.AllTeamMembersScreen
import com.example.ui.viewmodel.TeamMemberViewModel
import com.example.ui.viewmodel.TeamMemberViewModelFactory
import com.example.data.repository.TeamMemberRepository
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

@Composable
fun NormalUserDashboardScreen(
    user: UserAccount?,
    searchViewModel: VehicleSearchViewModel,
    onLogoutClick: () -> Unit,
    initialTab: String = "vehicles",
    permissionsLoaded: Boolean = true
) {
    val searchState by searchViewModel.searchState.collectAsState()
    val searchResults by searchViewModel.searchResults.collectAsState()
    var showHelpDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showThemeCustomization by remember { mutableStateOf(false) }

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

    // Strict default-deny until the user's UID-scoped Firestore permission document has loaded.
    val showName = permissionsLoaded && user?.showName == true
    val showMemberNo = permissionsLoaded && user?.showMemberNo == true
    val showMobile = permissionsLoaded && user?.showMobile == true
    val showDepartment = permissionsLoaded && user?.showDepartment == true
    val showBusRoute = permissionsLoaded && user?.showBusRoute == true
    val showTransportHelpDesk = permissionsLoaded && user?.showTransportHelpDesk == true
    val showAiAssistant = permissionsLoaded && user?.showAiAssistant == true
    val showAllTeamMembers = permissionsLoaded && user?.showAllTeamMembers == true
    val canViewAllDetails = permissionsLoaded && user?.hasAllDetailsPermission == true
    val hasAnyDetailPermission = canViewAllDetails || showName || showMemberNo || showMobile || showDepartment

    data class UserTabItem(val id: String, val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)
    val availableTabs = remember(showBusRoute, showTransportHelpDesk, showAiAssistant, showAllTeamMembers) {
        buildList {
            add(UserTabItem("vehicles", "Vehicle Search", Icons.Default.DirectionsCar))
            if (showBusRoute) {
                add(UserTabItem("bus_routes", "Bus Routes", Icons.Default.DirectionsBus))
            }
            if (showTransportHelpDesk) {
                add(UserTabItem("help_desk", "Help Desk", Icons.Default.ContactPhone))
            }
            if (showAiAssistant) {
                add(UserTabItem("ai_assistant", "AI Assistant", Icons.Default.SmartToy))
            }
            if (showAllTeamMembers) {
                add(UserTabItem("team_members", "Team Members", Icons.Default.Person))
            }
        }
    }

    var selectedTabId by remember(initialTab) { mutableStateOf(initialTab) }

    LaunchedEffect(availableTabs) {
        if (availableTabs.none { it.id == selectedTabId }) {
            selectedTabId = "vehicles"
        }
    }

    LaunchedEffect(hasAnyDetailPermission) {
        searchViewModel.setSearchScope(!hasAnyDetailPermission)
    }

    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp
    val isNarrow = screenWidth < 360
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val searchInteractionSource = remember { MutableInteractionSource() }
    val listState = rememberLazyListState()

    // Tap-to-Reopen Keyboard: when user taps or presses the Vehicle Search bar, request focus and pop dynamic keypad back up
    LaunchedEffect(searchInteractionSource, searchState.searchMode) {
        searchInteractionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                searchFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    LaunchedEffect(searchResults.size, searchState.query) {
        if (searchResults.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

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

    LaunchedEffect(selectedTabId) {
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
                activeRoute = if (showThemeCustomization) "theme_customization" else selectedTabId,
                onSelectItem = { itemId ->
                    coroutineScope.launch { drawerState.close() }
                    when (itemId) {
                        "help" -> showHelpDialog = true
                        "settings" -> showSettingsDialog = true
                        "theme_customization" -> showThemeCustomization = true
                        else -> selectedTabId = itemId
                    }
                },
                onCloseDrawer = {
                    coroutineScope.launch { drawerState.close() }
                },
                permissionsLoaded = permissionsLoaded
            )
        }
    ) {
        Scaffold(
            modifier = Modifier.nestedScroll(nestedScrollConnection),
            contentWindowInsets = WindowInsets.navigationBars,
            floatingActionButton = {
                if (selectedTabId == "vehicles") {
                    FloatingActionButton(
                        onClick = { searchViewModel.triggerManualSync() },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("floating_sync_button")
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = "Sync Database")
                    }
                }
            }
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
                // Opaque fixed status-bar safe area: keeps clock, 4G/5G, signal & battery always readable
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                )

                // Collapsible Top Header (App Top Bar + Navigation Tabs) that scrolls cleanly below status bar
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

                // Navigation tabs if user has permission for Bus Route or Transport Help Desk
                if (availableTabs.size > 1) {
                    ScrollableTabRow(
                        selectedTabIndex = availableTabs.indexOfFirst { it.id == selectedTabId }.coerceAtLeast(0),
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                        edgePadding = if (isNarrow) 4.dp else 8.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        availableTabs.forEach { tab ->
                            Tab(
                                selected = selectedTabId == tab.id,
                                onClick = { selectedTabId = tab.id },
                                icon = { Icon(tab.icon, contentDescription = tab.title, modifier = Modifier.size(if (isNarrow) 16.dp else 18.dp)) },
                                text = {
                                    Text(
                                        tab.title,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (isNarrow) 10.sp else 11.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("user_tab_${tab.id}")
                            )
                        }
                    }
                }
            }

            when (selectedTabId) {
                "bus_routes" -> {
                    if (showBusRoute) {
                        val app = LocalContext.current.applicationContext as android.app.Application
                        val busViewModel: BusRouteViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                            factory = BusRouteViewModelFactory(DNHAApp.getCloudSyncManager(app))
                        )
                        BusRouteScreen(
                            isAdmin = false,
                            onBack = { selectedTabId = "vehicles" },
                            viewModel = busViewModel
                        )
                    } else {
                        AccessDeniedCard(
                            moduleName = "Bus Routes",
                            isLoading = !permissionsLoaded,
                            onReturnToVehicleSearch = { selectedTabId = "vehicles" }
                        )
                    }
                }
                "help_desk" -> {
                    if (showTransportHelpDesk) {
                        TransportHelpDeskScreen(
                            isAdmin = false,
                            onBack = { selectedTabId = "vehicles" }
                        )
                    } else {
                        AccessDeniedCard(
                            moduleName = "Help Desk",
                            isLoading = !permissionsLoaded,
                            onReturnToVehicleSearch = { selectedTabId = "vehicles" }
                        )
                    }
                }
                "ai_assistant" -> {
                    if (showAiAssistant && user != null) {
                        val app = LocalContext.current.applicationContext as android.app.Application
                        val db = remember { AppDatabase.getInstance(app) }
                        val aiViewModel: AiAssistantViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                            factory = AiAssistantViewModelFactory(app, db)
                        )
                        AiAssistantScreen(
                            user = user,
                            aiViewModel = aiViewModel
                        )
                    } else {
                        AccessDeniedCard(
                            moduleName = "AI Assistant",
                            isLoading = !permissionsLoaded,
                            onReturnToVehicleSearch = { selectedTabId = "vehicles" }
                        )
                    }
                }
                "team_members" -> {
                    if (showAllTeamMembers) {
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
                            isAdmin = false,
                            onBack = { selectedTabId = "vehicles" }
                        )
                    } else {
                        AccessDeniedCard(
                            moduleName = "All Team Members",
                            isLoading = !permissionsLoaded,
                            onReturnToVehicleSearch = { selectedTabId = "vehicles" }
                        )
                    }
                }
                else -> {
                    // Search Input Header Section - Compact, responsive, no wasted height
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
                                        text = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                            "Real-Time Vehicle Search"
                                        } else {
                                            "Person / Name Search"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (isNarrow) 14.sp else 15.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                            "Enter last 4 digits (e.g. 5866, 0854, 7076, 6673)"
                                        } else {
                                            "Search by driver / employee name (e.g. Sunil Singh Panwar)"
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = if (isNarrow) 10.sp else 11.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Active Mode Indicator Pill
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    } else {
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
                                    },
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                        } else {
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                                        }
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(
                                                    color = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.secondary
                                                    },
                                                    shape = CircleShape
                                                )
                                        )
                                        Text(
                                            text = if (searchState.searchMode == VehicleSearchMode.NUMBER) "# 123 Number" else "Aa Name",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = if (isNarrow) 9.sp else 10.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.secondary
                                            }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Vehicle Search Input Row with Toggle Switch next to the search bar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (isNarrow) 6.dp else 8.dp)
                            ) {
                                OutlinedTextField(
                                    value = searchState.query,
                                    onValueChange = { input ->
                                        if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                            // Restrict strictly to numbers (0-9) and limit to max 4 digits
                                            val sanitized = input.filter { it.isDigit() }.take(4)
                                            if (sanitized != searchState.query) {
                                                searchViewModel.onQueryChanged(sanitized)
                                            }
                                            // Auto-close Keyboard & remove focus (blur) on exactly 4 digits
                                            if (sanitized.length == 4) {
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                            }
                                        } else {
                                            // Name Search Mode: standard alphanumeric, live filter, keyboard remains open
                                            if (input != searchState.query) {
                                                searchViewModel.onQueryChanged(input)
                                            }
                                        }
                                    },
                                    placeholder = {
                                        Text(
                                            if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                                "Enter 4 digits (e.g. 5866)..."
                                            } else {
                                                "Enter person name (e.g. Sunil)..."
                                            },
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = if (isNarrow) 12.sp else 13.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                        )
                                    },
                                    leadingIcon = {
                                        IconButton(
                                            onClick = {
                                                searchFocusRequester.requestFocus()
                                                keyboardController?.show()
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                                    Icons.Default.Search
                                                } else {
                                                    Icons.Default.Person
                                                },
                                                contentDescription = "Search",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(if (isNarrow) 18.dp else 20.dp)
                                            )
                                        }
                                    },
                                    trailingIcon = {
                                        if (searchState.query.isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    searchViewModel.clearQuery()
                                                    searchFocusRequester.requestFocus()
                                                    keyboardController?.show()
                                                },
                                                modifier = Modifier.testTag("clear_search_query_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Clear,
                                                    contentDescription = "Clear Search",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(if (isNarrow) 16.dp else 18.dp)
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    keyboardOptions = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                        KeyboardOptions(
                                            keyboardType = KeyboardType.Number,
                                            imeAction = ImeAction.Done
                                        )
                                    } else {
                                        KeyboardOptions(
                                            keyboardType = KeyboardType.Text,
                                            imeAction = ImeAction.Search
                                        )
                                    },
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                        },
                                        onSearch = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                        }
                                    ),
                                    interactionSource = searchInteractionSource,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(searchFocusRequester)
                                        .onFocusChanged { focusState ->
                                            if (focusState.isFocused) {
                                                keyboardController?.show()
                                            }
                                        }
                                        .testTag("vehicle_search_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                    )
                                )

                                // Mode Switcher Button (Toggles between Number and Name Search)
                                Surface(
                                    onClick = {
                                        val newMode = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                            VehicleSearchMode.NAME
                                        } else {
                                            VehicleSearchMode.NUMBER
                                        }
                                        searchViewModel.setSearchMode(newMode)
                                        searchViewModel.clearQuery()
                                        searchFocusRequester.requestFocus()
                                        keyboardController?.show()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        } else {
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .height(if (isNarrow) 48.dp else 52.dp)
                                        .widthIn(min = if (isNarrow) 58.dp else 68.dp)
                                        .testTag("vehicle_search_mode_toggle")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(horizontal = if (isNarrow) 6.dp else 8.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                                    Icons.Default.Numbers
                                                } else {
                                                    Icons.Default.Person
                                                },
                                                contentDescription = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                                    "Switch to Name Search"
                                                } else {
                                                    "Switch to Number Search"
                                                },
                                                tint = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                },
                                                modifier = Modifier.size(if (isNarrow) 14.dp else 16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = if (searchState.searchMode == VehicleSearchMode.NUMBER) "123" else "Aa",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = if (isNarrow) 11.sp else 12.sp
                                                ),
                                                color = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                }
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (searchState.searchMode == VehicleSearchMode.NUMBER) "Number" else "Name",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = if (isNarrow) 9.sp else 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = if (searchState.searchMode == VehicleSearchMode.NUMBER) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            },
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Result count summary strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (isNarrow) 10.dp else 14.dp,
                                vertical = 2.dp
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (searchState.query.isBlank())
                                "Showing all ${searchState.totalRecordsCount} registered vehicles"
                            else
                                "Found ${searchResults.size} matching record${if (searchResults.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isNarrow) 10.sp else 11.sp
                            ),
                            color = if (searchResults.isEmpty() && searchState.query.isNotBlank())
                                MaterialTheme.colorScheme.error
                            else
                                MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        if (canViewAllDetails) {
                            Text(
                                text = "Full View",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isNarrow) 10.sp else 11.sp
                                ),
                                color = SuccessGreen
                            )
                        } else if (hasAnyDetailPermission) {
                            Text(
                                text = "Custom Columns",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isNarrow) 10.sp else 11.sp
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Results List / Empty State
                    if (searchResults.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            com.example.ui.components.VehicleNotFoundCard(
                                query = searchState.query
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("vehicle_results_list"),
                            contentPadding = PaddingValues(top = 2.dp, bottom = 72.dp)
                        ) {
                            items(searchResults, key = { it.id }) { record ->
                                VehicleCard(
                                    record = record,
                                    showName = showName,
                                    showMemberNo = showMemberNo,
                                    showMobile = showMobile,
                                    showDepartment = showDepartment,
                                    showAllDetails = canViewAllDetails,
                                    isAdmin = false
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

@Composable
private fun AccessDeniedCard(
    moduleName: String,
    isLoading: Boolean,
    onReturnToVehicleSearch: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .testTag("access_denied_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "Access Restricted",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Text(
                    text = if (isLoading) "Verifying Access..." else "Access Restricted",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isLoading) {
                        "Checking your Firebase permissions for $moduleName. Restricted modules stay blocked until verified."
                    } else {
                        "You do not have permission to access $moduleName. Ask an authorized Administrator to enable it for your account."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                androidx.compose.material3.Button(
                    onClick = onReturnToVehicleSearch,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("return_to_vehicle_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DirectionsCar,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Go to Vehicle Search")
                }
            }
        }
    }
}
