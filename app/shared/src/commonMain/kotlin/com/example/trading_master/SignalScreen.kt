@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.example.trading_master

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.Json
import kotlin.math.*

@Composable internal fun SignalScreen() {
    var tab by remember { mutableStateOf("Dashboard") }
    val state = SignalRuntime.state
    SectionHeading("Signal", "Arus transaksi BTC & SOL · Trade dan Futures")
    SectionTabs(listOf("Dashboard", "Log aktivitas", "Analisis", "Pengaturan"), tab, { tab = it })
    when (tab) {
        "Dashboard" -> {
            SurfaceBox {
                StatusPill(if (TradingRuntime.state.running) "PEMANTAUAN AKTIF" else "PEMANTAUAN OFF", if (TradingRuntime.state.running) Up else Muted)
                ResponsiveGrid(4, minWidth = 112.dp, maxColumns = 4) { index ->
                    when (index) {
                        0 -> SignalMetric("Dominasi minimum", "${number(state.settings.dominancePct, 1)}%", Accent)
                        1 -> SignalMetric("Berturut-turut", "${state.settings.streak} kali", Accent)
                        2 -> SignalMetric("Signal tercatat", state.logs.count { it.type == "SIGNAL" }.toString())
                        else -> SignalMetric("Belum dibaca", state.logs.count { it.type == "SIGNAL" && !it.seen }.toString())
                    }
                }
                Text(if (TradingRuntime.state.running) "Dominasi berdasarkan nilai USDT. Jeda signal untuk aturan yang sama: 60 detik."
                    else "Nyalakan sistem dari switch di atas untuk memantau simulasi dan signal.", color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
            }
            val pairs = state.settings.pairs()
            ResponsiveGrid(pairs.size, minWidth = 340.dp, gap = 16.dp) { index -> SignalTape(pairs[index]) }
        }
        "Pengaturan" -> SignalSettingsPanel(state.settings)
        "Log aktivitas" -> SignalLogs(state.logs)
        else -> SignalAnalysisPanel(state)
    }
}

@Composable private fun SignalTape(pair: SignalPair) = SurfaceBox {
    val trades = SignalRuntime.tapes[pair].orEmpty()
    val totals = signalTotals(trades)
    var shown by remember { mutableStateOf(6) }
    val status = SignalRuntime.statuses[pair] ?: "OFF"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("${pair.symbol.removeSuffix("USDT")} / USDT", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(if (pair.market == SignalMarket.SPOT) "Trade · spot" else "Futures · perpetual", color = Muted, fontSize = 11.sp)
        }
        StatusPill(if (status == "LIVE") "LIVE" else if (status == "OFF") "OFF" else "KONEKSI", if (status == "LIVE") Up else Muted)
    }
    if (status != "LIVE" && status != "OFF") Text(status, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
    ResponsiveGrid(2, minWidth = 112.dp) { index ->
        if (index == 0) SignalMetric("BUY · ${number(totals.buyPct, 1)}%", usd(totals.buy), Up)
        else SignalMetric("SELL · ${number(totals.sellPct, 1)}%", usd(totals.sell), Down)
    }
    LinearProgressIndicator(progress = { (totals.buyPct / 100).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = Up, trackColor = Down)
    val cfg = SignalRuntime.state.settings
    ResponsiveGrid(2, minWidth = 112.dp) { index ->
        val side = if (index == 0) "BUY" else "SELL"
        Text("Streak $side  ${SignalRuntime.streaks["${pair.key}|$side"] ?: 0}/${cfg.streak}", color = Muted, fontSize = 11.sp)
    }
    Text("${trades.size}/${cfg.limit} transaksi · terbaru di atas · WIB", color = Muted, fontSize = 11.sp)
    TradeTable(trades.take(shown))
    if (shown < trades.size) OutlinedButton(onClick = { shown += 25 }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("Tampilkan lebih banyak") }
}

@Composable private fun SignalMetric(label: String, value: String, color: androidx.compose.ui.graphics.Color = Ink) {
    Column(Modifier.fillMaxWidth().background(Bg, RoundedCornerShape(12.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = Muted, fontSize = 10.sp, lineHeight = 16.sp)
        Text(value, color = color, fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 21.sp)
    }
}

@Composable private fun TradeTable(trades: List<SignalTrade>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 440.dp
        SelectionContainer {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!compact) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("WAKTU WIB", Modifier.weight(1f), color = Muted, fontSize = 10.sp)
                Text("HARGA USDT", Modifier.weight(1.2f), color = Muted, fontSize = 10.sp, textAlign = TextAlign.End)
                Text("NILAI USDT", Modifier.weight(1.2f), color = Muted, fontSize = 10.sp, textAlign = TextAlign.End)
                Text("SISI", Modifier.width(44.dp), color = Muted, fontSize = 10.sp, textAlign = TextAlign.End)
            }
            trades.forEachIndexed { index, trade ->
                val color = if (trade.status == "BUY") Up else Down
                val clock = trade.time.ifBlank { SignalFeed.timeWib(trade.ts) }
                Row(Modifier.fillMaxWidth().background(if (index % 2 == 0) Bg.copy(alpha = .6f) else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (compact) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(clock, color = Muted, fontSize = 10.sp)
                            Text(usd(trade.price, 3), color = Ink, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(trade.status, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(usd(trade.qty), color = color, fontSize = 12.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End)
                        }
                    } else {
                        Text(clock, Modifier.weight(1f), color = Muted, fontSize = 11.sp)
                        Text(number(trade.price, 3), Modifier.weight(1.2f), color = Ink, fontSize = 11.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End)
                        Text(number(trade.qty, 2), Modifier.weight(1.2f), color = color, fontSize = 11.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End)
                        Text(trade.status, Modifier.width(44.dp), color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                    }
                }
            }
            if (trades.isEmpty()) Text("Transaksi akan tampil di sini saat feed aktif.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 16.dp))
        }
        }
    }
}

@Composable private fun SignalSettingsPanel(cfg: SignalSettings) {
    var pct by remember(cfg) { mutableStateOf(cfg.dominancePct.toString()) }
    var streak by remember(cfg) { mutableStateOf(cfg.streak.toString()) }
    var symbols by remember(cfg) { mutableStateOf(cfg.symbols.joinToString(",")) }
    var limit by remember(cfg) { mutableStateOf(cfg.limit.toString()) }
    var spot by remember(cfg) { mutableStateOf(cfg.spot) }
    var future by remember(cfg) { mutableStateOf(cfg.future) }
    var server by remember(cfg) { mutableStateOf(cfg.server) }
    var url by remember(cfg) { mutableStateOf(cfg.wsUrl) }
    var unlimited by remember(cfg) { mutableStateOf(cfg.logUnlimited) }
    var logMax by remember(cfg) { mutableStateOf(cfg.logMax.toString()) }
    var leverage by remember(cfg) { mutableStateOf(cfg.leverage.toString()) }
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<SignalSettings?>(null) }
    fun apply(value: SignalSettings) {
        runCatching { SignalRuntime.configure(value) }.onSuccess { message = "Pengaturan tersimpan. Ambang baru berlaku langsung; perubahan sumber menyambungkan ulang feed." }.onFailure { message = it.message }
    }
    ResponsiveGrid(3, minWidth = 300.dp, maxColumns = 3, gap = 16.dp) { index ->
        when (index) {
            0 -> SurfaceBox {
                StatusPill("01 · ATURAN SIGNAL", Accent)
                Text("Tentukan pemicu", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("Porsi BUY atau SELL yang harus terpenuhi pada pembaruan data berurutan.", color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
                Field(pct, "Minimum unggul (%)", { pct = it })
                Text("Rentang 51–100% · bawaan 88%", color = Muted, fontSize = 11.sp)
                Field(streak, "Berturut-turut (kali)", { streak = it })
                Text("Rentang 1–200 kali · bawaan 15 kali", color = Muted, fontSize = 11.sp)
                Text("Perubahan aturan memulai hitungan streak dari awal.", color = Accent, fontSize = 12.sp, lineHeight = 18.sp)
            }
            1 -> SurfaceBox {
                StatusPill("02 · SUMBER DATA", Accent)
                Text("Koneksi & pasar", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                ChoiceToggle("WebSocket server sendiri", server, { server = it })
                if (server) OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("Alamat ws:// atau wss://", fontSize = 12.sp) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                else Text("Binance publik · REST + WebSocket", color = Muted, fontSize = 12.sp)
                OutlinedTextField(symbols, { symbols = it }, Modifier.fillMaxWidth(), label = { Text("Simbol koin (maks. 6)", fontSize = 12.sp) }, singleLine = true, shape = RoundedCornerShape(12.dp))
                Field(limit, "Transaksi per daftar", { limit = it })
                Text("Limit 1–1000 · bawaan 50 transaksi", color = Muted, fontSize = 11.sp)
                ChoiceToggle("Trade / spot", spot, { spot = it })
                ChoiceToggle("Futures", future, { future = it })
            }
            else -> SurfaceBox {
                StatusPill("03 · LOG & ANALISIS", Accent)
                Text("Riwayat & skenario", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                ChoiceToggle("Simpan log tanpa batas", unlimited, { unlimited = it })
                if (!unlimited) {
                    Field(logMax, "Maksimum log", { logMax = it })
                    Text("10–1.000.000 entri", color = Muted, fontSize = 11.sp)
                }
                Field(leverage, "Leverage analisis (x)", { leverage = it })
                Text("1–125x · hanya untuk skenario analisis", color = Muted, fontSize = 11.sp)
                Text("Detail lengkap untuk 500 log terbaru. Log lama menyimpan harga dan ringkasan.", color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
            }
        }
    }
    SurfaceBox {
        Text("Simpan perubahan", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Text("Pengaturan berlaku pada seluruh panel signal.", color = Muted, fontSize = 12.sp)
        Button(onClick = {
            runCatching {
                SignalSettings(parse(pct), streak.trim().toInt(), symbols.uppercase().split(Regex("[,;\\s]+")).filter { it.isNotBlank() }.distinct(),
                    limit.trim().toInt(), spot, future, server, url.trim(), unlimited,
                    if (unlimited) cfg.logMax else logMax.trim().toInt(), leverage.trim().toInt()).also { it.validate() }
            }.onSuccess { next ->
                if (!next.logUnlimited && next.logMax < SignalRuntime.state.logs.size) pending = next else apply(next)
            }.onFailure { message = it.message ?: "Periksa angka pengaturan." }
        }, enabled = !TradingRuntime.blocked, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(12.dp)) { Text("Simpan pengaturan", fontWeight = FontWeight.SemiBold) }
        message?.let { Text(it, color = Accent, fontSize = 12.sp) }
    }
    pending?.let { next -> AlertDialog(onDismissRequest = { pending = null }, title = { Text("Kurangi kapasitas log?") },
        text = { Text("${SignalRuntime.state.logs.size - next.logMax} log paling lama akan dihapus.") },
        confirmButton = { TextButton(onClick = { apply(next); pending = null }) { Text("Hapus & simpan") } },
        dismissButton = { TextButton(onClick = { pending = null }) { Text("Batal") } }) }
}

@Composable private fun SignalLogs(logs: List<SignalLog>) {
    var filter by remember { mutableStateOf("Semua") }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var deleting by remember { mutableStateOf<Set<Long>?>(null) }
    var detail by remember { mutableStateOf<Long?>(null) }
    var count by remember { mutableStateOf(50) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var exportMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    val filtered = logs.filter { filter == "Semua" || it.type == filter }
    SectionTabs(listOf("Semua", "Signal", "Sistem"), when (filter) { "SIGNAL" -> "Signal"; "SYSTEM" -> "Sistem"; else -> "Semua" },
        { filter = when (it) { "Signal" -> "SIGNAL"; "Sistem" -> "SYSTEM"; else -> "Semua" } })
    SurfaceBox {
        Text("${logs.size} log tersimpan · ${selected.size} dipilih", color = Muted)
        ResponsiveGrid(2, minWidth = 110.dp, maxColumns = 2) { index ->
            if (index == 0) Box {
                OutlinedButton(onClick = { exportMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
                    AppIcon(UiIcon.DOWNLOAD); Spacer(Modifier.width(8.dp)); Text("Ekspor", fontSize = 13.sp)
                }
                DropdownMenu(exportMenu, { exportMenu = false }) {
                    DropdownMenuItem(text = { Text("Unduh JSON") }, onClick = { exportMenu = false; runCatching { platformExport("signal-logs.json", Json { prettyPrint = true; encodeDefaults = true }.encodeToString(SignalRuntime.state)) }.onFailure { exportError = it.message } })
                    DropdownMenuItem(text = { Text("Unduh CSV") }, onClick = { exportMenu = false; runCatching { platformExport("signal-logs.csv", signalCsv(logs)) }.onFailure { exportError = it.message } })
                }
            } else Box {
                OutlinedButton(onClick = { moreMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("Kelola log", fontSize = 13.sp) }
                DropdownMenu(moreMenu, { moreMenu = false }) {
                    DropdownMenuItem(text = { Text(if (selected.isEmpty()) "Pilih semua hasil filter" else "Lepas pilihan") }, onClick = { moreMenu = false; selected = if (selected.isEmpty()) filtered.map { it.id }.toSet() else emptySet() })
                    DropdownMenuItem(text = { Text("Hapus semua log", color = Down) }, enabled = logs.isNotEmpty(), onClick = { moreMenu = false; deleting = logs.map { it.id }.toSet() })
                }
            }
        }
        if (selected.isNotEmpty()) OutlinedButton(onClick = { deleting = selected }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("Hapus ${selected.size} log dipilih", color = Down, fontSize = 13.sp) }
        exportError?.let { Text(it, color = Down) }
    }
    if (filtered.isEmpty()) SurfaceBox { Text("Belum ada log untuk filter ini.", color = Muted) }
    filtered.take(count).forEach { log ->
        SurfaceBox {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(log.id in selected, { selected = if (it) selected + log.id else selected - log.id })
                Column(Modifier.weight(1f)) {
                    Text(log.title + if (!log.seen && log.type == "SIGNAL") " • baru" else "", color = if (log.side == "BUY") Up else if (log.side == "SELL") Down else Accent)
                    Text(platformTime(log.ts, true), color = Muted, fontSize = 11.sp)
                }
            }
            if (log.type == "SIGNAL") {
                Text("Dominasi ${log.sharePct}% · ${log.streak}× · ambang ${number(log.thrPct, 1)}%", fontSize = 12.sp, lineHeight = 19.sp)
                ResponsiveGrid(2, minWidth = 112.dp) { index ->
                    if (index == 0) SignalMetric("BUY", usd(log.buy), Up) else SignalMetric("SELL", usd(log.sell), Down)
                }
                OutlinedButton(onClick = { SignalRuntime.seen(log.id); detail = log.id }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("Lihat snapshot & hasil", fontSize = 13.sp) }
            } else Text(log.message, color = Muted, fontSize = 12.sp)
        }
    }
    if (count < filtered.size) TextButton(onClick = { count += 50 }) { Text("Muat 50 log berikutnya") }
    deleting?.let { ids -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Hapus ${ids.size} log?") },
        text = { Text("Analisis akan memakai log yang tersisa. Penghapusan tidak dapat dibatalkan.") },
        confirmButton = { TextButton(onClick = { SignalRuntime.delete(ids); selected = emptySet(); deleting = null }) { Text("Hapus") } },
        dismissButton = { TextButton(onClick = { deleting = null }) { Text("Batal") } }) }
    logs.firstOrNull { it.id == detail }?.let { log ->
        AlertDialog(onDismissRequest = { detail = null }, title = { Text(log.title) }, text = {
            Column(Modifier.heightIn(max = 550.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${platformTime(log.ts, true)} · ${log.sharePct}% · ${log.streak}×", color = Accent)
                log.stats?.let { stats -> Text("Jendela ${stats.n} transaksi / ${number(stats.seconds, 1)} detik\nBUY ${stats.buyCnt} transaksi\nTerbesar ${usd(stats.maxTradeUsdt)} ${stats.maxTradeSide}\nHigh ${usd(stats.priceHigh, 3)} / Low ${usd(stats.priceLow, 3)}\nVWAP ${usd(stats.vwap, 3)}", fontSize = 12.sp) }
                listOf(5, 15, 60, 240, 720).forEach { minutes ->
                    val price = log.outcomes[minutes]
                    Text("+$minutes menit: ${price?.let { usd(it, 3) } ?: "belum tercatat"}", color = Muted, fontSize = 12.sp)
                }
                if (log.trades.size == 1 && (log.stats?.n ?: 0) > 1) Text("Log lama diringkas; hanya transaksi terbaru disimpan.", color = Muted)
                TradeTable(log.trades)
            }
        }, confirmButton = { TextButton(onClick = { detail = null }) { Text("Tutup") } })
    }
}

internal fun signalCsv(logs: List<SignalLog>): String {
    fun cell(value: Any?) = "\"${value.toString().replace("\"", "\"\"")}\""
    return "id,ts,type,symbol,market,side,buy_usdt,sell_usdt,share_pct,streak,threshold_pct,price,px5m,px15m,px1h,px4h,px12h,title,message\n" + logs.joinToString("\n") { e ->
        listOf(e.id, e.ts, e.type, e.symbol, e.market.label, e.side, e.buy, e.sell, e.sharePct, e.streak, e.thrPct,
            e.trades.firstOrNull()?.price ?: "", e.outcomes[5] ?: "", e.outcomes[15] ?: "", e.outcomes[60] ?: "", e.outcomes[240] ?: "", e.outcomes[720] ?: "", e.title, e.message).joinToString(",", transform = ::cell)
    }
}

@Composable private fun SignalAnalysisPanel(state: SignalState) {
    val pairs = (state.settings.pairs() + state.logs.filter { it.type == "SIGNAL" }.map { SignalPair(it.symbol, it.market) }).distinct()
    var key by remember { mutableStateOf(pairs.firstOrNull()?.key) }
    val pair = pairs.firstOrNull { it.key == key } ?: pairs.first()
    SectionTabs(pairs.map { "${it.symbol.removeSuffix("USDT")} · ${it.market.label}" }, "${pair.symbol.removeSuffix("USDT")} · ${pair.market.label}",
        { name -> key = pairs.first { "${it.symbol.removeSuffix("USDT")} · ${it.market.label}" == name }.key })
    val a = analyzeSignals(state.logs, pair, TradingRuntime.now)
    if (a == null) { SurfaceBox { Text("Belum ada signal ${pair.symbol} ${pair.market.label}. Analisis muncul setelah signal tercatat.", color = Muted) }; return }
    SurfaceBox {
        Text(a.direction, color = signColor(a.score.toDouble()), fontSize = 20.sp)
        Text("Skor ${a.score} / −100…100 · keyakinan ${a.confidence}", color = Accent)
        Text("${a.n} signal selama ${number(a.spanMin)} menit · BUY ${a.buy} / SELL ${a.sell}")
        Text("Bobot waktu BUY ${a.weightedBuyPct}% / SELL ${100 - a.weightedBuyPct}%", color = Up)
        LinearProgressIndicator(progress = { a.weightedBuyPct / 100f }, modifier = Modifier.fillMaxWidth(), color = Up, trackColor = Down)
        Text("Bobot separuh setiap 30 menit; skor = 35% keseimbangan berbobot + 35% signal terbaru + 30% arah harga. Skor heuristik, bukan probabilitas.", color = Muted, fontSize = 12.sp)
        Text("Terbaru BUY ${a.recentBuy} / SELL ${a.recentSell}\nArah berganti ${a.flips}× · rangkaian terpanjang ${a.longest}×\nSekarang ${a.current}× ${a.currentSide}", fontSize = 13.sp)
        Text("Harga ${usd(a.first, 3)} → ${usd(a.last, 3)} (${pct((a.last / a.first - 1) * 100)})\nLow ${usd(a.low, 3)} / High ${usd(a.high, 3)}", fontSize = 13.sp)
        if (a.staleMinutes >= 30) Text("Signal terakhir ${a.staleMinutes} menit lalu; kondisi sekarang bisa berbeda.", color = Accent, fontSize = 12.sp)
        if (a.confidence == "Rendah") Text("Data masih sedikit; gambaran arah belum kuat.", color = Accent, fontSize = 12.sp)
        if (!state.settings.logUnlimited && state.logs.size >= state.settings.logMax) Text("Kapasitas log penuh; data terlama dibuang dari analisis.", color = Accent, fontSize = 12.sp)
        if (state.logs.any { it.type == "SYSTEM" && it.title == "Terputus" }) Text("Ada koneksi terputus dalam log; sebagian signal mungkin terlewat.", color = Accent, fontSize = 12.sp)
    }
    Spacer(Modifier.height(16.dp))
    val pairLogs = remember(state.logs, pair) {
        state.logs.filter { it.type == "SIGNAL" && it.symbol == pair.symbol && it.market == pair.market }.sortedBy { it.ts }
    }
    val hours = remember(pairLogs) { signalHours(pairLogs) }
    SurfaceBox {
        Text("Harga saat signal", fontWeight = FontWeight.Bold)
        val logs = pairLogs.filter { it.trades.isNotEmpty() }
        TradingChart(logs.map { Sample(it.ts, it.trades.first().price, it.trades.first().price, it.sharePct.toDouble()) }, false,
            logs.firstOrNull()?.ts ?: 0L, 1.0, pair.symbol, logs.map { it.side }, hours)
        Text("Titik hijau = signal BUY, merah = SELL. Latar per jam mengikuti dominasi jumlah signal. Harga hanya dicatat saat signal muncul.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
        a.hits.forEach { (h, hit) -> Text("Uji $h menit: ${hit.first}/${hit.second} searah harga${if (hit.second > 0) " (${number(hit.first * 100.0 / hit.second)}%)" else " · belum cukup pembanding"}", fontSize = 12.sp) }
    }
    Spacer(Modifier.height(16.dp))
    SurfaceBox {
        Text("Aktivitas signal per jam", fontWeight = FontWeight.Bold)
        SignalHourlyChart(hours, pair.key)
    }
    Spacer(Modifier.height(16.dp))
    SurfaceBox {
        val lev = state.settings.leverage
        val lower = 30.0 / lev; val upper = 50.0 / lev
        Text("Skenario 12–18 jam / ${lev}x", fontWeight = FontWeight.Bold)
        Text("ROI 30–50% memerlukan gerak harga ${number(lower, 2)}–${number(upper, 2)}% searah posisi, sebelum fee/funding.", fontSize = 12.sp)
        Text("LONG: ${usd(a.last * (1 + lower / 100), 3)}–${usd(a.last * (1 + upper / 100), 3)}\nSHORT: ${usd(a.last * (1 - upper / 100), 3)}–${usd(a.last * (1 - lower / 100), 3)}", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        Text("Gerak berlawanan sekitar ${number(100.0 / lev, 2)}% mendekati habis margin; fee dan maintenance margin mempersempitnya.", color = Muted, fontSize = 12.sp)
        val solid = abs(a.score) >= 40 && (a.n <= 1 || a.flips.toDouble() / (a.n - 1) < .5)
        Text(if (solid) "Utama: ${if (a.score > 0) "lanjut naik" else "lanjut turun"}, bila arus dan harga terus searah." else "Utama: sideways / arah lemah; tunggu konfirmasi arus dan harga.", color = Accent, fontSize = 13.sp)
        Text("Breakout di atas ${usd(a.high, 3)} disertai BUY beruntun menguatkan arah naik. Breakdown di bawah ${usd(a.low, 3)} disertai SELL beruntun menguatkan arah turun.", fontSize = 12.sp)
        if (a.n >= 6 && a.spanMin >= 30 && a.high > a.low) {
            val range = (a.high - a.low) / a.first * 100
            Text("Perkiraan rentang √waktu: ${number(range * sqrt(720 / a.spanMin), 2)}–${number(range * sqrt(1080 / a.spanMin), 2)}%. Sampel harga signal bisa meremehkan rentang pasar.", color = Muted, fontSize = 12.sp)
        }
    }
}
