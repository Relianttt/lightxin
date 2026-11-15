package com.lightxin.feature.water

import com.lightxin.feature.water.data.QzxyException
import com.lightxin.feature.water.data.bt.Frame
import com.lightxin.feature.water.data.bt.QzxyFrame
import com.lightxin.feature.water.data.bt.hexToBytes
import com.lightxin.feature.water.data.bt.toHexLower
import com.lightxin.feature.water.domain.ActiveOrder
import com.lightxin.feature.water.domain.DeviceStatus
import com.lightxin.feature.water.domain.RateOrderInfo
import com.lightxin.feature.water.domain.RecentDevice
import com.lightxin.feature.water.domain.SettleResult
import com.lightxin.feature.water.domain.SettleOutcome
import com.lightxin.feature.water.domain.StartOutcome
import com.lightxin.feature.water.domain.WaterDevice
import com.lightxin.feature.water.domain.WaterOrderApi
import com.lightxin.feature.water.domain.WaterOrderRunner
import com.lightxin.feature.water.domain.WaterOrderStore
import com.lightxin.feature.water.domain.WaterTransport
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterOrderRunnerTest {

    private val device = WaterDevice(
        deviceId = 915,
        deviceName = "热水表测试",
        bigTypeId = WaterDevice.TYPE_HOT_WATER,
        smallTypeId = 57,
        macAddress = "C4:7F:0E:26:9C:B1",
        communicationTypeId = 0,
        isUse = 1,
    )

    @Test
    fun `正常开阀再结算`() = runBlocking {
        val transport = FakeTransport()
        transport.statusPool += statusPayload(state = 0, random = "69020000")
        transport.statusPool += statusPayload(state = 1, random = "254e0000")
        transport.statusPool += statusPayload(state = 0)
        val api = FakeApi()
        val store = FakeStore()
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

        val started = runner.start(device)
        assertEquals(StartOutcome.Running, started.getOrThrow())
        assertEquals(1, api.rateCalls.size)
        assertEquals("69020000", api.rateCalls.single().second.randomNumber)
        assertTrue(store.activeOrder!!.opened)
        assertEquals(0, transport.closeCount)

        val rateFrame = transport.requests.single { it.first == QzxyFrame.CMD_RATE }
        assertArrayEquals(hexToBytes(DOWN_DATA.lowercase()), rateFrame.second)

        val settled = runner.settle(device)
        val result = (settled.getOrThrow() as SettleOutcome.Settled).result
        assertEquals(110L, result.consumeMoneyLi)
        assertNull(store.activeOrder)
        assertEquals(1, store.recentDevices.size)
        assertEquals(1, transport.closeCount)

        // 上传用的是结算时那次 0x23 的 randomNumber，不是开阀那次
        assertEquals("10", api.uploadCalls.single().protocolType)
        assertEquals("254e0000", api.uploadCalls.single().randomNumber)
        assertEquals(XF_DATA.toHexLower(), api.uploadCalls.single().xfData)
        val ack = transport.requests.single { it.first == QzxyFrame.CMD_ACK }
        assertArrayEquals(QzxyFrame.ackPayload(XF_DATA), ack.second)
    }

    @Test
    fun `设备被他人使用时不调用下单`() = runBlocking {
        val transport = FakeTransport()
        transport.statusPool += statusPayload(state = 1, acct = 0x1111)
        val api = FakeApi()
        val store = FakeStore()
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

        val result = runner.start(device)
        assertEquals("设备使用中", result.exceptionOrNull()?.message)
        assertTrue(api.rateCalls.isEmpty())
        assertNull(store.activeOrder)
        assertEquals(1, transport.closeCount)
    }

    @Test
    fun `失败后保留最近一次 0x23 载荷供诊断`() = runBlocking {
        val transport = FakeTransport()
        val busy = statusPayload(state = 1, acct = 0x1111)
        transport.statusPool += busy
        val runner = WaterOrderRunner(UnusedTransport, transport, FakeApi(), FakeStore())

        assertTrue(runner.start(device).isFailure)
        assertArrayEquals(busy, runner.lastStatusPayload)
    }

    @Test
    fun `写费率失败时撤销并清掉未结算单`() = runBlocking {
        val transport = FakeTransport()
        transport.statusPool += statusPayload(state = 0)
        transport.failCommands += QzxyFrame.CMD_RATE
        val api = FakeApi()
        val store = FakeStore()
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

        val result = runner.start(device)
        assertEquals("开阀失败，已撤销", result.exceptionOrNull()?.message)
        assertEquals(listOf(RATE_CONSUME_DATE), api.failCalls)
        assertNull(store.activeOrder)
        assertEquals(1, transport.closeCount)
    }

    @Test
    fun `撤销也失败时保留未结算单`() = runBlocking {
        val transport = FakeTransport()
        transport.statusPool += statusPayload(state = 0)
        transport.failCommands += QzxyFrame.CMD_RATE
        val api = FakeApi()
        api.failThrows = true
        val store = FakeStore()
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

        val result = runner.start(device)
        assertEquals("开阀失败，请稍后在设备页结算", result.exceptionOrNull()?.message)
        // 阀门没开：重进设备页应显示「未结算」而不是「使用中」
        assertEquals(false, store.activeOrder!!.opened)
    }

    @Test
    fun `状态帧失败时绝不调用下单`() = runBlocking {
        val transport = FakeTransport()
        transport.statusPool += statusPayload(state = 0).also { it[0] = 0x00 }
        val api = FakeApi()
        val store = FakeStore()
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

        val result = runner.start(device)
        assertEquals("设备未响应", result.exceptionOrNull()?.message)
        assertTrue(api.rateCalls.isEmpty())
        assertNull(store.activeOrder)
    }

    @Test
    fun `上传失败时保留未结算单可重试`() = runBlocking {
        val transport = FakeTransport()
        transport.statusPool += statusPayload(state = 0)
        val api = FakeApi()
        val store = FakeStore()
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)
        runner.start(device).getOrThrow()

        transport.statusPool += statusPayload(state = 1, random = "254e0000")
        api.uploadThrows = true
        val failed = runner.settle(device)
        assertEquals("加密校验失败", failed.exceptionOrNull()?.message)
        assertNotNull(store.activeOrder)

        // 重试时重走整个流程，重新取 randomNumber
        transport.statusPool += statusPayload(state = 1, random = "772f0000")
        transport.statusPool += statusPayload(state = 0)
        api.uploadThrows = false
        assertTrue(runner.settle(device).isSuccess)
        assertEquals(2, api.uploadCalls.size)
        assertEquals("772f0000", api.uploadCalls.last().randomNumber)
        assertNull(store.activeOrder)
    }

    @Test
    fun `写回失败不影响结算结果`() = runBlocking {
        val transport = FakeTransport()
        transport.statusPool += statusPayload(state = 0)
        val api = FakeApi()
        val store = FakeStore()
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)
        runner.start(device).getOrThrow()

        transport.statusPool += statusPayload(state = 1)
        transport.failCommands += QzxyFrame.CMD_ACK
        val outcome = runner.settle(device).getOrThrow() as SettleOutcome.Settled
        assertEquals(110L, outcome.result.consumeMoneyLi)
        assertTrue(outcome.cleanupPending)
        assertNull(store.activeOrder)
        assertEquals(QzxyFrame.ackPayload(XF_DATA).toHexLower(), store.pendingCleanup(device.macWithColon))
        assertTrue(api.failCalls.isEmpty())
    }

    @Test
    fun `写回应答丢失但设备空闲则清理成功`() = runBlocking {
        val transport = FakeTransport().apply {
            statusPool += statusPayload(state = 3)
            statusPool += statusPayload(state = 0)
            failCommands += QzxyFrame.CMD_ACK
        }
        val store = FakeStore()
        val runner = WaterOrderRunner(UnusedTransport, transport, FakeApi(), store)

        val outcome = runner.settle(device).getOrThrow() as SettleOutcome.Settled
        assertEquals(false, outcome.cleanupPending)
        assertNull(store.pendingCleanup(device.macWithColon))
    }

    @Test
    fun `写回时取消仍已保存入账确认包且不撤销订单`() = runBlocking {
        val store = FakeStore().apply { activeOrder = ActiveOrder(mac = device.macWithColon) }
        val api = FakeApi()
        val transport = FakeTransport().apply {
            statusPool += statusPayload(state = 3)
            beforeRequest = { cmd ->
                if (cmd == QzxyFrame.CMD_ACK) {
                    assertNotNull(store.cleanups[device.macWithColon])
                    assertNull(store.activeOrder)
                    throw CancellationException("离开页面")
                }
            }
        }
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)
        var cancelled = false
        try {
            runner.settle(device)
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertNotNull(store.pendingCleanup(device.macWithColon))
        assertTrue(api.failCalls.isEmpty())
        assertEquals(1, transport.closeCount)
    }

    @Test
    fun `写回应答成功但状态仍待结算则保留恢复记录`() = runBlocking {
        val transport = FakeTransport().apply {
            statusPool += statusPayload(state = 3)
            statusPool += statusPayload(state = 3)
        }
        val store = FakeStore()
        val runner = WaterOrderRunner(UnusedTransport, transport, FakeApi(), store)

        assertTrue((runner.settle(device).getOrThrow() as SettleOutcome.Settled).cleanupPending)
        assertNotNull(store.pendingCleanup(device.macWithColon))
    }

    @Test
    fun `重新创建编排器后只恢复设备不重复上传已结算消费`() = runBlocking {
        val first = FakeTransport().apply { statusPool += statusPayload(state = 3) }
        val store = FakeStore()
        val api = FakeApi()
        WaterOrderRunner(UnusedTransport, first, api, store).settle(device).getOrThrow()

        val retry = FakeTransport().apply {
            statusPool += statusPayload(state = 6)
            statusPool += statusPayload(state = 0)
        }
        assertEquals(
            SettleOutcome.AlreadyIdle,
            WaterOrderRunner(UnusedTransport, retry, api, store).settle(device).getOrThrow(),
        )
        assertEquals(1, api.uploadCalls.size)
        assertTrue(api.failCalls.isEmpty())
        assertNull(store.pendingCleanup(device.macWithColon))
        assertTrue(retry.requests.none { it.first == QzxyFrame.CMD_CLOSE })
    }

    @Test
    fun `恢复时设备已空闲则不再采集或写回`() = runBlocking {
        val transport = FakeTransport().apply { statusPool += statusPayload(state = 0) }
        val store = FakeStore().apply { savePendingCleanup(device.macWithColon, "00") }
        val api = FakeApi()
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

        assertEquals(SettleOutcome.AlreadyIdle, runner.settle(device).getOrThrow())
        assertEquals(listOf(QzxyFrame.CMD_STATUS), transport.requests.map { it.first })
        assertTrue(api.uploadCalls.isEmpty())
        assertNull(store.pendingCleanup(device.macWithColon))
    }

    @Test
    fun `恢复确认包与设备记录不符时按新消费结算而不写旧确认包`() = runBlocking {
        val transport = FakeTransport().apply {
            statusPool += statusPayload(state = 6)
            statusPool += statusPayload(state = 0)
        }
        val store = FakeStore().apply { savePendingCleanup(device.macWithColon, "00") }
        val api = FakeApi()
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

        assertEquals(SettleOutcome.AlreadyIdle, runner.settle(device).getOrThrow())
        assertArrayEquals(
            QzxyFrame.ackPayload(XF_DATA),
            transport.requests.single { it.first == QzxyFrame.CMD_ACK }.second,
        )
        assertEquals(1, api.uploadCalls.size)
        assertNull(store.pendingCleanup(device.macWithColon))
    }

    @Test
    fun `本人和他人的遗留消费均先补结算再用重连参数开阀`() = runBlocking {
        for (state in listOf(3, 6)) {
            for (acct in listOf(11749, 0x1111)) {
                val transport = FakeTransport().apply {
                    statusPool += statusPayload(state = state, acct = acct, random = "11220000")
                    statusPool += statusPayload(state = 0, random = "33440000")
                    statusPool += statusPayload(state = 0, random = "55660000")
                }
                val api = FakeApi()
                val store = FakeStore()
                val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

                assertEquals(StartOutcome.Running, runner.start(device).getOrThrow())
                assertEquals("11220000", api.uploadCalls.single().randomNumber)
                assertEquals("55660000", api.rateCalls.single().second.randomNumber)
                assertEquals(2, transport.connectCount)
                assertTrue(transport.requests.none { it.first == QzxyFrame.CMD_CLOSE })
                assertTrue(store.activeOrder!!.opened)
                assertNull(store.pendingCleanup(device.macWithColon))
            }
        }
    }

    @Test
    fun `补结算失败或设备清理未确认时不创建下一笔订单`() = runBlocking {
        for (uploadFails in listOf(true, false)) {
            val transport = FakeTransport().apply {
                statusPool += statusPayload(state = 6)
                statusPool += statusPayload(state = 6)
            }
            val api = FakeApi().apply { uploadThrows = uploadFails }
            val store = FakeStore()
            val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

            assertTrue(runner.start(device).isFailure)
            assertTrue(api.rateCalls.isEmpty())
            assertTrue(api.failCalls.isEmpty())
            assertEquals(!uploadFails, store.pendingCleanup(device.macWithColon) != null)
        }
    }

    @Test
    fun `消费体长度不足时不上传也不写回`() = runBlocking {
        val transport = FakeTransport().apply {
            statusPool += statusPayload(state = 6)
            collected = byteArrayOf(0x80.toByte())
        }
        val api = FakeApi()
        val runner = WaterOrderRunner(UnusedTransport, transport, api, FakeStore())

        assertEquals("读取用量失败", runner.start(device).exceptionOrNull()?.message)
        assertTrue(api.uploadCalls.isEmpty())
        assertTrue(api.rateCalls.isEmpty())
        assertTrue(transport.requests.none { it.first == QzxyFrame.CMD_ACK })
    }

    private fun statusPayload(
        state: Int,
        acct: Int = 11749,
        random: String = "69020000",
        protocolType: Int = 0x10,
    ): ByteArray {
        val payload = ByteArray(48)
        payload[0] = 0x80.toByte()
        payload[11] = (acct shr 8 and 0xFF).toByte()
        payload[12] = (acct and 0xFF).toByte()
        payload[19] = protocolType.toByte()
        hexToBytes(random).copyInto(payload, 24)
        payload[28] = state.toByte()
        payload[29] = 0x00
        payload[30] = 0x39
        return payload
    }

    @Test
    fun `设备空闲且服务端找不到订单时静默清除本设备旧记录`() = runBlocking {
        val transport = FakeTransport()
        // 本次故障的 48 字节状态帧：state=0。
        transport.statusPool += hexToBytes(
            "80000001fa0000039300002e00c47f0e269cb110b9360012b9000000000039110000782e002000782e0020f100000011",
        )
        val api = FakeApi().apply { uploadError = "未找到订单" }
        val store = FakeStore().apply { activeOrder = ActiveOrder(mac = device.macWithColon) }
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

        assertEquals(SettleOutcome.AlreadyIdle, runner.settle(device).getOrThrow())
        assertNull(store.activeOrder)
        assertEquals(1, api.uploadCalls.size)
        assertTrue(api.rateCalls.isEmpty())
        assertTrue(api.failCalls.isEmpty())
        assertTrue(transport.requests.none { it.first == QzxyFrame.CMD_ACK })
        assertEquals(1, transport.closeCount)
    }

    @Test
    fun `空闲设备恢复不清除其他设备未结算单`() = runBlocking {
        val transport = FakeTransport().apply { statusPool += statusPayload(state = 0) }
        val otherOrder = ActiveOrder(mac = "00:11:22:33:44:55")
        val store = FakeStore().apply { activeOrder = otherOrder }
        val api = FakeApi().apply { uploadError = "未找到订单" }
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

        assertEquals(SettleOutcome.AlreadyIdle, runner.settle(device).getOrThrow())
        assertEquals(otherOrder, store.activeOrder)
    }

    @Test
    fun `设备仍待结算时未找到订单也保留本地记录`() = runBlocking {
        for (state in listOf(1, 3, 6)) {
            val transport = FakeTransport().apply { statusPool += statusPayload(state = state) }
            val api = FakeApi().apply { uploadError = "未找到订单" }
            val order = ActiveOrder(mac = device.macWithColon)
            val store = FakeStore().apply { activeOrder = order }
            val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

            assertEquals("未找到订单", runner.settle(device).exceptionOrNull()?.message)
            assertEquals(order, store.activeOrder)
            assertTrue(transport.requests.none { it.first == QzxyFrame.CMD_ACK })
        }
    }

    @Test
    fun `设备空闲但上传其他错误时保留本地记录`() = runBlocking {
        val transport = FakeTransport().apply { statusPool += statusPayload(state = 0) }
        val api = FakeApi().apply { uploadThrows = true }
        val order = ActiveOrder(mac = device.macWithColon)
        val store = FakeStore().apply { activeOrder = order }
        val runner = WaterOrderRunner(UnusedTransport, transport, api, store)

        assertEquals("加密校验失败", runner.settle(device).exceptionOrNull()?.message)
        assertEquals(order, store.activeOrder)
    }

    @Test
    fun `饮水机走 SPP 传输层`() = runBlocking {
        val spp = FakeTransport()
        spp.statusPool += statusPayload(state = 0)
        val runner = WaterOrderRunner(spp, UnusedTransport, FakeApi(), FakeStore())

        val drinking = device.copy(bigTypeId = WaterDevice.TYPE_DRINKING, smallTypeId = 56)
        assertEquals(StartOutcome.Running, runner.start(drinking).getOrThrow())
        assertTrue(spp.requests.any { it.first == QzxyFrame.CMD_RATE })
    }

    /** 本用例不该用到的传输层；一旦被调用即失败。 */
    private object UnusedTransport : WaterTransport {
        override suspend fun connect(mac: String) = throw AssertionError("用错了传输层")

        override suspend fun request(cmd: Int, data: ByteArray, timeoutMs: Long): Frame =
            throw AssertionError("用错了传输层")

        override fun close() = Unit
    }

    private class FakeTransport : WaterTransport {
        val statusPool = ArrayDeque<ByteArray>()
        val requests = mutableListOf<Pair<Int, ByteArray>>()
        val failCommands = mutableSetOf<Int>()
        var closeCount = 0
        var connectCount = 0
        var collected = XF_DATA
        var beforeRequest: ((Int) -> Unit)? = null

        override suspend fun connect(mac: String) { connectCount++ }

        override suspend fun request(cmd: Int, data: ByteArray, timeoutMs: Long): Frame {
            requests += cmd to data
            beforeRequest?.invoke(cmd)
            if (cmd in failCommands) throw QzxyException("等待设备响应超时")
            val payload = when (cmd) {
                QzxyFrame.CMD_STATUS -> statusPool.removeFirst()
                QzxyFrame.CMD_COLLECT -> collected
                else -> byteArrayOf(QzxyFrame.OK.toByte())
            }
            return Frame(QzxyFrame.RESPONSE, cmd, payload)
        }

        override fun close() {
            closeCount++
        }
    }

    private class FakeApi : WaterOrderApi {
        val rateCalls = mutableListOf<Pair<WaterDevice, DeviceStatus>>()
        val uploadCalls = mutableListOf<UploadCall>()
        val failCalls = mutableListOf<String>()
        var uploadThrows = false
        var uploadError: String? = null
        var failThrows = false

        override suspend fun localAccountId(): Int? = 11749

        override suspend fun rateOrder(device: WaterDevice, status: DeviceStatus): RateOrderInfo {
            rateCalls += device to status
            return RateOrderInfo(downData = DOWN_DATA, consumeDate = RATE_CONSUME_DATE, rateLi = 50)
        }

        override suspend fun uploadData(status: DeviceStatus, xfDataLower: String): SettleResult {
            uploadCalls += UploadCall(status.protocolType, status.randomNumber, xfDataLower)
            if (uploadThrows) throw QzxyException("加密校验失败")
            uploadError?.let { throw QzxyException(it) }
            return SettleResult(consumeMoneyLi = 110, balanceAfterLi = 890, orderNo = "order-1")
        }

        override suspend fun uploadFail(consumeDate: String) {
            failCalls += consumeDate
            if (failThrows) throw QzxyException("撤销失败")
        }
    }

    private class FakeStore : WaterOrderStore {
        var activeOrder: ActiveOrder? = null
        val recentDevices = mutableListOf<RecentDevice>()
        val cleanups = mutableMapOf<String, String>()

        override suspend fun setActiveOrder(order: ActiveOrder) {
            activeOrder = order
        }

        override suspend fun clearActiveOrder() {
            activeOrder = null
        }

        override suspend fun clearActiveOrderFor(mac: String) {
            if (activeOrder?.mac.equals(mac, ignoreCase = true)) activeOrder = null
        }

        override suspend fun pendingCleanup(mac: String): String? = cleanups[mac.uppercase()]

        override suspend fun savePendingCleanup(mac: String, ackHex: String) {
            cleanups[mac.uppercase()] = ackHex
            clearActiveOrderFor(mac)
        }

        override suspend fun clearPendingCleanup(mac: String) {
            cleanups.remove(mac.uppercase())
        }

        override suspend fun addRecentDevice(device: RecentDevice) {
            recentDevices += device
        }
    }

    private data class UploadCall(val protocolType: String, val randomNumber: String, val xfData: String)

    private companion object {
        const val RATE_CONSUME_DATE = "20261101195519"
        const val DOWN_DATA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val XF_DATA = byteArrayOf(0x80.toByte()) + ByteArray(41) { (it + 1).toByte() }
    }
}
