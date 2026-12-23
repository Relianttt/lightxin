package com.lightxin.feature.running.exercise.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lightxin.feature.running.data.RunningRepository
import com.lightxin.feature.running.exercise.domain.ExerciseCheckPoller
import com.lightxin.feature.running.exercise.domain.ExerciseQrPayload
import com.lightxin.feature.running.exercise.domain.PollOutcome
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class CheckPhase { POLLING, SUCCESS, TIMEOUT, ERROR }

data class ExerciseCheckUiState(
    val qrContent: String = "",
    val phase: CheckPhase = CheckPhase.POLLING,
    val remainingSeconds: Int = 60,
    val pollWarning: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class ExerciseCheckViewModel @Inject constructor(
    private val repository: RunningRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private var currentAutoId: String = savedStateHandle["autoId"] ?: ""
    private var currentMemberId: String = savedStateHandle["memberId"] ?: ""

    private val _uiState = MutableStateFlow(ExerciseCheckUiState())
    val uiState: StateFlow<ExerciseCheckUiState> = _uiState

    private var sessionJob: Job? = null

    init {
        if (currentAutoId.isNotBlank() && currentMemberId.isNotBlank()) {
            startSession()
        }
    }

    /** 双栏嵌入模式复用同一个 ViewModel 实例时，切换考勤任务需重新启动会话。 */
    fun load(autoId: String, memberId: String) {
        if (autoId == currentAutoId && memberId == currentMemberId && sessionJob?.isActive == true) {
            return
        }
        currentAutoId = autoId
        currentMemberId = memberId
        sessionJob?.cancel()
        _uiState.value = ExerciseCheckUiState()
        startSession()
    }

    /** 一轮打卡会话：参数非空保护 → 取消上一轮轮询 → 生成新 timestamp + 二维码 → 倒计时与轮询。 */
    private fun startSession() {
        sessionJob?.cancel()
        sessionJob = viewModelScope.launch {
            val studentCode = repository.currentStudentCode().trim()
            if (currentAutoId.isBlank() || currentMemberId.isBlank() || studentCode.isBlank()) {
                _uiState.update {
                    it.copy(
                        phase = CheckPhase.ERROR,
                        qrContent = "",
                        pollWarning = null,
                        errorMessage = "登录信息或任务参数缺失，请返回重试",
                    )
                }
                return@launch
            }

            // timestamp 本轮生成一次，二维码与轮询共用同一值（服务端匹配键）
            val timestamp = System.currentTimeMillis()
            val deadline = timestamp + TIMEOUT_MS
            _uiState.update {
                it.copy(
                    phase = CheckPhase.POLLING,
                    remainingSeconds = (TIMEOUT_MS / 1000L).toInt(),
                    pollWarning = null,
                    errorMessage = null,
                    qrContent = ExerciseQrPayload(
                        exerciseId = currentAutoId,
                        memberId = currentMemberId,
                        studentCode = studentCode,
                        timestamp = timestamp,
                    ).toJson(),
                )
            }
            coroutineScope {
                val countdownJob = launch { runCountdown(deadline) }
                try {
                    poll(timestamp, deadline)
                } finally {
                    countdownJob.cancel()
                }
            }
        }
    }

    private suspend fun runCountdown(deadline: Long) {
        while (true) {
            val remaining = ((deadline - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0)
            _uiState.update { it.copy(remainingSeconds = remaining) }
            if (remaining <= 0) return
            delay(COUNTDOWN_TICK_MS)
        }
    }

    private suspend fun poll(timestamp: Long, deadline: Long) {
        var consecutiveFailures = 0
        while (true) {
            val result = repository.pollQrcodeResult(timestamp)
            val success = if (result.isSuccess) {
                consecutiveFailures = 0
                if (_uiState.value.pollWarning != null) {
                    _uiState.update { it.copy(pollWarning = null) }
                }
                result.getOrDefault(false)
            } else {
                consecutiveFailures++
                if (consecutiveFailures >= WARNING_FAILURE_THRESHOLD) {
                    _uiState.update { it.copy(pollWarning = "网络波动，正在继续重试…") }
                }
                false
            }
            when (ExerciseCheckPoller.decide(success, System.currentTimeMillis(), deadline)) {
                PollOutcome.SUCCESS -> {
                    _uiState.update { it.copy(phase = CheckPhase.SUCCESS, pollWarning = null) }
                    return
                }
                PollOutcome.TIMEOUT -> {
                    _uiState.update { it.copy(phase = CheckPhase.TIMEOUT, remainingSeconds = 0, pollWarning = null) }
                    return
                }
                PollOutcome.CONTINUE -> delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun retry() {
        if (_uiState.value.phase == CheckPhase.SUCCESS) return
        startSession()
    }

    companion object {
        private const val POLL_INTERVAL_MS = 1500L
        private const val COUNTDOWN_TICK_MS = 1000L
        private const val TIMEOUT_MS = 60_000L
        private const val WARNING_FAILURE_THRESHOLD = 2
    }
}
