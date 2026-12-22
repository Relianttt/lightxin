package com.lightxin.feature.home.domain

import com.lightxin.core.auth.AccountContext
import com.lightxin.core.auth.AccountSession
import com.lightxin.core.auth.TokenManager
import com.lightxin.core.database.SnapshotKeys
import com.lightxin.core.database.SnapshotStore
import com.lightxin.core.network.isAuthExpired
import com.lightxin.feature.aiclass.data.AiClassMemoryStore
import com.lightxin.feature.aiclass.data.AiClassRepository
import com.lightxin.feature.aiclass.data.AiClassSessionCheck
import com.lightxin.feature.aiclass.data.AiClassSessionGuard
import com.lightxin.feature.checkin.data.CheckinRepository
import com.lightxin.feature.checkin.domain.CheckinTask
import com.lightxin.feature.holiday.data.HolidayRepository
import com.lightxin.feature.holiday.domain.HolidayTask
import com.lightxin.feature.labor.data.LaborRepository
import com.lightxin.feature.labor.domain.HoursSummary
import com.lightxin.feature.running.data.RunningRepository
import com.lightxin.feature.running.domain.RunningDashboard
import com.lightxin.feature.schedule.domain.Course
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Source results are merged separately; cached courses never wait for check-in or extras. */
@Singleton
class HomeBootstrap {
    private val tokenManager: TokenManager
    private val courseLoader: TodayCourseLoader
    private val checkinRepository: CheckinRepository
    private val session: AccountSession
    private val runningRepository: RunningRepository?
    private val laborRepository: LaborRepository?
    private val holidayRepository: HolidayRepository?
    private val snapshotStore: SnapshotStore?
    private val aiClassSessionGuard: AiClassSessionGuard?
    private val aiClassRepository: AiClassRepository?
    private val aiClassMemory: AiClassMemoryStore?

    @Inject
    constructor(
        tokenManager: TokenManager,
        courseLoader: TodayCourseLoader,
        checkinRepository: CheckinRepository,
        session: AccountSession,
        runningRepository: RunningRepository,
        laborRepository: LaborRepository,
        holidayRepository: HolidayRepository,
        snapshotStore: SnapshotStore,
        aiClassSessionGuard: AiClassSessionGuard,
        aiClassRepository: AiClassRepository,
        aiClassMemory: AiClassMemoryStore,
    ) {
        this.tokenManager = tokenManager
        this.courseLoader = courseLoader
        this.checkinRepository = checkinRepository
        this.session = session
        this.runningRepository = runningRepository
        this.laborRepository = laborRepository
        this.holidayRepository = holidayRepository
        this.snapshotStore = snapshotStore
        this.aiClassSessionGuard = aiClassSessionGuard
        this.aiClassRepository = aiClassRepository
        this.aiClassMemory = aiClassMemory
    }

    /** 仅供单测使用的精简构造器（仅测课表与查寝启动链路）。 */
    internal constructor(
        tokenManager: TokenManager,
        courseLoader: TodayCourseLoader,
        checkinRepository: CheckinRepository,
        session: AccountSession,
    ) {
        this.tokenManager = tokenManager
        this.courseLoader = courseLoader
        this.checkinRepository = checkinRepository
        this.session = session
        this.runningRepository = null
        this.laborRepository = null
        this.holidayRepository = null
        this.snapshotStore = null
        this.aiClassSessionGuard = null
        this.aiClassRepository = null
        this.aiClassMemory = null
    }

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()
    private val _snapshot = MutableStateFlow<HomeBootstrapSnapshot?>(null)
    val snapshot: StateFlow<HomeBootstrapSnapshot?> = _snapshot.asStateFlow()
    private val loadMutex = Mutex()
    private var loaded = false
    private var generation = 0L
    private var courseJob: Job? = null

    suspend fun resetAfterRelogin() = loadMutex.withLock {
        generation++
        loaded = false
        courseJob?.cancel()
        _snapshot.value = null
    }

    suspend fun load() {
        loadMutex.withLock {
            if (loaded) return
            val account = tokenManager.account()
            if (account.userCode.isBlank() || tokenManager.getAccessToken().isNullOrBlank()) {
                _ready.value = true
                return
            }
            loaded = true
            val currentGeneration = generation
            _snapshot.value = HomeBootstrapSnapshot(userName = tokenManager.getUserName().orEmpty())

            // 先从本地 SnapshotStore 恢复运动进度与劳动工时，首帧直接画真实数据
            account.lease.scope.launch {
                val store = snapshotStore ?: return@launch
                launch {
                    val cached = runCatching {
                        store.read<RunningDashboard>(account, SnapshotKeys.RunningDashboard, RunningDashboard::class.java)
                    }.getOrNull()?.value
                    if (cached != null) {
                        update(account, currentGeneration) { current ->
                            if (current.runningLoaded) current else current.copy(runningProgress = cached)
                        }
                    }
                }
                launch {
                    val cached = runCatching {
                        store.read<HoursSummary>(account, SnapshotKeys.LaborSummary, HoursSummary::class.java)
                    }.getOrNull()?.value
                    if (cached != null) {
                        update(account, currentGeneration) { current ->
                            if (current.laborLoaded) current else current.copy(laborHours = cached)
                        }
                    }
                }
            }

            courseJob = account.lease.scope.launch {
                courseLoader.observe(account).collect { courses ->
                    update(account, currentGeneration) { it.copy(
                        todayCourses = courses.todayCourses, tomorrowFirstSection = courses.tomorrowFirstSection,
                        currentWeek = courses.currentWeek, todayKnown = courses.todayKnown, tomorrowKnown = courses.tomorrowKnown,
                        scheduleError = courses.error, scheduleLoaded = courses.todayKnown || courses.error != null,
                        scheduleSyncedAt = courses.lastSyncedAt,
                    ) }
                }
            }
            account.lease.scope.launch { refresh() }
            // AI 课堂预热提前到冷启动独立协程抢跑（不阻塞 Splash）
            account.lease.scope.launch { prewarmAiClass(account, currentGeneration) }
        }
    }

    suspend fun refresh() = coroutineScope {
        val account = tokenManager.account()
        val currentGeneration = loadMutex.withLock { generation }
        launch { courseLoader.refresh(account) }
        launch {
            val result = checkinRepository.getTasks(page = 1, pageSize = 5)
            val task = result.getOrNull()?.firstOrNull { !it.isSigned && it.isInOpenWindow }
            update(account, currentGeneration) { it.copy(nextUnsignedCheckin = task,
                checkinError = result.exceptionOrNull()?.message, checkinLoaded = true) }
        }
        runningRepository?.let { repo ->
            launch {
                val result = repo.getDashboard()
                val dashboard = result.getOrNull()
                if (dashboard != null) {
                    runCatching { snapshotStore?.write(account, SnapshotKeys.RunningDashboard, dashboard) }
                }
                update(account, currentGeneration) { current ->
                    current.copy(
                        runningProgress = dashboard ?: current.runningProgress,
                        runningError = result.exceptionOrNull()?.message,
                        runningLoaded = true,
                    )
                }
            }
        }
        laborRepository?.let { repo ->
            launch {
                val result = repo.getHoursSummary()
                val summary = result.getOrNull()
                if (summary != null) {
                    runCatching { snapshotStore?.write(account, SnapshotKeys.LaborSummary, summary) }
                }
                val authExpired = result.exceptionOrNull()?.isAuthExpired() == true
                update(account, currentGeneration) { current ->
                    current.copy(
                        laborHours = summary ?: current.laborHours,
                        laborError = result.exceptionOrNull()?.message,
                        laborLoaded = true,
                        laborAuthExpired = current.laborAuthExpired || authExpired,
                    )
                }
            }
        }
        holidayRepository?.let { repo ->
            launch {
                val result = repo.getFirstUnregistered()
                update(account, currentGeneration) { current ->
                    current.copy(
                        holidayTask = if (result.isSuccess) result.getOrNull() else current.holidayTask,
                        holidayError = result.exceptionOrNull()?.message,
                        holidayLoaded = true,
                    )
                }
            }
        }
    }

    private suspend fun prewarmAiClass(account: AccountContext, currentGeneration: Long) {
        val guard = aiClassSessionGuard ?: return
        val repo = aiClassRepository ?: return
        val memory = aiClassMemory ?: return
        try {
            val check = guard.checkOnLaunch()
            session.requireCurrent(account.lease)
            if (check == AiClassSessionCheck.Blocked) memory.markBlocked(account.lease)
            update(account, currentGeneration) { it.copy(aiClassCheck = check) }
            if (check == AiClassSessionCheck.Healthy) {
                try {
                    repo.warmUp(check)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Ordinary prewarm failures do not change login status.
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Keep prewarm silent on transient errors.
        }
    }

    private suspend fun update(account: AccountContext, version: Long, transform: (HomeBootstrapSnapshot) -> HomeBootstrapSnapshot) {
        loadMutex.withLock {
            if (version != generation || !session.isCurrent(account.lease)) return
            _snapshot.value = _snapshot.value?.let(transform)
            if (_snapshot.value?.scheduleLoaded == true) _ready.value = true
        }
    }
}

data class HomeBootstrapSnapshot(
    val userName: String,
    val todayCourses: List<Course> = emptyList(),
    val tomorrowFirstSection: Int? = null,
    val currentWeek: Int = 0,
    val nextUnsignedCheckin: CheckinTask? = null,
    val scheduleError: String? = null,
    val checkinError: String? = null,
    val scheduleLoaded: Boolean = false,
    val checkinLoaded: Boolean = false,
    val todayKnown: Boolean = false,
    val tomorrowKnown: Boolean = false,
    val scheduleSyncedAt: Long? = null,
    val runningProgress: RunningDashboard? = null,
    val runningLoaded: Boolean = false,
    val runningError: String? = null,
    val laborHours: HoursSummary? = null,
    val laborLoaded: Boolean = false,
    val laborError: String? = null,
    val laborAuthExpired: Boolean = false,
    val holidayTask: HolidayTask? = null,
    val holidayLoaded: Boolean = false,
    val holidayError: String? = null,
    val aiClassCheck: AiClassSessionCheck? = null,
)
