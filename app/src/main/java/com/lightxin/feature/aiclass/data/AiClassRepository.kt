package com.lightxin.feature.aiclass.data

import android.net.Uri
import android.text.TextUtils
import android.util.Log
import com.lightxin.core.auth.TokenManager
import com.lightxin.core.database.SnapshotKeys
import com.lightxin.core.database.SnapshotStore
import com.lightxin.core.network.ApiConstants
import com.lightxin.core.network.FifOkHttpClient
import com.lightxin.core.network.FifOperation
import com.lightxin.core.network.FifRetrofit
import com.lightxin.core.network.FifSessionManager
import com.lightxin.core.network.IzuoyeRetrofit
import com.lightxin.feature.aiclass.domain.AiCourse
import com.lightxin.feature.aiclass.domain.AiQuiz
import com.lightxin.feature.aiclass.domain.AiClassQrPayload
import com.lightxin.feature.aiclass.domain.AiSignInInfo
import com.lightxin.feature.aiclass.domain.AiWorkingRecord
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.HttpException
import retrofit2.Retrofit
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val REPOSITORY_LOG_TAG = "AiClassRepo"
private const val WEBVIEW_REQUESTED_WITH = "com.lightxin"
private const val AICLASS_PRIMARY_REQUEST_TIMEOUT_MS = 12_000L
private const val AICLASS_SUPPLEMENT_REQUEST_TIMEOUT_MS = 6_000L
private const val AICLASS_TIMETABLE_REQUEST_TIMEOUT_MS = 5_000L

@Singleton
class AiClassRepository {
    private val api: AiClassApi
    private val izuoyeApi: IzuoyeApi
    private val fifSession: FifSessionManager
    private val cookieJar: CookieJar
    private val fifClient: OkHttpClient
    private val memory: AiClassMemoryStore
    private val snapshotStore: SnapshotStore?
    private val tokenManager: TokenManager?

    @Inject
    constructor(
        api: AiClassApi,
        izuoyeApi: IzuoyeApi,
        fifSession: FifSessionManager,
        cookieJar: CookieJar,
        @FifOkHttpClient fifClient: OkHttpClient,
        memory: AiClassMemoryStore,
        snapshotStore: SnapshotStore,
        tokenManager: TokenManager,
    ) {
        this.api = api
        this.izuoyeApi = izuoyeApi
        this.fifSession = fifSession
        this.cookieJar = cookieJar
        this.fifClient = fifClient
        this.memory = memory
        this.snapshotStore = snapshotStore
        this.tokenManager = tokenManager
    }

    internal constructor(
        api: AiClassApi,
        izuoyeApi: IzuoyeApi,
        fifSession: FifSessionManager,
        cookieJar: CookieJar,
        fifClient: OkHttpClient,
        memory: AiClassMemoryStore,
    ) {
        this.api = api
        this.izuoyeApi = izuoyeApi
        this.fifSession = fifSession
        this.cookieJar = cookieJar
        this.fifClient = fifClient
        this.memory = memory
        this.snapshotStore = null
        this.tokenManager = null
    }

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun resetFifSession() {
        memory.clear()
        clearJtzyCache()
        fifSession.clear()
        val store = snapshotStore ?: return
        val tokens = tokenManager ?: return
        runCatching {
            val account = tokens.account()
            if (account.userCode.isNotBlank()) {
                store.delete(account, SnapshotKeys.AiClassCourses)
            }
        }
    }

    /** 冷启动从本地 SnapshotStore 恢复课程快照到内存（不阻塞网络刷新）。 */
    suspend fun loadCachedCourses(): AiCourseSnapshot? {
        memory.snapshot().courses?.let { return it }
        val store = snapshotStore ?: return null
        val tokens = tokenManager ?: return null
        return runCatching {
            val account = tokens.account()
            if (account.userCode.isBlank()) return null
            val cached = store.read<AiCourseSnapshot>(
                account = account,
                key = SnapshotKeys.AiClassCourses,
                type = AiCourseSnapshot::class.java,
            )?.value ?: return null
            memory.seedCourses(account, cached)
            cached
        }.getOrNull()
    }

    private suspend fun persistCoursesSnapshot(snapshot: AiCourseSnapshot) {
        val store = snapshotStore ?: return
        val tokens = tokenManager ?: return
        runCatching {
            val account = tokens.account()
            if (account.userCode.isNotBlank()) {
                store.write(account, SnapshotKeys.AiClassCourses, snapshot)
            }
        }
    }

    /** 确保 FIF 会话有效，无效则自动 SSO */
    private suspend fun ensureSession(forceRefresh: Boolean = false): String {
        if (forceRefresh || !fifSession.isSessionValid()) {
            fifSession.performSso(forceRefresh = forceRefresh).getOrThrow()
        }
        return fifSession.buildAuthHeader()
    }

    /** 获取当前学期课程列表 */
    suspend fun getCourses(forceRefresh: Boolean = false): Result<List<AiCourse>> =
        memory.courses(if (forceRefresh) 0 else 300_000, ::fetchCourses).map { it.courses }

    suspend fun getWorkingRecord(forceRefresh: Boolean = false): Result<AiWorkingRecord?> =
        memory.working(if (forceRefresh) 0 else 20_000, ::fetchWorkingRecord)

    suspend fun warmUp(check: AiClassSessionCheck) {
        if (check != AiClassSessionCheck.Healthy) return
        val cached = memory.snapshot()
        val now = System.currentTimeMillis()
        coroutineScope {
            if (cached.coursesAt == null || now - cached.coursesAt >= 300_000 || com.lightxin.core.network.FifOperation.COURSES in cached.failures) {
                launch { getCourses() }
            }
            if (cached.workingAt == null || now - cached.workingAt >= 20_000 || com.lightxin.core.network.FifOperation.WORKING_RECORD in cached.failures) {
                launch { getWorkingRecord() }
            }
        }
    }

    private suspend fun fetchCourses(): Result<AiCourseSnapshot> {
        return try {
            val auth = ensureSession()
            val cachedTerm = memory.snapshot().courses
                ?.takeIf { it.termYear.isNotBlank() && it.term.isNotBlank() }
                ?: loadCachedCourses()?.takeIf { it.termYear.isNotBlank() && it.term.isNotBlank() }

            var termYear: String
            var term: String
            var primaryCourses: List<AiCourse>
            var supplementDeferred: kotlinx.coroutines.Deferred<Result<List<AiCourse>>>

            if (cachedTerm != null) {
                // 命中上次成功的 (termYear, term)：跳过 getTermList（省 1 次完整 RTT），直接并发主课程与补充课表
                termYear = cachedTerm.termYear
                term = cachedTerm.term
                supplementDeferred = backgroundScope.async {
                    fetchSupplementSafely(auth = auth, termYear = termYear, term = term)
                }
                primaryCourses = fetchPrimaryCourses(termYear, term, auth)
                if (primaryCourses.isEmpty()) {
                    // 主课程为空时回退查学期列表，确认是否跨学期
                    val resolved = resolveCurrentTerm(auth)
                    if (resolved != null && (resolved.first != termYear || resolved.second != term)) {
                        supplementDeferred.cancel()
                        termYear = resolved.first
                        term = resolved.second
                        supplementDeferred = backgroundScope.async {
                            fetchSupplementSafely(auth = auth, termYear = termYear, term = term)
                        }
                        primaryCourses = fetchPrimaryCourses(termYear, term, auth)
                    }
                }
            } else {
                val resolved = resolveCurrentTerm(auth)
                    ?: return Result.failure(Exception("无法获取当前学期"))
                termYear = resolved.first
                term = resolved.second
                supplementDeferred = backgroundScope.async {
                    fetchSupplementSafely(auth = auth, termYear = termYear, term = term)
                }
                primaryCourses = fetchPrimaryCourses(termYear, term, auth)
            }

            val primarySnapshot = AiCourseSnapshot(termYear, term, primaryCourses)
            persistCoursesSnapshot(primarySnapshot)

            // 主课程立刻返回上屏；补充课表（最长 5s）完成后异步合并写回内存与本地快照
            backgroundScope.launch {
                val supplementResult = supplementDeferred.await()
                val failure = supplementResult.exceptionOrNull()
                if (failure != null) {
                    if (failure.definitiveFifFailure() != null) {
                        runCatching { memory.recordFailure(FifOperation.COURSES, failure) }
                    }
                    return@launch
                }
                val supplementalCourses = supplementResult.getOrDefault(emptyList())
                if (supplementalCourses.isEmpty()) return@launch
                val merged = AiClassCourseMerger.mergeCourses(
                    primary = primaryCourses,
                    supplemental = supplementalCourses,
                    log = { message -> Log.i(REPOSITORY_LOG_TAG, message) },
                )
                val mergedSnapshot = AiCourseSnapshot(termYear, term, merged)
                runCatching { memory.updateMergedCourses(mergedSnapshot) }
                persistCoursesSnapshot(mergedSnapshot)
            }

            Result.success(primarySnapshot)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapError("获取课程列表", e), e))
        }
    }

    private suspend fun resolveCurrentTerm(auth: String): Pair<String, String>? {
        val termResp = api.getTermList(auth)
        val currentTerm = termResp.data?.dataList?.find { it.selected == "1" }
        val year = currentTerm?.year ?: return null
        val num = currentTerm.num ?: return null
        return year to num
    }

    private suspend fun fetchPrimaryCourses(termYear: String, term: String, auth: String): List<AiCourse> {
        val resp = api.getCourses(termYear, term, auth)
        val list = resp.data?.dataList.orEmpty()
        return list.map { item ->
            val classId = item.classId.orEmpty()
            val teachClassId = item.teachClassId.orEmpty().ifBlank { classId }
            val typeName = item.typeName.orEmpty().ifBlank {
                parseTypeName(
                    listOf(
                        item.className,
                        item.classNames,
                        item.classNameStr,
                    ).filterNotNull().joinToString(" "),
                )
            }
            AiCourse(
                stableId = buildCourseStableId(item),
                id = item.id.orEmpty(),
                code = item.code.orEmpty(),
                classId = classId,
                courseId = item.courseId.orEmpty(),
                courseRecordId = item.courseRecordId.orEmpty(),
                courseName = item.courseName.orEmpty(),
                teacherName = item.teacherName.orEmpty(),
                studentNum = item.studentNum ?: 0,
                teachClassId = teachClassId,
                cover = item.cover.orEmpty(),
                termYear = item.termYear.orEmpty().ifBlank { termYear },
                term = item.term.orEmpty().ifBlank { term },
                typeName = typeName,
            )
        }
    }

    private suspend fun fetchSupplementSafely(
        auth: String,
        termYear: String,
        term: String,
    ): Result<List<AiCourse>> = try {
        Result.success(loadTimetableSupplementCourses(auth = auth, termYear = termYear, term = term))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e.definitiveFifFailure() != null) {
            Result.failure(e)
        } else {
            Log.w(REPOSITORY_LOG_TAG, "loadTimetableSupplementCourses failed: ${e::class.simpleName}")
            Result.success(emptyList())
        }
    }

    /** 查询正在进行的课堂 */
    private suspend fun fetchWorkingRecord(): Result<AiWorkingRecord?> {
        return try {
            val auth = ensureSession()
            val studentId = fifSession.getStudentId().orEmpty()
            val resp = api.getWorkingCourseRecord(studentId, auth)
            val data = resp.data.orEmpty().firstOrNull()
            val courseRecordId = data?.courseRecordId?.takeIf { it.isNotBlank() }

            if (courseRecordId == null) {
                Result.success(null)
            } else {
                Result.success(
                    AiWorkingRecord(
                        courseRecordId = courseRecordId,
                        courseName = data.courseName.orEmpty(),
                        courseItemName = data.courseItemName.orEmpty(),
                        teachClassId = data.teachClassId
                            ?.takeIf { it.isNotBlank() }
                            ?: data.courseId.orEmpty(),
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapError("获取课堂状态", e), e))
        }
    }

    /** 查询签到信息 */
    suspend fun getSignInInfo(teachClassId: String, courseRecordId: String): Result<AiSignInInfo?> {
        return try {
            val auth = ensureSession()
            val studentId = fifSession.getStudentId().orEmpty()
            val resp = api.getSignInInfo(teachClassId, courseRecordId, studentId, auth)
            val data = resp.data
            val signId = data?.signId?.takeIf { it.isNotBlank() }

            if (signId == null) {
                Result.success(null)
            } else {
                Result.success(
                    AiSignInInfo(
                        signId = signId,
                        teacherName = data.teacherName.orEmpty(),
                        hasActiveSign = true,
                    ),
                )
            }
        } catch (e: Exception) {
            Result.failure(Exception(mapError("查询签到", e), e))
        }
    }

    /** 数字码签到 */
    suspend fun submitSignCode(signId: String, signCode: String): Result<String> {
        return try {
            val auth = ensureSession()
            val userName = fifSession.getUserName().orEmpty()
            val resp = api.submitSignCode(signId, userName, signCode, auth)

            if (resp.status == "success") {
                Result.success(resp.message ?: "签到成功")
            } else {
                Result.failure(Exception(resp.message ?: "签到失败"))
            }
        } catch (e: Exception) {
            Result.failure(Exception(mapError("签到", e), e))
        }
    }

    /** 查询课程测验列表 */
    suspend fun getQuizList(courseId: String): Result<List<AiQuiz>> {
        return try {
            val auth = ensureSession()
            val studentId = fifSession.getStudentId().orEmpty()
            val userId = fifSession.getMemberUserId().orEmpty()
            if (studentId.isBlank()) {
                return Result.failure(Exception("AI课堂身份不完整，请重新进入"))
            }

            val publishPaperList = if (userId.isBlank()) {
                emptyList()
            } else {
                val publishResult = withNetworkTimeout("获取测验列表", AICLASS_PRIMARY_REQUEST_TIMEOUT_MS) {
                    api.getPublishPaperListOfStudent(
                        courseId = courseId,
                        studentId = studentId,
                        userId = userId,
                        auth = auth,
                    )
                }
                val response = publishResult.getOrElse { error ->
                    val fallbackList = loadCoursePaperQuizList(courseId, studentId, auth)
                    return if (fallbackList.isNotEmpty()) {
                        Result.success(fallbackList)
                    } else {
                        Result.failure(error)
                    }
                }
                AiClassQuizParser.extractQuizzesFromCoursePaperInfo(response.data)
            }

            if (publishPaperList.isNotEmpty()) return Result.success(publishPaperList)

            val coursePaperList = loadCoursePaperQuizList(courseId, studentId, auth)

            when {
                coursePaperList.isNotEmpty() -> Result.success(coursePaperList)
                userId.isBlank() -> Result.failure(Exception("AI课堂身份不完整，请重新进入"))
                else -> Result.success(emptyList())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapError("获取测验列表", e), e))
        }
    }

    // ─── 作业相关 ───

    /** jtzy token 内存缓存 */
    private var cachedJtzy: String? = null
    private var cachedJtzyParams: JtzyParams? = null

    private data class JtzyParams(
        val cwId: String,
        val teachClassId: String,
        val schoolId: String,
        val userId: String,
        val teaCwId: String,
        val uid: String,
    )

    /** 获取课程作业列表 */
    suspend fun getHomeworkList(courseId: String, teachClassId: String): Result<List<com.lightxin.feature.aiclass.domain.AiHomework>> {
        return try {
            val auth = ensureSession()
            val userName = fifSession.getUserName().orEmpty()
            val resp = withNetworkTimeout("获取作业列表", AICLASS_PRIMARY_REQUEST_TIMEOUT_MS) {
                api.listStudentHomework(
                    courseId = courseId,
                    teachClassId = teachClassId,
                    userName = userName,
                    auth = auth,
                )
            }.getOrElse { error ->
                return Result.failure(error)
            }
            val items = resp.data?.dataList.orEmpty().flatMap { group ->
                group.fileList.orEmpty().map { item ->
                    com.lightxin.feature.aiclass.domain.AiHomework(
                        id = item.id.orEmpty(),
                        title = item.jobTitle.orEmpty(),
                        endTime = item.endTime.orEmpty(),
                        jobState = item.jobState.orEmpty(),
                        score = item.score.orEmpty(),
                    )
                }
            }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapError("获取作业列表", e), e))
        }
    }

    /** 获取jtzy token并缓存，返回解析后的参数 */
    private suspend fun ensureJtzy(cwId: String, teachClassId: String): Result<JtzyParams> {
        cachedJtzyParams?.let {
            if (cachedJtzy != null && it.cwId == cwId && it.teachClassId == teachClassId) {
                return Result.success(it)
            }
        }

        return try {
            val auth = ensureSession()
            val userName = fifSession.getUserName().orEmpty()
            val resp = api.getHomeworkDetailUrl(
                userName = userName,
                classId = teachClassId,
                cwId = cwId,
                auth = auth,
            )
            val url = resp.data ?: return Result.failure(Exception("获取作业详情入口失败"))

            // 从URL中解析参数
            val jtzy = extractParam(url, "jtzy") ?: return Result.failure(Exception("jtzy token 解析失败"))
            val schoolId = extractParam(url, "schoolId").orEmpty()
            val userId = extractParam(url, "userId").orEmpty()
            val teaCwId = extractParam(url, "cwId").orEmpty()
            val uid = extractParam(url, "uid").orEmpty()

            cachedJtzy = jtzy
            val params = JtzyParams(
                cwId = cwId,
                teachClassId = teachClassId,
                schoolId = schoolId,
                userId = userId,
                teaCwId = teaCwId,
                uid = uid,
            )
            cachedJtzyParams = params
            Result.success(params)
        } catch (e: Exception) {
            Result.failure(Exception(mapError("获取作业认证", e), e))
        }
    }

    /** 获取教师作业详情 */
    suspend fun getHomeworkDetail(cwId: String, teachClassId: String): Result<com.lightxin.feature.aiclass.domain.AiHomeworkDetail> {
        return try {
            val params = ensureJtzy(cwId, teachClassId).getOrThrow()
            val jtzy = cachedJtzy!!
            val resp = izuoyeApi.getTeaWorkDetail(
                schoolId = params.schoolId,
                userId = params.userId,
                teaCwId = params.teaCwId,
                uid = params.uid,
                classId = teachClassId,
                studentId = params.userId,
                jtzy = jtzy,
            )
            val data = resp.data ?: return Result.failure(Exception("作业详情为空"))
            Result.success(
                com.lightxin.feature.aiclass.domain.AiHomeworkDetail(
                    teaCwId = data.teaCwId.orEmpty(),
                    title = data.cwTitle.orEmpty(),
                    htmlContent = data.teaCwContent ?: data.showContent.orEmpty(),
                    startTime = data.cwStartTimeFormat.orEmpty(),
                    deadline = data.cwDeadlineFormat.orEmpty(),
                    teacherName = data.creatorUserName.orEmpty(),
                    cwDeadlineFormat = data.cwDeadlineFormat.orEmpty(),
                ),
            )
        } catch (e: Exception) {
            Result.failure(Exception(mapError("获取作业详情", e), e))
        }
    }

    /** 获取学生提交列表 */
    suspend fun getStuWorkList(cwId: String, teachClassId: String, cwDeadline: String = "", page: Int = 1): Result<List<com.lightxin.feature.aiclass.domain.AiStudentWork>> {
        return try {
            val params = ensureJtzy(cwId, teachClassId).getOrThrow()
            val jtzy = cachedJtzy!!
            val resp = izuoyeApi.getStuWorkList(
                schoolId = params.schoolId,
                userId = params.userId,
                teaCwId = params.teaCwId,
                classId = teachClassId,
                studentId = params.userId,
                currentPage = page.toString(),
                cwDeadline = cwDeadline,
                jtzy = jtzy,
            )
            val items = resp.data?.datalist.orEmpty().map { item ->
                com.lightxin.feature.aiclass.domain.AiStudentWork(
                    stuCwId = item.stuCwId ?: item.uid.orEmpty(),
                    studentName = item.studentName.orEmpty(),
                    showContent = item.showContent.orEmpty(),
                    cwStatus = item.cwStatus ?: 0,
                    correctStatus = item.correctStatus ?: 0,
                    score = item.score.orEmpty(),
                    submitTime = item.submitTimeFormat.orEmpty(),
                )
            }
            Result.success(items)
        } catch (e: Exception) {
            Result.failure(Exception(mapError("获取提交列表", e), e))
        }
    }

    /** 提交纯文本作业 */
    suspend fun submitHomework(cwId: String, teachClassId: String, textContent: String): Result<String> {
        return try {
            val params = ensureJtzy(cwId, teachClassId).getOrThrow()
            val jtzy = cachedJtzy!!

            // 获取 storageId（即 stuCwId）
            val storageResp = izuoyeApi.getStorageId(
                schoolId = params.schoolId,
                userId = params.userId,
                teaCwId = params.teaCwId,
                classId = teachClassId,
                jtzy = jtzy,
            )
            val stuCwId = storageResp.data ?: return Result.failure(Exception("获取提交ID失败"))

            // 包装为HTML并提交
            val htmlContent = toHtmlParagraph(textContent)
            val resp = izuoyeApi.submitWork(
                schoolId = params.schoolId,
                userId = params.userId,
                teaCwId = params.teaCwId,
                classId = teachClassId,
                stuCwId = stuCwId,
                showContent = htmlContent,
                jtzy = jtzy,
            )

            if (resp.code == 200 || resp.code == 0) {
                Result.success("提交成功")
            } else {
                Result.failure(Exception(resp.message ?: "提交失败"))
            }
        } catch (e: Exception) {
            Result.failure(Exception(mapError("提交作业", e), e))
        }
    }

    /** 清除jtzy缓存（切换作业时调用） */
    fun clearJtzyCache() {
        cachedJtzy = null
        cachedJtzyParams = null
    }

    private fun extractParam(url: String, key: String): String? {
        // 优先使用 Uri 解析，自动 URL decode；失败时再回退 regex
        runCatching { Uri.parse(url).getQueryParameter(key) }
            .getOrNull()
            ?.let { return it }
        val regex = Regex("[?&]$key=([^&]+)")
        return regex.find(url)?.groupValues?.get(1)
    }

    private fun toHtmlParagraph(text: String): String {
        val encoded = TextUtils.htmlEncode(text)
            .replace("\n", "<br/>")
        return "<p>$encoded</p>"
    }

    /**
     * 扫码签到：用二维码 token 调用 qrcodeHandler。
     * 该接口返回 302 跳转到成功页，不是 JSON。
     */
    suspend fun submitQrCode(payload: AiClassQrPayload): Result<String> = withContext(Dispatchers.IO) {
        try {
            Log.i(
                REPOSITORY_LOG_TAG,
                "submitQrCode start",
            )
            var auth = ensureSession()
            var attempt = executeQrCodeRequest(payload, auth)
            if (AiClassQrResultResolver.requiresSessionRefresh(attempt)) {
                Log.w(REPOSITORY_LOG_TAG, "qrcodeHandler redirected to loginManage, forcing SSO retry")
                auth = ensureSession(forceRefresh = true)
                attempt = executeQrCodeRequest(payload, auth)
            }

            AiClassQrResultResolver.resolveResult(attempt)
        } catch (e: Exception) {
            Log.e(REPOSITORY_LOG_TAG, "submitQrCode failed: ${e::class.simpleName}")
            Result.failure(Exception(mapError("扫码签到", e), e))
        }
    }

    private suspend fun buildQrHandlerUrl(payload: AiClassQrPayload): String {
        val rawValue = payload.rawValue.trim()
        val baseUrl = if (rawValue.toHttpUrlOrNull() != null) {
            rawValue
        } else {
            "${ApiConstants.BASE_FIF}/coursecenter-interaction/qrcodeV2/qrcodeHandler?token=${payload.token}&openTheWay=2"
        }
        return fifSession.appendQrLoginParams(baseUrl)
    }

    private suspend fun buildQrCookieHeader(url: String): String {
        val studentId = fifSession.getStudentId().orEmpty()
        val userName = fifSession.getUserName().orEmpty()
        val requestUrl = url.toHttpUrl()
        val mergedCookies = linkedMapOf<String, String>()

        cookieJar.loadForRequest(requestUrl).forEach { cookie ->
            mergedCookies[cookie.name] = cookie.value
        }
        if (studentId.isNotBlank()) {
            mergedCookies["id"] = studentId
            mergedCookies["studentId"] = studentId
        }
        if (userName.isNotBlank()) {
            mergedCookies["currentUserName"] = userName
        }

        return mergedCookies.entries.joinToString("; ") { (name, value) -> "$name=$value" }
    }

    private suspend fun executeQrCodeRequest(payload: AiClassQrPayload, auth: String): QrRequestResult {
        val url = buildQrHandlerUrl(payload)
        val cookieHeader = buildQrCookieHeader(url)

        val noRedirectClient = fifClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        val requestBuilder = Request.Builder()
            .url(url)
            .get()
            .header("authorization", auth)
            .header("Visit-Type", "mobile")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 10; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.0.0 Mobile Safari/537.36",
            )
            .header("X-Requested-With", WEBVIEW_REQUESTED_WITH)
            .header(
                "Accept",
                "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8",
            )
            .header("Upgrade-Insecure-Requests", "1")
        if (cookieHeader.isNotBlank()) {
            requestBuilder.header("Cookie", cookieHeader)
        }
        val request = requestBuilder.build()

        val response = noRedirectClient.newCall(request).execute()
        val code = response.code
        val location = response.header("Location").orEmpty()
        response.close()

        Log.i(
            REPOSITORY_LOG_TAG,
            "qrcodeHandler finished, httpCode=$code",
        )

        return QrRequestResult(
            code = code,
            location = location,
            requestUrl = url,
        )
    }

    private fun mapError(action: String, error: Exception): String {
        return when (error) {
            is HttpException -> when {
                error.code() == 401 -> "FIF 登录已失效，请重试"
                error.code() >= 500 -> "${action}接口暂时异常"
                else -> "${action}失败（HTTP ${error.code()}）"
            }
            is IOException -> "网络异常，请检查连接"
            else -> error.message ?: "${action}失败"
        }
    }

    private suspend fun <T> withNetworkTimeout(
        action: String,
        timeoutMs: Long,
        block: suspend () -> T,
    ): Result<T> {
        return try {
            Result.success(withTimeout(timeoutMs) { block() })
        } catch (e: TimeoutCancellationException) {
            Result.failure(Exception("${action}超时，请稍后重试", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapError(action, e), e))
        }
    }

    private suspend fun loadCoursePaperQuizList(
        courseId: String,
        studentId: String,
        auth: String,
    ): List<AiQuiz> {
        val response = withNetworkTimeout("获取测验补充信息", AICLASS_SUPPLEMENT_REQUEST_TIMEOUT_MS) {
            api.getPaperInCourseInfo(
                courseId = courseId,
                studentId = studentId,
                auth = auth,
            )
        }.getOrElse { error ->
            Log.w(REPOSITORY_LOG_TAG, "loadCoursePaperQuizList failed: ${error::class.simpleName}")
            return emptyList()
        }
        return AiClassQuizParser.extractQuizzesFromCoursePaperInfo(response.data)
    }

    private suspend fun loadTimetableSupplementCourses(
        auth: String,
        termYear: String,
        term: String,
    ): List<AiCourse> {
        val schoolId = fifSession.getSchoolId().orEmpty()
        val memberId = fifSession.getMemberUserId().orEmpty()
        if (schoolId.isBlank() || memberId.isBlank()) {
            Log.w(REPOSITORY_LOG_TAG, "loadTimetableSupplementCourses skipped: schoolId or memberId blank")
            return emptyList()
        }

        val response = withNetworkTimeout("获取AI课堂课表", AICLASS_TIMETABLE_REQUEST_TIMEOUT_MS) {
            api.getTimetableInfo(
                schoolId = schoolId,
                memberId = memberId,
                auth = auth,
            )
        }.getOrElse { error ->
            if (error.definitiveFifFailure() != null) throw error
            Log.w(REPOSITORY_LOG_TAG, "loadTimetableSupplementCourses failed: ${error::class.simpleName}")
            return emptyList()
        }
        val courses = extractTimetableCourses(
            element = response.data,
            termYear = termYear,
            term = term,
        )
        Log.i(REPOSITORY_LOG_TAG, "Timetable supplement: ${courses.size} courses loaded")
        return courses
    }
}

private fun buildCourseStableId(item: AiClassCourseResponse.CourseItem): String {
    return listOf(
        item.id,
        item.classId,
        item.teachClassId,
        item.courseId,
        item.courseRecordId,
        item.termYear,
        item.term,
        item.courseName,
        item.teacherName,
        item.typeName,
        item.className,
        item.classNames,
        item.classNameStr,
    ).filter { !it.isNullOrBlank() }
        .joinToString("|")
        .ifBlank { "course:${item.hashCode()}" }
}

private fun extractTimetableCourses(
    element: JsonElement?,
    termYear: String,
    term: String,
): List<AiCourse> {
    val results = LinkedHashMap<String, AiCourse>()

    fun walk(node: JsonElement?) {
        when {
            node == null || node.isJsonNull -> Unit
            node.isJsonArray -> node.asJsonArray.forEach(::walk)
            node.isJsonObject -> {
                val obj = node.asJsonObject
                obj.toTimetableCourseOrNull(termYear, term)?.let { course ->
                    // 同一 teachClassId 之下理论/实验是不同班次，key 带上 typeName 区分
                    val baseKey = course.teachClassId.ifBlank { course.classId }
                    val dedupKey = if (course.typeName.isNotBlank()) "$baseKey|${course.typeName}" else baseKey
                    results.putIfAbsent(dedupKey.ifBlank { course.stableId }, course)
                }
                obj.entrySet().forEach { (_, child) -> walk(child) }
            }
        }
    }

    walk(element)
    Log.i(REPOSITORY_LOG_TAG, "Timetable extraction done: ${results.size} courses found")
    return results.values.toList()
}

private fun JsonObject.toTimetableCourseOrNull(termYear: String, term: String): AiCourse? {
    val teachClassId = stringValue("classId", "classIds", "teachClassId", "id").trim()
    val courseName = stringValue("courseName", "courseItemName", "name", "title").trim()
    if (teachClassId.isBlank() || courseName.isBlank()) {
        return null
    }

    val className = stringValue("className", "classNames", "name", "classNameStr")
    val typeName = parseTypeName(className)
    val course = AiCourse(
        stableId = "",
        id = teachClassId,
        code = "",
        classId = teachClassId,
        courseId = teachClassId,
        courseRecordId = "",
        courseName = courseName,
        teacherName = stringValue("teacherName", "teacher").trim(),
        studentNum = 0,
        teachClassId = teachClassId,
        cover = "",
        termYear = termYear,
        term = term,
        typeName = typeName,
    )
    Log.i(
        REPOSITORY_LOG_TAG,
        "Timetable entry parsed: name=$courseName, teachClassId=$teachClassId, typeName=$typeName, className=$className",
    )
    return course.copy(stableId = buildCourseStableId(course))
}

@Module
@InstallIn(SingletonComponent::class)
object AiClassModule {

    @Provides
    @Singleton
    fun provideAiClassApi(@FifRetrofit retrofit: Retrofit): AiClassApi =
        retrofit.create(AiClassApi::class.java)

    @Provides
    @Singleton
    fun provideIzuoyeApi(@IzuoyeRetrofit retrofit: Retrofit): IzuoyeApi =
        retrofit.create(IzuoyeApi::class.java)
}
