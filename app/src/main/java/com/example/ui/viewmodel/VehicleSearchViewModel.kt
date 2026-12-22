package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudSyncStatus
import com.example.data.model.VehicleRecord
import com.example.data.repository.VehicleRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VehicleSearchMode {
    NUMBER,
    NAME
}

enum class SyncIndicatorState {
    LIVE,
    SYNCING,
    OFFLINE,
    ERROR
}

data class SearchUiState(
    val query: String = "",
    val searchMode: VehicleSearchMode = VehicleSearchMode.NUMBER,
    val isSearching: Boolean = false,
    val totalRecordsCount: Int = 0,
    val syncStatus: String = "Connecting to Cloud Database...",
    val syncIndicatorState: SyncIndicatorState = SyncIndicatorState.SYNCING,
    val isCloudConnected: Boolean = true,
    val lastSyncTime: Long = System.currentTimeMillis()
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class VehicleSearchViewModel(
    private val vehicleRepository: VehicleRepository
) : ViewModel() {

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _queryFlow = MutableStateFlow("")
    private val _onlyVehiclesFlow = MutableStateFlow(true)
    private val _searchModeFlow = MutableStateFlow(VehicleSearchMode.NUMBER)

    val searchResults: StateFlow<List<VehicleRecord>> = combine(
        _queryFlow.debounce(150),
        _onlyVehiclesFlow,
        _searchModeFlow
    ) { query, onlyVehicles, searchMode ->
        Triple(query, onlyVehicles, searchMode)
    }.flatMapLatest { (query, onlyVehicles, searchMode) ->
        if (query.isBlank()) {
            vehicleRepository.getAllRecordsFlow()
        } else {
            val onlyNames = (searchMode == VehicleSearchMode.NAME)
            val onlyNumbers = if (onlyNames) false else onlyVehicles
            vehicleRepository.searchVehicles(query, onlyVehicleNumbers = onlyNumbers, onlyNames = onlyNames)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val totalRecords: StateFlow<Int> = vehicleRepository.getRecordCountFlow().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    init {
        viewModelScope.launch {
            totalRecords.collect { count ->
                _searchState.update { it.copy(totalRecordsCount = count) }
            }
        }

        viewModelScope.launch {
            vehicleRepository.cloudSyncStatus?.collect { status ->
                when (status) {
                    is CloudSyncStatus.LiveConnected -> {
                        _searchState.update {
                            it.copy(
                                syncStatus = "Real-Time Cloud Live (${status.count} records)",
                                syncIndicatorState = SyncIndicatorState.LIVE,
                                isCloudConnected = true,
                                lastSyncTime = status.lastSyncedAt
                            )
                        }
                    }
                    is CloudSyncStatus.Syncing -> {
                        _searchState.update {
                            it.copy(
                                syncStatus = "Syncing Cloud Data...",
                                syncIndicatorState = SyncIndicatorState.SYNCING,
                                isCloudConnected = true
                            )
                        }
                    }
                    is CloudSyncStatus.LocalOnly -> {
                        _searchState.update {
                            it.copy(
                                syncStatus = status.reason.ifBlank { "Offline (Cached Data)" },
                                syncIndicatorState = SyncIndicatorState.OFFLINE,
                                isCloudConnected = false
                            )
                        }
                    }
                    is CloudSyncStatus.Error -> {
                        _searchState.update {
                            it.copy(
                                syncStatus = "Sync Error: ${status.message.take(36)}",
                                syncIndicatorState = SyncIndicatorState.ERROR,
                                isCloudConnected = false
                            )
                        }
                    }
                    is CloudSyncStatus.Initializing -> {
                        _searchState.update {
                            it.copy(
                                syncStatus = "Connecting to Cloud Database...",
                                syncIndicatorState = SyncIndicatorState.SYNCING
                            )
                        }
                    }
                }
            }
        }
    }

    fun onQueryChanged(newQuery: String) {
        _searchState.update { it.copy(query = newQuery) }
        _queryFlow.value = newQuery
    }

    fun setSearchMode(mode: VehicleSearchMode) {
        _searchModeFlow.value = mode
        _searchState.update { it.copy(searchMode = mode) }
    }

    fun setSearchScope(onlyVehicleNumbers: Boolean) {
        _onlyVehiclesFlow.value = onlyVehicleNumbers
    }

    fun clearQuery() {
        _searchState.update { it.copy(query = "") }
        _queryFlow.value = ""
    }

    fun triggerManualSync() {
        viewModelScope.launch {
            _searchState.update {
                it.copy(
                    syncStatus = "Syncing Cloud Database...",
                    syncIndicatorState = SyncIndicatorState.SYNCING
                )
            }
            val result = vehicleRepository.verifyManualSync()
            result.onSuccess { count ->
                _searchState.update {
                    it.copy(
                        syncStatus = "Real-Time Cloud Live ($count records)",
                        syncIndicatorState = SyncIndicatorState.LIVE,
                        isCloudConnected = true,
                        lastSyncTime = System.currentTimeMillis()
                    )
                }
            }.onFailure { err ->
                val isOffline = err.message?.contains("offline", ignoreCase = true) == true
                _searchState.update {
                    it.copy(
                        syncStatus = if (isOffline) "Offline (Cached Data)" else "Sync Error: ${err.message?.take(30) ?: "Retry"}",
                        syncIndicatorState = if (isOffline) SyncIndicatorState.OFFLINE else SyncIndicatorState.ERROR,
                        isCloudConnected = false
                    )
                }
            }
        }
    }
}

class VehicleSearchViewModelFactory(private val repository: VehicleRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return VehicleSearchViewModel(repository) as T
    }
}
