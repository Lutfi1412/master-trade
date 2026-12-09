package com.example.trading_master

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

expect fun platformLoad(): String?
expect fun platformIsWeb(): Boolean
expect fun platformExport(name: String, content: String)
expect fun platformSave(value: String)
expect fun platformNow(): Long
expect fun platformTime(value: Long, date: Boolean = false): String
expect fun platformHttpClient(): HttpClient
expect fun platformBackground(running: Boolean)
expect suspend fun platformInstallLifecycle(onExit: () -> Unit): Boolean

object TradingRuntime {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ledger = TradingEngine()
    var state by mutableStateOf(ledger.state)
        private set
    var connection by mutableStateOf("Menghubungkan Binance…")
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var now by mutableStateOf(platformNow())
        private set
    var blocked by mutableStateOf(false)
        private set
    private var booted = false
    private var lastSave = 0L
    private var storageHealthy = true
    private var resumeWhenLive = false

    // Called only by Android's restarted foreground service, after crash recovery.
    fun resumeMonitoring() {
        if (!blocked) resumeWhenLive = true
    }

    suspend fun boot() {
        if (booted) return
        booted = true
        if (!platformInstallLifecycle { stop("TAB DITUTUP · HARGA TERAKHIR") }) {
            blocked = true
            connection = "Wallet terkunci di tab lain atau Web Locks tidak tersedia. Tutup tab lain, gunakan browser modern di localhost/HTTPS, lalu muat ulang."
            return
        }
        try {
            val saved = platformLoad()
            if (saved != null) {
                val restored = json.decodeFromString<TradingState>(saved)
                require(restored.schema == 1) { "Versi data tidak didukung." }
                SignalRuntime.restore(restored.signals)
                // Do not let stale open positions resume after a process crash or reload.
                val recovery = TradingEngine(restored)
                val hadPositions = restored.positions.isNotEmpty()
                recovery.recover(now)
                replace(recovery.state)
                if (hadPositions) message = "Sesi terputus: posisi ditutup memakai snapshot harga terakhir yang tersimpan."
            }
        } catch (e: Exception) {
            blocked = true
            connection = "Data lokal gagal dibaca. Data asli dipertahankan. ${e.message}"
            return
        }
        publish(true)
        scope.launch {
            while (isActive) {
                delay(1000)
                now = platformNow()
                if (state.running && !ledger.fresh(now)) interruptFeed("FEED TERPUTUS · HARGA TERAKHIR")
                if (now - lastSave >= 5000) publish(true)
            }
        }
        scope.launch { feed() }
    }

    private fun replace(value: TradingState) { ledger = TradingEngine(value); state = value }

    private fun publish(save: Boolean = false) {
        state = ledger.state.copy(signals = SignalRuntime.state)
        if (save) {
            try {
                platformSave(json.encodeToString(state))
                lastSave = platformNow()
                storageHealthy = true
            } catch (e: Exception) {
                storageHealthy = false
                resumeWhenLive = false
                ledger.stop(platformNow(), "PENYIMPANAN GAGAL")
                SignalRuntime.stop()
                state = ledger.state.copy(signals = SignalRuntime.state)
                platformBackground(false)
                message = "Penyimpanan lokal gagal. Simulasi dihentikan: ${e.message}"
            }
        }
    }
    fun clearMessage() { message = null }
    fun save() { if (!blocked) publish(true) }
    fun action(block: TradingEngine.() -> Unit) {
        if (blocked) return
        try {
            val wasRunning = state.running
            ledger.block()
            publish(true)
            if (wasRunning && !state.running) {
                resumeWhenLive = false
                SignalRuntime.stop()
                platformBackground(false)
            }
        } catch (e: Exception) { message = e.message ?: "Tindakan gagal." }
    }
    fun toggle() {
        if (state.running) stop() else {
            if (!storageHealthy) { publish(true); if (!storageHealthy) return }
            action { start(platformNow()) }
            if (state.running) {
                try { platformBackground(true); SignalRuntime.start() }
                catch (e: Exception) { stop("LAYANAN LATAR GAGAL"); message = e.message }
            }
        }
    }
    fun stop(reason: String = "SISTEM OFF") {
        resumeWhenLive = false
        if (blocked) return
        ledger.stop(platformNow(), reason)
        SignalRuntime.stop()
        publish(true)
        platformBackground(false)
    }

    private fun interruptFeed(reason: String) {
        if (state.positions.isEmpty()) return
        ledger.interruptFeed(platformNow(), reason)
        publish(true)
    }

    private suspend fun feed() {
        val client = platformHttpClient()
        var retry = 1000L
        var lastUi = 0L
        while (currentCoroutineContext().isActive) {
            connection = "Menghubungkan Binance…"
            try {
                client.webSocket("wss://fstream.binance.com/market/ws/solusdt@aggTrade") {
                    var receivedAt = platformNow()
                    val watchdog = launch {
                        while (isActive) {
                            delay(5000)
                            if (platformNow() - receivedAt > 15_000) {
                                this@webSocket.cancel("Feed tidak mengirim data")
                            }
                        }
                    }
                    try {
                        for (frame in incoming) {
                            if (frame !is Frame.Text) continue
                            val data = json.parseToJsonElement(frame.readText()).jsonObject
                            if (data["s"]?.jsonPrimitive?.content != "SOLUSDT") continue
                            val price = data["p"]?.jsonPrimitive?.doubleOrNull ?: continue
                            val eventTime = data["E"]?.jsonPrimitive?.longOrNull ?: continue
                            val time = platformNow()
                            if (time - eventTime !in -5000..15_000) continue
                            receivedAt = time
                            if (ledger.state.running && !ledger.fresh(time)) interruptFeed("JEDA FEED · HARGA TERAKHIR")
                            val closedBefore = ledger.state.closed.size
                            ledger.tick(price, time)
                            if (resumeWhenLive && ledger.fresh(time)) {
                                resumeWhenLive = false
                                if (!state.running && state.initialized && storageHealthy && !blocked) {
                                    ledger.start(time)
                                    publish(true)
                                    if (state.running) SignalRuntime.start()
                                }
                            }
                            if (time - lastUi >= 250 || closedBefore != ledger.state.closed.size) {
                                publish(closedBefore != ledger.state.closed.size)
                                lastUi = time
                            }
                            connection = "LIVE · Binance Futures"
                            retry = 1000L
                        }
                    } finally { watchdog.cancel() }
                }
            } catch (e: Exception) {
                if (!currentCoroutineContext().isActive) throw e
            }
            if (state.running) interruptFeed("FEED TERPUTUS · HARGA TERAKHIR")
            connection = "Feed terputus · mencoba lagi ${retry / 1000} dtk"
            delay(retry)
            retry = (retry * 2).coerceAtMost(30_000)
        }
    }
}
