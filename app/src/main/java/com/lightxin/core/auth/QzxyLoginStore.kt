package com.lightxin.core.auth

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private val Context.qzxyLoginDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "qzxy_login")

/**
 * 趣智校园登录页“记住账号 / 记住密码”的落盘处，只服务预填。
 *
 * 与 [RememberedLoginStore] 分开存（DataStore `qzxy_login`、独立 KeyStore 别名），
 * 与趣智会话 `qzxy_session` 也分开：退出登录清会话不影响预填。
 * 密码加密方式与主 App 登录一致（AndroidKeyStore AES/GCM），见 [CredentialCipher]。
 */
@Singleton
class QzxyLoginStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val cipher = CredentialCipher(KEY_ALIAS)

    /** 上次登录的手机号；没存过为空串。 */
    suspend fun loadPhone(): String = withContext(Dispatchers.IO) {
        context.qzxyLoginDataStore.data.first()[KEY_PHONE].orEmpty()
    }

    /** 只有勾选过“记住密码”且能解密时才返回密码，否则 null */
    suspend fun loadPassword(): String? = withContext(Dispatchers.IO) {
        val prefs = context.qzxyLoginDataStore.data.first()
        if (prefs[KEY_REMEMBER] != true) return@withContext null
        val payload = prefs[KEY_ENCRYPTED_PASSWORD] ?: return@withContext null
        val password = runCatching { cipher.decrypt(payload) }
            .onFailure { Log.w(LOG_TAG, "已存密码解密失败，按未记住处理", it) }
            .getOrNull()
        if (password == null) {
            // 密钥被系统回收（换机 / 恢复备份）时清掉密文，别每次启动都白试一遍
            context.qzxyLoginDataStore.edit {
                it.remove(KEY_ENCRYPTED_PASSWORD)
                it[KEY_REMEMBER] = false
            }
        }
        password
    }

    /** 登录成功后只记手机号（短信验证码登录），不动已存的密码。 */
    suspend fun savePhone(phone: String) = withContext(Dispatchers.IO) {
        context.qzxyLoginDataStore.edit { it[KEY_PHONE] = phone }
    }

    /**
     * 密码登录成功后调用。手机号总是记住；密码只在勾选 [remember] 时加密落盘，
     * 未勾选则清掉旧密文（与主 App 登录页一致）。
     */
    suspend fun save(phone: String, password: String, remember: Boolean) = withContext(Dispatchers.IO) {
        val encrypted = if (remember && password.isNotBlank()) {
            runCatching { cipher.encrypt(password) }
                .onFailure { Log.w(LOG_TAG, "密码加密失败，本次不记住", it) }
                .getOrNull()
        } else {
            null
        }
        context.qzxyLoginDataStore.edit { prefs ->
            prefs[KEY_PHONE] = phone
            prefs[KEY_REMEMBER] = encrypted != null
            if (encrypted != null) {
                prefs[KEY_ENCRYPTED_PASSWORD] = encrypted
            } else {
                prefs.remove(KEY_ENCRYPTED_PASSWORD)
            }
        }
    }

    private companion object {
        val KEY_PHONE = stringPreferencesKey("saved_phone")
        val KEY_REMEMBER = booleanPreferencesKey("remember_password")
        val KEY_ENCRYPTED_PASSWORD = stringPreferencesKey("encrypted_password")
        const val KEY_ALIAS = "lightxin.qzxy_login"
        const val LOG_TAG = "QzxyLoginStore"
    }
}
