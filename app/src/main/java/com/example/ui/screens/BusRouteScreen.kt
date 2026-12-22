package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.DNHAApp
import com.example.data.model.BusRouteRecord
import com.example.data.model.BusRouteValidationReport
import com.example.data.model.BusShift
import com.example.data.model.BusStop
import com.example.data.model.BusStopSearchResult
import com.example.data.util.BusRouteTimeNormalizer
import com.example.ui.theme.LocalAppThemeExtras
import com.example.ui.viewmodel.BusRouteViewModel
import com.example.ui.viewmodel.BusRouteViewModelFactory

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BusRouteScreen(
    isAdmin: Boolean = false,
    onBack: () -> Unit,
    viewModel: BusRouteViewModel = viewModel(
        factory = BusRouteViewModelFactory(DNHAApp.getCloudSyncManager(LocalContext.current))
    )
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var routeDropdownExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.toastMessage, uiState.errorMessage) {
        uiState.toastMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
        uiState.errorMessage?.let { err ->
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            viewModel.clearToast()
        }
    }

    val listState = rememberLazyListState()
    val isScrolledPastHeader by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (isAdmin) {
                FloatingActionButton(
                    onClick = { if (!uiState.isSaving) viewModel.showAddRouteDialog(true) },
                    modifier = Modifier.testTag("bus_route_add_fab"),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add New Route"
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            // 1. Compact Page Header (Scrolls away with page scroll)
            item(key = "bus_route_header") {
                CompactBusRouteHeader(
                    isAdmin = isAdmin,
                    onBack = onBack,
                    onReset = { viewModel.resetToPdfRoster() },
                    onValidation = { viewModel.toggleValidationDialog(true) }
                )
            }

            // 2. Sticky Compact Control Bar (Shift + Transport + Route + Search)
            stickyHeader(key = "bus_route_sticky_controls") {
                CompactBusRouteStickyControls(
                    uiState = uiState,
                    viewModel = viewModel,
                    routeDropdownExpanded = routeDropdownExpanded,
                    onDropdownToggle = { routeDropdownExpanded = it },
                    onBack = onBack,
                    isScrolled = isScrolledPastHeader
                )
            }

            // 3. Autocomplete Suggestions (if active)
            if (uiState.stoppageSuggestions.isNotEmpty()) {
                item(key = "bus_route_suggestions") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(6.dp)) {
                            Text(
                                text = "Suggestions:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
                            )
                            uiState.stoppageSuggestions.take(5).forEach { suggestion ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.selectSuggestion(suggestion) }
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Stoppages in Scope Count Bar
            item(key = "bus_route_scope_count") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${uiState.searchResults.size} Stoppages in Scope",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isAdmin) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Admin Edit Mode Active",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // 5. Results List or Empty State
            if (uiState.searchResults.isEmpty()) {
                item(key = "bus_route_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.DirectionsBus,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.outline
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No Stoppages Found",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Try searching for a different stop name or select another shift/route filter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(
                    items = uiState.searchResults,
                    key = { "${it.route.id}_${it.stop.sequence}" }
                ) { result ->
                    Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                        BusStopCard(
                            result = result,
                            isAdmin = isAdmin,
                            onViewRoute = { viewModel.selectRouteDetail(result.route) },
                            onEditRoute = { viewModel.startEditingRoute(result.route) },
                            onManageStops = { viewModel.startManagingStops(result.route) },
                            onDeleteRoute = { viewModel.promptDeleteRoute(result.route) },
                            onCall = { phone ->
                                if (phone.isNotBlank()) {
                                    val clean = phone.replace("[^0-9+]".toRegex(), "")
                                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
                                    context.startActivity(intent)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // Detail Route Modal Dialog
    uiState.selectedRouteDetail?.let { route ->
        FullRouteDetailDialog(
            route = route,
            isAdmin = isAdmin,
            onDismiss = { viewModel.selectRouteDetail(null) },
            onEditRoute = {
                viewModel.selectRouteDetail(null)
                viewModel.startEditingRoute(route)
            },
            onManageStops = {
                viewModel.selectRouteDetail(null)
                viewModel.startManagingStops(route)
            },
            onCall = { phone ->
                if (phone.isNotBlank()) {
                    val clean = phone.replace("[^0-9+]".toRegex(), "")
                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
                    context.startActivity(intent)
                }
            }
        )
    }

    // Admin Validation Quality Report Dialog
    if (uiState.showValidationDialog && uiState.validationReport != null) {
        BusRouteValidationDialog(
            report = uiState.validationReport!!,
            onDismiss = { viewModel.toggleValidationDialog(false) }
        )
    }

    // Admin Edit Route Dialog
    uiState.editingRoute?.let { route ->
        EditRouteDialog(
            route = route,
            isSaving = uiState.isSaving,
            onDismiss = { if (!uiState.isSaving) viewModel.dismissEditRouteDialog() },
            onSave = { updated -> viewModel.saveEditedRoute(updated) }
        )
    }

    // Admin Manage Stops Dialog
    uiState.managingStopsRoute?.let { route ->
        ManageStopsDialog(
            route = route,
            isSaving = uiState.isSaving,
            onDismiss = { if (!uiState.isSaving) viewModel.dismissManageStopsDialog() },
            onUpdateStop = { updatedStop -> viewModel.updateStop(route.id, updatedStop) },
            onAddStop = { name, landmark, timing ->
                viewModel.addStop(route.id, name, landmark, timing, route.shift.code)
            },
            onDeleteStop = { seq -> viewModel.deleteStop(route.id, seq) },
            onMoveStop = { seq, moveUp -> viewModel.moveStop(route.id, seq, moveUp) }
        )
    }

    // Admin Add Route Dialog
    if (uiState.showAddRouteDialog) {
        AddRouteDialog(
            isSaving = uiState.isSaving,
            onDismiss = { if (!uiState.isSaving) viewModel.showAddRouteDialog(false) },
            onAdd = { shift, routeNo, routeName, vehNo, company, supName, supContact, dest, destTime ->
                viewModel.addNewRoute(
                    shift, routeNo, routeName, vehNo, company, supName, supContact, dest, destTime
                )
            }
        )
    }

    // Admin Delete Route Confirmation Dialog
    uiState.routeToDelete?.let { route ->
        AlertDialog(
            onDismissRequest = { if (!uiState.isSaving) viewModel.dismissDeleteDialog() },
            title = { Text("Delete Route") },
            text = {
                Text("Are you sure you want to delete '${route.routeNumber}' (${route.routeName})? This will remove all its ${route.stops.size} stops.")
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmDeleteRoute() },
                    enabled = !uiState.isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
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
fun BusStopCard(
    result: BusStopSearchResult,
    isAdmin: Boolean,
    onViewRoute: () -> Unit,
    onEditRoute: () -> Unit,
    onManageStops: () -> Unit,
    onDeleteRoute: () -> Unit,
    onCall: (String) -> Unit
) {
    val shift = result.shift
    val stop = result.stop
    val route = result.route

    val isDark = LocalAppThemeExtras.current.isDarkMode
    val badgeColor = if (isDark) {
        when (shift) {
            BusShift.A -> Color(0xFFFFB74D)
            BusShift.B -> Color(0xFF64B5F6)
            BusShift.C -> Color(0xFFCE93D8)
            BusShift.G -> Color(0xFF4DB6AC)
        }
    } else {
        when (shift) {
            BusShift.A -> Color(0xFFE65100) // Deep Orange
            BusShift.B -> Color(0xFF1565C0) // Deep Blue
            BusShift.C -> Color(0xFF6A1B9A) // Deep Purple
            BusShift.G -> Color(0xFF00695C) // Teal
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bus_stop_card_${stop.sequence}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            // Header Row: Shift Badge, Bus Vehicle No, Route No
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = "${shift.displayName} (${shift.code})",
                            color = badgeColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    if (route.vehicleNumber.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "Bus ${route.vehicleNumber}",
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Text(
                    text = route.routeNumber,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Transport Category & Supervisor Contact Row
            val transportDisplay = route.transportCategory.ifBlank { route.transportName.ifBlank { "DNHA Transport" } }
            val supervisorDisplay = route.driverSupervisorNumber.ifBlank { route.supervisorContact.ifBlank { route.coordinatorContact } }

            Spacer(modifier = Modifier.height(3.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                        RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Transport: $transportDisplay",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (supervisorDisplay.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { onCall(supervisorDisplay) }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Call,
                            contentDescription = "Call",
                            modifier = Modifier.size(11.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = supervisorDisplay,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Main Stoppage Sequence, Name, Landmark, and Timing Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(20.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${stop.sequence}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stop.stopName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        )
                    }

                    if (stop.landmark.isNotBlank()) {
                        Text(
                            text = "Landmark: ${stop.landmark}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 26.dp, top = 1.dp)
                        )
                    }

                    Text(
                        text = "Coverage: ${route.routeName}",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 26.dp, top = 1.dp)
                    )
                }

                // Timing / Remark Pill
                val isDrop = stop.isDropOnly || 
                    stop.normalizedTime.equals("Drop Only", ignoreCase = true) || 
                    stop.stopRemark.contains("DROP", ignoreCase = true)

                val displayTiming = when {
                    stop.normalizedTime.isNotBlank() && !stop.normalizedTime.equals("NORMAL", ignoreCase = true) -> stop.normalizedTime
                    isDrop -> "Drop Only"
                    stop.stopRemark.isNotBlank() && !stop.stopRemark.equals("NORMAL", ignoreCase = true) -> stop.stopRemark
                    stop.rawTime.isNotBlank() && !stop.rawTime.equals("NORMAL", ignoreCase = true) -> {
                        val digits = stop.rawTime.filter { it.isDigit() }
                        if (digits.isNotEmpty()) {
                            BusRouteTimeNormalizer.normalize(stop.rawTime, route.shift.code).displayTime
                        } else stop.rawTime
                    }
                    else -> "Scheduled"
                }
                val isSpecial = isDrop || displayTiming.contains("Drop Only", ignoreCase = true)

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSpecial) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.padding(start = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = if (isSpecial) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = displayTiming,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = if (isSpecial) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (stop.specialNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Note: ${stop.specialNote}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 26.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Footer / Actions: Contact + Destination + View Full Route
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val contactPerson = when {
                    route.driverContact.isNotBlank() -> Pair("Driver (${route.driverName.ifBlank { "Contact" }})", route.driverContact)
                    route.supervisorContact.isNotBlank() -> Pair("Sup: ${route.supervisorContact}", route.supervisorContact)
                    route.coordinatorContact.isNotBlank() -> Pair("Coord: ${route.coordinatorContact}", route.coordinatorContact)
                    else -> null
                }

                if (contactPerson != null) {
                    OutlinedButton(
                        onClick = { onCall(contactPerson.second) },
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Call,
                            contentDescription = "Call",
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = contactPerson.first,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
                        )
                    }
                } else {
                    Text(
                        text = "Destination: ${route.destination} (${route.destinationTime})",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                TextButton(
                    onClick = onViewRoute,
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("All Stoppages", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold))
                }
            }

            // Admin Control Actions Row (Visible only if Admin)
            if (isAdmin) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Admin Controls:",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )

                    IconButton(
                        onClick = onEditRoute
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Route",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(
                        onClick = onManageStops
                    ) {
                        Icon(
                            imageVector = Icons.Default.FormatListNumbered,
                            contentDescription = "Manage Stops",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }

                    IconButton(
                        onClick = onDeleteRoute
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete Route",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactBusRouteHeader(
    isAdmin: Boolean,
    onBack: () -> Unit,
    onReset: () -> Unit,
    onValidation: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("bus_route_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "DNHA Bus Routes & Timing",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        letterSpacing = 0.2.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Employee Transportation Roster",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isAdmin) {
                IconButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("bus_route_reset_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Restore Authoritative PDF Roster",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = onValidation,
                    modifier = Modifier.testTag("bus_route_validation_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = "Data Validation Report",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactBusRouteStickyControls(
    uiState: com.example.ui.viewmodel.BusRouteUiState,
    viewModel: BusRouteViewModel,
    routeDropdownExpanded: Boolean,
    onDropdownToggle: (Boolean) -> Unit,
    onBack: () -> Unit,
    isScrolled: Boolean,
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isScrolled) 4.dp else 1.dp,
        shadowElevation = if (isScrolled) 4.dp else 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 1. Shift Filter Row (Horizontal Scrollable)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactFilterPill(
                    selected = uiState.selectedShift == null,
                    label = "All Shifts",
                    onClick = { viewModel.selectShift(null) }
                )

                uiState.availableShifts.forEach { shift ->
                    val isSelected = uiState.selectedShift == shift
                    CompactFilterPill(
                        selected = isSelected,
                        label = "${shift.displayName} Shift",
                        onClick = { viewModel.selectShift(shift) }
                    )
                }
            }

            // 2. Transport Filter Row (Horizontal Scrollable)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                uiState.availableTransports.forEach { transport ->
                    val isSelected = (uiState.selectedTransport == transport) ||
                            (transport == "All" && uiState.selectedTransport.isNullOrBlank())
                    CompactFilterPill(
                        selected = isSelected,
                        label = if (transport == "All") "All Transports" else transport,
                        leadingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.DirectionsBus,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        } else null,
                        onClick = { viewModel.selectTransport(transport) }
                    )
                }
            }

            // 3. Route Dropdown & Quick Reset Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // If scrolled, show compact back button here so user can navigate back easily
                if (isScrolled) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Compact Route Dropdown Button
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        onClick = { onDropdownToggle(true) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = androidx.compose.foundation.BorderStroke(
                            0.8.dp,
                            MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .testTag("bus_route_dropdown_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.selectedRouteNumber ?: "All Routes",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Select Route",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = routeDropdownExpanded,
                        onDismissRequest = { onDropdownToggle(false) }
                    ) {
                        uiState.availableRoutes.forEach { routeOpt ->
                            DropdownMenuItem(
                                text = { Text(routeOpt, style = MaterialTheme.typography.bodyMedium) },
                                onClick = {
                                    viewModel.selectRoute(routeOpt)
                                    onDropdownToggle(false)
                                }
                            )
                        }
                    }
                }

                // Reset Button if any filter active
                if (uiState.selectedRouteNumber != null || uiState.stoppageQuery.isNotBlank() || uiState.selectedShift != null || !uiState.selectedTransport.isNullOrBlank()) {
                    Surface(
                        onClick = { viewModel.clearSearch() },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear Filters",
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                ),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // 4. Compact Search Box
            OutlinedTextField(
                value = uiState.stoppageQuery,
                onValueChange = { viewModel.updateStoppageQuery(it) },
                placeholder = {
                    Text(
                        "Search Stoppage, Landmark, Route or Vehicle No...",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (uiState.stoppageQuery.isNotBlank()) {
                        IconButton(onClick = { viewModel.updateStoppageQuery("") }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear Query",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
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
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .testTag("bus_stoppage_search_input")
            )
        }
    }
}

@Composable
private fun CompactFilterPill(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    leadingIcon: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        border = if (selected) null else androidx.compose.foundation.BorderStroke(
            0.8.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier.height(28.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 11.5.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
fun FullRouteDetailDialog(
    route: BusRouteRecord,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onEditRoute: () -> Unit,
    onManageStops: () -> Unit,
    onCall: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.DirectionsBus,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${route.shift.displayName} • ${route.routeNumber}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = route.routeName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "1. SHIFT: ${route.shift.displayName} (Arrival: ${route.shift.arrivalTime})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "2. ROUTE NO.: ${route.routeNumber}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "3. BUS LOCATION / COVERAGE: ${route.routeName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "4. VEHICLE NO.: ${route.vehicleNumber}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "5. TRANSPORT NAME: ${route.transportCategory.ifBlank { route.transportName }}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )

                        val supNum = route.driverSupervisorNumber.ifBlank { route.supervisorContact.ifBlank { route.driverContact } }
                        if (supNum.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onCall(supNum) }
                                    .padding(vertical = 2.dp)
                            ) {
                                Text(
                                    text = "6. DRIVER / SUPERVISOR NUMBER: $supNum",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Default.Call,
                                    contentDescription = "Call Supervisor",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else {
                            Text(
                                text = "6. DRIVER / SUPERVISOR NUMBER: Not Available",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "Destination: ${route.destination} at ${route.destinationTime}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "Source Roster: ${route.sourceDocument} (Page ${route.sourcePage})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }

                Text(
                    text = "Complete Sequence of Stoppages (${route.stops.size} stops):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(route.stops) { stop ->
                        val isDrop = stop.isDropOnly || 
                            stop.normalizedTime.equals("Drop Only", ignoreCase = true) || 
                            stop.stopRemark.contains("DROP", ignoreCase = true)

                        val displayTiming = when {
                            stop.normalizedTime.isNotBlank() && !stop.normalizedTime.equals("NORMAL", ignoreCase = true) -> stop.normalizedTime
                            isDrop -> "Drop Only"
                            stop.stopRemark.isNotBlank() && !stop.stopRemark.equals("NORMAL", ignoreCase = true) -> stop.stopRemark
                            stop.rawTime.isNotBlank() && !stop.rawTime.equals("NORMAL", ignoreCase = true) -> {
                                val digits = stop.rawTime.filter { it.isDigit() }
                                if (digits.isNotEmpty()) {
                                    BusRouteTimeNormalizer.normalize(stop.rawTime, route.shift.code).displayTime
                                } else stop.rawTime
                            }
                            else -> "Scheduled"
                        }
                        val isSpecial = isDrop || displayTiming.contains("Drop Only", ignoreCase = true)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isSpecial) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${stop.sequence}.",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(24.dp)
                                )
                                Column {
                                    Text(
                                        text = stop.stopName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (stop.landmark.isNotBlank()) {
                                        Text(
                                            text = stop.landmark,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isSpecial) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier.padding(start = 8.dp)
                            ) {
                                Text(
                                    text = displayTiming,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSpecial) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        },
        dismissButton = {
            if (isAdmin) {
                Row {
                    OutlinedButton(onClick = onEditRoute) {
                        Text("Edit Route")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(onClick = onManageStops) {
                        Text("Edit Stops")
                    }
                }
            }
        }
    )
}

/**
 * Administrative Route-Level Editor Dialog
 */
@Composable
fun EditRouteDialog(
    route: BusRouteRecord,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (BusRouteRecord) -> Unit
) {
    var routeNo by remember { mutableStateOf(route.routeNumber) }
    var routeName by remember { mutableStateOf(route.routeName) }
    var vehicleNo by remember { mutableStateOf(route.vehicleNumber) }
    var transportComp by remember { mutableStateOf(route.supervisorName) }
    var supervisorContact by remember { mutableStateOf(route.supervisorContact) }
    var driverName by remember { mutableStateOf(route.driverName) }
    var driverContact by remember { mutableStateOf(route.driverContact) }
    var destination by remember { mutableStateOf(route.destination) }
    var destinationTime by remember { mutableStateOf(route.destinationTime) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Edit Route & Vehicle Details") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = routeNo,
                    onValueChange = { routeNo = it },
                    label = { Text("Route Number (e.g. Route No - 1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = routeName,
                    onValueChange = { routeName = it },
                    label = { Text("Route Name / Coverage") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = vehicleNo,
                    onValueChange = { vehicleNo = it },
                    label = { Text("Vehicle Number (Preserves leading zeros e.g. 0311)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = transportComp,
                    onValueChange = { transportComp = it },
                    label = { Text("Transport Company / Vendor") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = supervisorContact,
                    onValueChange = { supervisorContact = it },
                    label = { Text("Supervisor / Coordinator Mobile No") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = driverName,
                    onValueChange = { driverName = it },
                    label = { Text("Driver Name (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = driverContact,
                    onValueChange = { driverContact = it },
                    label = { Text("Driver Mobile No (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = destination,
                        onValueChange = { destination = it },
                        label = { Text("Destination") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = destinationTime,
                        onValueChange = { destinationTime = it },
                        label = { Text("Arrival Time") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        route.copy(
                            routeNumber = routeNo.trim(),
                            routeName = routeName.trim(),
                            vehicleNumber = vehicleNo.trim(),
                            supervisorName = transportComp.trim(),
                            supervisorContact = supervisorContact.trim(),
                            driverName = driverName.trim(),
                            driverContact = driverContact.trim(),
                            destination = destination.trim(),
                            destinationTime = destinationTime.trim(),
                            isAdminModified = true,
                            lastModifiedAt = System.currentTimeMillis()
                        )
                    )
                },
                enabled = !isSaving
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

/**
 * Administrative Stoppage Editor & Sequencer Dialog
 */
@Composable
fun ManageStopsDialog(
    route: BusRouteRecord,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onUpdateStop: (BusStop) -> Unit,
    onAddStop: (name: String, landmark: String, timing: String) -> Unit,
    onDeleteStop: (sequence: Int) -> Unit,
    onMoveStop: (sequence: Int, moveUp: Boolean) -> Unit
) {
    var newStopName by remember { mutableStateOf("") }
    var newLandmark by remember { mutableStateOf("") }
    var newTiming by remember { mutableStateOf("") }

    var editingStop by remember { mutableStateOf<BusStop?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Column {
                Text("Manage Stoppages (${route.routeNumber})")
                Text(
                    text = "Shift: ${route.shift.displayName} • ${route.stops.size} Total Stops",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // If currently editing a single stop inline
                if (editingStop != null) {
                    var editName by remember(editingStop) { mutableStateOf(editingStop!!.stopName) }
                    var editLandmark by remember(editingStop) { mutableStateOf(editingStop!!.landmark) }
                    var editTime by remember(editingStop) { mutableStateOf(editingStop!!.rawTime) }
                    var isDropOnly by remember(editingStop) { mutableStateOf(editingStop!!.isDropOnly) }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Edit Stop #${editingStop!!.sequence}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = editName,
                                onValueChange = { editName = it },
                                label = { Text("Stop Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = editLandmark,
                                onValueChange = { editLandmark = it },
                                label = { Text("Landmark / Location Detail") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = editTime,
                                onValueChange = { editTime = it },
                                label = { Text("Timing (e.g. 0700, 655, NA, Drop Only)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = isDropOnly,
                                    onCheckedChange = { isDropOnly = it }
                                )
                                Text("Drop Only Stop", style = MaterialTheme.typography.bodySmall)
                            }

                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                TextButton(onClick = { editingStop = null }) {
                                    Text("Cancel")
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        val norm = BusRouteTimeNormalizer.normalize(editTime, route.shift.code)
                                        val updated = editingStop!!.copy(
                                            stopName = editName.trim(),
                                            landmark = editLandmark.trim(),
                                            rawTime = editTime.trim(),
                                            normalizedTime = if (isDropOnly) "Drop Only" else norm.displayTime,
                                            isDropOnly = isDropOnly,
                                            specialNote = norm.specialNote
                                        )
                                        onUpdateStop(updated)
                                        editingStop = null
                                    },
                                    enabled = !isSaving
                                ) {
                                    Text(if (isSaving) "Syncing..." else "Update")
                                }
                            }
                        }
                    }
                }

                // Add New Stop Box
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "+ Add New Stoppage to Route",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = newStopName,
                                onValueChange = { newStopName = it },
                                label = { Text("Stop Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = newTiming,
                                onValueChange = { newTiming = it },
                                label = { Text("Time/NA") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                        }
                        OutlinedTextField(
                            value = newLandmark,
                            onValueChange = { newLandmark = it },
                            label = { Text("Landmark (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (newStopName.isNotBlank()) {
                                    onAddStop(newStopName, newLandmark, newTiming.ifBlank { "NA" })
                                    newStopName = ""
                                    newLandmark = ""
                                    newTiming = ""
                                }
                            },
                            modifier = Modifier.align(Alignment.End),
                            enabled = !isSaving && newStopName.isNotBlank()
                        ) {
                            Text(if (isSaving) "Syncing..." else "Append Stop")
                        }
                    }
                }

                Text(
                    text = "Existing Stoppages (${route.stops.size}):",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )

                // List of stops
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(route.stops) { stop ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${stop.sequence}.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stop.stopName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                val adminTiming = when {
                                    stop.normalizedTime.isNotBlank() && !stop.normalizedTime.equals("NORMAL", ignoreCase = true) -> stop.normalizedTime
                                    stop.isDropOnly -> "Drop Only"
                                    stop.rawTime.isNotBlank() && !stop.rawTime.equals("NORMAL", ignoreCase = true) -> stop.rawTime
                                    else -> "Scheduled"
                                }
                                Text(
                                    text = "Timing: $adminTiming",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { editingStop = stop },
                                enabled = !isSaving
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Stop",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (stop.sequence > 1) {
                                IconButton(
                                    onClick = { onMoveStop(stop.sequence, true) },
                                    enabled = !isSaving
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Move Up",
                                        modifier = Modifier.size(20.dp).rotate(180f),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (stop.sequence < route.stops.size) {
                                IconButton(
                                    onClick = { onMoveStop(stop.sequence, false) },
                                    enabled = !isSaving
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Move Down",
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onDeleteStop(stop.sequence) },
                                enabled = !isSaving
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete Stop",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, enabled = !isSaving) {
                Text(if (isSaving) "Syncing..." else "Done")
            }
        }
    )
}

/**
 * Administrative Add New Route Dialog
 */
@Composable
fun AddRouteDialog(
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onAdd: (
        shift: BusShift,
        routeNo: String,
        routeName: String,
        vehNo: String,
        company: String,
        supName: String,
        supContact: String,
        dest: String,
        destTime: String
    ) -> Unit
) {
    var selectedShift by remember { mutableStateOf(BusShift.G) }
    var routeNo by remember { mutableStateOf("") }
    var routeName by remember { mutableStateOf("") }
    var vehNo by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    var supName by remember { mutableStateOf("") }
    var supContact by remember { mutableStateOf("") }
    var dest by remember { mutableStateOf("DNHA") }
    var destTime by remember { mutableStateOf("08:10 AM") }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Add New Route to Roster") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Select Shift:", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(BusShift.G, BusShift.A, BusShift.B, BusShift.C).forEach { shift ->
                        FilterChip(
                            selected = selectedShift == shift,
                            onClick = {
                                selectedShift = shift
                                destTime = shift.arrivalTime
                            },
                            label = { Text(shift.displayName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = routeNo,
                    onValueChange = { routeNo = it },
                    label = { Text("Route Number (e.g. Route No - 15)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = routeName,
                    onValueChange = { routeName = it },
                    label = { Text("Route Name / Coverage (e.g. SECTOR 56 TO DNHA)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = vehNo,
                    onValueChange = { vehNo = it },
                    label = { Text("Vehicle Number (e.g. 0311)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = company,
                    onValueChange = { company = it },
                    label = { Text("Transport Company (e.g. Sea Hawk, Rajeev Travels)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = supName,
                    onValueChange = { supName = it },
                    label = { Text("Supervisor / Coordinator Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = supContact,
                    onValueChange = { supContact = it },
                    label = { Text("Supervisor Contact Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dest,
                        onValueChange = { dest = it },
                        label = { Text("Destination") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = destTime,
                        onValueChange = { destTime = it },
                        label = { Text("Arrival Time") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (routeNo.isNotBlank()) {
                        onAdd(
                            selectedShift, routeNo, routeName, vehNo,
                            company, supName, supContact, dest, destTime
                        )
                    }
                },
                enabled = !isSaving && routeNo.isNotBlank()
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
                    Text("Create Route")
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

/**
 * Section 24 Final Validation and Import Summary Report Dialog
 */
@Composable
fun BusRouteValidationDialog(
    report: BusRouteValidationReport,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Roster Import & Validation Report")
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Authoritative PDF Roster Statistics:",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("• Total Shifts: ${report.totalShifts}")
                        Text("• Total Routes: ${report.totalRoutes}")
                        Text("• Total Vehicles: ${report.totalVehicles}")
                        Text("• Total Stops: ${report.totalStoppages}")
                        Text("• Records requiring review: ${report.recordsRequiringReview}")
                        Text("• Records successfully validated: ${report.recordsValidated}")
                    }
                }

                Text(
                    text = "Shift-wise Summary (Only Extracted Shifts):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))

                report.shiftSummaries.forEach { summary ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = "${summary.shift.displayName} (Arrival ${summary.shift.arrivalTime})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text("  - Routes: ${summary.routeCount}")
                            Text("  - Vehicles: ${summary.vehicleCount}")
                            Text("  - Stops: ${summary.stopCount}")
                        }
                    }
                }

                if (report.warningsOrNotes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Data Integrity Highlights:",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                    report.warningsOrNotes.forEach { note ->
                        Text(
                            text = "• $note",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Acknowledge")
            }
        }
    )
}
