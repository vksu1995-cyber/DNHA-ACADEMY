package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.model.TransportHelpDeskContact
import com.example.data.repository.TransportHelpDeskRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TransportHelpDeskUiState(
    val searchQuery: String = "",
    val editingContact: TransportHelpDeskContact? = null,
    val isCreatingNew: Boolean = false,
    val contactToDelete: TransportHelpDeskContact? = null,
    val actionMessage: String? = null,
    val errorMessage: String? = null,
    val isLoading: Boolean = false
)

class TransportHelpDeskViewModel(
    application: Application,
    private val repository: TransportHelpDeskRepository = TransportHelpDeskRepository(
        AppDatabase.getInstance(application).transportHelpDeskDao()
    )
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(TransportHelpDeskUiState())
    val uiState: StateFlow<TransportHelpDeskUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.seedDefaultsIfEmpty()
        }
    }

    val allContacts: StateFlow<List<TransportHelpDeskContact>> = repository.getAllContactsFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val filteredContacts: StateFlow<List<TransportHelpDeskContact>> = combine(
        allContacts,
        _uiState
    ) { contacts, state ->
        val query = state.searchQuery.trim().lowercase()
        if (query.isEmpty()) {
            contacts
        } else {
            val queryDigits = query.filter { it.isDigit() }
            contacts.filter { contact ->
                val supDigits = contact.supervisorMobile.filter { it.isDigit() }
                val offDigits = contact.officeMobile.filter { it.isDigit() }
                val inchargeDigits = contact.officeInchargeMobile.filter { it.isDigit() }
                val addDigits = contact.additionalContactMobile.filter { it.isDigit() }

                contact.companyName.lowercase().contains(query) ||
                contact.supervisorName.lowercase().contains(query) ||
                contact.supervisorMobile.lowercase().contains(query) ||
                (queryDigits.isNotEmpty() && supDigits.contains(queryDigits)) ||
                contact.officeMobile.lowercase().contains(query) ||
                (queryDigits.isNotEmpty() && offDigits.contains(queryDigits)) ||
                contact.officeInchargeName.lowercase().contains(query) ||
                contact.officeInchargeMobile.lowercase().contains(query) ||
                (queryDigits.isNotEmpty() && inchargeDigits.contains(queryDigits)) ||
                contact.additionalContactName.lowercase().contains(query) ||
                contact.additionalContactMobile.lowercase().contains(query) ||
                (queryDigits.isNotEmpty() && addDigits.contains(queryDigits)) ||
                contact.notes.lowercase().contains(query)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearSearchQuery() {
        _uiState.update { it.copy(searchQuery = "") }
    }

    fun startCreateNewContact() {
        _uiState.update {
            it.copy(
                isCreatingNew = true,
                editingContact = TransportHelpDeskContact(
                    sortOrder = (allContacts.value.maxOfOrNull { c -> c.sortOrder } ?: 0) + 1
                )
            )
        }
    }

    fun startEditContact(contact: TransportHelpDeskContact) {
        _uiState.update {
            it.copy(
                isCreatingNew = false,
                editingContact = contact
            )
        }
    }

    fun dismissEditDialog() {
        _uiState.update {
            it.copy(
                isCreatingNew = false,
                editingContact = null
            )
        }
    }

    fun saveContact(contact: TransportHelpDeskContact) {
        viewModelScope.launch {
            if (contact.companyName.isBlank()) {
                _uiState.update { it.copy(errorMessage = "Company name cannot be blank") }
                return@launch
            }
            val result = repository.saveContact(contact)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        editingContact = null,
                        isCreatingNew = false,
                        actionMessage = "Saved contact for '${contact.companyName}'."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        errorMessage = "Failed to save contact: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    fun promptDeleteContact(contact: TransportHelpDeskContact) {
        _uiState.update { it.copy(contactToDelete = contact) }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(contactToDelete = null) }
    }

    fun confirmDeleteContact() {
        val contact = _uiState.value.contactToDelete ?: return
        viewModelScope.launch {
            val result = repository.deleteContact(contact)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        contactToDelete = null,
                        actionMessage = "Deleted contact for '${contact.companyName}'."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        contactToDelete = null,
                        errorMessage = "Failed to delete: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    fun resetToDefaults() {
        viewModelScope.launch {
            val result = repository.resetToDefaultContacts()
            if (result.isSuccess) {
                _uiState.update { it.copy(actionMessage = "Restored default transport help desk contacts.") }
            } else {
                _uiState.update { it.copy(errorMessage = "Failed to restore defaults.") }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionMessage = null, errorMessage = null) }
    }
}

class TransportHelpDeskViewModelFactory(
    private val application: Application
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TransportHelpDeskViewModel::class.java)) {
            return TransportHelpDeskViewModel(application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
