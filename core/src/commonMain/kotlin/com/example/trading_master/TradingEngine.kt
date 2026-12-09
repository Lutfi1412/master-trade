package com.example.trading_master

import kotlinx.serialization.Serializable
import kotlin.math.max

@Serializable enum class Side { LONG, SHORT }
@Serializable data class Sample(val time: Long, val price: Double, val value: Double, val percent: Double)
@Serializable data class Position(
    val id: Long, val side: Side, val entry: Double, val margin: Double, val leverage: Int,
    val quantity: Double, val entryFee: Double, val closeFeeRate: Double, val fx: Double,
    val openedAt: Long, val tp: Double? = null, val sl: Double? = null,
    val samples: List<Sample> = emptyList(), val closedAt: Long? = null,
    val exit: Double? = null, val net: Double? = null, val reason: String? = null,
    val worst: Double? = null, val best: Double? = null
) {
    fun gross(price: Double) = (price - entry) * quantity * fx * if (side == Side.LONG) 1 else -1
    fun exitFee(price: Double) = price * quantity * fx * closeFeeRate / 100
    // Isolated margin: losses cannot consume another position's collateral.
    fun settlement(price: Double) = max(-margin, gross(price) - exitFee(price))
    fun profit(price: Double) = settlement(price) - entryFee
    fun roi(price: Double) = profit(price) / (margin + entryFee) * 100
}
@Serializable data class SessionRecord(
    val startedAt: Long, val endedAt: Long, val deposit: Double, val finalBalance: Double,
    val positions: List<Position>, val samples: List<Sample>, val fx: Double? = null
)
@Serializable data class TradingState(
    val schema: Int = 1, val initialized: Boolean = false, val running: Boolean = false,
    val startedAt: Long = 0, val deposit: Double = 0.0, val wallet: Double = 0.0,
    val price: Double = 0.0, val tickAt: Long = 0, val nextId: Long = 1,
    val fx: Double = 16000.0, val entryFeeRate: Double = 0.05, val closeFeeRate: Double = 0.05,
    val positions: List<Position> = emptyList(), val closed: List<Position> = emptyList(),
    val equity: List<Sample> = emptyList(), val history: List<SessionRecord> = emptyList(),
    val signals: SignalState = SignalState()
) {
    val locked get() = positions.sumOf { it.margin }
    val available get() = max(0.0, wallet - locked)
    val balance get() = wallet + positions.sumOf { it.settlement(price) }
    val profit get() = balance - deposit
    val percent get() = if (deposit > 0) profit / deposit * 100 else 0.0
}

/** Pure shared ledger. IDR accounting, SOLUSDT prices, fixed FX per entry, no exchange orders. */
class TradingEngine(initial: TradingState = TradingState()) {
    var state: TradingState = initial
        private set

    fun configure(fx: Double, entryFee: Double, closeFee: Double) {
        require(fx.isFinite() && fx > 0) { "Kurs harus lebih dari nol." }
        require(entryFee.isFinite() && closeFee.isFinite() && entryFee in 0.0..5.0 && closeFee in 0.0..5.0) {
            "Biaya harus 0–5 persen."
        }
        state = state.copy(fx = fx, entryFeeRate = entryFee, closeFeeRate = closeFee)
    }

    fun reset(amount: Double, now: Long) {
        require(amount.isFinite() && amount > 0 && amount <= 1e15) { "Saldo harus > 0 dan maksimal 1.000 triliun." }
        stop(now, "RESET SALDO")
        val previous = state
        val history = if (previous.initialized) previous.history + SessionRecord(
            previous.startedAt, now, previous.deposit, previous.wallet, previous.closed, previous.equity, previous.fx
        ) else previous.history
        state = TradingState(initialized = true, startedAt = now, deposit = amount, wallet = amount,
            nextId = previous.nextId, price = previous.price, tickAt = previous.tickAt,
            fx = previous.fx, entryFeeRate = previous.entryFeeRate, closeFeeRate = previous.closeFeeRate,
            history = history, signals = previous.signals, equity = listOf(Sample(now, previous.price, amount, 0.0)))
    }

    fun fresh(now: Long) = state.price > 0 && now - state.tickAt in 0..15_000
    fun start(now: Long) {
        require(state.initialized) { "Isi saldo simulasi terlebih dahulu." }
        require(fresh(now)) { "Tunggu harga live Binance sebelum menyalakan simulasi." }
        state = state.copy(running = true)
    }
    fun stop(now: Long, reason: String = "SISTEM OFF") {
        state.positions.toList().forEach { close(it.id, now, reason) }
        state = state.copy(running = false)
    }
    fun recover(now: Long) = stop(now, "PEMULIHAN · HARGA TERAKHIR")

    /** Reconcile exposed positions while keeping user-requested monitoring enabled. */
    fun interruptFeed(now: Long, reason: String) {
        state.positions.toList().forEach { close(it.id, now, reason) }
    }

    fun open(side: Side, margin: Double, leverage: Int, now: Long, tp: Double? = null, sl: Double? = null) {
        require(state.running && fresh(now)) { "Sistem harus ON dan harga harus live." }
        require(margin.isFinite() && margin > 0 && leverage in 1..125) { "Margin harus > 0; leverage 1–125x." }
        val fee = margin * leverage * state.entryFeeRate / 100
        require(margin + fee <= state.available + max(1e-7, state.available * 1e-12)) { "Saldo tersedia tidak cukup untuk modal dan biaya entry." }
        validateLevels(side, state.price, tp, sl)
        val p = Position(state.nextId, side, state.price, margin, leverage,
            margin * leverage / state.fx / state.price, fee, state.closeFeeRate, state.fx, now, tp, sl)
        val sample = Sample(now, state.price, p.profit(state.price), p.roi(state.price))
        state = state.copy(wallet = state.wallet - fee, nextId = state.nextId + 1,
            positions = state.positions + p.copy(samples = listOf(sample), worst = sample.value, best = sample.value))
        recordEquity(now, true)
    }
    fun levels(id: Long, tp: Double?, sl: Double?) {
        val p = state.positions.firstOrNull { it.id == id } ?: error("Posisi sudah ditutup.")
        validateLevels(p.side, state.price, tp, sl)
        state = state.copy(positions = state.positions.map { if (it.id == id) it.copy(tp = tp, sl = sl) else it })
    }
    private fun validateLevels(side: Side, price: Double, tp: Double?, sl: Double?) {
        require(tp == null || tp.isFinite() && tp > 0 && if (side == Side.LONG) tp > price else tp < price) {
            "TP harus di sisi profit dari harga saat ini."
        }
        require(sl == null || sl.isFinite() && sl > 0 && if (side == Side.LONG) sl < price else sl > price) {
            "SL harus di sisi rugi dari harga saat ini."
        }
    }
    fun close(id: Long, now: Long, reason: String = "MANUAL") {
        val p = state.positions.firstOrNull { it.id == id } ?: return
        val price = state.price.takeIf { it > 0 } ?: p.entry
        val net = p.profit(price)
        val closed = p.copy(closedAt = now, exit = price, net = net, reason = reason,
            samples = p.samples + Sample(now, price, net, p.roi(price)))
        state = state.copy(wallet = max(0.0, state.wallet + p.settlement(price)),
            positions = state.positions.filterNot { it.id == id }, closed = state.closed + closed)
        recordEquity(now, true)
    }
    fun tick(price: Double, now: Long) {
        if (!price.isFinite() || price <= 0 || now < state.tickAt) return
        state = state.copy(price = price, tickAt = now)
        state.positions.toList().forEach { p ->
            val reason = when {
                p.gross(price) - p.exitFee(price) <= -p.margin -> "MARGIN HABIS"
                p.tp != null && (if (p.side == Side.LONG) price >= p.tp else price <= p.tp) -> "TAKE PROFIT"
                p.sl != null && (if (p.side == Side.LONG) price <= p.sl else price >= p.sl) -> "STOP LOSS"
                else -> null
            }
            if (reason != null) close(p.id, now, reason)
        }
        state = state.copy(positions = state.positions.map { p ->
            val value = p.profit(price)
            val shouldSample = now - (p.samples.lastOrNull()?.time ?: 0) >= 20_000 ||
                value < (p.worst ?: value) || value > (p.best ?: value)
            if (shouldSample) p.copy(samples = compact(p.samples + Sample(now, price, value, p.roi(price))),
                worst = minOf(p.worst ?: value, value), best = maxOf(p.best ?: value, value)) else p
        })
        recordEquity(now)
    }
    private fun compact(samples: List<Sample>): List<Sample> {
        if (samples.size <= 20_000) return samples
        // Keep extrema while reducing older samples, rather than dropping the beginning of a position.
        val older = samples.take(16_000).chunked(4).flatMap { bucket ->
            listOf(bucket.minBy { it.value }, bucket.maxBy { it.value }).distinct().sortedBy { it.time }
        }
        return (listOf(samples.first()) + older + samples.drop(16_000)).distinctBy { it.time }
    }
    fun recordEquity(now: Long, force: Boolean = false) {
        if (!state.initialized) return
        val recent = state.equity.filter { it.time >= now - 172_800_000 }
        val sample = Sample(now, state.price, state.balance, state.percent)
        state = state.copy(equity = if (force || now - (recent.lastOrNull()?.time ?: 0) >= 20_000)
            recent + sample else recent)
    }
}
