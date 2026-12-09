@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.example.trading_master

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable internal fun EntryDialog(s: TradingState, dismiss: () -> Unit) {
    var side by remember { mutableStateOf(Side.LONG) }
    var basis by remember { mutableStateOf(EntryBasis.CAPITAL) }
    var percent by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("5") }
    var leverage by remember { mutableStateOf("5") }
    var roiMode by remember { mutableStateOf(false) }
    var tp by remember { mutableStateOf("") }
    var sl by remember { mutableStateOf("") }
    val lev = leverage.toIntOrNull() ?: 0
    val quote = runCatching { quoteEntry(s, parse(amount), percent, basis, lev) }
    val levels = runCatching {
        val p = previewPosition(s, quote.getOrThrow(), side, lev)
        resolveLevels(p, roiMode, optional(tp), optional(sl))
    }
    val fresh = s.price > 0 && TradingRuntime.now - s.tickAt <= 15_000
    val affordable = quote.getOrNull()?.remaining?.let { it >= -1e-7 } ?: false
    FormDialog("Buka entry · SOL / USDT", "Buka ${side.name}", dismiss, confirm = {
        TradingRuntime.action {
            val leverageValue = leverage.toIntOrNull() ?: error("Leverage harus bilangan bulat.")
            val q = quoteEntry(state, parse(amount), percent, basis, leverageValue)
            val next = resolveLevels(previewPosition(state, q, side, leverageValue), roiMode, optional(tp), optional(sl))
            open(side, q.margin, leverageValue, platformNow(), next.tp, next.sl)
        }
        if (TradingRuntime.message == null) dismiss()
    }, enabled = s.running && fresh && affordable && levels.isSuccess, color = if (side == Side.LONG) Up else Down) {
            Text("Dolar ditampilkan sebagai USDT (≈ USD). Tersedia ${usd(s.available / s.fx)}.", color = Accent, fontSize = 12.sp)
            SectionTabs(Side.entries.map { it.name }, side.name, { side = Side.valueOf(it) })
            Text("Dasar nominal", color = Muted, fontSize = 11.sp)
            SectionTabs(listOf("Modal asli", "Nilai posisi"), if (basis == EntryBasis.CAPITAL) "Modal asli" else "Nilai posisi",
                { basis = if (it == "Modal asli") EntryBasis.CAPITAL else EntryBasis.NOTIONAL })
            Text(if (basis == EntryBasis.CAPITAL) "Modal asli = uang sebelum leverage. Nilai posisi = modal × leverage."
                else "Nilai posisi = nominal sesudah leverage. Modal yang dikunci = nilai posisi ÷ leverage.", color = Muted, fontSize = 11.sp)
            ResponsiveGrid(2, minWidth = 140.dp) { index ->
                if (index == 0) ChoiceToggle("Nominal USDT", !percent) { percent = false; amount = "5" }
                else ChoiceToggle("% saldo tersedia", percent) { percent = true; amount = "10" }
            }
            Field(amount, (if (basis == EntryBasis.CAPITAL) "Modal asli" else "Nilai posisi") +
                if (percent) " (% saldo tersedia)" else " ($ / USDT)", { amount = it })
            Field(leverage, "Leverage (1–125x)", { leverage = it })
            if (lev in 1..125) {
                TextButton(onClick = {
                    percent = false
                    // Round down so displaying the maximum never overdraws the wallet.
                    val max = maximumEntry(s, basis, lev)
                    amount = (kotlin.math.floor(max * 1_000_000) / 1_000_000).toString()
                }, contentPadding = PaddingValues(0.dp)) {
                    Text("Gunakan maksimum · ${usd(maximumEntry(s, basis, lev), 4)}", fontSize = 11.sp)
                }
            }
            if (percent) Text("Persentase mengacu saldo tersedia sekarang. Fee entry terpisah; tombol maksimum sudah menyisihkan fee.", color = Muted, fontSize = 11.sp)
            HorizontalDivider(color = Line)
            quote.getOrNull()?.let { q ->
                Column(Modifier.fillMaxWidth().background(Bg, RoundedCornerShape(8.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuoteLine("Modal yang dikunci", usd(q.margin / s.fx, 4))
                    QuoteLine("Nilai posisi · ${lev}x", usd(q.notional / s.fx, 4))
                    QuoteLine("Fee entry", usd(q.fee / s.fx, 4))
                    QuoteLine("Total dialokasikan", usd(q.debit / s.fx, 4))
                    QuoteLine("Sisa bisa dipertaruhkan", usd(q.remaining / s.fx, 4), q.remaining < -1e-7)
                }
                if (!affordable) Text("Saldo tidak cukup untuk modal + fee. Kurangi nominal atau gunakan maksimum.", color = Down, fontSize = 11.sp)
            }
            quote.exceptionOrNull()?.message?.let { Text(it, color = Down, fontSize = 11.sp) }
            LevelsFields(roiMode, { roiMode = it; tp = ""; sl = "" }, tp, { tp = it }, sl, { sl = it })
            levels.getOrNull()?.let { LevelPreview(it) }
            levels.exceptionOrNull()?.message?.takeIf { tp.isNotBlank() || sl.isNotBlank() }?.let { Text(it, color = Down, fontSize = 11.sp) }
            if (!s.running || !fresh) Text("Nyalakan simulasi dan tunggu harga live untuk membuka posisi.", color = Accent, fontSize = 11.sp)
    }
}

@Composable private fun QuoteLine(label: String, value: String, loss: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(value, modifier = Modifier.weight(1f), color = if (loss) Down else Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable internal fun LevelsFields(roiMode: Boolean, mode: (Boolean) -> Unit,
    tp: String, changeTp: (String) -> Unit, sl: String, changeSl: (String) -> Unit) {
    Text("Take profit / stop loss · opsional", fontWeight = FontWeight.SemiBold)
    SectionTabs(listOf("Harga SOL", "Profit / rugi %"), if (roiMode) "Profit / rugi %" else "Harga SOL",
        { next -> if ((next == "Profit / rugi %") != roiMode) mode(next == "Profit / rugi %") })
    ResponsiveGrid(2, minWidth = 180.dp) { index ->
        if (index == 0) Field(tp, if (roiMode) "Profit (%)" else "TP ($ / SOL)", changeTp)
        else Field(sl, if (roiMode) "Rugi (%)" else "SL ($ / SOL)", changeSl)
    }
    Text(if (roiMode) "Isi angka positif. ROI bersih dihitung dari modal + fee entry, setelah estimasi fee close. Batas rugi harus <100%."
        else "Isi harga SOL dalam USDT. Gunakan titik atau koma untuk desimal.", color = Muted, fontSize = 11.sp)
}

@Composable internal fun LevelPreview(levels: ExitLevels) {
    if (levels.tp != null || levels.sl != null) Text(
        "Harga eksekusi · TP ${levels.tp?.let { usd(it, 4) } ?: "—"} / SL ${levels.sl?.let { usd(it, 4) } ?: "—"}",
        color = Accent, fontSize = 11.sp)
}
