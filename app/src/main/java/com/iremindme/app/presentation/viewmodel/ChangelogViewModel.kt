package com.iremindme.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.iremindme.app.domain.repository.ChangelogRepository
import com.iremindme.app.presentation.state.changelog.ChangelogUiState

class ChangelogViewModel(
    private val repository: ChangelogRepository
) : ViewModel() {

    private val _state = MutableStateFlow(ChangelogUiState())
    val state = _state.asStateFlow()

    init {
        loadChangelog()
    }

    private fun loadChangelog() {
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isLoading = true) }
            val entries = repository.getChangelogEntries().toPersistentList()
            _state.update {
                it.copy(
                    entries = entries,
                    isLoading = false
                )
            }
        }
    }
}
