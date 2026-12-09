package com.example.trading_master

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.*

/** Shared time-based chart. Touch/mouse inspection, independent scaling, and 2D pan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun TradingChart(samples: List<Sample>, position: Boolean, startedAt: Long, fx: Double, signalSymbol: String? = null,
    signalSides: List<String> = emptyList(), hourly: List<SignalHour> = emptyList()) {
    var zoomX by remember(startedAt) { mutableStateOf(1f) }
    var zoomY by remember(startedAt) { mutableStateOf(1f) }
    var panX by remember(startedAt) { mutableStateOf(0f) }
    var panY by remember(startedAt) { mutableStateOf(0f) }
    var selected by remember(startedAt) { mutableStateOf<Sample?>(null) }
    var controls by remember { mutableStateOf(false) }
    LaunchedEffect(zoomX, zoomY, panX, panY) { selected = null }
    if (samples.isEmpty()) {
        Text(if (signalSymbol != null) "Belum ada harga signal untuk ditampilkan." else "Grafik dimulai setelah saldo diisi.", color = Muted, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().height(180.dp).padding(top = 70.dp))
        return
    }
    val firstTime = samples.first().time
    val lastTime = max(samples.last().time, firstTime + 60_000)
    val fullSpan = (lastTime - firstTime).toDouble()
    val span = fullSpan / zoomX
    val viewStart = firstTime + fullSpan * panX
    val low = remember(samples) { samples.minOf { it.value } }
    val high = remember(samples) { samples.maxOf { it.value } }
    val range = max(high - low, max(abs(high) * .002, 1.0))
    val center = (high + low) / 2 + range * panY
    val bottom = center - range * .65 / zoomY
    val top = center + range * .65 / zoomY
    val sides = remember(samples, signalSides) { samples.zip(signalSides).toMap() }
    fun pointColor(point: Sample) = if (signalSymbol != null) when (sides[point]) {
        "BUY" -> Up; "SELL" -> Down; else -> Muted
    } else signColor(if (position) point.value else point.percent)
    val tooltipGap = with(LocalDensity.current) { 12.dp.roundToPx() }
    fun amount(value: Double) = usd(value / fx, if (position) 4 else 2)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChartLegend(if (signalSymbol != null) "BUY" else "Untung / positif", if (signalSymbol != null) "SELL" else "Rugi / negatif")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(amount(top), color = Muted, fontSize = 10.sp)
            Text(if (signalSymbol != null) "$signalSymbol · USDT" else if (position) "P&L NET · USD" else "EKUITAS · USD", color = Muted, fontSize = 10.sp)
        }
        Box(Modifier.fillMaxWidth().height(if (position) 150.dp else 195.dp)
            .clip(RoundedCornerShape(6.dp)).background(Bg)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().clipToBounds()
            .pointerInput(samples, zoomX, panX, zoomY, panY) {
                detectTapGestures { point ->
                    val inset = 16.dp.toPx()
                    val hit = samples.filter { it.time >= viewStart && it.time <= viewStart + span }
                        .minByOrNull {
                            val dx = inset + (it.time - viewStart) / span * (size.width - 2 * inset) - point.x
                            val dy = (top - it.value) / (top - bottom) * size.height - point.y
                            dx * dx + dy * dy
                        }
                    selected = if (selected == hit) null else hit
                }
            }.pointerInput(startedAt) {
                detectTransformGestures { _, pan, zoom, _ ->
                    zoomX = (zoomX * zoom).coerceIn(1f, 48f)
                    zoomY = (zoomY * zoom).coerceIn(.25f, 16f)
                    panX = (panX - pan.x / size.width / zoomX).coerceIn(0f, 1f - 1f / zoomX)
                    panY = (panY + pan.y / size.height / zoomY).coerceIn(-4f, 4f)
                }
            }) {
            val inset = 16.dp.toPx()
            fun x(t: Long) = inset + ((t - viewStart) / span * (size.width - 2 * inset)).toFloat()
            fun y(v: Double) = ((top - v) / (top - bottom) * size.height).toFloat()
            hourly.forEach { hour ->
                val left = x(hour.start).coerceAtLeast(inset)
                val right = x(hour.start + SIGNAL_HOUR_MS).coerceAtMost(size.width - inset)
                if (right > left && hour.buy != hour.sell) drawRect(
                    (if (hour.buy > hour.sell) Up else Down).copy(alpha = .07f),
                    Offset(left, 0f), androidx.compose.ui.geometry.Size(right - left, size.height))
            }
            repeat(5) { i -> drawLine(Line, Offset(inset, size.height * i / 4), Offset(size.width - inset, size.height * i / 4), 1f) }
            val interval = 1_200_000L * max(1, ceil(span / 1_200_000 / 6).toInt())
            var t = (viewStart.toLong() / interval + 1) * interval
            while (t <= viewStart + span) {
                drawLine(Line, Offset(x(t), 0f), Offset(x(t), size.height), 1f); t += interval
            }
            if (position && bottom <= 0 && top >= 0) drawLine(Muted, Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1f)
            val visible = samples.filter { it.time >= viewStart - span * .01 && it.time <= viewStart + span * 1.01 }
            // Preserve extrema instead of averaging away narrow P&L spikes.
            val plotted = if (visible.size > size.width * 2) visible.groupBy { x(it.time).toInt() }.values.flatMap { bucket ->
                listOf(bucket.first(), bucket.minBy { it.value }, bucket.maxBy { it.value }, bucket.last()).distinct().sortedBy { it.time }
            } else visible
            plotted.zipWithNext().forEach { (a, b) ->
                drawLine(pointColor(b).copy(alpha = .8f), Offset(x(a.time), y(a.value)), Offset(x(b.time), y(b.value)), 2.dp.toPx())
            }
            // Raised inspection markers. Dense timelines reveal more individual points when zoomed.
            val markerStep = max(1, ceil(plotted.size / max(1f, size.width / 18.dp.toPx())).toInt())
            plotted.forEachIndexed { index, p ->
                if (index % markerStep == 0 || index == plotted.lastIndex) {
                    val color = pointColor(p)
                    val at = Offset(x(p.time), y(p.value))
                    drawCircle(color.copy(alpha = .15f), 7.dp.toPx(), at)
                    drawCircle(Bg, 4.dp.toPx(), at)
                    drawCircle(color, 3.dp.toPx(), at)
                    drawCircle(Ink.copy(alpha = .75f), 1.dp.toPx(), at - Offset(0f, 1.dp.toPx()))
                }
            }
            selected?.let { p ->
                drawLine(Muted, Offset(x(p.time), 0f), Offset(x(p.time), size.height), 1f)
                drawCircle(Ink.copy(alpha = .18f), 10.dp.toPx(), Offset(x(p.time), y(p.value)))
                drawCircle(Bg, 6.dp.toPx(), Offset(x(p.time), y(p.value)))
                drawCircle(pointColor(p), 4.dp.toPx(), Offset(x(p.time), y(p.value)))
            }
        }
        selected?.takeIf { it.time >= viewStart && it.time <= viewStart + span && it.value in bottom..top }?.let { point ->
            val fractionX = 16.dp / maxWidth + ((point.time - viewStart) / span).toFloat() * (1f - 32.dp / maxWidth)
            val fractionY = ((top - point.value) / (top - bottom)).toFloat()
            Popup(popupPositionProvider = remember(fractionX, fractionY, tooltipGap) { ChartTooltipPosition(fractionX, fractionY, tooltipGap) },
                onDismissRequest = { selected = null }, properties = PopupProperties(focusable = false)) {
                ChartTooltip(point, position, amount(point.value), signalSymbol, sides[point]) { selected = null }
            }
        }
        }
        }
        Text(amount(bottom), color = Muted, fontSize = 10.sp)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(18.dp)) {
            val interval = 1_200_000L * max(1, ceil(span / 1_200_000 / 4).toInt())
            val labels = mutableListOf<Long>()
            var at = (viewStart.toLong() / interval + 1) * interval
            while (at <= viewStart + span && labels.size < 5) { labels.add(at); at += interval }
            if (labels.isEmpty()) labels.add(viewStart.toLong())
            labels.forEach { time ->
                val fraction = ((time - viewStart) / span).toFloat().coerceIn(0f, 1f)
                Text(platformTime(time), color = Muted, fontSize = 10.sp,
                    modifier = Modifier.offset(x = (maxWidth * fraction - 16.dp).coerceIn(0.dp, maxWidth - 34.dp)))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Zoom waktu", modifier = Modifier.weight(1f), color = Muted, fontSize = 11.sp)
            OutlinedButton(onClick = { zoomX = (zoomX / 1.5f).coerceAtLeast(1f); panX = panX.coerceAtMost(1f - 1f / zoomX) },
                modifier = Modifier.size(48.dp).semantics { contentDescription = "Perkecil grafik" }, contentPadding = PaddingValues(0.dp), shape = RoundedCornerShape(12.dp)) { Text("−", fontSize = 20.sp) }
            OutlinedButton(onClick = { zoomX = (zoomX * 1.5f).coerceAtMost(48f) },
                modifier = Modifier.size(48.dp).semantics { contentDescription = "Perbesar grafik" }, contentPadding = PaddingValues(0.dp), shape = RoundedCornerShape(12.dp)) { Text("+", fontSize = 20.sp) }
            IconButton(onClick = { controls = !controls }, modifier = Modifier.size(48.dp).semantics { contentDescription = "Tampilkan kontrol grafik" }) { AppIcon(UiIcon.SETTINGS, if (controls) Accent else Muted) }
        }
        if (controls) Column(Modifier.fillMaxWidth().background(Bg, RoundedCornerShape(12.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ResponsiveGrid(6, minWidth = 100.dp, maxColumns = 2, gap = 8.dp) { index ->
                when (index) {
                    0 -> ChartButton("Y · perkecil") { zoomY = (zoomY / 1.5f).coerceAtLeast(.25f) }
                    1 -> ChartButton("Y · perbesar") { zoomY = (zoomY * 1.5f).coerceAtMost(16f) }
                    2 -> ChartButton("← Kiri") { panX = (panX - .2f / zoomX).coerceAtLeast(0f) }
                    3 -> ChartButton("Kanan →") { panX = (panX + .2f / zoomX).coerceAtMost(1f - 1f / zoomX) }
                    4 -> ChartButton("↑ Atas") { panY = (panY + .2f / zoomY).coerceAtMost(4f) }
                    else -> ChartButton("↓ Bawah") { panY = (panY - .2f / zoomY).coerceAtLeast(-4f) }
                }
            }
            ChartButton("Reset tampilan") { zoomX = 1f; zoomY = 1f; panX = 0f; panY = 0f; selected = null }
        }
    }
}
@Composable private fun ChartButton(label: String, action: () -> Unit) {
    OutlinedButton(onClick = action, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp), shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label, fontSize = 11.sp) }
}

/** Position beside the selected point, with the entire tooltip kept inside the window. */
private class ChartTooltipPosition(private val x: Float, private val y: Float, private val inset: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
        layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val pointX = anchorBounds.left + (anchorBounds.width * x).roundToInt()
        val pointY = anchorBounds.top + (anchorBounds.height * y).roundToInt()
        val left = if (pointX + inset + popupContentSize.width <= windowSize.width - inset)
            pointX + inset else pointX - popupContentSize.width - inset
        val top = if (pointY - popupContentSize.height - inset >= inset)
            pointY - popupContentSize.height - inset else pointY + inset
        return IntOffset(left.coerceIn(inset, max(inset, windowSize.width - popupContentSize.width - inset)),
            top.coerceIn(inset, max(inset, windowSize.height - popupContentSize.height - inset)))
    }
}

@Composable private fun ChartTooltip(point: Sample, position: Boolean, value: String, signalSymbol: String?, side: String?, dismiss: () -> Unit) {
    Surface(modifier = Modifier.width(260.dp), color = Panel, contentColor = Ink,
        shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Line), shadowElevation = 10.dp) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Detail titik", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = dismiss, contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.height(28.dp).widthIn(min = 40.dp)) { Text("Tutup", fontSize = 10.sp) }
            }
            TooltipRow("Waktu", platformTime(point.time, true))
            TooltipRow(if (signalSymbol != null) "Harga signal" else if (position) "P&L bersih" else "Ekuitas", value)
            if (signalSymbol != null) TooltipRow("Sisi signal", side ?: "—", if (side == "BUY") Up else if (side == "SELL") Down else Muted)
            TooltipRow(if (signalSymbol != null) "Dominasi" else if (position) "ROI" else "Perubahan", if (signalSymbol != null) "${number(point.percent, 1)}%" else pct(point.percent), if (signalSymbol != null && side == "SELL") Down else signColor(point.percent))
            if (signalSymbol == null) TooltipRow("Harga SOL", usd(point.price, 3))
        }
    }
}

@Composable private fun TooltipRow(label: String, value: String, color: androidx.compose.ui.graphics.Color = Ink) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("$label:", color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(value, color = color, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }
}
