package com.ridertracker

import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

private val Green = Color(0xFF7AE3A6)
private val Red = Color(0xFFFF8585)
private val Muted = Color(0xFFA6A6A6)
private val RapidoYellow = Color(0xFFFFD54F)
private val SwiggyOrange = Color(0xFFFF8A3D)
private val PetrolTeal = Color(0xFF64C9BD)
private val EarningsGreen = Color(0xFF8BCB92)
private val LocalSectionAccent = staticCompositionLocalOf<Color?> { null }
private fun kindAccent(kind: String): Color? = when(kind) {
    Kind.RAPIDO, Kind.RIDE -> RapidoYellow
    Kind.SWIGGY, Kind.ORDER -> SwiggyOrange
    Kind.PERSONAL -> PetrolTeal
    else -> null
}
@Composable private fun SectionPalette(accent: Color?, content: @Composable ()->Unit) {
    val base = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalSectionAccent provides accent) {
        MaterialTheme(colorScheme = if(accent == null) base else base.copy(
            primaryContainer = accent.copy(alpha = 0.18f),onPrimaryContainer = Color.White,
            secondaryContainer = accent.copy(alpha = 0.18f),onSecondaryContainer = Color.White,
            outline = accent.copy(alpha = 0.65f),tertiary = accent
        ),content = content)
    }
}

class MainActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color.White,onPrimary = Color.Black,primaryContainer = Color(0xFF303030),onPrimaryContainer = Color.White,
                background = Color(0xFF080808),onBackground = Color.White,surface = Color(0xFF171717),onSurface = Color.White,
                surfaceVariant = Color(0xFF242424),onSurfaceVariant = Muted,surfaceTint = Color.Transparent,
                surfaceContainer = Color(0xFF1C1C1C),surfaceContainerLow = Color(0xFF171717),surfaceContainerLowest = Color(0xFF080808),surfaceContainerHigh = Color(0xFF222222),surfaceContainerHighest = Color(0xFF282828),
                secondary = Green,secondaryContainer = Color(0xFF303030),onSecondaryContainer = Color.White,error = Red
            )) {
                Surface(Modifier.fillMaxSize()) { RiderRoot() }
            }
        }
    }
}

private data class Deletion(val type: String, val id: String, val description: String)
@Composable
fun RiderRoot(vm: RiderViewModel = viewModel()) {
    val data by vm.records.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val serviceError by TrackingService.errors.collectAsStateWithLifecycle()
    val gps by TrackingService.gps.collectAsStateWithLifecycle()
    val restore by vm.pendingRestore.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf("Home") }
    var permissionExplanation by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<Pair<String,String>?>(null) }
    var stop by remember { mutableStateOf<Session?>(null) }
    var deletion by remember { mutableStateOf<Deletion?>(null) }
    val context = LocalContext.current
    val snack = remember { SnackbarHostState() }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val uiScope = rememberCoroutineScope()
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if(ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            pendingAction?.let { vm.track(it.first,it.second) }
        } else vm.message.value = "Precise location is needed for distance tracking. Enable it in Android app permissions. Manual records still work."
        pendingAction = null
    }
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { uri -> vm.export(uri,false) } }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let { uri -> vm.export(uri,true) } }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::readBackup) }
    fun tracking(action: String, value: String) {
        if(ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            pendingAction = action to value; permissionExplanation = true
        } else vm.track(action,value)
    }
    LaunchedEffect(message) { message?.let { snack.showSnackbar(it); vm.message.value = null } }
    LaunchedEffect(serviceError) { serviceError?.let { snack.showSnackbar(it); TrackingService.errors.value = null } }
    val sectionAccent = when(page) { "Rapido" -> RapidoYellow; "Swiggy" -> SwiggyOrange; "Petrol" -> PetrolTeal; "Daily Earnings" -> EarningsGreen; else -> null }
    SectionPalette(sectionAccent) {
    BackHandler(drawer.isOpen || page != "Home") { if(drawer.isOpen) uiScope.launch { drawer.close() } else page = "Home" }
    ModalNavigationDrawer(drawerState = drawer,drawerContent = {
                ModalDrawerSheet(drawerContainerColor = Color(0xFF171717)) {
            Spacer(Modifier.height(24.dp))
            Text("RIDER TRACKER",Modifier.padding(24.dp),fontWeight = FontWeight.Bold,fontSize = 22.sp)
            listOf("Home","Daily History","Weekly Report","Export / Backup","Settings","Help").forEach { destination ->
                NavigationDrawerItem(label = { Text(destination) },selected = page == destination,onClick = { page = destination; uiScope.launch { drawer.close() } },colors = NavigationDrawerItemDefaults.colors(selectedContainerColor = Color(0xFF303030),selectedTextColor = Color.White,unselectedTextColor = Muted),modifier = Modifier.padding(horizontal = 12.dp,vertical = 4.dp).testTag("menu-$destination"))
            }
        }
    }) {
    Scaffold(snackbarHost = { SnackbarHost(snack) }, topBar = {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp,vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if(page == "Home") TextButton(onClick = { uiScope.launch { drawer.open() } },modifier = Modifier.semantics { contentDescription = "Open navigation menu" }) { Text("☰",fontSize = 24.sp) }
            if(page != "Home") TextButton(onClick = { page = "Home" }) { Text("‹ Home") }
            if(sectionAccent != null) Box(Modifier.padding(end = 10.dp).width(4.dp).height(24.dp).background(sectionAccent,MaterialTheme.shapes.extraSmall))
            Text(if(page == "Home") "RIDER TRACKER" else page,Modifier.weight(1f).testTag("page-title"),fontWeight = FontWeight.Bold,fontSize = if(page == "Home") 22.sp else 20.sp)
            if(page == "Home") TextButton(onClick = { page = "Settings" }) { Text("Settings") }
        }
    }) { padding ->
        val pageScroll = key(page) { rememberScrollState() }
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(pageScroll).padding(horizontal = 20.dp).padding(bottom = 28.dp),verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val open = data.sessions.filter { it.status != "DONE" }
            if(open.isNotEmpty()) {
                Panel {
                    Text(if(open.any { it.status == "PAUSED" }) "Tracking interrupted" else "● Tracking active",color = if(open.any { it.status == "PAUSED" }) Red else Green,fontWeight = FontWeight.Bold)
                    Text(if(open.any { it.status == "PAUSED" }) "Recorded distance is safe. The unobserved gap is excluded. Resume all sessions or open the module to complete them." else gps,color = Muted)
                    if(open.any { it.status == "PAUSED" }) Button(onClick = { tracking("RESUME","") }) { Text("Resume saved sessions") }
                    TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }) { Text("Location settings") }
                }
            }
            when(page) {
                "Home" -> {
                    Text("Your ride. Your records.",color = Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ModuleButton("Rapido","Shifts & rides",Modifier.weight(1f),accent = RapidoYellow) { page = "Rapido" }
                        ModuleButton("Swiggy","Shifts & orders",Modifier.weight(1f),accent = SwiggyOrange) { page = "Swiggy" }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ModuleButton("Petrol","Travel & fuel",Modifier.weight(1f),accent = PetrolTeal) { page = "Petrol" }
                        ModuleButton("Daily Earnings","Income & balance",Modifier.weight(1f),accent = EarningsGreen) { page = "Daily Earnings" }
                    }
                    Dashboard(data)
                }
                "Rapido", "Swiggy" -> WorkModule(if(page == "Rapido") Kind.RAPIDO else Kind.SWIGGY,data,{ tracking("START",it) },{ stop = it },{ deletion = Deletion("session",it.id,"Delete this shift and its individual records?") })
                "Petrol" -> PetrolModule(data,vm,{ tracking("START",Kind.PERSONAL) },{ stop = it },{ t,id -> deletion = Deletion(t,id,"Delete this saved record?") })
                "Daily Earnings" -> EarningsModule(data,vm) { deletion = Deletion("earning",it,"Delete earnings for $it?") }
                "Daily History" -> DailyHistory(data)
                "Weekly Report" -> Dashboard(data,initialWeekly = true,showModes = false)
                "Help" -> HelpScreen()
                "Settings", "Export / Backup" -> {
                    Text("OFFLINE BY DESIGN",color = Muted,fontSize = 12.sp)
                    Panel {
                        Text("Backup & restore",style = MaterialTheme.typography.titleLarge)
                        Text("Save a complete JSON backup to a file you choose. Restore replaces local records after validation. Keep a backup before restoring.",color = Muted)
                        Button(onClick = { exportJson.launch("rider-tracker-${LocalDate.now()}.json") },enabled = !busy) { Text("Export JSON backup") }
                        OutlinedButton(onClick = { importJson.launch(arrayOf("application/json","text/plain","application/octet-stream")) },enabled = !busy && open.isEmpty()) { Text("Restore JSON backup") }
                        if(open.isNotEmpty()) Text("Complete all sessions before restoring.",color = Muted)
                        OutlinedButton(onClick = { exportCsv.launch("rider-tracker-${LocalDate.now()}.csv") },enabled = !busy) { Text("Export all records as CSV") }
                        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Panel {
                        val interval by vm.interval.collectAsStateWithLifecycle()
                        Text("GPS update interval",style = MaterialTheme.typography.titleMedium)
                        Text("${interval/1000} seconds • shorter intervals use more battery",color = Muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(2000L,3000L,5000L,10000L).forEach { n -> FilterChip(selected = interval == n,onClick = { vm.interval(n) },label = { Text("${n/1000}s") }) } }
                    }
                    Panel {
                        Text("Privacy & permissions",style = MaterialTheme.typography.titleMedium)
                        Text("All data stays on this device unless you export it. No login, internet permission, ads or analytics. Precise location measures travel. A visible foreground service continues tracking with the screen off. Notifications show tracking status. Background location access is not requested.",color = Muted)
                        Text("Use controls only when safely parked. GPS accuracy depends on your device and surroundings.",color = Muted)
                        TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:${context.packageName}"))) }) { Text("App permissions & battery settings") }
                    }
                }
            }
        }
    }
    }
    if(permissionExplanation) AlertDialog(onDismissRequest = { permissionExplanation = false; pendingAction = null },title = { Text("Enable precise location") },text = { Text("GPS measures distance on your device. Choose precise location and allow while using the app. A foreground notification keeps tracking visible while the screen is locked. Notification permission is optional.") },confirmButton = { TextButton(onClick = {
        permissionExplanation = false
        permissions.launch(buildList { add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION); if(Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }.toTypedArray())
    }) { Text("Continue") } },dismissButton = { TextButton(onClick = { permissionExplanation = false; pendingAction = null }) { Text("Cancel") } })
    stop?.let { s ->
        val hasChild = data.sessions.any { it.parentId == s.id && it.status != "DONE" }
        Confirm("Stop ${s.kind.lowercase()}?",if(hasChild) "The active ${if(s.kind == Kind.RAPIDO) "ride" else "order"} will also be completed and saved." else "Save this session and stop tracking it?",{ stop = null }) { vm.track("STOP",s.id); stop = null }
    }
    deletion?.let { d -> Confirm("Delete record?",d.description,{ deletion = null }) { vm.delete(d.type,d.id); deletion = null } }
    restore?.let { r -> Confirm("Replace local data?","Restore ${r.sessions.size} tracking records, ${r.expenses.size} expenses and ${r.earnings.size} earnings dates? Current records will be replaced. Re-importing this backup will not duplicate records.",{ vm.pendingRestore.value = null }) { vm.restore() } }
    }
}

@Composable private fun Panel(accent: Color? = LocalSectionAccent.current, content: @Composable ColumnScope.()->Unit) {
    Card(Modifier.fillMaxWidth().animateContentSize(),shape = MaterialTheme.shapes.large,border = accent?.let { BorderStroke(1.dp,it.copy(alpha = 0.30f)) },colors = CardDefaults.cardColors(containerColor = Color(0xFF171717))) {
        Column(Modifier.padding(18.dp),verticalArrangement = Arrangement.spacedBy(10.dp),content = content)
    }
}
@Composable private fun ModuleButton(title: String, subtitle: String, modifier: Modifier, accent: Color? = null, action: ()->Unit) {
    Card(onClick = action,modifier = modifier.heightIn(min = 112.dp),border = accent?.let { BorderStroke(1.dp,it.copy(alpha = 0.75f)) },colors = CardDefaults.cardColors(containerColor = Color(0xFF202020),contentColor = Color.White)) {
        Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if(accent != null) Box(Modifier.width(4.dp).height(24.dp).background(accent,MaterialTheme.shapes.extraSmall))
                Text(title,color = Color.White,fontSize = 19.sp,fontWeight = FontWeight.SemiBold)
            }
            Text(subtitle,color = if(accent != null) Color.White.copy(alpha = 0.85f) else Muted,fontSize = 12.sp)
        }
    }
}
@Composable private fun Metric(label: String, value: String, color: Color = Color.White, accent: Color? = null) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween,verticalAlignment = Alignment.CenterVertically) {
        if(accent != null) Box(Modifier.padding(end = 8.dp).width(3.dp).height(14.dp).background(accent,MaterialTheme.shapes.extraSmall))
        Text(label,Modifier.weight(1f).padding(end = 12.dp),color = Muted); Text(value,color = color,fontWeight = FontWeight.Medium)
    }
}
@Composable private fun Confirm(title: String, text: String, dismiss: ()->Unit, accept: ()->Unit) {
    AlertDialog(onDismissRequest = dismiss,title = { Text(title) },text = { Text(text) },confirmButton = { TextButton(onClick = accept) { Text("Confirm") } },dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}
@Composable private fun DateSelector(day: LocalDate, change: (LocalDate)->Unit, weekly: Boolean = false) {
    val context = LocalContext.current
    val accent = LocalSectionAccent.current
    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { change(day.minusDays(if(weekly) 7 else 1)) }) { Text("‹ Prev") }
        TextButton(onClick = { DatePickerDialog(context,{ _,y,m,d -> change(LocalDate.of(y,m+1,d)) },day.year,day.monthValue-1,day.dayOfMonth).show() },colors = ButtonDefaults.textButtonColors(containerColor = accent?.copy(alpha = 0.12f) ?: Color.Transparent),border = accent?.let { BorderStroke(1.dp,it.copy(alpha = 0.5f)) }) { Text(day.toString()) }
        TextButton(onClick = { change(day.plusDays(if(weekly) 7 else 1)) }) { Text("Next ›") }
    }
}

@Composable private fun Dashboard(data: Records, initialWeekly: Boolean = false, showModes: Boolean = true) {
    var weekly by rememberSaveable { mutableStateOf(initialWeekly) }
    var selected by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val day = LocalDate.parse(selected)
    val start = if(weekly) day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) else day
    val end = if(weekly) start.plusDays(6) else day
    val t = aggregate(data.sessions,data.slices,data.expenses,data.earnings,start,end)
    Text("Dashboard",style = MaterialTheme.typography.headlineSmall)
    if(showModes) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { FilterChip(!weekly,{ weekly = false },label = { Text("Daily") }); FilterChip(weekly,{ weekly = true },label = { Text("Weekly") }) }
    DateSelector(day,{ selected = it.toString() },weekly)
    if(weekly) Text("$start → $end • Monday–Sunday",color = Muted,fontSize = 12.sp)
    Panel {
        Text("TOTAL WORK DISTANCE",color = Muted,fontSize = 12.sp)
        Text(km(t.workM),fontSize = 38.sp,fontWeight = FontWeight.Bold)
        Metric("Total work duration",duration(t.workMs))
        HorizontalDivider(color = Color.DarkGray)
        Metric("Rapido distance",km(t.rapidoM),accent = RapidoYellow); Metric("Rapido duration",duration(t.rapidoMs),accent = RapidoYellow); Metric("Completed rides",t.rides.toString(),accent = RapidoYellow)
        Metric("Swiggy distance",km(t.swiggyM),accent = SwiggyOrange); Metric("Swiggy duration",duration(t.swiggyMs),accent = SwiggyOrange); Metric("Completed orders",t.orders.toString(),accent = SwiggyOrange)
        HorizontalDivider(color = Color.DarkGray)
        Metric("Personal travel • separate",km(t.personalM),accent = PetrolTeal)
    }
    Panel {
        Text("EARNINGS & PETROL",color = Muted,fontSize = 12.sp)
        Metric("Rapido earnings",rupees(t.rapidoPaise),accent = RapidoYellow); Metric("Swiggy earnings",rupees(t.swiggyPaise),accent = SwiggyOrange); Metric("Total earnings",rupees(t.earnings),accent = EarningsGreen); Metric("Petrol expenses",rupees(t.petrolPaise),accent = PetrolTeal)
        HorizontalDivider(color = Color.DarkGray)
        Metric("Balance after petrol",rupees(t.balance),if(t.balance >= 0) Green else Red)
        Text("Other operating costs are not deducted.",fontSize = 12.sp,color = Muted)
        if(weekly) { Metric("Average daily work distance",km(t.workM/7)); Metric("Average daily earnings",rupees(BigDecimal.valueOf(t.earnings).divide(BigDecimal(7),0,java.math.RoundingMode.HALF_UP).toLong())) }
        val fuel = data.fuel.filter { it.day in start.toString()..end.toString() }
        val m = mileage(fuel.sumOf { it.distanceMetres },fuel.sumOf { it.consumedLitres })
        Metric("Measured mileage",m?.let { "%.2f km/L".format(it) } ?: "Insufficient data",accent = PetrolTeal)
        Text("Mileage uses recorded consumption measurements ending in this period.",fontSize = 12.sp,color = Muted)
    }
    if(weekly) {
        val days = (0L..6L).map { start.plusDays(it) }
        val totals = days.map { aggregate(data.sessions,data.slices,data.expenses,data.earnings,it,it) }
        Bars("Daily work distance (km)",days.map { it.dayOfWeek.name.take(2) },totals.map { it.workM/1000 })
        Bars("Daily earnings (₹)",days.map { it.dayOfWeek.name.take(2) },totals.map { it.earnings/100.0 },List(7) { EarningsGreen })
        Bars("Rapido versus Swiggy (km)",listOf("Rapido","Swiggy"),listOf(t.rapidoM/1000,t.swiggyM/1000),listOf(RapidoYellow,SwiggyOrange))
        Bars("Earnings versus petrol (₹)",listOf("Earnings","Petrol"),listOf(t.earnings/100.0,t.petrolPaise/100.0),listOf(EarningsGreen,PetrolTeal))
    }
}
@Composable private fun Bars(title: String, labels: List<String>, values: List<Double>, accents: List<Color> = List(values.size) { Color.White }) {
    Panel {
        Text(title,fontWeight = FontWeight.SemiBold)
        val maximum = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
        Row(Modifier.fillMaxWidth().height(130.dp),horizontalArrangement = Arrangement.spacedBy(8.dp),verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { i,v ->
                Column(Modifier.weight(1f),horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.Bottom) {
                    Text("%.1f".format(v),fontSize = 10.sp,color = Muted,maxLines = 1)
                    Spacer(Modifier.height(5.dp))
                    Box(Modifier.fillMaxWidth(0.65f).height((v/maximum*86).toFloat().coerceAtLeast(2f).dp).background(if(v > 0) accents[i] else Color.DarkGray,MaterialTheme.shapes.extraSmall))
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(5.dp).background(accents[i],MaterialTheme.shapes.extraSmall))
                        Text(labels[i],fontSize = 10.sp,color = Color.White)
                    }
                }
            }
        }
    }
}

private fun stamp(ms: Long?) = ms?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd MMM, HH:mm:ss")) } ?: "—"
@Composable private fun SessionCounter(s: Session) {
    Text(km(s.metres),fontSize = 42.sp,fontWeight = FontWeight.Bold)
    Text(duration(s.durationMs),fontSize = 26.sp,color = if(s.status == "ACTIVE") Green else Color.White)
    Metric("Status",s.status.lowercase().replaceFirstChar { it.uppercase() })
    Metric("Started",stamp(s.startMs)); Metric("Ended",stamp(s.endMs))
    if(s.interrupted) Text("An interruption gap was excluded from this session.",color = Muted,fontSize = 12.sp)
}
@Composable private fun WorkModule(kind: String, data: Records, start: (String)->Unit, stop: (Session)->Unit, delete: (Session)->Unit) {
    val active = data.sessions.firstOrNull { it.kind == kind && it.status != "DONE" }
    val other = data.sessions.any { Kind.isWork(it.kind) && it.kind != kind && it.status != "DONE" }
    val childKind = Kind.child(kind)
    val noun = if(kind == Kind.RAPIDO) "ride" else "order"
    Panel {
        Text(if(active == null) "Ready for your next shift" else "${kind.lowercase().replaceFirstChar { it.uppercase() }} shift",style = MaterialTheme.typography.titleLarge)
        if(active == null) {
            Text("Shift distance includes all $noun travel.",color = Muted)
            Button(onClick = { start(kind) },enabled = !other,modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Start Shift") }
            if(other) Text("Complete the other platform's shift first.",color = Red)
        } else {
            SessionCounter(active)
            Button(onClick = { stop(active) },modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("Stop Shift") }
            val children = data.sessions.filter { it.parentId == active.id }
            val child = children.firstOrNull { it.status != "DONE" }
            HorizontalDivider(color = Color.DarkGray)
            if(child != null) {
                Text("${noun.replaceFirstChar { it.uppercase() }} ${child.number}",style = MaterialTheme.typography.titleMedium)
                SessionCounter(child)
                OutlinedButton(onClick = { stop(child) },modifier = Modifier.fillMaxWidth()) { Text("Stop $noun ${child.number}") }
            } else {
                if(kind == Kind.SWIGGY) Text("Start when you accept an order; stop after delivery. Pickup travel is included.",color = Muted)
                OutlinedButton(onClick = { start(childKind) },enabled = active.status == "ACTIVE",modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Start $noun ${children.size+1}") }
            }
            ShiftSummary(active,children,noun)
        }
    }
    Text("Shift history",style = MaterialTheme.typography.titleLarge)
    SessionHistory(data,kind,delete)
}
@Composable private fun ShiftSummary(s: Session, children: List<Session>, noun: String) {
    val childMetres = children.sumOf { it.metres }
    Metric("Total shift distance",km(s.metres)); Metric("Total shift duration",duration(s.durationMs))
    Metric("Completed ${noun}s",children.count { it.status == "DONE" }.toString()); Metric("Individual ${noun} distance",km(childMetres))
    Metric("Outside ${noun}s",km((s.metres-childMetres).coerceAtLeast(0.0)))
}
@Composable private fun SessionHistory(data: Records, kind: String, delete: (Session)->Unit) {
    var filter by rememberSaveable(kind) { mutableStateOf("") }
    OutlinedTextField(filter,{ filter = it },label = { Text("Filter date (YYYY-MM-DD), blank for all") },singleLine = true,modifier = Modifier.fillMaxWidth())
    val saved = data.sessions.filter { it.kind == kind && it.status == "DONE" && (filter.isBlank() || Instant.ofEpochMilli(it.startMs).atZone(ZoneId.systemDefault()).toLocalDate().toString().contains(filter)) }
    if(saved.isEmpty()) Text("No saved sessions for this date.",color = Muted)
    saved.forEach { s ->
        var expanded by rememberSaveable(s.id) { mutableStateOf(false) }
        Panel {
            Text(stamp(s.startMs),fontWeight = FontWeight.Bold)
            Metric("Distance",km(s.metres)); Metric("Duration",duration(s.durationMs))
            TextButton(onClick = { expanded = !expanded }) { Text(if(expanded) "Hide details" else "View details") }
            if(expanded) {
                SessionCounter(s)
                val children = data.sessions.filter { it.parentId == s.id }.sortedBy { it.number }
                if(Kind.isWork(kind)) ShiftSummary(s,children,if(kind == Kind.RAPIDO) "ride" else "order")
                children.forEach { child ->
                    HorizontalDivider(color = Color.DarkGray)
                    Text("${child.kind.lowercase().replaceFirstChar { it.uppercase() }} ${child.number}",fontWeight = FontWeight.Bold)
                    Metric("Distance",km(child.metres)); Metric("Duration",duration(child.durationMs)); Metric("Started",stamp(child.startMs)); Metric("Ended",stamp(child.endMs))
                }
                TextButton(onClick = { delete(s) }) { Text("Delete session",color = Red) }
            }
        }
    }
}

@Composable private fun PetrolModule(data: Records, vm: RiderViewModel, start: ()->Unit, stop: (Session)->Unit, delete: (String,String)->Unit) {
    var showExpense by remember { mutableStateOf(false) }
    var editExpense by remember { mutableStateOf<Expense?>(null) }
    var showFuel by remember { mutableStateOf(false) }
    var editFuel by remember { mutableStateOf<FuelMeasurement?>(null) }
    val active = data.sessions.firstOrNull { it.kind == Kind.PERSONAL && it.status != "DONE" }
    Panel {
        Text("Personal travel",style = MaterialTheme.typography.titleLarge)
        Text("Independent of work shifts. Overlapping personal travel never increases work distance.",color = Muted)
        if(active == null) Button(onClick = start,modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Start Tracking") }
        else { SessionCounter(active); Button(onClick = { stop(active) },colors = ButtonDefaults.buttonColors(containerColor = Red),modifier = Modifier.fillMaxWidth()) { Text("Stop Tracking") } }
    }
    Panel {
        Text("Petrol expenses",style = MaterialTheme.typography.titleLarge)
        val today = LocalDate.now()
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        Metric("Today",rupees(data.expenses.filter { it.day == today.toString() }.sumOf { it.paise }))
        Metric("This week",rupees(data.expenses.filter { it.day in monday.toString()..monday.plusDays(6).toString() }.sumOf { it.paise }))
        Button(onClick = { editExpense = null; showExpense = true }) { Text("Add petrol expense") }
    }
    Panel {
        Text("Measured mileage",style = MaterialTheme.typography.titleLarge)
        val last = data.fuel.firstOrNull()
        Text(last?.let { "%.2f km/L".format(mileage(it.distanceMetres,it.consumedLitres)) } ?: "Insufficient data",fontSize = 26.sp,fontWeight = FontWeight.Bold)
        Text("Use known fuel consumption, or a full-tank-to-full-tank interval. Fuel bought today is not assumed to be consumed today.",color = Muted)
        OutlinedButton(onClick = { editFuel = null; showFuel = true }) { Text("Add mileage measurement") }
    }
    var historyFilter by rememberSaveable { mutableStateOf("") }
    Text("Expense & mileage history",style = MaterialTheme.typography.titleLarge)
    OutlinedTextField(historyFilter,{ historyFilter = it },label = { Text("Filter date (YYYY-MM-DD), blank for all") },modifier = Modifier.fillMaxWidth(),singleLine = true)
    val expenses = data.expenses.filter { it.day.contains(historyFilter) }
    if(expenses.isEmpty()) Text("No petrol expenses for this date.",color = Muted)
    expenses.forEach { e -> Panel {
        Metric(e.day,rupees(e.paise))
        ExpenseTimes(e.trackingStartMs,e.trackingEndMs)
        e.litres?.let { Metric("Purchased", "$it L") }; e.pricePaise?.let { Metric("Price per litre",rupees(it)) }; e.odometerKm?.let { Metric("Odometer","$it km") }
        if(e.notes.isNotBlank()) Text(e.notes,color = Muted)
        Row { TextButton(onClick = { editExpense = e; showExpense = true }) { Text("Edit") }; TextButton(onClick = { delete("expense",e.id) }) { Text("Delete",color = Red) } }
    } }
    data.fuel.filter { it.day.contains(historyFilter) }.forEach { f -> Panel {
        Metric(f.day,"%.2f km/L".format(mileage(f.distanceMetres,f.consumedLitres)))
        Text("${km(f.distanceMetres)} ÷ ${f.consumedLitres} L • ${if(f.method == "FULL_TANK") "Full tank interval" else "Measured consumption"}",color = Muted)
        if(f.notes.isNotBlank()) Text(f.notes,color = Muted)
        Row { TextButton(onClick = { editFuel = f; showFuel = true }) { Text("Edit") }; TextButton(onClick = { delete("fuel",f.id) }) { Text("Delete",color = Red) } }
    } }
    Text("Travel history",style = MaterialTheme.typography.titleLarge)
    SessionHistory(data,Kind.PERSONAL) { delete("session",it.id) }
    if(showExpense) ExpenseForm(editExpense,data.sessions,vm) { showExpense = false }
    if(showFuel) FuelForm(editFuel,vm) { showFuel = false }
}

private fun decimalInput(s: String, name: String, allowZero: Boolean = false): Double {
    val v = s.toDoubleOrNull()
    require(v != null && v.isFinite() && if(allowZero) v >= 0 else v > 0) { "$name must be ${if(allowZero) "zero or " else ""}greater than zero." }
    return v!!
}
private fun amountText(paise: Long) = BigDecimal.valueOf(paise,2).toPlainString()
@Composable private fun FormField(label: String, value: String, set: (String)->Unit, number: Boolean = false) {
    val accent = LocalSectionAccent.current
    OutlinedTextField(value,set,label = { Text(label) },modifier = Modifier.fillMaxWidth(),singleLine = true,colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent ?: Color.White,focusedLabelColor = Color.White,cursorColor = Color.White),keyboardOptions = KeyboardOptions(keyboardType = if(number) KeyboardType.Decimal else KeyboardType.Text))
}
@Composable private fun FormDialog(title: String, close: ()->Unit, save: ()->Unit, content: @Composable ColumnScope.()->Unit) {
    AlertDialog(onDismissRequest = close,title = { Text(title) },text = { Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(10.dp),content = content) },confirmButton = { TextButton(onClick = save) { Text("Save") } },dismissButton = { TextButton(onClick = close) { Text("Cancel") } })
}
@Composable private fun ExpenseForm(existing: Expense?, sessions: List<Session>, vm: RiderViewModel, close: ()->Unit) {
    val day = existing?.day ?: LocalDate.now().toString()
    var amount by rememberSaveable(existing?.id) { mutableStateOf(existing?.let { amountText(it.paise) } ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    FormDialog(if(existing == null) "Add petrol expense" else "Edit petrol expense",close,{
        try {
            vm.expense(amountOnlyExpense(amount,day,sessions,existing),close)
        } catch(e: Exception) { error = e.message ?: "Check your amount." }
    }) {
        FormField("Amount (₹)",amount,{ amount = it },true)
        Metric("Date",day)
        val latest = latestPetrolSession(sessions,day)
        ExpenseTimes(existing?.trackingStartMs ?: latest?.startMs,existing?.trackingEndMs ?: latest?.endMs)
        error?.let { Text(it,color = Red) }
    }
}

@Composable private fun ExpenseTimes(start: Long?, end: Long?) {
    if(start != null && end != null) {
        Metric("Tracking Start",stamp(start)); Metric("Tracking Stop",stamp(end))
    } else Text("No completed Petrol Tracking session for this date. You can still save an amount.",color = Muted,fontSize = 12.sp)
}

@Composable private fun DailyHistory(data: Records) {
    var selected by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val day = LocalDate.parse(selected)
    DateSelector(day,{ selected = it.toString() })
    val total = aggregate(data.sessions,data.slices,data.expenses,data.earnings,day,day)
    Panel { Metric("Work distance",km(total.workM)); Metric("Personal travel",km(total.personalM),accent = PetrolTeal); Metric("Earnings",rupees(total.earnings),accent = EarningsGreen); Metric("Petrol",rupees(total.petrolPaise),accent = PetrolTeal); Metric("Balance after petrol",rupees(total.balance)) }
    val ids = data.slices.filter { it.day == selected }.map { it.sessionId }.toSet()
    val sessions = data.sessions.filter { it.id in ids || Instant.ofEpochMilli(it.startMs).atZone(ZoneId.systemDefault()).toLocalDate() == day }
    if(sessions.isEmpty()) Text("No tracking records for this date.",color = Muted)
    sessions.forEach { s -> Panel(accent = kindAccent(s.kind)) { Text("${s.kind} ${if(s.number > 0) s.number else ""}",fontWeight = FontWeight.Bold); SessionCounter(s) } }
    data.expenses.filter { it.day == selected }.forEach { e -> Panel(accent = PetrolTeal) { Metric("Petrol expense",rupees(e.paise),accent = PetrolTeal); ExpenseTimes(e.trackingStartMs,e.trackingEndMs) } }
    Text("Open a module from Home to edit manual records or manage shift history.",color = Muted)
}

@Composable private fun HelpScreen() {
    Panel {
        Text("GPS & permissions",style = MaterialTheme.typography.titleLarge)
        Text("Enable Android Location and grant precise location while using the app. Start tracking while the app is visible. The foreground service continues with the screen locked; allow notifications to see its status. If tracking is interrupted, reopen the app and choose Resume saved sessions. Missing GPS distance is never estimated.",color = Muted)
    }
    Panel {
        Text("Tracking",style = MaterialTheme.typography.titleLarge)
        Text("Start a Rapido or Swiggy shift before starting a ride or order. Only one work platform can run at a time. Personal travel in Petrol may run alongside a shift and stays separate. Stop Shift asks for confirmation and also completes any active ride or order. Use controls only while safely parked.",color = Muted)
    }
    Panel {
        Text("Expenses & mileage",style = MaterialTheme.typography.titleLarge)
        Text("Enter only the petrol amount. Today’s date and the latest completed Petrol Tracking Start–Stop times appear automatically. Without a completed session you can still save the expense. Mileage is recorded separately using measured consumption or a full-tank-to-full-tank interval.",color = Muted)
    }
    Panel {
        Text("Offline backup",style = MaterialTheme.typography.titleLarge)
        Text("Open Export / Backup from the menu to save a JSON backup or CSV file. Finish active sessions before restoring JSON. Restore validates the file and asks before replacing current records. No network or account is needed. Keep exported files somewhere safe; uninstalling the app removes local data.",color = Muted)
    }
}
@Composable private fun FuelForm(existing: FuelMeasurement?, vm: RiderViewModel, close: ()->Unit) {
    var day by rememberSaveable { mutableStateOf(existing?.day ?: LocalDate.now().toString()) }
    var fullTank by rememberSaveable { mutableStateOf(existing?.method == "FULL_TANK") }
    var distance by rememberSaveable { mutableStateOf(existing?.let { (it.distanceMetres/1000).toString() } ?: "") }
    var litres by rememberSaveable { mutableStateOf(existing?.consumedLitres?.toString() ?: "") }
    var startOdo by rememberSaveable { mutableStateOf("") }
    var endOdo by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    FormDialog("Mileage measurement",close,{
        try {
            LocalDate.parse(day)
            val d = if(fullTank && (startOdo.isNotBlank() || endOdo.isNotBlank())) decimalInput(endOdo,"End odometer",true)-decimalInput(startOdo,"Start odometer",true) else decimalInput(distance,"Distance")
            require(d > 0) { "End odometer must exceed start odometer." }
            vm.fuel(FuelMeasurement(existing?.id ?: java.util.UUID.randomUUID().toString(),day,d*1000,decimalInput(litres,"Fuel consumed"),if(fullTank) "FULL_TANK" else "MEASURED",notes),close)
        } catch(e: Exception) { error = if(e is java.time.format.DateTimeParseException) "Use date YYYY-MM-DD." else e.message ?: "Check your input." }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(fullTank,{ fullTank = it },colors = SwitchDefaults.colors(checkedThumbColor = Color.White,checkedTrackColor = PetrolTeal.copy(alpha = 0.45f),checkedBorderColor = PetrolTeal)); Spacer(Modifier.width(8.dp)); Text("Full tank to full tank") }
        Text(if(fullTank) "Fill the tank fully at both ends. Enter all litres added AFTER the first full tank, including the final refill and any intermediate refills. Exclude the first fill. Use the odometers below or enter measured interval distance." else "Enter travel distance and fuel actually consumed over the same measured interval. Purchased fuel alone does not establish consumption.",color = Muted)
        FormField("Measurement end date (YYYY-MM-DD)",day,{ day = it })
        if(fullTank) { FormField("Start odometer km",startOdo,{ startOdo = it },true); FormField("End odometer km",endOdo,{ endOdo = it },true) }
        FormField("Measured distance km",distance,{ distance = it },true)
        FormField(if(fullTank) "All refilled litres in interval" else "Measured consumed litres",litres,{ litres = it },true)
        FormField("Notes (optional)",notes,{ notes = it })
        val d = if(fullTank && startOdo.toDoubleOrNull() != null && endOdo.toDoubleOrNull() != null) endOdo.toDouble()-startOdo.toDouble() else distance.toDoubleOrNull()
        val m = mileage((d ?: 0.0)*1000,litres.toDoubleOrNull())
        Text(m?.let { "%.2f km/L".format(it) } ?: "Insufficient data",color = Green)
        error?.let { Text(it,color = Red) }
    }
}

@Composable private fun EarningsModule(data: Records, vm: RiderViewModel, delete: (String)->Unit) {
    var dayText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val selected = data.earnings.firstOrNull { it.day == dayText }
    var rapido by rememberSaveable(dayText,selected) { mutableStateOf(selected?.let { amountText(it.rapidoPaise) } ?: "") }
    var swiggy by rememberSaveable(dayText,selected) { mutableStateOf(selected?.let { amountText(it.swiggyPaise) } ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    DateSelector(LocalDate.parse(dayText),{ dayText = it.toString() })
    Panel {
        Text(if(selected == null) "Daily earnings" else "Edit saved earnings",style = MaterialTheme.typography.titleLarge)
        FormField("Swiggy Earnings (₹)",swiggy,{ swiggy = it },true)
        FormField("Rapido Earnings (₹)",rapido,{ rapido = it },true)
        val r = runCatching { moneyInput(rapido.ifBlank { "0" }) }.getOrDefault(0)
        val s = runCatching { moneyInput(swiggy.ifBlank { "0" }) }.getOrDefault(0)
        val petrol = data.expenses.filter { it.day == dayText }.sumOf { it.paise }
        Metric("Total Earnings",rupees(r+s),accent = EarningsGreen); Metric("Daily Petrol Expenses",rupees(petrol),accent = PetrolTeal); Metric("Balance After Petrol",rupees(r+s-petrol))
        Text("Balance excludes other operating costs.",color = Muted,fontSize = 12.sp)
        Button(onClick = {
            try { vm.earning(Earning(dayText,moneyInput(rapido.ifBlank { "0" }),moneyInput(swiggy.ifBlank { "0" }))) { error = null } }
            catch(e: Exception) { error = e.message }
        },modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(if(selected == null) "Save earnings" else "Update earnings") }
        error?.let { Text(it,color = Red) }
    }
    Text("Earnings history",style = MaterialTheme.typography.titleLarge)
    if(data.earnings.isEmpty()) Text("No earnings saved. Select a date to begin.",color = Muted)
    data.earnings.forEach { e -> Panel {
        Text(e.day,fontWeight = FontWeight.Bold)
        Metric("Swiggy",rupees(e.swiggyPaise),accent = SwiggyOrange); Metric("Rapido",rupees(e.rapidoPaise),accent = RapidoYellow); Metric("Total",rupees(e.swiggyPaise+e.rapidoPaise),accent = EarningsGreen)
        Row { TextButton(onClick = { dayText = e.day }) { Text("Edit") }; TextButton(onClick = { delete(e.day) }) { Text("Delete",color = Red) } }
    } }
}
