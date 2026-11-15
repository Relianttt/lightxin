package com.lightxin.feature.water.domain

import com.lightxin.feature.water.data.QzxyException
import com.lightxin.feature.water.data.bt.Frame
import com.lightxin.feature.water.data.bt.QzxyFrame
import com.lightxin.feature.water.data.bt.hexToBytes
import com.lightxin.feature.water.data.bt.toHexLower
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** 蓝牙传输层。mac 带冒号大写。 */
interface WaterTransport {
    suspend fun connect(mac: String)

    suspend fun request(cmd: Int, data: ByteArray, timeoutMs: Long = 5_000): Frame

    fun close()
}

/** 订单所依赖的服务端能力；实现见 `QzxyRepository`，单测用假实现。 */
interface WaterOrderApi {
    /** 本人账号尾号（accountId & 0xFFFF），用于判断设备是否被自己占用。 */
    suspend fun localAccountId(): Int?

    suspend fun rateOrder(device: WaterDevice, status: DeviceStatus): RateOrderInfo

    suspend fun uploadData(status: DeviceStatus, xfDataLower: String): SettleResult

    suspend fun uploadFail(consumeDate: String)
}

/** 订单状态落盘；实现见 `WaterLocalStore`。 */
interface WaterOrderStore {
    suspend fun setActiveOrder(order: ActiveOrder)

    suspend fun clearActiveOrder()

    /** 仅清理该设备的本地旧记录，避免误删其他设备的未结算单。 */
    suspend fun clearActiveOrderFor(mac: String)

    suspend fun pendingCleanup(mac: String): String?

    /** 保存已入账记录的确认包，并移除该设备的未结算单。 */
    suspend fun savePendingCleanup(mac: String, ackHex: String)

    suspend fun clearPendingCleanup(mac: String)

    suspend fun addRecentDevice(device: RecentDevice)
}

sealed interface StartOutcome {
    data object Running : StartOutcome

    /** 设备上有本人的未结算单，UI 引导先结算。 */
    data object NeedSettle : StartOutcome
}

sealed interface SettleOutcome {
    data class Settled(val result: SettleResult, val cleanupPending: Boolean = false) : SettleOutcome

    /** 设备已空闲，静默移除本地旧记录；不代表服务端完成了一次结算。 */
    data object AlreadyIdle : SettleOutcome
}

/**
 * 开阀与结算编排。
 *
 * 不变量（见设计 §5.2）：没有成功的 `0x23` 绝不调 `rateOrder`；`rateOrder` 成功后到
 * `upload/data` 或 `upload/fail` 成功前 `ActiveOrder` 一直存在；上传失败保留 `ActiveOrder`
 * 供重试，重试时重走整个结算流程。上传成功后改存按设备区分的待确认包；设备确认空闲前
 * 保留该包，恢复同一消费只写回和查询，不重复上传或撤销。
 *
 * 传输层按品类选：本校热水表走 BLE GATT，饮水机走经典蓝牙 SPP（两者均有 btsnoop 实证），帧协议相同。
 */
class WaterOrderRunner(
    private val spp: WaterTransport,
    private val ble: WaterTransport,
    private val api: WaterOrderApi,
    private val store: WaterOrderStore,
) {

    /** 本次 start/settle 最近一次 `0x23` 原始载荷（含解析失败的），失败时供诊断输出。 */
    @Volatile
    var lastStatusPayload: ByteArray? = null
        private set

    private fun transportOf(device: WaterDevice): WaterTransport = if (device.isHotWater) ble else spp

    /** [onConnected] 在蓝牙连上后立即回调，供 UI 从「连接中」切到「开阀中」。 */
    suspend fun start(
        device: WaterDevice,
        onConnected: () -> Unit = {},
    ): Result<StartOutcome> {
        val transport = transportOf(device)
        lastStatusPayload = null
        var keepOpen = false
        return try {
            transport.connect(device.macWithColon)
            onConnected()
            var status = query(transport)
            val pending = store.pendingCleanup(device.macWithColon)
            if (pending != null || status.isPendingSettle) {
                if (pending != null) {
                    if (!recoverCleanup(transport, device, status, pending)) throw cleanupUnconfirmed()
                } else {
                    val outcome = collectAndSettle(transport, device, status)
                    if (outcome is SettleOutcome.Settled && outcome.cleanupPending) throw cleanupUnconfirmed()
                }
                // 清理后重连、重新读取会话参数，绝不复用补结算前的 randomNumber 下单。
                transport.close()
                transport.connect(device.macWithColon)
                status = query(transport)
                if (!status.isIdle) throw QzxyException("设备尚未空闲，请稍后重试")
            }

            if (status.isIdle) {
                val rate = api.rateOrder(device, status)
                val order = ActiveOrder(
                    mac = device.macWithColon,
                    deviceId = device.deviceId,
                    deviceName = device.deviceName,
                    bigTypeId = device.bigTypeId,
                    consumeDate = rate.consumeDate,
                    startedAt = System.currentTimeMillis(),
                )
                store.setActiveOrder(order)
                if (writeRate(transport, rate.downData)) {
                    store.setActiveOrder(order.copy(opened = true))
                    keepOpen = true
                    Result.success(StartOutcome.Running)
                } else {
                    Result.failure(revoke(rate.consumeDate))
                }
            } else if (status.acct == api.localAccountId()) {
                Result.success(StartOutcome.NeedSettle)
            } else {
                Result.failure(QzxyException("设备使用中"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(wrap(e))
        } finally {
            if (!keepOpen) transport.close()
        }
    }

    suspend fun settle(device: WaterDevice): Result<SettleOutcome> {
        val transport = transportOf(device)
        lastStatusPayload = null
        return try {
            transport.connect(device.macWithColon)
            val status = query(transport)
            val pending = store.pendingCleanup(device.macWithColon)
            if (pending != null) {
                if (!recoverCleanup(transport, device, status, pending)) throw cleanupUnconfirmed()
                return Result.success(SettleOutcome.AlreadyIdle)
            }
            // 关阀：设备可能已自行关阀，0x22 的应答不决定结算成败
            runCatching { transport.request(QzxyFrame.CMD_CLOSE, byteArrayOf(0)) }

            Result.success(collectAndSettle(transport, device, status))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(wrap(e))
        } finally {
            transport.close()
        }
    }

    private suspend fun collectAndSettle(
        transport: WaterTransport,
        device: WaterDevice,
        status: DeviceStatus,
        collectedData: ByteArray? = null,
    ): SettleOutcome {
        val collected = collectedData ?: collect(transport)
        val result = try {
            api.uploadData(status, collected.toHexLower())
        } catch (e: QzxyException) {
            // 空闲本身不能证明服务端已无订单：仅在服务端也明确找不到订单时清理。
            if (!status.isIdle || e.message != "未找到订单") throw e
            store.clearActiveOrderFor(device.macWithColon)
            return SettleOutcome.AlreadyIdle
        }
        // 收到成功响应后先落盘，再碰蓝牙；取消或断连后也不会重复上传已入账记录。
        val ack = QzxyFrame.ackPayload(collected).toHexLower()
        withContext(NonCancellable) { store.savePendingCleanup(device.macWithColon, ack) }
        val cleared = confirmCleanup(transport, device, ack)
        store.addRecentDevice(
            RecentDevice(
                mac = device.macWithColon,
                deviceName = device.deviceName,
                bigTypeId = device.bigTypeId,
                roomName = device.roomName,
                areaName = device.areaName,
                buildingName = device.buildingName,
                floorName = device.floorName,
            ),
        )
        return SettleOutcome.Settled(result, cleanupPending = !cleared)
    }

    private suspend fun query(transport: WaterTransport): DeviceStatus =
        statusOf(transport.request(QzxyFrame.CMD_STATUS, byteArrayOf(0)))

    private suspend fun collect(transport: WaterTransport): ByteArray {
        val data = transport.request(QzxyFrame.CMD_COLLECT, byteArrayOf(0)).data
        if (data.size < 42 || (data[0].toInt() and 0xFF) != QzxyFrame.OK) {
            throw QzxyException("读取用量失败")
        }
        return data
    }

    private suspend fun recoverCleanup(
        transport: WaterTransport,
        device: WaterDevice,
        status: DeviceStatus,
        ack: String,
    ): Boolean {
        if (status.isIdle) {
            store.clearPendingCleanup(device.macWithColon)
            return true
        }
        // 只确认同一条已入账消费，不能用旧确认包清理下一位使用者的记录。
        if (!status.isPendingSettle) throw QzxyException("设备使用中")
        val collected = collect(transport)
        if (QzxyFrame.ackPayload(collected).toHexLower() != ack) {
            // 旧记录已被其他客户端清理，当前是下一笔：按当前记录结算，绝不写旧确认包。
            val outcome = collectAndSettle(transport, device, status, collected)
            return outcome is SettleOutcome.Settled && !outcome.cleanupPending
        }
        return confirmCleanup(transport, device, ack)
    }

    private suspend fun confirmCleanup(transport: WaterTransport, device: WaterDevice, ack: String): Boolean {
        try {
            transport.request(QzxyFrame.CMD_ACK, hexToBytes(ack))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 应答丢失不等于未执行，仍查询实际状态。
        }
        val idle = try {
            query(transport).isIdle
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (idle) store.clearPendingCleanup(device.macWithColon)
        return idle
    }

    private fun cleanupUnconfirmed() = QzxyException("账单已结清，设备清理未确认，请靠近后重试")

    fun close() {
        spp.close()
        ble.close()
    }

    private suspend fun writeRate(transport: WaterTransport, downData: String): Boolean {
        val frame = runCatching {
            transport.request(QzxyFrame.CMD_RATE, hexToBytes(downData.lowercase()))
        }.getOrNull() ?: return false
        return frame.data.isNotEmpty() && (frame.data[0].toInt() and 0xFF) == QzxyFrame.OK
    }

    /** 开阀失败时撤销预扣；撤销本身失败则保留 ActiveOrder 让用户稍后结算。 */
    private suspend fun revoke(consumeDate: String): QzxyException {
        val revoked = runCatching { api.uploadFail(consumeDate) }.isSuccess
        return if (revoked) {
            store.clearActiveOrder()
            QzxyException("开阀失败，已撤销")
        } else {
            QzxyException("开阀失败，请稍后在设备页结算")
        }
    }

    private fun statusOf(frame: Frame): DeviceStatus {
        val data = frame.data
        lastStatusPayload = data
        if (data.isEmpty() || (data[0].toInt() and 0xFF) != QzxyFrame.OK) {
            throw QzxyException("设备未响应")
        }
        return QzxyFrame.parseStatus(data)
    }

    private fun wrap(e: Exception): Exception = when (e) {
        is UnsupportedProtocol -> QzxyException("暂不支持此设备", e)
        is QzxyException -> e
        else -> QzxyException(e.message ?: "操作失败", e)
    }
}
