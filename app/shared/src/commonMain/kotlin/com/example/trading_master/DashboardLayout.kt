package com.example.trading_master

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

internal enum class UiIcon { MENU, HOME, SIGNAL, SETTINGS, WALLET, CLOSE, DOWNLOAD, HISTORY }

@Composable internal fun AppIcon(icon: UiIcon, tint: Color = LocalContentColor.current, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp)) {
        val scale = size.minDimension / 24f
        fun point(x: Float, y: Float) = Offset(x * scale, y * scale)
        fun line(x: Float, y: Float, endX: Float, endY: Float) = drawLine(tint, point(x, y), point(endX, endY), 1.8f * scale, StrokeCap.Round)
        when (icon) {
            UiIcon.MENU -> { line(4f, 6f, 20f, 6f); line(4f, 12f, 20f, 12f); line(4f, 18f, 15f, 18f) }
            UiIcon.HOME -> {
                val p = Path().apply { moveTo(3f * scale, 10f * scale); lineTo(12f * scale, 3f * scale); lineTo(21f * scale, 10f * scale); moveTo(6f * scale, 9f * scale); lineTo(6f * scale, 21f * scale); lineTo(18f * scale, 21f * scale); lineTo(18f * scale, 9f * scale) }
                drawPath(p, tint, style = Stroke(1.8f * scale, cap = StrokeCap.Round)); line(10f, 21f, 10f, 14f); line(10f, 14f, 14f, 14f); line(14f, 14f, 14f, 21f)
            }
            UiIcon.SIGNAL -> { line(4f, 20f, 4f, 12f); line(10f, 20f, 10f, 8f); line(16f, 20f, 16f, 4f); line(22f, 20f, 22f, 10f) }
            UiIcon.SETTINGS -> {
                line(4f, 6f, 20f, 6f); line(4f, 12f, 20f, 12f); line(4f, 18f, 20f, 18f)
                listOf(point(9f, 6f), point(16f, 12f), point(8f, 18f)).forEach { drawCircle(Panel, 2.8f * scale, it); drawCircle(tint, 2.8f * scale, it, style = Stroke(1.8f * scale)) }
            }
            UiIcon.WALLET -> { line(4f, 5f, 20f, 5f); line(4f, 5f, 4f, 20f); line(4f, 20f, 20f, 20f); line(20f, 5f, 20f, 20f); line(20f, 10f, 14f, 10f); line(14f, 10f, 14f, 15f); line(14f, 15f, 20f, 15f) }
            UiIcon.CLOSE -> { line(6f, 6f, 18f, 18f); line(6f, 18f, 18f, 6f) }
            UiIcon.DOWNLOAD -> { line(12f, 3f, 12f, 15f); line(7f, 10f, 12f, 15f); line(12f, 15f, 17f, 10f); line(4f, 17f, 4f, 21f); line(4f, 21f, 20f, 21f); line(20f, 21f, 20f, 17f) }
            UiIcon.HISTORY -> { drawCircle(tint, 8f * scale, point(12f, 12f), style = Stroke(1.8f * scale)); line(12f, 7f, 12f, 12f); line(12f, 12f, 16f, 14f) }
        }
    }
}

/** Content width, rather than device name, decides the grid. Large system fonts get fewer columns. */
@Composable internal fun ResponsiveGrid(count: Int, minWidth: Dp = 240.dp, maxColumns: Int = 2, gap: Dp = 12.dp, content: @Composable (Int) -> Unit) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = ((maxWidth + gap) / (minWidth * fontScale + gap)).toInt().coerceIn(1, maxColumns)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            (0 until count).chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { index -> Box(Modifier.weight(1f)) { content(index) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable internal fun SectionTabs(names: List<String>, selected: String, select: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEach { name ->
            val active = name == selected
            Surface(onClick = { select(name) }, shape = RoundedCornerShape(12.dp),
                color = if (active) Accent.copy(alpha = .14f) else Panel,
                border = BorderStroke(1.dp, if (active) Accent.copy(alpha = .5f) else Line)) {
                Text(name, Modifier.padding(horizontal = 16.dp, vertical = 14.dp), color = if (active) Accent else Muted,
                    fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable internal fun SectionHeading(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.5).sp)
        subtitle?.let { Text(it, color = Muted, fontSize = 13.sp, lineHeight = 20.sp) }
    }
}

@Composable internal fun StatusPill(label: String, color: Color = Muted) {
    Row(Modifier.background(color.copy(alpha = .1f), RoundedCornerShape(8.dp)).padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(5.dp).background(color, CircleShape))
        Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable internal fun ChoiceToggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Surface(onClick = { change(!checked) }, color = Bg, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, if (checked) Accent.copy(alpha = .5f) else Line)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked, change)
            Text(label, Modifier.weight(1f).padding(end = 8.dp), fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

@Composable internal fun DashboardShell(module: String, selectModule: (String) -> Unit, content: @Composable ColumnScope.(Boolean) -> Unit) {
    val web = platformIsWeb()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(true) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Bg).safeDrawingPadding().imePadding()) {
        val desktop = web && maxWidth >= 1100.dp
        val compact = maxWidth < 600.dp
        val navigation: @Composable (Boolean, () -> Unit) -> Unit = { full, dismiss ->
            Column(Modifier.width(if (full) 244.dp else 76.dp).fillMaxHeight().background(Panel).padding(if (full) 16.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (full) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        BrandMark()
                        Text("Workspace", Modifier.weight(1f).padding(start = 12.dp), color = Ink, fontWeight = FontWeight.SemiBold)
                        if (!desktop) IconButton(onClick = dismiss, modifier = Modifier.semantics { contentDescription = "Tutup menu" }) { AppIcon(UiIcon.CLOSE) }
                    }
                    Text("MENU UTAMA", Modifier.padding(start = 12.dp, bottom = 8.dp), fontSize = 10.sp, letterSpacing = 1.5.sp, color = Muted)
                } else Spacer(Modifier.height(12.dp))
                listOf("Home", "Signal").forEach { name ->
                    val active = module == name
                    Surface(onClick = { selectModule(name); dismiss() }, shape = RoundedCornerShape(14.dp),
                        color = if (active) Accent.copy(alpha = .12f) else Color.Transparent,
                        contentColor = if (active) Accent else Muted) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = if (full) 14.dp else 0.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (full) Arrangement.spacedBy(14.dp) else Arrangement.Center) {
                            AppIcon(if (name == "Home") UiIcon.HOME else UiIcon.SIGNAL,
                                modifier = Modifier.semantics { contentDescription = name })
                            if (full) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(if (name == "Home") "Simulasi trading" else "Mining & analisis", fontSize = 11.sp, color = Muted)
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (full) Column(Modifier.fillMaxWidth().background(Bg, RoundedCornerShape(14.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill("SIMULASI LOKAL", Accent)
                    Text("Ruang latihan.\nPasar sungguhan.", color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
                }
            }
        }
        ModalNavigationDrawer(drawerState = drawer, gesturesEnabled = web && !desktop, drawerContent = {
            if (web && !desktop) ModalDrawerSheet(drawerContainerColor = Panel) { navigation(true) { scope.launch { drawer.close() } } }
        }) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = if (compact) 12.dp else 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 14.dp)) {
                    if (web) IconButton(onClick = { if (desktop) expanded = !expanded else scope.launch { drawer.open() } },
                        modifier = Modifier.size(44.dp).semantics { contentDescription = "Buka atau ciutkan menu navigasi" }) { AppIcon(UiIcon.MENU) }
                    if (!compact || !web) BrandMark()
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Tradingmaster", fontSize = if (compact) 15.sp else 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (module == "Home") "Simulasi trading" else "Signal & mining", color = Muted, fontSize = 11.sp, maxLines = 1)
                    }
                    val running = TradingRuntime.state.running
                    Column(horizontalAlignment = Alignment.End) {
                        Text(if (running) "SISTEM ON" else "SISTEM OFF", fontSize = 9.sp, letterSpacing = .5.sp, color = if (running) Up else Muted)
                        Switch(checked = running, onCheckedChange = { TradingRuntime.toggle() }, enabled = !TradingRuntime.blocked,
                            modifier = Modifier.height(36.dp).semantics { contentDescription = "ON/OFF semua modul; OFF menjeda pemantauan dan menyimpan posisi" },
                            colors = SwitchDefaults.colors(checkedTrackColor = Up, checkedThumbColor = Bg, uncheckedTrackColor = Panel, uncheckedBorderColor = Line))
                    }
                }
                HorizontalDivider(color = Line.copy(alpha = .7f))
                Row(Modifier.weight(1f)) {
                    if (desktop) { navigation(expanded) {}; VerticalDivider(color = Line.copy(alpha = .6f)) }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                        val roomy = maxWidth >= 1000.dp
                        val scroll = key(module) { rememberScrollState() }
                        Column(Modifier.widthIn(max = 1440.dp).fillMaxWidth().fillMaxHeight().verticalScroll(scroll)
                            .padding(horizontal = if (maxWidth >= 800.dp) 28.dp else 16.dp, vertical = if (compact) 20.dp else 28.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)) { content(roomy); Spacer(Modifier.height(8.dp)) }
                    }
                }
                if (!web) {
                    HorizontalDivider(color = Line)
                    NavigationBar(containerColor = Panel, tonalElevation = 0.dp, windowInsets = WindowInsets(0, 0, 0, 0), modifier = Modifier.height(72.dp)) {
                        listOf("Home", "Signal").forEach { name ->
                            NavigationBarItem(selected = module == name, onClick = { selectModule(name) },
                                icon = { AppIcon(if (name == "Home") UiIcon.HOME else UiIcon.SIGNAL) }, label = { Text(name, fontSize = 11.sp) },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = Accent, selectedTextColor = Accent, indicatorColor = Accent.copy(alpha = .12f), unselectedIconColor = Muted, unselectedTextColor = Muted))
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun BrandMark() {
    Box(Modifier.size(36.dp).background(Accent.copy(alpha = .14f), RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
        AppIcon(UiIcon.SIGNAL, Accent, Modifier.size(20.dp))
    }
}

/** Full available phone width, capped on desktop, with a scrollable body and reachable actions. */
@Composable internal fun FormDialog(title: String, confirmLabel: String, dismiss: () -> Unit,
    confirm: () -> Unit, enabled: Boolean = true, color: Color = Accent, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(12.dp), contentAlignment = Alignment.Center) {
            Surface(Modifier.widthIn(max = 620.dp).fillMaxWidth().heightIn(max = maxHeight),
                shape = RoundedCornerShape(24.dp), color = Panel, contentColor = Ink, border = BorderStroke(1.dp, Line)) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(title, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = dismiss, modifier = Modifier.semantics { contentDescription = "Tutup dialog" }) { AppIcon(UiIcon.CLOSE) }
                    }
                    HorizontalDivider(color = Line)
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
                    HorizontalDivider(color = Line)
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = confirm, enabled = enabled,
                            modifier = Modifier.weight(2f).heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Bg)) { Text(confirmLabel, fontSize = 13.sp) }
                        OutlinedButton(onClick = dismiss,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp), shape = RoundedCornerShape(12.dp)) { Text("Batal", fontSize = 13.sp) }
                    }
                }
            }
        }
    }
}
