package com.lightxin.feature.exam.data

import android.content.Context
import com.google.gson.Gson
import com.lightxin.core.auth.AccountContext
import com.lightxin.core.auth.AccountSession
import com.lightxin.core.auth.TokenManager
import com.lightxin.core.database.SnapshotKeys
import com.lightxin.core.database.SnapshotStore
import com.lightxin.feature.exam.domain.ElectiveCatalog
import com.lightxin.feature.exam.domain.ElectiveCatalogIndex
import com.lightxin.feature.exam.domain.ElectiveCategory
import com.lightxin.feature.exam.domain.ElectivePrefs
import com.lightxin.feature.exam.domain.ElectiveSummary
import com.lightxin.feature.exam.domain.SchoolYear
import com.lightxin.feature.exam.domain.TakenElectiveRaw
import com.lightxin.feature.exam.domain.TakenElectiveSnapshot
import com.lightxin.feature.exam.domain.electiveCourseKey
import com.lightxin.feature.exam.domain.examTermOptions
import com.lightxin.feature.exam.domain.isArtExemptByProfile
import com.lightxin.feature.exam.domain.isElectiveCourse
import com.lightxin.feature.exam.domain.summarizeElectives
import com.lightxin.feature.leave.data.LeaveRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val CATALOG_TTL_MS = 24L * 60 * 60 * 1000

private val REMOTE_CATALOG_URLS = listOf(
    "https://raw.githubusercontent.com/Relianttt/lightxin/main/app/src/main/assets/elective_catalog.json",
    "https://cdn.jsdelivr.net/gh/Relianttt/lightxin@main/app/src/main/assets/elective_catalog.json",
)

internal suspend fun fetchFirstValidCatalog(
    urls: List<String>,
    fetcher: suspend (String) -> ElectiveCatalog?,
): ElectiveCatalog? = coroutineScope {
    if (urls.isEmpty()) return@coroutineScope null
    val results = Channel<ElectiveCatalog?>(capacity = urls.size)
    val jobs = urls.map { url ->
        launch {
            val catalog = runCatching { fetcher(url) }.getOrNull()
                ?.takeIf { it.courses.isNotEmpty() && it.totalRequired > 0 }
            results.trySend(catalog)
        }
    }
    var winner: ElectiveCatalog? = null
    repeat(urls.size) {
        val item = results.receive()
        if (item != null && winner == null) {
            winner = item
            jobs.forEach { it.cancel() }
            return@repeat
        }
    }
    results.close()
    winner
}

data class ElectiveStateSnapshot(
    val catalog: ElectiveCatalog,
    val summary: ElectiveSummary,
    val fetchedAt: Long?,
)

@Singleton
class ElectiveRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val examRepository: ExamRepository,
    private val leaveRepository: LeaveRepository,
    private val snapshotStore: SnapshotStore,
    private val accountSession: AccountSession,
    private val tokenManager: TokenManager,
) {
    private val gson = Gson()
    private val catalogHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedCatalog: ElectiveCatalog? = null

    @Volatile
    private var bundledCatalog: ElectiveCatalog? = null

    private suspend fun currentAccount(): AccountContext? {
        val userCode = tokenManager.getUserCode().orEmpty().trim()
        if (userCode.isEmpty()) return null
        return AccountContext(userCode, accountSession.capture())
    }

    private suspend fun loadBundledCatalog(): ElectiveCatalog = bundledCatalog ?: withContext(Dispatchers.IO) {
        bundledCatalog ?: runCatching {
            context.assets.open("elective_catalog.json").bufferedReader().use { reader ->
                gson.fromJson(reader, ElectiveCatalog::class.java)
            }
        }.getOrNull()?.also { bundledCatalog = it } ?: ElectiveCatalog()
    }

    suspend fun loadCatalog(account: AccountContext? = null): ElectiveCatalog {
        cachedCatalog?.let { return it }
        val resolvedAccount = account ?: currentAccount()
        if (resolvedAccount != null) {
            val remoteCached = runCatching {
                snapshotStore.read<ElectiveCatalog>(
                    account = resolvedAccount,
                    key = SnapshotKeys.ElectiveCatalog,
                    type = ElectiveCatalog::class.java,
                )?.value
            }.getOrNull()?.takeIf { it.courses.isNotEmpty() }
            if (remoteCached != null) {
                cachedCatalog = remoteCached
                return remoteCached
            }
        }
        return loadBundledCatalog().also { cachedCatalog = it }
    }

    private suspend fun refreshCatalogIfNeeded(
        account: AccountContext,
        force: Boolean,
    ): ElectiveCatalog {
        val cachedSnap = runCatching {
            snapshotStore.read<ElectiveCatalog>(
                account = account,
                key = SnapshotKeys.ElectiveCatalog,
                type = ElectiveCatalog::class.java,
            )
        }.getOrNull()
        val now = System.currentTimeMillis()
        val freshEnough = !force && cachedSnap != null && (now - cachedSnap.fetchedAt) < CATALOG_TTL_MS
        if (freshEnough && cachedSnap!!.value.courses.isNotEmpty()) {
            cachedCatalog = cachedSnap.value
            return cachedSnap.value
        }

        val remote = fetchFirstValidCatalog(REMOTE_CATALOG_URLS) { url ->
            withContext(Dispatchers.IO) {
                val request = Request.Builder().url(url).get().build()
                catalogHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string() ?: return@use null
                    gson.fromJson(body, ElectiveCatalog::class.java)
                }
            }
        }
        if (remote != null) {
            runCatching { snapshotStore.write(account, SnapshotKeys.ElectiveCatalog, remote) }
            cachedCatalog = remote
            return remote
        }
        return cachedSnap?.value?.takeIf { it.courses.isNotEmpty() }
            ?: loadBundledCatalog()
    }

    suspend fun readCachedState(): ElectiveStateSnapshot? {
        val account = currentAccount() ?: return null
        val catalog = loadCatalog(account)
        val recordsSnap = snapshotStore.read<TakenElectiveSnapshot>(
            account = account,
            key = SnapshotKeys.ElectiveRecords,
            type = TakenElectiveSnapshot::class.java,
        ) ?: return null
        val prefs = readPrefs(account)
        return ElectiveStateSnapshot(
            catalog = catalog,
            summary = summarizeElectives(recordsSnap.value.items, catalog, prefs),
            fetchedAt = recordsSnap.fetchedAt,
        )
    }

    suspend fun refresh(
        knownYears: List<SchoolYear>? = null,
        forceCatalogRefresh: Boolean = false,
    ): Result<ElectiveStateSnapshot> {
        val account = currentAccount()
            ?: return Result.failure(Exception("登录信息已失效"))

        return coroutineScope {
            val catalogDeferred = async { refreshCatalogIfNeeded(account, forceCatalogRefresh) }
            val prefsDeferred = async { resolveProfilePrefsIfNeeded(account) }
            val years = knownYears?.takeIf { it.isNotEmpty() }
                ?: examRepository.getSchoolYears().getOrElse {
                    catalogDeferred.cancel()
                    prefsDeferred.cancel()
                    return@coroutineScope Result.failure(it)
                }
            val catalog = catalogDeferred.await()
            val index = ElectiveCatalogIndex(catalog)

            val terms = examTermOptions(years)
            if (terms.isEmpty()) {
                val prefs = prefsDeferred.await()
                snapshotStore.write(account, SnapshotKeys.ElectiveRecords, TakenElectiveSnapshot())
                return@coroutineScope Result.success(
                    ElectiveStateSnapshot(
                        catalog = catalog,
                        summary = summarizeElectives(emptyList(), catalog, prefs),
                        fetchedAt = System.currentTimeMillis(),
                    ),
                )
            }

            val limiter = Semaphore(4)
            val perTermResults = terms.map { term ->
                async {
                    limiter.withPermit {
                        val parts = term.value.split('|', limit = 2)
                        val year = parts[0]
                        val semester = parts.getOrElse(1) { "1" }
                        val shortLabel = "${year}-${year.toIntOrNull()?.plus(1) ?: year} ${if (semester == "1") "①" else "②"}"
                        examRepository.getExamScores(year, semester).map { scores ->
                            scores.filter { isElectiveCourse(it, index) }.map { score ->
                                TakenElectiveRaw(
                                    courseCode = score.courseCode,
                                    courseName = score.courseName,
                                    department = score.department,
                                    credit = score.credit,
                                    score = score.score,
                                    gpa = score.gpa,
                                    category = score.category,
                                    termLabel = shortLabel,
                                    termSortKey = term.sortKey,
                                )
                            }
                        }
                    }
                }
            }.awaitAll()

            val succeeded = perTermResults.filter { it.isSuccess }
            if (succeeded.isEmpty()) {
                prefsDeferred.cancel()
                val firstError = perTermResults.firstNotNullOfOrNull { it.exceptionOrNull() }
                    ?: Exception("获取公选课成绩失败")
                return@coroutineScope Result.failure(firstError)
            }

            val allRaw = succeeded.flatMap { it.getOrDefault(emptyList()) }
            snapshotStore.write(account, SnapshotKeys.ElectiveRecords, TakenElectiveSnapshot(allRaw))
            val prefs = prefsDeferred.await()
            Result.success(
                ElectiveStateSnapshot(
                    catalog = catalog,
                    summary = summarizeElectives(allRaw, catalog, prefs),
                    fetchedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    private suspend fun resolveProfilePrefsIfNeeded(account: AccountContext): ElectivePrefs {
        val current = readPrefs(account)
        if (current.profileResolved) return current
        val defaults = runCatching {
            val defId = leaveRepository.getDefinitionId().getOrNull() ?: return@runCatching null
            leaveRepository.getDefaults(defId).getOrNull()
        }.getOrNull() ?: return current

        val className = defaults.get("bjmc")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty().trim()
        val collegeName = defaults.get("yxmc")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty().trim()
        if (className.isBlank() && collegeName.isBlank()) return current

        val updated = current.copy(
            artExempt = isArtExemptByProfile(className, collegeName),
            profileResolved = true,
            className = className,
            collegeName = collegeName,
        )
        runCatching { snapshotStore.write(account, SnapshotKeys.ElectivePrefs, updated) }
        return updated
    }

    suspend fun setArtExempt(exempt: Boolean): ElectiveStateSnapshot? {
        val account = currentAccount() ?: return null
        val updated = readPrefs(account).copy(artExempt = exempt)
        snapshotStore.write(account, SnapshotKeys.ElectivePrefs, updated)
        return readCachedState()
    }

    suspend fun setManualCategory(courseCode: String, courseName: String, category: ElectiveCategory): ElectiveStateSnapshot? {
        val account = currentAccount() ?: return null
        val key = electiveCourseKey(courseCode, courseName)
        if (key.isEmpty()) return readCachedState()
        val current = readPrefs(account)
        val overrides = current.categoryOverrides.toMutableMap()
        if (category == ElectiveCategory.UNCLASSIFIED) {
            overrides.remove(key)
        } else {
            overrides[key] = category.label
        }
        snapshotStore.write(account, SnapshotKeys.ElectivePrefs, current.copy(categoryOverrides = overrides))
        return readCachedState()
    }

    private suspend fun readPrefs(account: AccountContext): ElectivePrefs {
        return snapshotStore.read<ElectivePrefs>(
            account = account,
            key = SnapshotKeys.ElectivePrefs,
            type = ElectivePrefs::class.java,
        )?.value ?: ElectivePrefs()
    }
}
