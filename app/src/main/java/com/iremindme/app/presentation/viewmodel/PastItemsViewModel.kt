package com.iremindme.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.domain.model.ItemStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PastItemsUiState(
    val items: List<InformationItemEntity> = emptyList(),
    val isLoading: Boolean = true,
)

class PastItemsViewModel(
    private val informationItemDao: InformationItemDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PastItemsUiState())
    val uiState: StateFlow<PastItemsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            informationItemDao.getAllItems()
                .map { allItems ->
                    allItems
                        .filter { item ->
                            item.status == ItemStatus.PAST ||
                                item.status.equals(STATUS_COMPLETED, ignoreCase = true)
                        }
                        .sortedByDescending { it.updatedAt }
                }
                .flowOn(Dispatchers.IO)
                .collect { pastItems ->
                    _uiState.update {
                        it.copy(
                            items = pastItems,
                            isLoading = false,
                        )
                    }
                }
        }
    }

    fun reopenItem(itemId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                informationItemDao.updateStatus(
                    id = itemId,
                    status = ItemStatus.ACTIVE,
                    updatedAt = System.currentTimeMillis(),
                    trashedAt = null,
                )
            }
        }
    }

    private companion object {
        const val STATUS_COMPLETED = "COMPLETED"
    }
}
