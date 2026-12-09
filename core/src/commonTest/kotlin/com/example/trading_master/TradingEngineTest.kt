package com.example.trading_master

import kotlin.test.*
import kotlinx.serialization.json.Json

class TradingEngineTest {
    private val t = 1_800_000_000_000L
    private fun engine(): TradingEngine = TradingEngine().apply {
        reset(1_000_000.0, t)
        configure(16000.0, .05, .05)
        tick(100.0, t)
        start(t)
    }
    @Test fun feedInterruptionClosesPositionsButKeepsMonitoringUntilExplicitStop() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 5, t)
        e.interruptFeed(t + 16_000, "FEED TERPUTUS")
        assertTrue(e.state.running)
        assertTrue(e.state.positions.isEmpty())
        assertEquals("FEED TERPUTUS", e.state.closed.single().reason)
        assertEquals(100.0, e.state.closed.single().exit)
        assertFailsWith<IllegalArgumentException> { e.open(Side.SHORT, 100_000.0, 5, t + 16_000) }
        e.interruptFeed(t + 17_000, "FEED TERPUTUS")
        assertEquals(1, e.state.closed.size)
        e.tick(105.0, t + 18_000)
        e.open(Side.SHORT, 100_000.0, 5, t + 18_000)
        assertEquals(1, e.state.positions.size)
        e.stop(t + 19_000)
        assertFalse(e.state.running)
    }
    @Test fun longFeesAndSettlementConserveWallet() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 10, t)
        assertEquals(999_500.0, e.state.wallet, .00001)
        assertEquals(899_500.0, e.state.available, .00001)
        e.tick(110.0, t + 1000)
        assertEquals(1_098_950.0, e.state.balance, .00001)
        e.close(1, t + 2000)
        assertEquals(98_950.0, e.state.closed.single().net!!, .00001)
        assertEquals(1_098_950.0, e.state.wallet, .00001)
        assertEquals(e.state.wallet, e.state.available)
    }
    @Test fun multipleOpposingPositionsHaveIndependentCollateral() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 5, t)
        e.open(Side.SHORT, 200_000.0, 5, t)
        assertEquals(2, e.state.positions.size)
        assertEquals(300_000.0, e.state.locked)
        e.tick(90.0, t + 1000)
        assertTrue(e.state.positions.first().profit(90.0) < 0)
        assertTrue(e.state.positions.last().profit(90.0) > 0)
        e.close(1, t + 2000)
        assertEquals(200_000.0, e.state.locked)
        assertEquals(Side.SHORT, e.state.positions.single().side)
    }
    @Test fun longTakeProfitAndShortStopLossUseObservedGapPrice() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 2, t, tp = 110.0, sl = 90.0)
        e.open(Side.SHORT, 100_000.0, 2, t, tp = 90.0, sl = 110.0)
        e.tick(115.0, t + 1000)
        assertTrue(e.state.positions.isEmpty())
        assertEquals(listOf("TAKE PROFIT", "STOP LOSS"), e.state.closed.map { it.reason })
        assertTrue(e.state.closed.all { it.exit == 115.0 })
    }
    @Test fun shortTakeProfitAndLongStopLoss() {
        val e = engine()
        e.open(Side.SHORT, 100_000.0, 2, t, tp = 90.0)
        e.open(Side.LONG, 100_000.0, 2, t, sl = 90.0)
        e.tick(85.0, t + 1000)
        assertEquals(listOf("TAKE PROFIT", "STOP LOSS"), e.state.closed.map { it.reason })
    }
    @Test fun isolatedLossCannotConsumeOtherCollateral() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 100, t)
        e.open(Side.SHORT, 100_000.0, 1, t)
        e.tick(1.0, t + 1000)
        assertEquals("MARGIN HABIS", e.state.closed.single().reason)
        assertEquals(-105_000.0, e.state.closed.single().net)
        assertEquals(894_950.0, e.state.wallet, .00001)
        assertEquals(1, e.state.positions.size)
    }
    @Test fun resetArchivesFinalResultAndStartsCleanGraph() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 2, t)
        e.tick(110.0, t + 1000)
        e.reset(500_000.0, t + 2000)
        val archive = e.state.history.single()
        assertEquals(1_000_000.0, archive.deposit)
        assertEquals(1_019_790.0, archive.finalBalance, .00001)
        assertEquals("RESET SALDO", archive.positions.single().reason)
        assertEquals(500_000.0, e.state.balance)
        assertFalse(e.state.running)
        assertTrue(e.state.positions.isEmpty())
        assertTrue(e.state.closed.isEmpty())
        assertEquals(1, e.state.equity.size)
        assertEquals(0.0, e.state.percent)
    }
    @Test fun recoveryClosesAtPersistedPriceAndNeverResumes() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 2, t)
        e.tick(102.0, t + 1000)
        val saved = Json.encodeToString(e.state)
        val restored = TradingEngine(Json.decodeFromString<TradingState>(saved))
        restored.recover(t + 60_000)
        assertEquals(102.0, restored.state.closed.single().exit)
        assertEquals("PEMULIHAN · HARGA TERAKHIR", restored.state.closed.single().reason)
        assertFalse(restored.state.running)
        assertTrue(restored.state.positions.isEmpty())
    }
    @Test fun invalidOrdersDoNotChangeLedger() {
        val e = engine()
        val before = e.state
        assertFailsWith<IllegalArgumentException> { e.open(Side.LONG, 1_000_000.0, 1, t) }
        assertFailsWith<IllegalArgumentException> { e.open(Side.LONG, Double.NaN, 1, t) }
        assertFailsWith<IllegalArgumentException> { e.open(Side.LONG, 100.0, 126, t) }
        assertFailsWith<IllegalArgumentException> { e.open(Side.LONG, 100.0, 1, t, tp = 80.0) }
        assertFailsWith<IllegalArgumentException> { e.open(Side.SHORT, 100.0, 1, t, sl = 80.0) }
        assertFailsWith<IllegalArgumentException> { e.open(Side.LONG, 100.0, 1, t + 16_000) }
        assertEquals(before, e.state)
    }
    @Test fun feeAndFxSettingsAreFrozenPerPosition() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 2, t)
        val p = e.state.positions.single()
        e.configure(20_000.0, 1.0, 2.0)
        e.tick(110.0, t + 1000)
        e.close(p.id, t + 2000)
        assertEquals(19_790.0, e.state.closed.single().net!!, .00001)
        assertEquals(16000.0, e.state.closed.single().fx)
        assertEquals(.05, e.state.closed.single().closeFeeRate)
    }
    @Test fun levelsCanBeRemovedAndOffClosesEverything() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 2, t, tp = 110.0, sl = 90.0)
        e.levels(1, null, null)
        e.tick(115.0, t + 1000)
        assertEquals(1, e.state.positions.size)
        e.stop(t + 2000)
        assertEquals("SISTEM OFF", e.state.closed.single().reason)
        assertFalse(e.state.running)
    }
    @Test fun equityHasRolling48HourRetentionAndExtremaAreRecorded() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 1, t)
        e.tick(101.0, t + 1000)
        e.tick(99.0, t + 2000)
        assertTrue(e.state.positions.single().samples.any { it.price == 101.0 })
        assertTrue(e.state.positions.single().samples.any { it.price == 99.0 })
        e.tick(100.0, t + 172_800_001)
        assertTrue(e.state.equity.all { it.time >= t + 1 })
    }
}
