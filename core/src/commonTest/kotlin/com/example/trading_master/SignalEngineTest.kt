package com.example.trading_master

import kotlin.test.*
import kotlinx.serialization.json.Json

class SignalEngineTest {
    private val t = 1_800_000_000_000L
    private val pair = SignalPair("BTCUSDT", SignalMarket.FUTURE)
    private fun trades(i: Int, buy: Double = 900.0) = listOf(
        SignalTrade(100.0 + i, buy, t + i * 200, "BUY"),
        SignalTrade(100.0, 1000.0 - buy, t + i * 200 - 100, "SELL"))
    private fun engine(streak: Int = 3) = SignalEngine(SignalState(SignalSettings(streak = streak)))

    @Test fun changedSnapshotsStreakCooldownAndIndependentRulesMatchReference() {
        val e = engine()
        assertTrue(e.accept(pair, trades(1), t).isEmpty())
        assertTrue(e.accept(pair, trades(1), t).isEmpty())
        e.accept(pair, trades(2), t)
        assertEquals(2, e.streak(pair, "BUY"))
        val signal = e.accept(pair, trades(3), t).single()
        assertEquals(90, signal.sharePct)
        assertEquals(88.0, signal.thrPct)
        assertEquals(3, signal.streak)
        for (i in 4..6) assertTrue(e.accept(pair, trades(i), t + 1000).isEmpty())
        for (i in 7..8) assertTrue(e.accept(pair, trades(i), t + 61_000).isEmpty())
        assertEquals(1, e.accept(pair, trades(9), t + 61_000).size)
        val other = SignalPair("SOLUSDT", SignalMarket.SPOT)
        for (i in 1..2) e.accept(other, trades(i, 50.0), t)
        assertEquals("SELL", e.accept(other, trades(3, 50.0), t).single().side)
    }
    @Test fun dominanceUsesUsdtAndBreakOrSettingChangeResetsStreak() {
        val e = engine()
        e.accept(pair, trades(1), t)
        e.accept(pair, trades(2, 500.0), t)
        assertEquals(0, e.streak(pair, "BUY"))
        e.accept(pair, trades(3), t)
        e.configure(e.state.settings.copy(dominancePct = 89.0))
        assertEquals(0, e.streak(pair, "BUY"))
        assertTrue(e.accept(pair, trades(4), t).isEmpty())
        assertEquals(1, e.streak(pair, "BUY"))
        e.resetPair(pair)
        assertEquals(0, e.streak(pair, "BUY"))
    }
    @Test fun statsOutcomesAndMissingOfflineHorizons() {
        val e = engine(1)
        val signal = e.accept(pair, trades(1), t).single()
        assertEquals(2, signal.stats?.n)
        assertEquals(1000.0 / (900.0 / 101 + 100.0 / 100), signal.stats!!.vwap, .000001)
        e.outcomes(t + 5 * 60_000, mapOf(pair to 110.0))
        e.outcomes(t + 6 * 60_000, mapOf(pair to 120.0))
        assertEquals(110.0, e.state.logs.single().outcomes[5])
        e.outcomes(t + 21 * 60_000, mapOf(pair to 130.0))
        assertNull(e.state.logs.single().outcomes[15])
        e.outcomes(t + 60 * 60_000, emptyMap())
        assertNull(e.state.logs.single().outcomes[60])
    }
    @Test fun seedMergeRoundNotionalAndSnapshotValidationMatchReference() {
        assertEquals("10:00:00", SignalFeed.timeWib(1_767_582_000_000L))
        assertEquals("--:--:--", SignalFeed.timeWib(0))
        val trade = SignalFeed.stream("""{"p":"100.5","q":"0.333","T":100,"m":false}""")!!
        assertEquals(33.47, trade.qty)
        assertEquals("BUY", trade.status)
        assertNull(SignalFeed.stream("""{"p":"NaN","q":"1","T":100,"m":true}"""))
        val b = SignalBuffer(3)
        b.push(trade.copy(ts = 90)); b.push(trade.copy(ts = 130))
        b.seed(listOf(trade.copy(ts = 120), trade.copy(ts = 110), trade.copy(ts = 100)))
        assertEquals(listOf(130L, 120L, 110L), b.snapshot().map { it.ts })
        b.push(trade.copy(ts = 140))
        assertEquals(listOf(140L, 130L, 120L), b.snapshot().map { it.ts })
        val snapshot = SignalFeed.snapshot("""{"BTCUSDT":{"future":[{"price":"100","qty":"1234","time":"10:00:00","status":"SELL","ts":123}]}}""")
        assertEquals(1234.0, snapshot.getValue(pair).single().qty)
        assertFails { SignalFeed.snapshot("""{"BTCUSDT":{"future":[{"price":0,"qty":2,"status":"BUY"}]}}""") }
    }
    @Test fun logCapSlimDeleteSeenAndSerializationKeepSignalData() {
        val e = SignalEngine(SignalState(SignalSettings(streak = 1, logUnlimited = true)))
        repeat(503) { e.accept(pair, trades(it), t + it * 61_000L) }
        assertEquals(503, e.state.logs.size)
        assertEquals(2, e.state.logs[499].trades.size)
        assertEquals(1, e.state.logs[500].trades.size)
        assertEquals(2, e.state.logs[500].stats!!.n)
        e.seen(e.state.logs.first().id)
        assertTrue(e.state.logs.first().seen)
        e.configure(e.state.settings.copy(logUnlimited = false, logMax = 10))
        assertEquals(10, e.state.logs.size)
        val saved = TradingState(signals = e.state)
        val restored = Json.decodeFromString<TradingState>(Json.encodeToString(saved))
        assertEquals(saved, restored)
        val ledger = TradingEngine(restored)
        ledger.reset(100.0, t)
        assertEquals(e.state, ledger.state.signals)
        e.delete(e.state.logs.map { it.id }.toSet())
        assertTrue(e.state.logs.isEmpty())
        assertEquals(SignalState(), Json.decodeFromString<TradingState>("{}").signals)
    }
    @Test fun timeWeightedScoreMatchesReferenceAndPriceSampleHorizon() {
        fun log(id: Long, minute: Long, side: String, price: Double) = SignalLog(id, t + minute * 60_000,
            title = side, symbol = pair.symbol, market = pair.market, side = side,
            trades = listOf(SignalTrade(price, 100.0, t + minute * 60_000, side)))
        val logs = listOf(log(1, 0, "BUY", 100.0), log(2, 30, "SELL", 100.0))
        val a = analyzeSignals(logs, pair, t + 30 * 60_000)!!
        assertEquals(33, a.weightedBuyPct) // old BUY half-weight; new SELL full-weight
        assertEquals(-7, a.score) // -11.67, reduced by .6 because every signal flipped
        assertEquals(1, a.flips)
        assertEquals("Rendah", a.confidence)
        val rising = (0..10).map { log(it.toLong(), it * 10L, "BUY", 100.0 + it) }
        val up = analyzeSignals(rising, pair, t + 100 * 60_000)!!
        assertEquals(100, up.score)
        assertEquals(100, up.weightedBuyPct)
        assertEquals("Sedang", up.confidence)
        assertEquals(9 to 9, up.hits[15])
    }
    @Test fun validatesAllSettings() {
        SignalSettings().validate()
        assertEquals(4, SignalSettings().pairs().size)
        listOf(SignalSettings(dominancePct = Double.NaN), SignalSettings(streak = 0),
            SignalSettings(limit = 1001), SignalSettings(spot = false, future = false),
            SignalSettings(server = true), SignalSettings(logMax = 9), SignalSettings(symbols = listOf("BTC$")))
            .forEach { assertFails { it.validate() } }
    }
}
