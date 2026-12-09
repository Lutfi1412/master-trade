package com.example.trading_master

import androidx.compose.runtime.*
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.*
import kotlinx.coroutines.*

/** Shares the simulator lifetime and persistence; no minute recorder or training-data jobs. */
object SignalRuntime {
    private var engine = SignalEngine()
    var state by mutableStateOf(engine.state); private set
    var tapes by mutableStateOf<Map<SignalPair, List<SignalTrade>>>(emptyMap()); private set
    var statuses by mutableStateOf<Map<SignalPair, String>>(emptyMap()); private set
    var streaks by mutableStateOf<Map<String, Int>>(emptyMap()); private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val updated = mutableMapOf<SignalPair, Long>()
    fun restore(value: SignalState) { value.settings.validate(); engine = SignalEngine(value); state = engine.state }
    private fun publish(save: Boolean = false) {
        state = engine.state
        streaks = state.settings.pairs().flatMap { p -> listOf("BUY", "SELL").map { "${p.key}|$it" to engine.streak(p, it) } }.toMap()
        if (save) TradingRuntime.save()
    }
    fun configure(value: SignalSettings) {
        check(!TradingRuntime.blocked) { "Data lokal terkunci atau gagal dibaca." }
        val old = state.settings
        engine.configure(value)
        publish(true)
        val changedSource = old.copy(dominancePct = value.dominancePct, streak = value.streak,
            logUnlimited = value.logUnlimited, logMax = value.logMax, leverage = value.leverage) != value
        if (changedSource && TradingRuntime.state.running) { stop(); start() }
    }
    fun seen(id: Long) { if (!TradingRuntime.blocked) { engine.seen(id); publish(true) } }
    fun delete(ids: Set<Long>) { if (!TradingRuntime.blocked) { engine.delete(ids); publish(true) } }
    fun start() {
        if (job?.isActive == true) return
        engine.resetSession()
        engine.system(platformNow(), "Sistem ON", "Signal dan simulasi aktif")
        publish(true)
        if (!TradingRuntime.state.running) return
        job = scope.launch {
            val client = platformHttpClient()
            try {
                val cfg = state.settings
                if (cfg.server) launch { serverLoop { text ->
                    val snapshot = SignalFeed.snapshot(text)
                    cfg.pairs().forEach { pair -> snapshot[pair]?.let { receive(pair, it.take(cfg.limit)) } }
                } } else cfg.pairs().forEach { pair -> launch {
                    var retry = 1000L
                    while (isActive) {
                        statuses = statuses + (pair to "Menghubungkan…")
                        engine.resetPair(pair)
                        tapes = tapes - pair; updated.remove(pair)
                        try {
                            coroutineScope { client.webSocket(SignalFeed.streamUrl(pair)) {
                                val buffer = SignalBuffer(cfg.limit)
                                var dirty = false
                                var received = platformNow()
                                val seed = launch {
                                    try {
                                        val trades = withTimeout(15_000) {
                                            val response = client.get(SignalFeed.restUrl(pair, cfg.limit))
                                            check(response.status.value == 200) { "REST HTTP ${response.status.value}" }
                                            SignalFeed.seed(response.bodyAsText())
                                        }
                                        buffer.seed(trades); dirty = true
                                    } catch (e: Exception) {
                                        currentCoroutineContext().ensureActive()
                                        error("Isi awal REST gagal: ${e.message}")
                                    }
                                }
                                val flush = launch {
                                    while (isActive) {
                                        delay(200)
                                        check(platformNow() - received < 20_000) { "Feed tidak mengirim transaksi" }
                                        if (dirty) { dirty = false; receive(pair, buffer.snapshot()) }
                                    }
                                }
                                try {
                                    for (frame in incoming) {
                                        if (frame !is Frame.Text) continue
                                        val trade = SignalFeed.stream(frame.readText()) ?: continue
                                        if (platformNow() - trade.ts !in -5000..15_000) continue
                                        received = platformNow(); retry = 1000L
                                        buffer.push(trade); dirty = true
                                    }
                                } finally { seed.cancel(); flush.cancel() }
                            } }
                        } catch (e: Exception) {
                            currentCoroutineContext().ensureActive()
                            statuses = statuses + (pair to "Terputus · ${e.message?.take(120)}")
                        }
                        if (statuses[pair] == "LIVE") statuses = statuses + (pair to "Terputus · menyambungkan ulang")
                        tapes = tapes - pair; updated.remove(pair); engine.resetPair(pair)
                        engine.system(platformNow(), "Terputus", "${pair.symbol} ${pair.market.label}: mencoba lagi ${retry / 1000} dtk")
                        publish(true)
                        delay(retry); retry = (retry * 2).coerceAtMost(30_000)
                    }
                } }
                while (isActive) {
                    delay(1000)
                    val time = platformNow()
                    engine.outcomes(time, tapes.filterKeys { time - (updated[it] ?: 0) in 0..15_000 }.mapValues { it.value.first().price })
                    publish()
                }
            } finally { client.close() }
        }
    }
    private suspend fun serverLoop(onText: (String) -> Unit) {
        val client = platformHttpClient()
        var retry = 1000L
        try {
            while (currentCoroutineContext().isActive) {
                try {
                    coroutineScope { client.webSocket(state.settings.wsUrl) {
                        var last = platformNow()
                        val watchdog = launch { while (isActive) { delay(5000); check(platformNow() - last < 20_000) { "Snapshot kedaluwarsa" } } }
                        try { for (frame in incoming) if (frame is Frame.Text) { onText(frame.readText()); last = platformNow(); retry = 1000L } }
                        finally { watchdog.cancel() }
                    } }
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    statuses = state.settings.pairs().associateWith { "Terputus · ${e.message?.take(120)}" }
                }
                statuses = state.settings.pairs().associateWith { "Terputus · menyambungkan ulang" }
                tapes = emptyMap(); updated.clear(); engine.resetSession()
                engine.system(platformNow(), "Terputus", "Server snapshot: mencoba lagi")
                publish(true); delay(retry); retry = (retry * 2).coerceAtMost(30_000)
            }
        } finally { client.close() }
    }
    private fun receive(pair: SignalPair, trades: List<SignalTrade>) {
        if (!TradingRuntime.state.running || trades.isEmpty()) return
        tapes = tapes + (pair to trades); updated[pair] = platformNow()
        statuses = statuses + (pair to "LIVE")
        val emitted = engine.accept(pair, trades, platformNow())
        publish(emitted.isNotEmpty())
    }
    fun stop() {
        val active = job != null
        job?.cancel(); job = null
        tapes = emptyMap(); statuses = emptyMap(); updated.clear(); engine.resetSession()
        if (active) engine.system(platformNow(), "Sistem OFF", "Pemantauan signal dihentikan")
        publish()
    }
}
