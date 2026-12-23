package com.lightxin.feature.exam.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lightxin.feature.exam.data.ExamScheduleRepository
import com.lightxin.feature.exam.data.ExamScheduleSyncResult
import com.lightxin.feature.exam.domain.ExamSchedulePartition
import com.lightxin.feature.exam.domain.partitionExamSchedule
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExamScheduleUiState(
    val partition: ExamSchedulePartition? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val sessionExpired: Boolean = false,
    val showAuthSheet: Boolean = false,
    val isAuthenticating: Boolean = false,
    val authError: String? = null,
    val error: String? = null,
)

@HiltViewModel
class ExamScheduleViewModel @Inject constructor(
    private val repository: ExamScheduleRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExamScheduleUiState())
    val uiState: StateFlow<ExamScheduleUiState> = _uiState

    init {
        loadInitial()
    }

    private fun loadInitial() {
        viewModelScope.launch {
            val cached = repository.readCachedSchedule()
            if (cached != null) {
                _uiState.update {
                    it.copy(
                        partition = partitionExamSchedule(cached),
                        isLoading = false,
                        error = null,
                    )
                }
            }
            refresh(silent = cached != null)
        }
    }

    fun refresh(silent: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !silent && it.partition == null,
                    isRefreshing = silent || it.partition != null,
                    error = if (it.partition == null) null else it.error,
                )
            }
            when (val result = repository.refreshWithStoredSession()) {
                is ExamScheduleSyncResult.Success -> {
                    _uiState.update {
                        it.copy(
                            partition = partitionExamSchedule(result.snapshot),
                            isLoading = false,
                            isRefreshing = false,
                            sessionExpired = false,
                            error = null,
                        )
                    }
                }
                ExamScheduleSyncResult.SessionExpired -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            sessionExpired = true,
                            error = null,
                        )
                    }
                }
                is ExamScheduleSyncResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = if (it.partition == null) result.message else null,
                        )
                    }
                }
            }
        }
    }

    fun openAuthSheet() {
        _uiState.update { it.copy(showAuthSheet = true, authError = null) }
    }

    fun dismissAuthSheet() {
        if (_uiState.value.isAuthenticating) return
        _uiState.update { it.copy(showAuthSheet = false, authError = null) }
    }

    fun syncWithPassword(password: String) {
        if (_uiState.value.isAuthenticating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthenticating = true, authError = null) }
            when (val result = repository.syncWithPassword(password)) {
                is ExamScheduleSyncResult.Success -> {
                    _uiState.update {
                        it.copy(
                            partition = partitionExamSchedule(result.snapshot),
                            isLoading = false,
                            isRefreshing = false,
                            sessionExpired = false,
                            showAuthSheet = false,
                            isAuthenticating = false,
                            authError = null,
                            error = null,
                        )
                    }
                }
                ExamScheduleSyncResult.SessionExpired -> {
                    _uiState.update {
                        it.copy(
                            isAuthenticating = false,
                            authError = "门户会话校验失败，请重试",
                        )
                    }
                }
                is ExamScheduleSyncResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isAuthenticating = false,
                            authError = result.message,
                        )
                    }
                }
            }
        }
    }
}
