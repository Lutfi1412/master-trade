package com.example.trading_master

import kotlin.test.*
import kotlinx.serialization.json.Json

class OrderInputTest {
    private val t = 1_800_000_000_000L
    private fun engine() = TradingEngine().apply {
        reset(1_600_000.0, t) // $100 at the configured simulated exchange rate.
        tick(100.0, t)
        start(t)
    }
    @Test fun dollarCapitalAndNotionalResolveToSameExposure() {
        val state = engine().state
        val capital = quoteEntry(state, 10.0, false, EntryBasis.CAPITAL, 5)
        val notional = quoteEntry(state, 50.0, false, EntryBasis.NOTIONAL, 5)
        assertEquals(capital, notional)
        assertEquals(160_000.0, capital.margin)
        assertEquals(800_000.0, capital.notional)
        assertEquals(400.0, capital.fee)
        assertEquals(1_439_600.0, capital.remaining)
    }
    @Test fun percentagesUseActualRemainingCashForBothBases() {
        val e = engine()
        e.open(Side.LONG, 160_000.0, 5, t)
        val capital = quoteEntry(e.state, 20.0, true, EntryBasis.CAPITAL, 5)
        val notional = quoteEntry(e.state, 20.0, true, EntryBasis.NOTIONAL, 5)
        assertEquals(e.state.available * .2, capital.margin, 1e-7)
        assertEquals(e.state.available * .2, notional.notional, 1e-7)
        assertEquals(capital.margin / 5, notional.margin, 1e-7)
        assertEquals(e.state.available - notional.debit, notional.remaining, 1e-7)
    }
    @Test fun maximumReservesFeeAndDoesNotOverdrawEvenAtHighLeverage() {
        EntryBasis.entries.forEach { basis ->
            listOf(1, 5, 125).forEach { leverage ->
                val e = engine()
                val quote = quoteEntry(e.state, maximumEntry(e.state, basis, leverage), false, basis, leverage)
                assertEquals(0.0, quote.remaining, 1e-7)
                e.open(Side.LONG, quote.margin, leverage, t)
                assertEquals(0.0, e.state.available, 1e-7)
            }
        }
    }
    @Test fun roiTargetsInvertActualNetProfitForBothSidesAndFeeRates() {
        Side.entries.forEach { side ->
            listOf(.05, 1.0, 2.0).forEach { rate ->
                val e = engine()
                e.configure(16000.0, rate, rate / 2)
                val q = quoteEntry(e.state, 10.0, false, EntryBasis.CAPITAL, 5)
                val p = previewPosition(e.state, q, side, 5)
                val targets = resolveLevels(p, true, 20.0, 30.0)
                assertEquals(20.0, p.roi(targets.tp!!), 1e-8)
                assertEquals(-30.0, p.roi(targets.sl!!), 1e-8)
                e.open(side, q.margin, 5, t, targets.tp, targets.sl)
                e.tick(targets.tp, t + 1000)
                assertEquals("TAKE PROFIT", e.state.closed.single().reason)
                val trade = e.state.closed.single()
                assertEquals(20.0, trade.net!! / (trade.margin + trade.entryFee) * 100, 1e-8)
            }
        }
    }
    @Test fun percentStopLossClosesAtTheRequestedNetRoi() {
        val e = engine()
        val q = quoteEntry(e.state, 10.0, false, EntryBasis.CAPITAL, 10)
        val p = previewPosition(e.state, q, Side.SHORT, 10)
        val exits = resolveLevels(p, true, null, 25.0)
        e.open(Side.SHORT, q.margin, 10, t, exits.tp, exits.sl)
        e.tick(exits.sl!!, t + 1000)
        assertEquals("STOP LOSS", e.state.closed.single().reason)
        assertEquals(-25.0, e.state.closed.single().roi(exits.sl), 1e-8)
    }
    @Test fun priceModeAndEmptyLevelsPreserveUserIntent() {
        val e = engine()
        val p = previewPosition(e.state, quoteEntry(e.state, 10.0, false, EntryBasis.CAPITAL, 5), Side.LONG, 5)
        assertEquals(ExitLevels(110.0, 90.0), resolveLevels(p, false, 110.0, 90.0))
        assertEquals(ExitLevels(null, null), resolveLevels(p, true, null, null))
        assertFailsWith<IllegalArgumentException> { resolveLevels(p, true, 0.0, null) }
        assertFailsWith<IllegalArgumentException> { resolveLevels(p, true, null, 100.0) }
        assertFailsWith<IllegalArgumentException> { resolveLevels(p, true, null, -10.0) }
        assertFailsWith<IllegalArgumentException> { roiPrice(p, Double.NaN) }
    }
    @Test fun invalidQuotesAreRejectedAndInsufficientCashIsVisible() {
        val s = engine().state
        assertFailsWith<IllegalArgumentException> { quoteEntry(s, Double.POSITIVE_INFINITY, false, EntryBasis.CAPITAL, 5) }
        assertFailsWith<IllegalArgumentException> { quoteEntry(s, 101.0, true, EntryBasis.CAPITAL, 5) }
        assertFailsWith<IllegalArgumentException> { quoteEntry(s, 1.0, false, EntryBasis.NOTIONAL, 0) }
        assertTrue(quoteEntry(s, 100.0, true, EntryBasis.CAPITAL, 5).remaining < 0)
    }
    @Test fun rupiahFormattingAndPasteNeverChangeNumericValue() {
        assertEquals("1.000.000", groupRupiah("1000000"))
        assertEquals("35.000,50", groupRupiah("35000,50"))
        assertEquals(35000.5, parseRupiah("Rp 35.000,50"))
        assertEquals(35000.0, parseRupiah("35.000"))
        assertEquals("", groupRupiah(""))
        assertNull(rupiahRaw("1,2,3"))
        assertNull(rupiahRaw("100abc"))
        assertFailsWith<IllegalStateException> { parseRupiah("") }
    }
    @Test fun newArchivesFreezeConversionAndLegacyArchivesStillDecode() {
        val e = engine()
        e.configure(17000.0, .05, .05)
        e.reset(35000.0, t + 1000)
        assertEquals(17000.0, e.state.history.single().fx)
        val legacy = """{"startedAt":1,"endedAt":2,"deposit":100,"finalBalance":110,"positions":[],"samples":[]}"""
        assertNull(Json.decodeFromString<SessionRecord>(legacy).fx)
    }
}
