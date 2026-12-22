package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudSyncManager
import com.example.data.model.BusRouteRecord
import com.example.data.model.BusRouteValidationReport
import com.example.data.model.BusShift
import com.example.data.model.BusStop
import com.example.data.model.BusStopSearchResult
import com.example.data.repository.BusRouteRepository
import com.example.data.util.BusRouteTimeNormalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BusRouteUiState(
    val selectedShift: BusShift? = null,
    val selectedRouteNumber: String? = null,
    val selectedTransport: String? = "All",
    val stoppageQuery: String = "",
    val stoppageSuggestions: List<String> = emptyList(),
    val searchResults: List<BusStopSearchResult> = emptyList(),
    val allRoutesInScope: List<BusRouteRecord> = emptyList(),
    val availableRoutes: List<String> = emptyList(),
    val availableShifts: List<BusShift> = emptyList(),
    val availableTransports: List<String> = listOf("All", "Sea Hawk", "Rajeev Travels", "Expatria"),
    val selectedRouteDetail: BusRouteRecord? = null,
    val validationReport: BusRouteValidationReport? = null,
    val showValidationDialog: Boolean = false,
    val editingRoute: BusRouteRecord? = null,
    val managingStopsRoute: BusRouteRecord? = null,
    val showAddRouteDialog: Boolean = false,
    val routeToDelete: BusRouteRecord? = null,
    val toastMessage: String? = null,
    val errorMessage: String? = null,
    val isSaving: Boolean = false,
    val hasSearched: Boolean = false
)

class BusRouteViewModel(
    private val repository: BusRouteRepository = BusRouteRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(BusRouteUiState())
    val uiState: StateFlow<BusRouteUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            BusRouteRepository.routesState.collect {
                refreshCurrentView()
            }
        }
    }

    private fun refreshCurrentView() {
        val shifts = repository.getAvailableShifts()
        val currentShift = _uiState.value.selectedShift
        val effectiveShift = if (currentShift != null && currentShift in shifts) currentShift else null

        val currentTransport = _uiState.value.selectedTransport
        val routes = repository.getRoutesForShift(effectiveShift, currentTransport)
        val routeOptions = listOf("All Routes") + repository.getRouteOptions(effectiveShift, currentTransport)
        val report = repository.generateValidationReport()

        val results = repository.searchRoutes(
            selectedShift = effectiveShift,
            selectedRouteNumber = _uiState.value.selectedRouteNumber,
            stopQuery = _uiState.value.stoppageQuery,
            transportCategory = currentTransport
        )

        _uiState.update {
            it.copy(
                availableShifts = shifts,
                selectedShift = effectiveShift,
                allRoutesInScope = routes,
                availableRoutes = routeOptions,
                searchResults = results,
                validationReport = report,
                selectedRouteDetail = it.selectedRouteDetail?.let { currentDetail ->
                    routes.find { r -> r.id == currentDetail.id }
                },
                managingStopsRoute = it.managingStopsRoute?.let { currentManaging ->
                    routes.find { r -> r.id == currentManaging.id }
                }
            )
        }
    }

    fun selectShift(shift: BusShift?) {
        val routeOptions = listOf("All Routes") + repository.getRouteOptions(shift, _uiState.value.selectedTransport)
        _uiState.update {
            it.copy(
                selectedShift = shift,
                selectedRouteNumber = null,
                availableRoutes = routeOptions
            )
        }
        performSearch()
    }

    fun selectTransport(transport: String?) {
        val cleanTransport = if (transport == "All" || transport.isNullOrBlank()) "All" else transport
        val routeOptions = listOf("All Routes") + repository.getRouteOptions(_uiState.value.selectedShift, cleanTransport)
        _uiState.update {
            it.copy(
                selectedTransport = cleanTransport,
                availableRoutes = routeOptions
            )
        }
        performSearch()
    }

    fun selectRoute(routeNumber: String?) {
        val cleanRoute = if (routeNumber == "All Routes") null else routeNumber
        _uiState.update {
            it.copy(selectedRouteNumber = cleanRoute)
        }
        performSearch()
    }

    fun updateStoppageQuery(query: String) {
        val suggestions = repository.getStoppageSuggestions(query, _uiState.value.selectedShift)
        _uiState.update {
            it.copy(
                stoppageQuery = query,
                stoppageSuggestions = suggestions
            )
        }
        performSearch()
    }

    fun selectSuggestion(suggestion: String) {
        _uiState.update {
            it.copy(
                stoppageQuery = suggestion,
                stoppageSuggestions = emptyList()
            )
        }
        performSearch()
    }

    fun clearSearch() {
        _uiState.update {
            it.copy(
                stoppageQuery = "",
                stoppageSuggestions = emptyList(),
                selectedRouteNumber = null,
                selectedTransport = "All"
            )
        }
        performSearch()
    }

    private fun performSearch() {
        val state = _uiState.value
        val results = repository.searchRoutes(
            selectedShift = state.selectedShift,
            selectedRouteNumber = state.selectedRouteNumber,
            stopQuery = state.stoppageQuery,
            transportCategory = state.selectedTransport
        )
        val routes = repository.getRoutesForShift(state.selectedShift, state.selectedTransport)
        _uiState.update {
            it.copy(
                searchResults = results,
                allRoutesInScope = routes,
                hasSearched = state.stoppageQuery.isNotBlank() || state.selectedShift != null || state.selectedRouteNumber != null || (state.selectedTransport != null && state.selectedTransport != "All")
            )
        }
    }

    fun selectRouteDetail(route: BusRouteRecord?) {
        _uiState.update { it.copy(selectedRouteDetail = route) }
    }

    fun toggleValidationDialog(show: Boolean) {
        _uiState.update { it.copy(showValidationDialog = show) }
    }

    // =========================================================================
    // ADMIN ACTIONS (Editing, Stoppages, Add, Delete, Reset)
    // =========================================================================

    fun startEditingRoute(route: BusRouteRecord) {
        _uiState.update { it.copy(editingRoute = route, errorMessage = null) }
    }

    fun dismissEditRouteDialog() {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(editingRoute = null) }
    }

    fun saveEditedRoute(updatedRoute: BusRouteRecord) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = repository.updateRouteRemote(updatedRoute)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        editingRoute = null,
                        toastMessage = "Route ${updatedRoute.routeNumber} synced & updated!"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Cloud save failed: ${result.exceptionOrNull()?.message ?: "Check connection"}"
                    )
                }
            }
        }
    }

    fun startManagingStops(route: BusRouteRecord) {
        _uiState.update { it.copy(managingStopsRoute = route, errorMessage = null) }
    }

    fun dismissManageStopsDialog() {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(managingStopsRoute = null) }
    }

    fun updateStop(routeId: String, updatedStop: BusStop) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = repository.updateStopRemote(routeId, updatedStop)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        toastMessage = "Stoppage '${updatedStop.stopName}' synced & updated!"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Cloud save failed: ${result.exceptionOrNull()?.message ?: "Check connection"}"
                    )
                }
            }
        }
    }

    fun addStop(routeId: String, stopName: String, landmark: String, timing: String, shiftCode: String) {
        if (_uiState.value.isSaving) return
        val norm = BusRouteTimeNormalizer.normalize(timing, shiftCode)
        val route = repository.getAllActiveRoutes().find { it.id == routeId } ?: return
        val newSeq = (route.stops.maxOfOrNull { it.sequence } ?: 0) + 1
        val newStop = BusStop(
            sequence = newSeq,
            stopName = stopName.trim(),
            landmark = landmark.trim(),
            rawTime = norm.rawTime,
            normalizedTime = norm.displayTime,
            isDropOnly = norm.isDropOnly,
            isPickupOnly = norm.isPickupOnly,
            specialNote = norm.specialNote
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = repository.addStopRemote(routeId, newStop)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        toastMessage = "Added & synced stop '${newStop.stopName}' at sequence $newSeq"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Cloud save failed: ${result.exceptionOrNull()?.message ?: "Check connection"}"
                    )
                }
            }
        }
    }

    fun deleteStop(routeId: String, stopSequence: Int) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = repository.deleteStopRemote(routeId, stopSequence)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        toastMessage = "Stoppage #$stopSequence removed & synced."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Cloud delete failed: ${result.exceptionOrNull()?.message ?: "Check connection"}"
                    )
                }
            }
        }
    }

    fun moveStop(routeId: String, stopSequence: Int, moveUp: Boolean) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = repository.moveStopRemote(routeId, stopSequence, moveUp)
            if (result.isSuccess) {
                _uiState.update { it.copy(isSaving = false) }
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Cloud reorder failed: ${result.exceptionOrNull()?.message ?: "Check connection"}"
                    )
                }
            }
        }
    }

    fun showAddRouteDialog(show: Boolean) {
        if (_uiState.value.isSaving && !show) return
        _uiState.update { it.copy(showAddRouteDialog = show, errorMessage = null) }
    }

    fun addNewRoute(
        shift: BusShift,
        routeNumber: String,
        routeName: String,
        vehicleNumber: String,
        transportCompany: String,
        supervisorName: String,
        supervisorContact: String,
        destination: String,
        destinationTime: String
    ) {
        if (_uiState.value.isSaving) return
        val newId = "CUSTOM_${System.currentTimeMillis()}"
        val newRoute = BusRouteRecord(
            id = newId,
            shift = shift,
            routeNumber = routeNumber.trim(),
            routeName = routeName.trim(),
            vehicleNumber = vehicleNumber.trim(),
            supervisorName = transportCompany.ifBlank { supervisorName }.trim(),
            supervisorContact = supervisorContact.trim(),
            coordinatorName = supervisorName.trim(),
            coordinatorContact = supervisorContact.trim(),
            destination = destination.trim().ifBlank { "DNHA" },
            destinationTime = destinationTime.trim(),
            sourceDocument = "Admin Created",
            sourcePage = 0,
            isAdminModified = true,
            lastModifiedAt = System.currentTimeMillis(),
            stops = emptyList()
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = repository.addRouteRemote(newRoute)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        showAddRouteDialog = false,
                        toastMessage = "New Route '${newRoute.routeNumber}' synced & added!"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Cloud save failed: ${result.exceptionOrNull()?.message ?: "Check connection"}"
                    )
                }
            }
        }
    }

    fun promptDeleteRoute(route: BusRouteRecord) {
        _uiState.update { it.copy(routeToDelete = route, errorMessage = null) }
    }

    fun dismissDeleteDialog() {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(routeToDelete = null) }
    }

    fun confirmDeleteRoute() {
        if (_uiState.value.isSaving) return
        val target = _uiState.value.routeToDelete ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = repository.deleteRouteRemote(target.id)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        routeToDelete = null,
                        toastMessage = "Route '${target.routeNumber}' deleted & synced."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        routeToDelete = null,
                        errorMessage = "Cloud delete failed: ${result.exceptionOrNull()?.message ?: "Check connection"}"
                    )
                }
            }
        }
    }

    fun resetToPdfRoster() {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = repository.resetToAuthoritativePdfRosterRemote()
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        toastMessage = "Restored & synced authoritative PDF roster."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Cloud reset failed: ${result.exceptionOrNull()?.message ?: "Check connection"}"
                    )
                }
            }
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null, errorMessage = null) }
    }
}

class BusRouteViewModelFactory(
    private val cloudSyncManager: CloudSyncManager? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BusRouteViewModel::class.java)) {
            return BusRouteViewModel(BusRouteRepository(cloudSyncManager)) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
