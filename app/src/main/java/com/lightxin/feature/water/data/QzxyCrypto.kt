package com.lightxin.feature.water.data

import java.security.MessageDigest

/**
 * 趣智校园签名工具。双层 md5 结构不变；6.5.31 新接口换用与 `signParams1` 一致的新外层密钥。
 */
object QzxyCrypto {

    /**
     * 6.5.31 起新接口用 `signParams1`：外层层密钥换成 sign-quzhi-*（另一把 signParams2 密钥未用到）。
     * 来源：官方 6.5.31 APK 的 libklcxkjencry.so 运行期 signParams1 调用与抓包回放。
     */
    private const val SIGN_KEY = "sign-quzhi-d773120e929945b0d1c111e2d6bcf4c3"
    private const val SMS_SECRET_SALT = "klcx"

    /** 32 位小写十六进制。 */
    fun md5Hex(s: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8))
        val out = StringBuilder(digest.size * 2)
        for (b in digest) {
            out.append(HEX[(b.toInt() shr 4) and 0x0F])
            out.append(HEX[b.toInt() and 0x0F])
        }
        return out.toString()
    }

    /** 密码摘要：取 md5 后 10 位大写。 */
    fun passwordDigest(plain: String): String = md5Hex(plain).takeLast(10).uppercase()

    /** 短信验证码 secret：手机号前 3 位 + 后 4 位 + "klcx" 的 md5。 */
    fun smsSecret(phone: String): String = md5Hex(phone.take(3) + phone.takeLast(4) + SMS_SECRET_SALT)

    /**
     * 签名。参与签名的字段是**硬编码白名单**，由调用方传入（见 [SIGNED_RATE_ORDER] 等），
     * 不是"全部参数升序"，因此不能把其它字段拼进来。
     */
    fun sign(loginCode: String, fields: Map<String, String>): String {
        val raw = StringBuilder()
        for (key in fields.keys.sorted()) raw.append(key).append(fields.getValue(key))
        val first = md5Hex(raw.toString() + "&key=" + loginCode)
        return md5Hex(first + "&key=" + SIGN_KEY)
    }

    /** 各接口参与签名的字段白名单（报告 §9.8、§9.10）。 */
    val SIGNED_RATE_ORDER = listOf("deviceId", "randomNumber", "telephone", "xfModel")
    val SIGNED_UPLOAD_DATA = listOf("loginCode", "telephone", "xfData")
    val SIGNED_UPLOAD_FAIL = listOf("consumeDate", "loginCode", "telephone")

    private val HEX = "0123456789abcdef".toCharArray()
}
