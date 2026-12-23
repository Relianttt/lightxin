package com.lightxin.feature.exam.data

import androidx.annotation.Keep
import com.google.gson.Gson
import com.lightxin.core.auth.AccountContext
import com.lightxin.core.auth.AccountSession
import com.lightxin.core.auth.CasDesCipher
import com.lightxin.core.auth.TokenManager
import com.lightxin.core.database.SnapshotKeys
import com.lightxin.core.database.SnapshotStore
import com.lightxin.feature.exam.domain.ExamScheduleItem
import com.lightxin.feature.exam.domain.ExamScheduleSnapshot
import com.lightxin.feature.exam.domain.PortalSessionSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val PORTAL_EXAM_PAGE_URL =
    "https://in.aiit.edu.cn/zhxy-portal/service-hall/student/exam-info.do"
private const val PORTAL_EXAM_API_URL =
    "https://in.aiit.edu.cn/zhxy-portal/portal/selectExamInformation.do"
private const val CAS_LOGIN_BASE_URL =
    "https://in.aiit.edu.cn/uaac-server/login"

private val LT_REGEX = Regex("""name="lt"\s+value="([^"]+)"""")
private val EXECUTION_REGEX = Regex("""name="execution"\s+value="([^"]+)"""")
private val FORM_ACTION_REGEX = Regex("""<form[^>]*id="loginForm"[^>]*action="([^"]+)"""")
private val TIP_ERROR_REGEX = Regex("""id="tip"[^>]*>([^<]+)<""")

@Keep
private data class PortalExamResponse(
    val flag: Boolean? = null,
    val result: String? = null,
    val rows: List<PortalExamRow>? = null,
    val data: PortalExamTerm? = null,
)

@Keep
private data class PortalExamTerm(
    val xn: String? = null,
    val xq: String? = null,
)

@Keep
private data class PortalExamRow(
    val ksrq: String? = null,
    val bjxx: String? = null,
    val xq: String? = null,
    val ksdd: String? = null,
    val kszwh: String? = null,
    val kcmc: String? = null,
    val ksmc: String? = null,
)

sealed interface ExamScheduleSyncResult {
    data class Success(val snapshot: ExamScheduleSnapshot) : ExamScheduleSyncResult
    data object SessionExpired : ExamScheduleSyncResult
    data class Failure(val message: String) : ExamScheduleSyncResult
}

@Singleton
class ExamScheduleRepository @Inject constructor(
    private val snapshotStore: SnapshotStore,
    private val accountSession: AccountSession,
    private val tokenManager: TokenManager,
) {
    private val gson = Gson()
    private val _scheduleFlow = MutableStateFlow<ExamScheduleSnapshot?>(null)
    val scheduleFlow: StateFlow<ExamScheduleSnapshot?> = _scheduleFlow.asStateFlow()
    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    private suspend fun currentAccount(): AccountContext? {
        val userCode = tokenManager.getUserCode().orEmpty().trim()
        if (userCode.isEmpty()) return null
        return AccountContext(userCode, accountSession.capture())
    }

    suspend fun readCachedSchedule(): ExamScheduleSnapshot? {
        val account = currentAccount() ?: return null
        val cached = runCatching {
            snapshotStore.read<ExamScheduleSnapshot>(
                account = account,
                key = SnapshotKeys.ExamSchedule,
                type = ExamScheduleSnapshot::class.java,
            )?.value
        }.getOrNull()
        if (cached != null) {
            _scheduleFlow.value = cached
        }
        return cached
    }

    /** 登录页主登录成功后后台异步预热门户会话与考试安排，绝不阻塞登录。 */
    fun warmUpAfterLoginAsync(userCode: String, password: String) {
        if (userCode.isBlank() || password.isBlank()) return
        val lease = accountSession.capture()
        lease.scope.launch {
            runCatching {
                val account = AccountContext(userCode.trim(), lease)
                val jsessionId = performCasLogin(userCode.trim(), password).getOrNull() ?: return@launch
                snapshotStore.write(account, SnapshotKeys.PortalSession, PortalSessionSnapshot(jsessionId))
                val outcome = fetchScheduleWithSession(jsessionId)
                if (outcome is ExamScheduleSyncResult.Success) {
                    snapshotStore.write(account, SnapshotKeys.ExamSchedule, outcome.snapshot)
                    _scheduleFlow.value = outcome.snapshot
                }
            }
        }
    }

    /** 使用已保存的门户 JSESSIONID 刷新考试安排；无会话或已过期返回 SessionExpired。 */
    suspend fun refreshWithStoredSession(): ExamScheduleSyncResult {
        val account = currentAccount()
            ?: return ExamScheduleSyncResult.Failure("登录信息已失效")
        val jsessionId = runCatching {
            snapshotStore.read<PortalSessionSnapshot>(
                account = account,
                key = SnapshotKeys.PortalSession,
                type = PortalSessionSnapshot::class.java,
            )?.value?.jsessionId.orEmpty()
        }.getOrDefault("")

        if (jsessionId.isBlank()) {
            return ExamScheduleSyncResult.SessionExpired
        }

        val outcome = fetchScheduleWithSession(jsessionId)
        if (outcome is ExamScheduleSyncResult.Success) {
            runCatching { snapshotStore.write(account, SnapshotKeys.ExamSchedule, outcome.snapshot) }
            _scheduleFlow.value = outcome.snapshot
        } else if (outcome is ExamScheduleSyncResult.SessionExpired) {
            runCatching { snapshotStore.delete(account, SnapshotKeys.PortalSession) }
        }
        return outcome
    }

    /** 用户在考试安排页输入一次密码后，换取新 JSESSIONID 并立即拉取最新考试安排。 */
    suspend fun syncWithPassword(password: String): ExamScheduleSyncResult {
        val account = currentAccount()
            ?: return ExamScheduleSyncResult.Failure("登录信息已失效")
        if (password.isBlank()) {
            return ExamScheduleSyncResult.Failure("请输入统一身份认证密码")
        }

        val loginResult = performCasLogin(account.userCode, password)
        val jsessionId = loginResult.getOrElse {
            return ExamScheduleSyncResult.Failure(it.message ?: "门户认证失败")
        }
        runCatching {
            snapshotStore.write(account, SnapshotKeys.PortalSession, PortalSessionSnapshot(jsessionId))
        }

        val outcome = fetchScheduleWithSession(jsessionId)
        if (outcome is ExamScheduleSyncResult.Success) {
            runCatching { snapshotStore.write(account, SnapshotKeys.ExamSchedule, outcome.snapshot) }
            _scheduleFlow.value = outcome.snapshot
        }
        return outcome
    }

    private suspend fun performCasLogin(userCode: String, password: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cookieJar = InMemoryCookieJar()
                val casClient = OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .cookieJar(cookieJar)
                    .followRedirects(true)
                    .build()

                val serviceEncoded = URLEncoder.encode(PORTAL_EXAM_PAGE_URL, "UTF-8")
                val loginPageUrl = "$CAS_LOGIN_BASE_URL?service=$serviceEncoded"
                val loginHtml = casClient.newCall(
                    Request.Builder().url(loginPageUrl).get().build(),
                ).execute().use { resp ->
                    if (!resp.isSuccessful) error("门户认证服务暂不可用（HTTP ${resp.code}）")
                    resp.body?.string().orEmpty()
                }

                val lt = LT_REGEX.find(loginHtml)?.groupValues?.get(1)
                    ?: error("无法解析门户登录令牌")
                val execution = EXECUTION_REGEX.find(loginHtml)?.groupValues?.get(1) ?: "e1s1"
                val actionPath = FORM_ACTION_REGEX.find(loginHtml)?.groupValues?.get(1)
                val postUrl = when {
                    actionPath.isNullOrBlank() -> loginPageUrl
                    actionPath.startsWith("http") -> actionPath
                    else -> "https://in.aiit.edu.cn$actionPath"
                }

                val encryptedPwd = CasDesCipher.encryptPortalPassword(password)
                val body = FormBody.Builder()
                    .add("lt", lt)
                    .add("execution", execution)
                    .add("_eventId", "submit")
                    .add("platform", "")
                    .add("isRemember", "")
                    .add("loginType", "LOGINNAME")
                    .add("username", userCode)
                    .add("password", encryptedPwd)
                    .build()

                val postRespBody = casClient.newCall(
                    Request.Builder()
                        .url(postUrl)
                        .header("Referer", loginPageUrl)
                        .post(body)
                        .build(),
                ).execute().use { resp ->
                    resp.body?.string().orEmpty()
                }

                val portalCookie = cookieJar.findPortalJSessionId()
                if (!portalCookie.isNullOrBlank()) {
                    return@runCatching portalCookie
                }

                val tip = TIP_ERROR_REGEX.find(postRespBody)?.groupValues?.get(1)?.trim()
                if (!tip.isNullOrBlank()) {
                    error(tip)
                }
                error("门户认证未通过，请核对密码")
            }
        }

    private suspend fun fetchScheduleWithSession(jsessionId: String): ExamScheduleSyncResult =
        withContext(Dispatchers.IO) {
            try {
                val url = "$PORTAL_EXAM_API_URL?_=${System.currentTimeMillis()}"
                val request = Request.Builder()
                    .url(url)
                    .header("Cookie", "JSESSIONID=$jsessionId")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("Referer", PORTAL_EXAM_PAGE_URL)
                    .get()
                    .build()

                apiClient.newCall(request).execute().use { resp ->
                    if (resp.code == 302 || resp.code == 401 || resp.code == 403 || resp.code == 500) {
                        return@withContext ExamScheduleSyncResult.SessionExpired
                    }
                    if (!resp.isSuccessful) {
                        return@withContext ExamScheduleSyncResult.Failure("查询考试安排失败（HTTP ${resp.code}）")
                    }
                    val body = resp.body?.string().orEmpty().trim()
                    if (!body.startsWith("{")) {
                        return@withContext ExamScheduleSyncResult.SessionExpired
                    }
                    val parsed = runCatching {
                        gson.fromJson(body, PortalExamResponse::class.java)
                    }.getOrNull() ?: return@withContext ExamScheduleSyncResult.SessionExpired

                    if (parsed.flag != true) {
                        return@withContext ExamScheduleSyncResult.SessionExpired
                    }

                    val items = parsed.rows.orEmpty().map { row ->
                        ExamScheduleItem(
                            courseName = row.kcmc.orEmpty().trim(),
                            examName = row.ksmc.orEmpty().trim(),
                            timeRaw = row.ksrq.orEmpty().trim(),
                            campus = row.xq.orEmpty().trim(),
                            room = row.ksdd.orEmpty().trim(),
                            seatNumber = row.kszwh.orEmpty().trim(),
                            classes = row.bjxx.orEmpty().trim(),
                        )
                    }
                    ExamScheduleSyncResult.Success(
                        ExamScheduleSnapshot(
                            schoolYear = parsed.data?.xn.orEmpty().trim(),
                            semester = parsed.data?.xq.orEmpty().trim(),
                            items = items,
                        ),
                    )
                }
            } catch (_: IOException) {
                ExamScheduleSyncResult.Failure("网络异常，请检查连接")
            } catch (e: Exception) {
                ExamScheduleSyncResult.Failure(e.message ?: "获取考试安排失败")
            }
        }
}

private class InMemoryCookieJar : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        for (cookie in cookies) {
            this.cookies.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
            this.cookies.add(cookie)
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        return cookies.filter { it.matches(url) }
    }

    @Synchronized
    fun findPortalJSessionId(): String? {
        return cookies.lastOrNull {
            it.name.equals("JSESSIONID", ignoreCase = true) && it.path.startsWith("/zhxy-portal")
        }?.value
    }
}
