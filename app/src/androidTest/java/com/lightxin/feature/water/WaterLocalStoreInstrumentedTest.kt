package com.lightxin.feature.water

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.lightxin.feature.water.data.WaterLocalStore
import com.lightxin.feature.water.domain.ActiveOrder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WaterLocalStoreInstrumentedTest {
    @Test
    fun cleanupSurvivesStoreRecreationAndOnlyRemovesMatchingOrder() = runBlocking {
        // 独立临时文件，不触碰用户的趣智账户或订单。
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "water-recovery-${System.nanoTime()}.preferences_pb")
        var job = SupervisorJob()
        var dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job),
            produceFile = { file },
        )
        var store = WaterLocalStore(dataStore)
        val mac = "AA:BB:CC:DD:EE:01"
        val other = "AA:BB:CC:DD:EE:02"
        val ack = "0123456789abcdef"
        try {
            store.setActiveOrder(ActiveOrder(mac = other))
            store.savePendingCleanup(mac, ack)
            assertEquals(other, store.activeOrder.first()?.mac)

            job.cancelAndJoin()
            job = SupervisorJob()
            dataStore = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(Dispatchers.IO + job),
                produceFile = { file },
            )
            val recreated = WaterLocalStore(dataStore)
            store = recreated
            assertEquals(ack, recreated.pendingCleanup(mac.lowercase()))
            recreated.setActiveOrder(ActiveOrder(mac = mac.lowercase()))
            recreated.savePendingCleanup(mac, ack)
            assertNull(recreated.activeOrder.first())

            recreated.savePendingCleanup(other, "abcdef")
            recreated.clearPendingCleanup(mac.lowercase())
            assertNull(recreated.pendingCleanup(mac))
            assertEquals("abcdef", recreated.pendingCleanup(other))
        } finally {
            store.clearPendingCleanup(mac)
            store.clearPendingCleanup(other)
            store.clearActiveOrder()
            job.cancelAndJoin()
            file.delete()
        }
    }
}
