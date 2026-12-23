package com.lightxin.feature.exam.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lightxin.feature.exam.data.ElectiveRepository
import com.lightxin.feature.exam.domain.CatalogRecommendationItem
import com.lightxin.feature.exam.domain.ElectiveCatalog
import com.lightxin.feature.exam.domain.ElectiveCategory
import com.lightxin.feature.exam.domain.ElectiveSummary
import com.lightxin.feature.exam.domain.TakenElective
import com.lightxin.feature.exam.domain.buildCatalogRecommendations
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ElectiveTab { RECOMMEND, TAKEN }

enum class ElectiveFilter(val label: String) {
    ALL("全部"),
    ART("美育类"),
    ONLINE("网络共享课"),
    CAMPUS("校内线下"),
    SCIENCE("自然科学"),
    HUMANITIES("人文社科"),
    GENERAL("综合类"),
}

data class ElectiveCreditsUiState(
    val catalog: ElectiveCatalog = ElectiveCatalog(),
    val summary: ElectiveSummary? = null,
    val recommendations: List<CatalogRecommendationItem> = emptyList(),
    val activeTab: ElectiveTab = ElectiveTab.RECOMMEND,
    val activeFilter: ElectiveFilter = ElectiveFilter.ALL,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ElectiveCreditsViewModel @Inject constructor(
    private val repository: ElectiveRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ElectiveCreditsUiState())
    val uiState: StateFlow<ElectiveCreditsUiState> = _uiState

    init {
        loadInitial()
    }

    private fun loadInitial() {
        viewModelScope.launch {
            val cached = runCatching { repository.readCachedState() }.getOrNull()
            if (cached != null) {
                _uiState.update {
                    it.copy(
                        catalog = cached.catalog,
                        summary = cached.summary,
                        recommendations = buildCatalogRecommendations(cached.catalog, cached.summary),
                        isLoading = false,
                        error = null,
                    )
                }
            }
            refresh(silent = cached != null)
        }
    }

    fun refresh(silent: Boolean = false, forceCatalog: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !silent && it.summary == null,
                    isRefreshing = silent || it.summary != null,
                    error = if (it.summary == null) null else it.error,
                )
            }
            val result = repository.refresh(forceCatalogRefresh = forceCatalog)
            result.onSuccess { snap ->
                _uiState.update {
                    it.copy(
                        catalog = snap.catalog,
                        summary = snap.summary,
                        recommendations = buildCatalogRecommendations(snap.catalog, snap.summary),
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (it.summary == null) err.message ?: "加载公选课进度失败" else null,
                    )
                }
            }
        }
    }

    fun selectTab(tab: ElectiveTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectFilter(filter: ElectiveFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun toggleArtExempt() {
        val current = _uiState.value.summary ?: return
        viewModelScope.launch {
            val updated = repository.setArtExempt(!current.artExempt) ?: return@launch
            _uiState.update {
                it.copy(
                    catalog = updated.catalog,
                    summary = updated.summary,
                    recommendations = buildCatalogRecommendations(updated.catalog, updated.summary),
                )
            }
        }
    }

    fun updateCourseCategory(course: TakenElective, category: ElectiveCategory) {
        viewModelScope.launch {
            val updated = repository.setManualCategory(
                courseCode = course.courseCode,
                courseName = course.courseName,
                category = category,
            ) ?: return@launch
            _uiState.update {
                it.copy(
                    catalog = updated.catalog,
                    summary = updated.summary,
                    recommendations = buildCatalogRecommendations(updated.catalog, updated.summary),
                )
            }
        }
    }
}
