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
import com.lightxin.feature.exam.domain.isElectiveCourse
import com.lightxin.feature.exam.domain.summarizeElectives
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class ElectiveStateSnapshot(
    val catalog: ElectiveCatalog,
    val summary: ElectiveSummary,
    val fetchedAt: Long?,
)

@Singleton
class ElectiveRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val examRepository: ExamRepository,
    private val snapshotStore: SnapshotStore,
    private val accountSession: AccountSession,
    private val tokenManager: TokenManager,
) {
    private val gson = Gson()

    @Volatile
    private var cachedCatalog: ElectiveCatalog? = null

    private suspend fun currentAccount(): AccountContext? {
        val userCode = tokenManager.getUserCode().orEmpty().trim()
        if (userCode.isEmpty()) return null
        return AccountContext(userCode, accountSession.capture())
    }

    suspend fun loadCatalog(): ElectiveCatalog = cachedCatalog ?: withContext(Dispatchers.IO) {
        cachedCatalog ?: runCatching {
            context.assets.open("elective_catalog.json").bufferedReader().use { reader ->
                gson.fromJson(reader, ElectiveCatalog::class.java)
            }
        }.getOrNull()?.also { cachedCatalog = it } ?: ElectiveCatalog()
    }

    suspend fun readCachedState(): ElectiveStateSnapshot? {
        val account = currentAccount() ?: return null
        val catalog = loadCatalog()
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

    suspend fun refresh(knownYears: List<SchoolYear>? = null): Result<ElectiveStateSnapshot> {
        val account = currentAccount()
            ?: return Result.failure(Exception("登录信息已失效"))
        val catalog = loadCatalog()
        val index = ElectiveCatalogIndex(catalog)

        val years = knownYears?.takeIf { it.isNotEmpty() }
            ?: examRepository.getSchoolYears().getOrElse { return Result.failure(it) }
        val terms = examTermOptions(years)
        if (terms.isEmpty()) {
            val prefs = readPrefs(account)
            snapshotStore.write(account, SnapshotKeys.ElectiveRecords, TakenElectiveSnapshot())
            return Result.success(
                ElectiveStateSnapshot(
                    catalog = catalog,
                    summary = summarizeElectives(emptyList(), catalog, prefs),
                    fetchedAt = System.currentTimeMillis(),
                ),
            )
        }

        val limiter = Semaphore(4)
        val perTermResults = coroutineScope {
            terms.map { term ->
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
        }

        val succeeded = perTermResults.filter { it.isSuccess }
        if (succeeded.isEmpty()) {
            val firstError = perTermResults.firstNotNullOfOrNull { it.exceptionOrNull() }
                ?: Exception("获取公选课成绩失败")
            return Result.failure(firstError)
        }

        val allRaw = succeeded.flatMap { it.getOrDefault(emptyList()) }
        snapshotStore.write(account, SnapshotKeys.ElectiveRecords, TakenElectiveSnapshot(allRaw))
        val prefs = readPrefs(account)
        return Result.success(
            ElectiveStateSnapshot(
                catalog = catalog,
                summary = summarizeElectives(allRaw, catalog, prefs),
                fetchedAt = System.currentTimeMillis(),
            ),
        )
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
