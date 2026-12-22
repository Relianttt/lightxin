package com.lightxin.feature.water

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.lightxin.feature.water.data.QzxyCrypto
import com.lightxin.feature.water.data.bt.QzxyFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.File
import java.net.URLDecoder

/**
 * 用本地抓包回放校验签名与字段集合。HAR 被 git 忽略，缺失时整测跳过。
 * 测试里不出现任何抓包中的真实值，只比对重算结果。
 */
class QzxyHarReplayTest {

    private val harFiles = listOf(
        "../HAR/趣智校园热水-20261215.har",
        "../HAR/趣智校园饮水抓包.har",
        "../HAR/趣智校园搜索设备.har",
    )

    @Test
    fun `回放抓包校验签名与字段集合`() {
        val files = harFiles.map(::File).filter { it.isFile }
        Assume.assumeTrue("本地没有趣智抓包，跳过", files.isNotEmpty())

        var checked = 0
        var newChecked = 0
        for (file in files) {
            val root = JsonParser.parseString(file.readText()).asJsonObject
            val entries = root.getAsJsonObject("log").getAsJsonArray("entries")
            for (element in entries) {
                val request = element.asJsonObject.getAsJsonObject("request")
                if (request.get("method").asString != "POST") continue
                val url = request.get("url").asString
                if (!url.contains("china-qzxy.cn")) continue
                val path = url.substringBefore('?')
                val ratePath = "/order/bluetooth/app/downRate/rateOrder"
                val uploadPath = "/order/bluetooth/app/upload/data"
                val signedFields = when {
                    path.endsWith(ratePath) -> QzxyCrypto.SIGNED_RATE_ORDER
                    path.endsWith(uploadPath) -> QzxyCrypto.SIGNED_UPLOAD_DATA
                    else -> continue
                }
                val expected = if (signedFields === QzxyCrypto.SIGNED_RATE_ORDER) RATE_ORDER_FIELDS else UPLOAD_DATA_FIELDS
                val fields = parseForm(request)
                assertEquals("字段集合不符：$path", expected, fields.keys)

                val payload = signedFields.associateWith { name ->
                    fields[name] ?: error("缺少签名字段 $name")
                }
                assertEquals(
                    "签名不符：$path",
                    fields.getValue("signature"),
                    QzxyCrypto.sign(fields.getValue("loginCode"), payload),
                )
                checked++
                newChecked++
                if (path.endsWith(ratePath)) {
                    val downData = element.asJsonObject
                        .getAsJsonObject("response")
                        .getAsJsonObject("content")
                        .get("text").asString
                        .let { JsonParser.parseString(it).asJsonObject }
                        .getAsJsonObject("data").get("downData").asString
                    assertEquals("费率整帧应解出 48 字节载荷", 48, QzxyFrame.ratePayload(downData).size)
                } else {
                    val xfData = fields.getValue("xfData")
                    val frame = QzxyFrame.decodeLine(xfData)
                        ?: error("xfData 不是合法的 0x85 应答帧")
                    assertEquals(QzxyFrame.RESPONSE, frame.direction)
                    assertEquals(QzxyFrame.CMD_COLLECT, frame.cmd)
                    assertEquals("上传整帧与载荷转换不一致", xfData, QzxyFrame.uploadXfData(frame.data))
                }
            }
        }

        Assume.assumeTrue("本地没有 6.5.31 新接口抓包，跳过", newChecked > 0)
        assertTrue("新接口回放应至少校验 2 条请求，实际 $checked", checked >= 2)
    }

    private fun parseForm(request: JsonObject): Map<String, String> {
        val text = request.getAsJsonObject("postData").get("text").asString
        return text.split('&').filter { it.isNotEmpty() }.associate { pair ->
            val idx = pair.indexOf('=')
            val name = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
            val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
            name to value
        }
    }

    private companion object {
        /** 拦截器补齐公共字段后的完整集合，见设计 §4.4。 */
        val RATE_ORDER_FIELDS = setOf(
            "accountId", "bigTypeId", "deviceId", "loginCode", "macAddress", "macType", "phoneSystem",
            "projectId", "protocolType", "randomNumber", "signature", "smallTypeId", "telPhone",
            "telephone", "userId", "version", "xfModel",
        )
        val UPLOAD_DATA_FIELDS = setOf(
            "accountId", "loginCode", "phoneSystem", "projectId", "protocolType", "randomNumber",
            "signature", "telPhone", "telephone", "userId", "version", "xfData",
        )
    }
}
