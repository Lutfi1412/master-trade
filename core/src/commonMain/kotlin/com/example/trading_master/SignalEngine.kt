package com.example.trading_master

import kotlinx.serialization.Serializable
import kotlin.math.*

@Serializable enum class SignalMarket(val label: String, val key: String) { FUTURE("Future", "future"), SPOT("Trade", "spot") }
@Serializable data class SignalSettings(
    val dominancePct: Double = 88.0, val streak: Int = 15,
    val symbols: List<String> = listOf("BTCUSDT", "SOLUSDT"), val limit: Int = 50,
    val spot: Boolean = true, val future: Boolean = true,
    val server: Boolean = false, val wsUrl: String = "",
    val logUnlimited: Boolean = false, val logMax: Int = 300, val leverage: Int = 10
) {
    fun validate() {
        require(dominancePct.isFinite() && dominancePct in 51.0..100.0) { "Minimum unggul harus 51–100%." }
        require(streak in 1..200) { "Berturut-turut harus 1–200 kali." }
        require(symbols.size in 1..6 && symbols.distinct().size == symbols.size && symbols.all { it.matches(Regex("[A-Z0-9]{3,20}")) }) { "Isi 1–6 simbol unik, misalnya BTCUSDT,SOLUSDT." }
        require(limit in 1..1000 && (spot || future)) { "Limit harus 1–1000 dan pilih minimal satu pasar." }
        require(!server || wsUrl.startsWith("wss://") || wsUrl.startsWith("ws://")) { "Alamat server harus ws:// atau wss://." }
        require(logMax in 10..1_000_000 && leverage in 1..125) { "Kapasitas log 10–1.000.000; leverage 1–125x." }
    }
    fun pairs() = symbols.flatMap { s -> SignalMarket.entries.filter { if (it == SignalMarket.SPOT) spot else future }.map { SignalPair(s, it) } }
}
data class SignalPair(val symbol: String, val market: SignalMarket) { val key get() = "$symbol|${market.key}" }
@Serializable data class SignalTrade(val price: Double, val qty: Double, val ts: Long, val status: String, val time: String = "")
@Serializable data class SignalWindow(
    val n: Int, val seconds: Double, val buyCnt: Int, val maxTradeUsdt: Double,
    val maxTradeSide: String, val priceOldest: Double, val priceHigh: Double, val priceLow: Double, val vwap: Double
)
@Serializable data class SignalLog(
    val id: Long, val ts: Long, val type: String = "SIGNAL", val title: String,
    val message: String = "", val symbol: String = "", val market: SignalMarket = SignalMarket.FUTURE,
    val side: String = "", val buy: Double = 0.0, val sell: Double = 0.0,
    val sharePct: Int = 0, val streak: Int = 0, val thrPct: Double = 0.0,
    val trades: List<SignalTrade> = emptyList(), val stats: SignalWindow? = null,
    val seen: Boolean = false, val outcomes: Map<Int, Double> = emptyMap()
)
@Serializable data class SignalState(val settings: SignalSettings = SignalSettings(), val logs: List<SignalLog> = emptyList(), val nextId: Long = 1)
data class SignalTotals(val buy: Double, val sell: Double) {
    val buyPct get() = if (buy + sell > 0) buy / (buy + sell) * 100 else 0.0
    val sellPct get() = if (buy + sell > 0) sell / (buy + sell) * 100 else 0.0
}
fun signalTotals(trades: List<SignalTrade>) = SignalTotals(trades.filter { it.status == "BUY" }.sumOf { it.qty }, trades.filter { it.status == "SELL" }.sumOf { it.qty })

/** Pure KMP port of mining-trade's eight dominance rules. Snapshots are newest first. */
class SignalEngine(initial: SignalState = SignalState()) {
    var state = initial; private set
    private val previous = mutableMapOf<String, List<SignalTrade>>()
    private val streaks = mutableMapOf<String, Int>()
    private val fired = mutableMapOf<String, Long>()
    fun streak(pair: SignalPair, side: String) = streaks["${pair.key}|$side"] ?: 0
    fun resetPair(pair: SignalPair) { previous.remove(pair.key); listOf("BUY", "SELL").forEach { streaks.remove("${pair.key}|$it") } }
    fun resetSession() { previous.clear(); streaks.clear(); fired.clear() }
    fun configure(settings: SignalSettings) {
        settings.validate()
        if (settings.dominancePct != state.settings.dominancePct || settings.streak != state.settings.streak) streaks.clear()
        state = state.copy(settings = settings)
        trim()
    }
    private fun trim() {
        val cfg = state.settings
        state = state.copy(logs = (if (cfg.logUnlimited) state.logs else state.logs.take(cfg.logMax))
            .mapIndexed { i, e -> if (i >= 500 && e.trades.size > 1) e.copy(trades = e.trades.take(1)) else e })
    }
    private fun append(log: SignalLog) { state = state.copy(logs = listOf(log) + state.logs, nextId = state.nextId + 1); trim() }
    fun system(now: Long, title: String, message: String = "") = append(SignalLog(state.nextId, now, "SYSTEM", title, message))
    fun seen(id: Long) { state = state.copy(logs = state.logs.map { if (it.id == id) it.copy(seen = true) else it }) }
    fun delete(ids: Set<Long>) { state = state.copy(logs = state.logs.filterNot { it.id in ids }) }
    fun accept(pair: SignalPair, trades: List<SignalTrade>, now: Long): List<SignalLog> {
        if (trades.isEmpty() || trades.any { !it.price.isFinite() || it.price <= 0 || !it.qty.isFinite() || it.qty < 0 || it.status !in listOf("BUY", "SELL") }) return emptyList()
        if (previous[pair.key] == trades) return emptyList()
        previous[pair.key] = trades.toList()
        val cfg = state.settings
        val totals = signalTotals(trades)
        val result = mutableListOf<SignalLog>()
        for (side in listOf("BUY", "SELL")) {
            val key = "${pair.key}|$side"
            val share = if (side == "BUY") totals.buyPct else totals.sellPct
            val count = if (share >= cfg.dominancePct) (streaks[key] ?: 0) + 1 else 0
            streaks[key] = if (count >= cfg.streak) 0 else count
            if (count < cfg.streak || fired[key]?.let { now - it < 60_000 } == true) continue
            fired[key] = now
            val largest = trades.maxBy { it.qty }
            val coins = trades.sumOf { it.qty / it.price }
            val stats = if (trades.size < 2) null else SignalWindow(trades.size,
                max(0.0, (trades.first().ts - trades.last().ts) / 1000.0), trades.count { it.status == "BUY" },
                largest.qty, largest.status, trades.last().price, trades.maxOf { it.price }, trades.minOf { it.price },
                if (coins > 0) (totals.buy + totals.sell) / coins else trades.first().price)
            val log = SignalLog(state.nextId, now, title = "$side • ${pair.market.label} ${pair.symbol.removeSuffix("USDT")}",
                symbol = pair.symbol, market = pair.market, side = side, buy = totals.buy, sell = totals.sell,
                sharePct = floor(share + .5).toInt(), streak = cfg.streak, thrPct = cfg.dominancePct, trades = trades.toList(), stats = stats)
            append(log); result += log
        }
        return result
    }
    /** Same five horizons and five-minute tolerance; missing/offline prices remain missing. */
    fun outcomes(now: Long, prices: Map<SignalPair, Double>) {
        state = state.copy(logs = state.logs.map { log ->
            val price = prices[SignalPair(log.symbol, log.market)]
            if (log.type != "SIGNAL" || price == null) log else {
                val due = listOf(5, 15, 60, 240, 720).filter { it !in log.outcomes && now - log.ts - it * 60_000L in 0..300_000L }
                if (due.isEmpty()) log else log.copy(outcomes = log.outcomes + due.associateWith { price })
            }
        })
    }
}

data class SignalAnalysis(
    val n: Int, val buy: Int, val sell: Int, val spanMin: Double, val weightedBuyPct: Int, val score: Int,
    val flips: Int, val longest: Int, val current: Int, val currentSide: String, val recentBuy: Int, val recentSell: Int,
    val first: Double, val last: Double, val low: Double, val high: Double, val confidence: String,
    val hits: Map<Int, Pair<Int, Int>>, val staleMinutes: Long
) {
    val direction get() = when { score >= 40 -> "Condong NAIK (cukup kuat)"; score >= 15 -> "Condong naik (lemah)"; score > -15 -> "NETRAL / belum jelas"; score > -40 -> "Condong turun (lemah)"; else -> "Condong TURUN (cukup kuat)" }
}
/** Same 35% time-weighted balance + 35% recent balance + 30% price direction, half-life 30 min. */
fun analyzeSignals(logs: List<SignalLog>, pair: SignalPair, now: Long): SignalAnalysis? {
    val list = logs.filter { it.type == "SIGNAL" && it.symbol == pair.symbol && it.market == pair.market && it.trades.isNotEmpty() }.sortedBy { it.ts }
    if (list.isEmpty()) return null
    val first = list.first(); val last = list.last(); val n = list.size
    val span = (last.ts - first.ts) / 60_000.0
    var recent = list.filter { it.ts >= last.ts - 1_800_000 }
    if (recent.size < 4) recent = list.takeLast(5)
    val rb = recent.count { it.side == "BUY" }; val rs = recent.size - rb
    val wb = list.filter { it.side == "BUY" }.sumOf { .5.pow((last.ts - it.ts) / 1_800_000.0) }
    val ws = list.filter { it.side == "SELL" }.sumOf { .5.pow((last.ts - it.ts) / 1_800_000.0) }
    val prices = list.map { it.trades.first().price }; val low = prices.min(); val high = prices.max()
    var flips = 0; var longest = 1; var current = 1
    for (i in 1 until n) { if (list[i].side == list[i - 1].side) current++ else { flips++; current = 1 }; longest = max(longest, current) }
    var raw = .35 * (wb - ws) / (wb + ws) + .35 * (rb - rs) / recent.size + .3 * (if (high > low) ((prices.last() - prices.first()) / (high - low)).coerceIn(-1.0, 1.0) else 0.0)
    if (n > 1 && flips.toDouble() / (n - 1) > .5) raw *= .6
    val hits = listOf(15, 30).associateWith { h ->
        var total = 0; var hit = 0; var j = 0
        for (i in list.indices) {
            j = max(j, i + 1)
            while (j < n && list[j].ts - list[i].ts < h * 60_000L) j++
            if (j < n) { total++; val diff = prices[j] - prices[i]; if (if (list[i].side == "BUY") diff > 0 else diff < 0) hit++ }
        }; hit to total
    }
    val buy = list.count { it.side == "BUY" }
    return SignalAnalysis(n, buy, n - buy, span, floor(wb / (wb + ws) * 100 + .5).toInt(), floor(raw * 100 + .5).toInt().coerceIn(-100, 100),
        flips, longest, current, last.side, rb, rs, prices.first(), prices.last(), low, high,
        if (n < 10 || span < 60) "Rendah" else if (n < 30 || span < 360) "Sedang" else "Cukup", hits, max(0L, (now - last.ts) / 60_000))
}
