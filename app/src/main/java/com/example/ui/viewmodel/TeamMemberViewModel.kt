package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.TeamMember
import com.example.data.repository.TeamMemberRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TeamMemberUiState(
    val query: String = "",
    val allMembers: List<TeamMember> = emptyList(),
    val filteredMembers: List<TeamMember> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val selectedDepartmentFilter: String = "ALL",
    val availableDepartments: List<String> = emptyList(),
    val actionMessage: String? = null,
    val errorMessage: String? = null
)

class TeamMemberViewModel(
    private val repository: TeamMemberRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TeamMemberUiState())
    val uiState: StateFlow<TeamMemberUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            repository.getAllTeamMembersFlow().collectLatest { members ->
                val depts = members.map { it.department.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .sorted()

                _uiState.update { current ->
                    val filtered = rankAndFilter(
                        members = members,
                        query = current.query,
                        department = current.selectedDepartmentFilter
                    )
                    current.copy(
                        allMembers = members,
                        filteredMembers = filtered,
                        availableDepartments = depts,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun onQueryChanged(newQuery: String) {
        _uiState.update { current ->
            val filtered = rankAndFilter(
                members = current.allMembers,
                query = newQuery,
                department = current.selectedDepartmentFilter
            )
            current.copy(query = newQuery, filteredMembers = filtered)
        }
    }

    fun setDepartmentFilter(dept: String) {
        _uiState.update { current ->
            val filtered = rankAndFilter(
                members = current.allMembers,
                query = current.query,
                department = dept
            )
            current.copy(selectedDepartmentFilter = dept, filteredMembers = filtered)
        }
    }

    fun clearQuery() {
        onQueryChanged("")
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionMessage = null, errorMessage = null) }
    }

    fun addTeamMember(member: TeamMember, onSuccess: () -> Unit = {}) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                repository.addTeamMember(member)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        actionMessage = "Team member added & synced!"
                    )
                }
                onSuccess()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Failed to add member: ${e.message ?: "Check connection"}"
                    )
                }
            }
        }
    }

    fun updateTeamMember(member: TeamMember, onSuccess: () -> Unit = {}) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                repository.updateTeamMember(member)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        actionMessage = "Team member updated & synced!"
                    )
                }
                onSuccess()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Failed to update member: ${e.message ?: "Check connection"}"
                    )
                }
            }
        }
    }

    fun deleteTeamMember(member: TeamMember, onSuccess: () -> Unit = {}) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                repository.deleteTeamMember(member)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        actionMessage = "Team member removed & synced."
                    )
                }
                onSuccess()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Failed to delete: ${e.message ?: "Check connection"}"
                    )
                }
            }
        }
    }

    companion object {
        /**
         * Smart search ranking:
         * Priority 1: Exact match (score 1000)
         * Priority 2: Starts-with / prefix match on Name, Member No, or Phone (score 800)
         * Priority 3: Word starts-with (e.g. surname starts with query) (score 600)
         * Priority 4: Contains match (score 400)
         * Priority 5: Digit-only contains match on phone (score 200)
         */
        fun rankAndFilter(
            members: List<TeamMember>,
            query: String,
            department: String
        ): List<TeamMember> {
            val q = query.trim().lowercase()
            val qDigits = q.filter { it.isDigit() }

            val list = if (department == "ALL" || department.isBlank()) {
                members
            } else {
                members.filter { it.department.equals(department, ignoreCase = true) }
            }

            if (q.isEmpty()) {
                return list
            }

            data class ScoredItem(val member: TeamMember, val score: Int)
            val scoredList = mutableListOf<ScoredItem>()

            for (m in list) {
                val name = m.teamMemberName.trim().lowercase()
                val num = m.teamMemberNumber.trim().lowercase()
                val phone = m.contactNumber.trim().lowercase()
                val phoneDigits = phone.filter { it.isDigit() }
                val dept = m.department.trim().lowercase()

                var score = 0

                // 1. Exact match
                if (name == q || num == q || phone == q || (qDigits.isNotEmpty() && phoneDigits == qDigits)) {
                    score = 1000
                }
                // 2. Starts-with match
                else if (name.startsWith(q) || num.startsWith(q) || phone.startsWith(q) || (qDigits.isNotEmpty() && phoneDigits.startsWith(qDigits))) {
                    score = 800
                }
                // 3. Word-starts-with match (e.g. "Singh" in "Deepak Singh" when query is "Si")
                else if (name.split(" ").any { it.startsWith(q) }) {
                    score = 600
                }
                // 4. Contains match in name or number
                else if (name.contains(q) || num.contains(q) || dept.contains(q)) {
                    score = 400
                }
                // 5. Phone contains query / digits match
                else if (phone.contains(q) || (qDigits.isNotEmpty() && phoneDigits.contains(qDigits))) {
                    score = 300
                }

                if (score > 0) {
                    scoredList.add(ScoredItem(m, score))
                }
            }

            // Sort by score descending, then by S No ascending
            return scoredList.sortedWith(
                compareByDescending<ScoredItem> { it.score }
                    .thenBy { it.member.sNo.toIntOrNull() ?: Int.MAX_VALUE }
            ).map { it.member }
        }
    }
}

class TeamMemberViewModelFactory(
    private val repository: TeamMemberRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return TeamMemberViewModel(repository) as T
    }
}
