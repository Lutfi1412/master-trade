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
    @Test fun interruptionPreservesPositionsAndChecksOnlyFreshPrices() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 5, t)
        e.open(Side.SHORT, 100_000.0, 5, t, tp = 90.0)
        val before = e.state
        e.interruptFeed()
        assertEquals(before, e.state)
        assertFailsWith<IllegalArgumentException> { e.open(Side.SHORT, 100_000.0, 5, t + 1) }
        e.tick(95.0, t + 18_000)
        assertEquals(2, e.state.positions.size)
        e.interruptFeed()
        e.tick(90.0, t + 19_000)
        assertEquals("TAKE PROFIT", e.state.closed.single().reason)
        assertEquals(1L, e.state.positions.single().id)
    }

    @Test fun reconnectWithoutLevelsPreservesPositionEvenAfterLargeGap() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 10, t)
        e.tick(80.0, t + 16_000)
        e.tick(79.0, t + 17_000)
        assertEquals(1, e.state.positions.size)
        assertTrue(e.state.closed.isEmpty())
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
    @Test fun longTakeProfitAndShortStopLossSettleAtLevels() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 2, t, tp = 110.0, sl = 90.0)
        e.open(Side.SHORT, 100_000.0, 2, t, tp = 90.0, sl = 110.0)
        e.interruptFeed()
        e.tick(115.0, t + 1000)
        assertTrue(e.state.positions.isEmpty())
        assertEquals(listOf("TAKE PROFIT", "STOP LOSS"), e.state.closed.map { it.reason })
        assertEquals(115.0, e.state.price)
        assertTrue(e.state.closed.all { it.exit == 110.0 && it.samples.last().price == 110.0 })
        assertEquals(19_790.0, e.state.closed.first().net!!, .00001)
        assertEquals(-20_210.0, e.state.closed.last().net!!, .00001)
        assertEquals(999_580.0, e.state.wallet, .00001)
        assertEquals(e.state.wallet, e.state.balance)
    }
    @Test fun shortTakeProfitAndLongStopLoss() {
        val e = engine()
        e.open(Side.SHORT, 100_000.0, 2, t, tp = 90.0)
        e.open(Side.LONG, 100_000.0, 2, t, sl = 90.0)
        e.tick(85.0, t + 1000)
        assertTrue(e.state.closed.all { it.exit == 90.0 })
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
    @Test fun recoveryWaitsForFreshPriceAndSettlesOnce() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 2, t, sl = 90.0)
        e.tick(102.0, t + 1000)
        val saved = Json.encodeToString(e.state)
        val restored = TradingEngine(Json.decodeFromString<TradingState>(saved))
        assertEquals(e.state, restored.state)
        assertFalse(restored.fresh(t + 1001))
        restored.tick(80.0, t + 60_000)
        restored.tick(75.0, t + 61_000)
        assertEquals(90.0, restored.state.closed.single().exit)
        assertEquals(979_810.0, restored.state.wallet, .00001)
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
    @Test fun offPausesExitsUntilOn() {
        val e = engine()
        e.open(Side.LONG, 100_000.0, 2, t, tp = 110.0, sl = 90.0)
        e.open(Side.SHORT, 100_000.0, 2, t, sl = 110.0)
        e.levels(1, null, null)
        e.stop()
        e.tick(115.0, t + 1000)
        assertFalse(e.state.running)
        assertEquals(2, e.state.positions.size)
        assertTrue(e.state.closed.isEmpty())
        e.start(t + 2000)
        assertEquals(110.0, e.state.closed.single().exit)
        assertEquals(1L, e.state.positions.single().id)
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
