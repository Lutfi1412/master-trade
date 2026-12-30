@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.example.trading_master

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

internal val Bg = Color(0xFF101312)
internal val Panel = Color(0xFF191D1B)
internal val Line = Color(0xFF303731)
internal val Muted = Color(0xFF9AA69D)
internal val Ink = Color(0xFFE9EEE8)
internal val Accent = Color(0xFFD8BD7A)
internal val Up = Color(0xFF7EDBB0)
internal val Down = Color(0xFFFF8C88)
internal fun signColor(n: Double) = if (n >= 0) Up else Down
internal fun number(value: Double, decimals: Int = 0): String {
    if (!value.isFinite()) return "—"
    val factor = 10.0.pow(decimals)
    val units = round(abs(value) * factor).toLong()
    val whole = (units / factor.toLong()).toString().reversed().chunked(3).joinToString(".").reversed()
    val fraction = if (decimals > 0) "," + (units % factor.toLong()).toString().padStart(decimals, '0') else ""
    return (if (value < 0) "−" else "") + whole + fraction
}
internal fun rp(value: Double) = "Rp ${number(value)}"
internal fun usd(value: Double, decimals: Int = 2) = "$ ${number(value, decimals)}"
internal fun pct(value: Double) = "${if (value >= 0) "+" else ""}${number(value, 2)}%"
internal fun parse(value: String): Double = value.trim().replace(',', '.').toDoubleOrNull()
    ?.takeIf { it.isFinite() } ?: error("Masukkan angka valid; gunakan titik atau koma untuk desimal.")
internal fun optional(value: String) = if (value.isBlank()) null else parse(value)

@Composable fun App() {
    LaunchedEffect(Unit) { TradingRuntime.boot() }
    val s = TradingRuntime.state
    var tab by remember { mutableStateOf("Terminal") }
    var module by remember { mutableStateOf("Home") }
    var dialog by remember { mutableStateOf<String?>(null) }
    MaterialTheme(colorScheme = darkColorScheme(primary = Accent, onPrimary = Bg,
        background = Bg, surface = Panel, onSurface = Ink, onBackground = Ink,
        outline = Line, secondary = Up, secondaryContainer = Line, onSecondaryContainer = Ink,
        surfaceVariant = Line, onSurfaceVariant = Muted, surfaceContainer = Panel,
        surfaceContainerHigh = Panel, surfaceContainerHighest = Line, surfaceContainerLow = Panel,
        surfaceContainerLowest = Bg, error = Down)) {
        CompositionLocalProvider(LocalContentColor provides Ink) {
        DashboardShell(module, { module = it }) { wide ->
                if (module == "Signal") SignalScreen() else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) { SectionHeading("Home", "Terminal simulasi · SOL / USDT") }
                    OutlinedIconButton(onClick = { dialog = "settings" }, modifier = Modifier.size(48.dp), shape = RoundedCornerShape(14.dp)) {
                        AppIcon(UiIcon.SETTINGS, modifier = Modifier.semantics { contentDescription = "Pengaturan biaya dan kurs" })
                    }
                }
                SectionTabs(listOf("Terminal", "Riwayat posisi", "Riwayat saldo"), tab, { tab = it })
                if (TradingRuntime.blocked) SurfaceBox { Text(TradingRuntime.connection, color = Down) }
                else {
                    if (wide) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Box(Modifier.weight(2f)) { BalancePanel(s) { dialog = "balance" } }
                        Box(Modifier.weight(1f)) { MarketPanel(s) }
                    } else { BalancePanel(s) { dialog = "balance" }; MarketPanel(s) }
                    when (tab) {
                        "Terminal" -> {
                            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                Box(Modifier.weight(2f)) { EquityPanel(s) }
                                Box(Modifier.weight(1f)) { EntryPanel(s) { dialog = "entry" } }
                            } else { EntryPanel(s) { dialog = "entry" }; EquityPanel(s) }
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Posisi terbuka", Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                                    StatusPill(s.positions.size.toString(), Accent)
                                }
                                if (s.positions.isNotEmpty()) OutlinedButton(onClick = { dialog = "closeAll" }, modifier = Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("Tutup semua posisi", color = Down) }
                            }
                            if (s.positions.isEmpty()) EmptyPanel("Belum ada posisi", "Isi saldo, nyalakan simulasi, lalu tentukan entry pertama Anda.")
                            s.positions.chunked(if (wide) 2 else 1).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                    row.forEach { p -> Box(Modifier.weight(1f)) { PositionPanel(p, s.price) } }
                                    if (wide && row.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        "Riwayat posisi" -> {
                            Text("Jurnal posisi · sesi saat ini", fontSize = 22.sp)
                            if (s.closed.isEmpty()) EmptyPanel("Jurnal masih kosong", "Posisi yang ditutup tercatat di sini beserta grafiknya.")
                            s.closed.asReversed().forEach { PositionPanel(it, it.exit ?: it.entry) }
                        }
                        else -> {
                            Text("Arsip saldo", fontSize = 22.sp)
                            Text("Setiap penggantian saldo mengarsipkan sesi lama dan memulai grafik baru.", color = Muted)
                            if (s.history.isEmpty()) EmptyPanel("Belum ada arsip", "Arsip dibuat saat saldo diganti.")
                            s.history.asReversed().forEach { HistoryPanel(it, s.fx) }
                        }
                    }
                }
                HorizontalDivider(color = Line)
                Text("SIMULASI LOKAL  /  SOLUSDT PERPETUAL\nMargin isolated · tanpa order sungguhan · tanpa sinkronisasi perangkat", color = Muted, fontSize = 11.sp)
                }
        }
        when (dialog) {
            "balance" -> BalanceDialog(s) { dialog = null }
            "settings" -> SettingsDialog(s) { dialog = null }
            "entry" -> EntryDialog(s) { dialog = null }
            "closeAll" -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Tutup semua posisi?") },
                text = { Text("Semua posisi diselesaikan memakai harga terakhir yang diterima. Biaya close tetap dikenakan.") },
                confirmButton = { Button(onClick = { TradingRuntime.action {
                    state.positions.toList().forEach { close(it.id, platformNow()) }
                }; dialog = null }) { Text("Tutup semua") } },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Batal") } })
        }
        TradingRuntime.message?.let { error ->
            AlertDialog(onDismissRequest = { TradingRuntime.clearMessage() }, title = { Text("Catatan simulasi") },
                text = { Text(error) }, confirmButton = { TextButton(onClick = { TradingRuntime.clearMessage() }) { Text("Mengerti") } })
        }
        }
    }
}
@Composable internal fun SurfaceBox(content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().border(1.dp, Line.copy(alpha = .8f), RoundedCornerShape(20.dp))
            .background(Panel, RoundedCornerShape(20.dp)).padding(if (maxWidth < 400.dp) 16.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
    }
}
@Composable private fun Badge(text: String, color: Color) {
    Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(color.copy(alpha = .10f), RoundedCornerShape(6.dp)).padding(8.dp, 5.dp))
}
@Composable private fun Metric(label: String, value: String, color: Color = Ink, secondary: String? = null) {
    Column(Modifier.fillMaxWidth().background(Bg.copy(alpha = .7f), RoundedCornerShape(12.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(label, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
        Text(value, color = color, fontSize = 14.sp, fontFamily = FontFamily.Monospace, lineHeight = 20.sp)
        secondary?.let { Text(it, color = Muted, fontSize = 11.sp) }
    }
}
@Composable private fun BalancePanel(s: TradingState, reset: () -> Unit) = SurfaceBox {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("EKUITAS SIMULASI", Modifier.weight(1f), color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
        AppIcon(UiIcon.WALLET, Accent)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        Text(rp(s.balance), color = Ink, fontSize = if (maxWidth < 340.dp) 28.sp else 36.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, lineHeight = 42.sp)
    }
    Text("${if (s.profit >= 0) "+" else ""}${rp(s.profit)}  (${pct(s.percent)})", color = signColor(s.profit), fontSize = 14.sp)
    Text("≈ ${usd(s.balance / s.fx)} · hasil ${usd(s.profit / s.fx)}", color = Muted, fontSize = 12.sp)
    OutlinedButton(onClick = reset, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
        Text(if (s.initialized) "Ganti saldo simulasi" else "Isi saldo simulasi")
    }
    HorizontalDivider(color = Line)
    ResponsiveGrid(4, minWidth = 112.dp, maxColumns = 2) { index ->
        when (index) {
            0 -> Metric("Saldo awal", rp(s.deposit), secondary = usd(s.deposit / s.fx))
            1 -> Metric("Tersedia untuk entry", rp(s.available), secondary = usd(s.available / s.fx))
            2 -> Metric("Modal terkunci", rp(s.locked), secondary = usd(s.locked / s.fx))
            else -> Metric("Saldo terealisasi", rp(s.wallet), secondary = usd(s.wallet / s.fx))
        }
    }
}
@Composable private fun MarketPanel(s: TradingState) = SurfaceBox {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("SOL / USDT", Modifier.weight(1f), fontWeight = FontWeight.Bold); StatusPill("FUTURES", Accent)
    }
    Text(if (s.price > 0) usd(s.price, 3) else "Menunggu harga…", fontSize = 30.sp, fontFamily = FontFamily.Monospace)
    val live = TradingRuntime.live
    Text(if (!live && s.tickAt > 0) "Harga terakhir · feed belum live" else TradingRuntime.connection,
        color = if (live) Up else Accent, fontSize = 12.sp)
    Text(if (s.tickAt > 0) "Tick terakhir ${platformTime(s.tickAt, true)}" else "Feed publik, tanpa API key", color = Muted, fontSize = 11.sp)
    HorizontalDivider(color = Line)
    Text("1 USDT = ${rp(s.fx)}\nKurs simulasi manual · tetap per posisi", color = Muted, fontSize = 12.sp)
}
@Composable private fun EquityPanel(s: TradingState) = SurfaceBox {
    Text("Perjalanan ekuitas", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    Text("48 jam terakhir · setelah estimasi biaya close", color = Muted, fontSize = 12.sp)
    TradingChart(s.equity, false, s.startedAt, s.fx)
}
@Composable internal fun Field(value: String, label: String, change: (String) -> Unit, rupiah: Boolean = false) {
    OutlinedTextField(value, { input -> if (rupiah) rupiahRaw(input)?.let(change) else change(input) }, Modifier.fillMaxWidth(),
        visualTransformation = if (rupiah) RupiahTransformation else VisualTransformation.None, label = { Text(label, fontSize = 12.sp) },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(12.dp))
}
@Composable private fun EntryPanel(s: TradingState, entry: () -> Unit) = SurfaceBox {
    Text("Entry manual", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    Text("Modal bebas untuk entry", color = Muted, fontSize = 12.sp)
    Text(usd(s.available / s.fx), color = Ink, fontFamily = FontFamily.Monospace, fontSize = 27.sp)
    Text("Sudah dikurangi modal yang terkunci dan fee entry posisi sebelumnya.", color = Muted, fontSize = 12.sp)
    Button(onClick = entry, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = !TradingRuntime.blocked, shape = RoundedCornerShape(12.dp)) { Text("+ Buka entry", fontWeight = FontWeight.SemiBold) }
    Text("LONG / SHORT · nominal atau % · TP / SL", color = Muted, fontSize = 11.sp)
}
@Composable private fun PositionPanel(p: Position, price: Double) = SurfaceBox {
    var edit by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val closed = p.closedAt != null
    val profit = p.net ?: p.profit(price)
    val roi = profit / (p.margin + p.entryFee) * 100
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(p.side.name, if (p.side == Side.LONG) Up else Down); Text("SOL · ${p.leverage}x", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Text("#${p.id.toString().padStart(3, '0')}", color = Muted, fontFamily = FontFamily.Monospace)
    }
    Text("${if (profit >= 0) "+" else ""}${usd(profit / p.fx)}", color = signColor(profit), fontSize = 27.sp, fontFamily = FontFamily.Monospace)
    Text("ROI bersih ${pct(roi)}", color = signColor(profit), fontSize = 13.sp)
    ResponsiveGrid(6, minWidth = 112.dp, maxColumns = 2) { index ->
        when (index) {
            0 -> Metric("Harga entry", usd(p.entry, 3))
            1 -> Metric(if (closed) "Harga keluar" else "Harga sekarang", usd(price, 3))
            2 -> Metric("Modal asli", usd(p.margin / p.fx))
            3 -> Metric("Nilai posisi", usd(p.margin * p.leverage / p.fx))
            4 -> Metric("Take profit", p.tp?.let { usd(it, 3) } ?: "—", secondary = p.tp?.let { pct(p.roi(it)) })
            else -> Metric("Stop loss", p.sl?.let { usd(it, 3) } ?: "—", secondary = p.sl?.let { pct(p.roi(it)) })
        }
    }
    Text("Durasi ${max(0L, ((p.closedAt ?: TradingRuntime.now) - p.openedAt) / 60_000)} menit", color = Muted, fontSize = 12.sp)
    Text("Masuk ${platformTime(p.openedAt, true)} · ${number(p.quantity, 5)} SOL", color = Muted, fontSize = 11.sp)
    Text("Fee entry ${usd(p.entryFee / p.fx, 4)} · ${if (closed) "Fee close" else "Est. close"} ${usd(p.exitFee(price) / p.fx, 4)}", color = Muted, fontSize = 11.sp)
    TradingChart(p.samples, true, p.openedAt, p.fx)
    if (!closed) ResponsiveGrid(2, minWidth = 150.dp, maxColumns = 2) { index ->
        if (index == 0) OutlinedButton(onClick = { edit = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("Atur TP / SL") }
        else Button(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Down.copy(alpha = .12f), contentColor = Down)) { Text("Close posisi") }
    } else Text("${p.reason} · ${platformTime(p.closedAt!!, true)}", color = Accent, fontSize = 12.sp)
    if (edit) LevelsDialog(p) { edit = false }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Tutup posisi #${p.id}?") },
        text = { Text("Hasil indikatif ${usd(profit / p.fx)}. Eksekusi memakai harga terakhir saat Anda menekan Tutup posisi.") },
        confirmButton = { Button(onClick = { TradingRuntime.action { close(p.id, platformNow()) }; confirm = false }) { Text("Tutup posisi") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Batal") } })
}
@Composable private fun HistoryPanel(h: SessionRecord, fallbackFx: Double) = SurfaceBox {
    var expanded by remember { mutableStateOf(false) }
    val net = h.finalBalance - h.deposit
    Text("${platformTime(h.startedAt, true)} → ${platformTime(h.endedAt, true)}", color = Muted, fontSize = 12.sp)
    ResponsiveGrid(3, minWidth = 150.dp, maxColumns = 3) { index ->
        when (index) {
            0 -> Metric("Saldo input", rp(h.deposit))
            1 -> Metric("Hasil akhir", rp(h.finalBalance))
            else -> Metric("Untung / rugi", rp(net), signColor(net), pct(net / h.deposit * 100))
        }
    }
    TradingChart(h.samples, false, h.startedAt, h.fx ?: fallbackFx)
    TextButton(onClick = { expanded = !expanded }) { Text("${if (expanded) "Sembunyikan" else "Lihat"} ${h.positions.size} posisi") }
    if (expanded) h.positions.asReversed().forEach { PositionPanel(it, it.exit ?: it.entry) }
}
@Composable private fun EmptyPanel(title: String, detail: String) = SurfaceBox {
    Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold); Text(detail, color = Muted, fontSize = 13.sp)
}
@Composable private fun BalanceDialog(s: TradingState, dismiss: () -> Unit) {
    var value by remember { mutableStateOf("1000000") }
    FormDialog(if (s.initialized) "Mulai sesi saldo baru" else "Isi saldo simulasi", "Simpan saldo", dismiss, confirm = {
        TradingRuntime.action { reset(parseRupiah(value), platformNow()) }
        if (TradingRuntime.message == null) { TradingRuntime.stop(); dismiss() }
    }) {
            Text("${s.positions.size} posisi terbuka akan ditutup pada harga terakhir. Sesi lama masuk arsip. Grafik dan hasil sesi baru dimulai dari nol.")
            Field(value, "Saldo baru (Rp)", { value = it }, rupiah = true)
            Text("≈ ${usd(runCatching { parseRupiah(value) / s.fx }.getOrDefault(0.0))} · kurs ${rp(s.fx)} / USDT", color = Muted, fontSize = 12.sp)
    }
}
@Composable private fun SettingsDialog(s: TradingState, dismiss: () -> Unit) {
    var fx by remember { mutableStateOf(rupiahInput(s.fx)) }
    var entry by remember { mutableStateOf(s.entryFeeRate.toString()) }
    var close by remember { mutableStateOf(s.closeFeeRate.toString()) }
    FormDialog("Biaya & kurs simulasi", "Simpan", dismiss, confirm = {
        TradingRuntime.action { configure(parseRupiah(fx), parse(entry), parse(close)) }
        if (TradingRuntime.message == null) dismiss()
    }) {
            Text("Default market / taker USDⓈ-M: 0,05% per transaksi. Kurs Rupiah diisi manual. Perubahan berlaku untuk entry berikutnya; posisi lama menyimpan biaya close dan kurs saat entry.", color = Muted, fontSize = 12.sp)
            ResponsiveGrid(2, minWidth = 180.dp) { index ->
                if (index == 0) Field(entry, "Biaya entry (%)", { entry = it }) else Field(close, "Biaya close (%)", { close = it })
            }
            Field(fx, "Kurs Rp per USDT", { fx = it }, rupiah = true)
            Text("Tanpa funding, slippage, atau maintenance margin Binance. TP/SL memakai level terpasang. Margin habis saat pemantauan aktif menutup posisi. ROI memakai margin + biaya entry.", color = Muted, fontSize = 11.sp)
    }
}
@Composable private fun LevelsDialog(p: Position, dismiss: () -> Unit) {
    var tp by remember { mutableStateOf(p.tp?.toString() ?: "") }
    var sl by remember { mutableStateOf(p.sl?.toString() ?: "") }
    var roiMode by remember { mutableStateOf(false) }
    val levels = runCatching { resolveLevels(p, roiMode, optional(tp), optional(sl)) }
    FormDialog("TP / SL · posisi #${p.id}", "Terapkan", dismiss, confirm = {
        TradingRuntime.action {
            val next = resolveLevels(p, roiMode, optional(tp), optional(sl))
            this.levels(p.id, next.tp, next.sl)
        }
        if (TradingRuntime.message == null) dismiss()
    }) {
            LevelsFields(roiMode, { roiMode = it; tp = ""; sl = "" }, tp, { tp = it }, sl, { sl = it })
            levels.getOrNull()?.let { LevelPreview(it) }
            levels.exceptionOrNull()?.message?.let { Text(it, color = Down, fontSize = 12.sp) }
            Text("Kosongkan untuk menghapus level. Target % tetap mengacu modal dan harga entry posisi ini.", color = Muted, fontSize = 11.sp)
    }
}
