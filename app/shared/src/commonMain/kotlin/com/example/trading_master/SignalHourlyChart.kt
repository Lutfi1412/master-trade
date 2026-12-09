package com.example.trading_master

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max

internal const val SIGNAL_HOUR_MS = 3_600_000L
internal data class SignalHour(val start: Long, val buy: Int, val sell: Int)

/** Sparse aggregation: empty hours are drawn by the viewport without allocating long gaps. */
internal fun signalHours(logs: List<SignalLog>): List<SignalHour> = logs
    .filter { it.type == "SIGNAL" && it.side in listOf("BUY", "SELL") }
    .groupBy { it.ts / SIGNAL_HOUR_MS * SIGNAL_HOUR_MS }
    .map { (start, entries) -> SignalHour(start, entries.count { it.side == "BUY" }, entries.count { it.side == "SELL" }) }
    .sortedBy { it.start }

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ChartLegend(positive: String, negative: String) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("● $positive", color = Up, fontSize = 11.sp)
        Text("● $negative", color = Down, fontSize = 11.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SignalHourlyChart(hours: List<SignalHour>, identity: String) {
    if (hours.isEmpty()) {
        Text("Belum ada signal BUY / SELL untuk grafik per jam.", color = Muted, fontSize = 12.sp)
        return
    }
    var page by remember(identity) { mutableStateOf(0) }
    var selected by remember(identity) { mutableStateOf<Long?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val slots = if (maxWidth < 480.dp) 6 else 12
        val first = hours.first().start
        val end = hours.last().start + SIGNAL_HOUR_MS
        val maxPage = max(0, ((end - first - 1) / (slots * SIGNAL_HOUR_MS)).toInt())
        val currentPage = page.coerceIn(0, maxPage)
        val start = max(first, end - (currentPage + 1L) * slots * SIGNAL_HOUR_MS)
        val visible = List(slots) { index ->
            val time = start + index * SIGNAL_HOUR_MS
            hours.binarySearchBy(time) { it.start }.let { if (it >= 0) hours[it] else SignalHour(time, 0, 0) }
        }
        val peak = max(1, visible.maxOf { max(it.buy, it.sell) })
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ChartLegend("BUY · atas", "SELL · bawah")
            Text("${platformTime(start, true)} — ${platformTime(start + slots * SIGNAL_HOUR_MS, true)}", color = Muted, fontSize = 10.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("BUY maks. $peak", color = Up, fontSize = 10.sp)
                Text("1 kolom = 1 jam", color = Muted, fontSize = 10.sp)
            }
            Canvas(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(10.dp)).background(Bg)
                .semantics { contentDescription = "Jumlah signal per jam. Hijau BUY di atas, merah SELL di bawah. Ketuk kolom untuk detail." }
                .pointerInput(start, slots) {
                    detectTapGestures { point ->
                        val index = (point.x / size.width * slots).toInt().coerceIn(0, slots - 1)
                        val time = start + index * SIGNAL_HOUR_MS
                        selected = if (selected == time) null else time
                    }
                }) {
                val width = size.width / slots
                val mid = size.height / 2
                val usable = mid - 14.dp.toPx()
                repeat(5) { i ->
                    val y = size.height * i / 4
                    drawLine(Line.copy(alpha = .6f), Offset(0f, y), Offset(size.width, y), 1f)
                }
                visible.forEachIndexed { index, hour ->
                    val left = width * index
                    val dominant = if (hour.buy > hour.sell) Up else if (hour.sell > hour.buy) Down else Muted
                    if (hour.buy + hour.sell > 0) drawRect(dominant.copy(alpha = .09f), Offset(left + 1f, 0f), Size(width - 2f, size.height))
                    if (selected == hour.start) drawRect(Ink.copy(alpha = .1f), Offset(left, 0f), Size(width, size.height))
                    val barWidth = width * .56f
                    val x = left + (width - barWidth) / 2
                    val buyHeight = hour.buy.toFloat() / peak * usable
                    val sellHeight = hour.sell.toFloat() / peak * usable
                    if (hour.buy > 0) drawRect(Up, Offset(x, mid - buyHeight), Size(barWidth, buyHeight))
                    if (hour.sell > 0) drawRect(Down, Offset(x, mid), Size(barWidth, sellHeight))
                    drawLine(Line, Offset(left, 0f), Offset(left, size.height), 1f)
                }
                drawLine(Muted, Offset(0f, mid), Offset(size.width, mid), 1.dp.toPx())
            }
            Row(Modifier.fillMaxWidth()) {
                visible.forEachIndexed { index, hour ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (slots <= 6 || index % 2 == 0) Text(platformTime(hour.start), color = Muted, fontSize = 9.sp, maxLines = 1)
                    }
                }
            }
            Text("SELL maks. $peak", color = Down, fontSize = 10.sp)
            val detail = visible.firstOrNull { it.start == selected }
            Column(Modifier.fillMaxWidth().background(Bg, RoundedCornerShape(10.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (detail == null) "Ketuk kolom untuk melihat detail jam." else "${platformTime(detail.start, true)} – ${platformTime(detail.start + SIGNAL_HOUR_MS)}", color = Muted, fontSize = 11.sp)
                if (detail != null) {
                    Text("BUY ${detail.buy}  /  SELL ${detail.sell}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    val dominant = if (detail.buy > detail.sell) "Dominan BUY" else if (detail.sell > detail.buy) "Dominan SELL" else if (detail.buy == 0) "Tidak ada signal" else "Seimbang"
                    Text(dominant, color = if (detail.buy > detail.sell) Up else if (detail.sell > detail.buy) Down else Muted, fontSize = 11.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { page = currentPage + 1; selected = null }, enabled = currentPage < maxPage, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("← Sebelumnya", fontSize = 11.sp) }
                OutlinedButton(onClick = { page = currentPage - 1; selected = null }, enabled = currentPage > 0, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Berikutnya →", fontSize = 11.sp) }
            }
            Text("Tinggi batang = jumlah signal. Latar kolom mengikuti dominasi jumlah BUY / SELL; seimbang berwarna netral.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
        }
    }
}
