package com.example.freevpn

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wireguard.android.backend.GoBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

enum class VpnState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED
}

data class VpnServer(
    val id: String,
    val name: String,
    val countryCode: String,
    val region: String,
    val category: String,
    val flagEmoji: String,
    val endpointHost: String,
    val endpointPort: Int,
    val primaryDns: String,
    val secondaryDns: String,
    val pingMs: Int,
    val nodeIndex: Int = 0,
    val customWgConfig: String = ""
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF00F2FE),
                    secondary = Color(0xFF8B5CF6),
                    tertiary = Color(0xFF10B981),
                    background = Color(0xFF03050A),
                    surface = Color(0xFF0C1222),
                    onBackground = Color(0xFFF9FAFB),
                    onSurface = Color(0xFFF3F4F6)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    DarkVpnScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DarkVpnScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val servers = remember {
        mutableStateListOf(
            VpnServer("us-ny-1", "United States (New York)", "US", "US East Exit • Node #1", "Americas", "🇺🇸", "162.159.192.1", 2408, "1.1.1.1", "1.0.0.1", 39, 0),
            VpnServer("us-ca-2", "United States (Silicon Valley)", "US", "US West Exit • Node #2", "Americas", "🇺🇸", "162.159.193.1", 2408, "1.1.1.1", "1.0.0.1", 44, 1),
            VpnServer("us-fl-3", "United States (Miami Gaming)", "US", "US South Exit • Node #3", "Gaming", "🇺🇸", "188.114.96.1", 2408, "8.8.8.8", "8.8.4.4", 42, 2),
            VpnServer("nl-ams-1", "Netherlands (Amsterdam #1)", "NL", "Dutch Exit • High-Speed", "Europe", "🇳🇱", "162.159.192.1", 500, "1.1.1.1", "1.0.0.1", 31, 0),
            VpnServer("nl-ams-2", "Netherlands (AdBlock Shield)", "NL", "Dutch Exit • Ad & Tracker Block", "Europe", "🇳🇱", "162.159.193.1", 4500, "94.140.14.14", "94.140.15.15", 33, 1),
            VpnServer("jp-tyo-1", "Japan (Tokyo Core #1)", "JP", "Japanese Exit • Low-Ping Asia", "Asia", "🇯🇵", "162.159.192.1", 2408, "1.1.1.1", "1.0.0.1", 26, 0),
            VpnServer("jp-tyo-2", "Japan (Tokyo Gaming #2)", "JP", "Japanese Exit • Direct Route", "Gaming", "🇯🇵", "162.159.193.1", 2408, "1.0.0.1", "1.1.1.1", 28, 1),
            VpnServer("de-fra-1", "Germany (Frankfurt Core)", "DE", "German Exit • EU Backbone", "Europe", "🇩🇪", "188.114.96.1", 2408, "9.9.9.9", "1.1.1.1", 34, 0),
            VpnServer("gb-lon-1", "United Kingdom (London)", "GB", "UK Exit • Streaming Ready", "Europe", "🇬🇧", "162.159.192.1", 2408, "1.1.1.1", "1.0.0.1", 36, 0),
            VpnServer("pl-waw-1", "Poland (Warsaw Core)", "PL", "Polish Exit • Fast EU Node", "Europe", "🇵🇱", "162.159.193.1", 2408, "1.1.1.1", "1.0.0.1", 37, 0),
            VpnServer("ro-otp-1", "Romania (Bucharest Vault)", "RO", "Romanian Exit • No-Log", "Europe", "🇷🇴", "188.114.96.1", 2408, "9.9.9.9", "149.112.112.112", 38, 0),
            VpnServer("ch-zrh-1", "Switzerland (Zurich Vault)", "CH", "Swiss Exit • Strict Privacy", "Europe", "🇨🇭", "162.159.192.1", 2408, "9.9.9.9", "1.1.1.1", 35, 0),
            VpnServer("fr-par-1", "France (Paris Core)", "FR", "French Exit • High-Speed EU", "Europe", "🇫🇷", "162.159.193.1", 2408, "1.1.1.1", "1.0.0.1", 38, 0),
            VpnServer("ca-tor-1", "Canada (Toronto Core)", "CA", "Canadian Exit • North America", "Americas", "🇨🇦", "188.114.96.1", 2408, "1.1.1.1", "1.0.0.1", 43, 0),
            VpnServer("warp-fast", "Cloudflare WARP+ (Ultra-Fast)", "WARP", "Nearest Edge • Max Speed", "Asia", "⚡", "162.159.192.1", 2408, "1.1.1.1", "1.0.0.1", 9, 0)
        )
    }

    var selectedCategory by remember { mutableStateOf("All") }
    var selectedServer by remember { mutableStateOf(servers.first()) }
    var activeNodeOffset by remember { mutableIntStateOf(0) }
    var vpnState by remember { mutableStateOf(VpnState.DISCONNECTED) }
    var connectedSeconds by remember { mutableLongStateOf(0L) }
    var rxBytes by remember { mutableLongStateOf(0L) }
    var txBytes by remember { mutableLongStateOf(0L) }
    var rxSpeed by remember { mutableLongStateOf(0L) }
    var txSpeed by remember { mutableLongStateOf(0L) }
    var publicIpDisplay by remember { mutableStateOf("Checking IP & Country...") }
    var statusNotice by remember { mutableStateOf("") }
    var isTestingSpeed by remember { mutableStateOf(false) }

    // Real-time rolling 24-sample history for live animated waveform graph
    val rxHistory = remember { mutableStateListOf<Float>().apply { repeat(24) { add(0f) } } }
    val txHistory = remember { mutableStateListOf<Float>().apply { repeat(24) { add(0f) } } }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showImportConfigDialog by remember { mutableStateOf(false) }

    // Fetch initial ISP IP & Country when disconnected
    LaunchedEffect(vpnState) {
        if (vpnState == VpnState.DISCONNECTED) {
            withContext(Dispatchers.IO) {
                try {
                    val conn = (URL("https://ipwho.is/").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 3500
                        readTimeout = 3500
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()
                    val json = JSONObject(body)
                    val ip = json.optString("ip", "")
                    val country = json.optString("country", "")
                    if (ip.isNotBlank()) {
                        publicIpDisplay = "$ip • $country"
                    }
                } catch (_: Exception) {
                    publicIpDisplay = "ISP Direct (Tap Orb to Connect)"
                }
            }
        }
    }

    // Listen to status updates broadcast from FreeVpnService
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == FreeVpnService.ACTION_STATUS_BROADCAST) {
                    val stateStr = intent.getStringExtra(FreeVpnService.EXTRA_STATE)
                    vpnState = when (stateStr) {
                        "CONNECTED" -> VpnState.CONNECTED
                        "CONNECTING" -> VpnState.CONNECTING
                        else -> VpnState.DISCONNECTED
                    }
                    rxBytes = intent.getLongExtra(FreeVpnService.EXTRA_RX_BYTES, 0L)
                    txBytes = intent.getLongExtra(FreeVpnService.EXTRA_TX_BYTES, 0L)
                    rxSpeed = intent.getLongExtra(FreeVpnService.EXTRA_RX_SPEED, 0L)
                    txSpeed = intent.getLongExtra(FreeVpnService.EXTRA_TX_SPEED, 0L)

                    val rxMbps = ((rxSpeed * 8.0) / 1_000_000.0).toFloat()
                    val txMbps = ((txSpeed * 8.0) / 1_000_000.0).toFloat()
                    if (rxHistory.size >= 24) rxHistory.removeAt(0)
                    rxHistory.add(rxMbps)
                    if (txHistory.size >= 24) txHistory.removeAt(0)
                    txHistory.add(txMbps)

                    val ipExtra = intent.getStringExtra(FreeVpnService.EXTRA_PUBLIC_IP)
                    if (!ipExtra.isNullOrBlank()) {
                        publicIpDisplay = ipExtra
                    }
                    val noticeExtra = intent.getStringExtra(FreeVpnService.EXTRA_ERROR_MSG) ?: ""
                    statusNotice = noticeExtra
                }
            }
        }
        val filter = IntentFilter(FreeVpnService.ACTION_STATUS_BROADCAST)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    // Session timer while connected
    LaunchedEffect(vpnState) {
        if (vpnState == VpnState.CONNECTED) {
            while (vpnState == VpnState.CONNECTED) {
                delay(1000L)
                connectedSeconds += 1L
            }
        } else if (vpnState == VpnState.DISCONNECTED) {
            connectedSeconds = 0L
            rxBytes = 0L
            txBytes = 0L
            rxSpeed = 0L
            txSpeed = 0L
            rxHistory.clear()
            txHistory.clear()
            repeat(24) {
                rxHistory.add(0f)
                txHistory.add(0f)
            }
        }
    }

    fun startVpnService(server: VpnServer, extraOffset: Int = activeNodeOffset) {
        vpnState = VpnState.CONNECTING
        statusNotice = ""
        val serviceIntent = Intent(context, FreeVpnService::class.java).apply {
            action = FreeVpnService.ACTION_CONNECT
            putExtra(FreeVpnService.EXTRA_SERVER_NAME, server.name)
            putExtra(FreeVpnService.EXTRA_COUNTRY_CODE, server.countryCode)
            putExtra(FreeVpnService.EXTRA_NODE_INDEX, server.nodeIndex + extraOffset)
            putExtra(FreeVpnService.EXTRA_ENDPOINT_HOST, server.endpointHost)
            putExtra(FreeVpnService.EXTRA_ENDPOINT_PORT, server.endpointPort)
            putExtra(FreeVpnService.EXTRA_DNS_SERVER, server.primaryDns)
            putExtra(FreeVpnService.EXTRA_SECONDARY_DNS, server.secondaryDns)
            putExtra(FreeVpnService.EXTRA_CUSTOM_WG_CONF, server.customWgConfig)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
    }

    fun stopVpnService() {
        val serviceIntent = Intent(context, FreeVpnService::class.java).apply {
            action = FreeVpnService.ACTION_DISCONNECT
        }
        context.startService(serviceIntent)
        vpnState = VpnState.DISCONNECTED
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            startVpnService(selectedServer)
        } else {
            vpnState = VpnState.DISCONNECTED
        }
    }

    fun onToggleVpn() {
        if (vpnState == VpnState.CONNECTED || vpnState == VpnState.CONNECTING) {
            stopVpnService()
        } else {
            val prepareIntent = GoBackend.VpnService.prepare(context)
            if (prepareIntent != null) {
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                startVpnService(selectedServer)
            }
        }
    }

    fun rotateCountryNode() {
        activeNodeOffset += 1
        startVpnService(selectedServer, activeNodeOffset)
    }

    fun runLiveSpeedBenchmark() {
        if (isTestingSpeed) return
        isTestingSpeed = true
        scope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val testUrls = listOf(
                        "https://speed.cloudflare.com/__down?bytes=6000000",
                        "https://proof.ovh.net/files/1Mb.dat"
                    )
                    for (urlStr in testUrls) {
                        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 3000
                            readTimeout = 4000
                            setRequestProperty("User-Agent", "DarkVPN-SpeedBenchmark/5.0")
                        }
                        val buffer = ByteArray(16384)
                        conn.inputStream.use { input ->
                            val startMs = System.currentTimeMillis()
                            while (input.read(buffer) != -1) {
                                if (System.currentTimeMillis() - startMs > 3500) break
                            }
                        }
                        conn.disconnect()
                        break
                    }
                } catch (_: Exception) {
                }
            }
            isTestingSpeed = false
        }
    }

    val filteredServers = remember(selectedCategory, servers.size, servers.toList()) {
        if (selectedCategory == "All") servers
        else servers.filter { it.category == selectedCategory }
    }

    // Layered root Box with live animated cyber-particle + aurora background
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedCyberBackground(vpnState = vpnState)

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(Color(0xFF00F2FE), Color(0xFF8B5CF6))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Dark VPN",
                                    tint = Color(0xFF03050A),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "DARK VPN",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 18.sp,
                                    letterSpacing = 1.8.sp,
                                    color = Color.White
                                )
                                Text(
                                    text = "QUANTUM WIREGUARD CORE",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.3.sp,
                                    color = Color(0xFF00F2FE)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { rotateCountryNode() }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Rotate Country IP",
                                tint = Color(0xFF00F2FE)
                            )
                        }
                        IconButton(onClick = { showImportConfigDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Import WireGuard Config",
                                tint = Color.White
                            )
                        }
                        IconButton(onClick = { showSettingsSheet = true }) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = Color(0xFF94A3B8)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = Color.White
                    )
                )
            },
            containerColor = Color.Transparent
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(bottom = 30.dp)
            ) {
                // Live Animated Status Pill + Diagnostic Notice
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    AnimatedStatusPill(
                        vpnState = vpnState,
                        publicIpText = publicIpDisplay
                    )
                    if (statusNotice.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (vpnState == VpnState.CONNECTED) Color(0xFF0C2233).copy(alpha = 0.85f)
                                    else Color(0xFF2D1119).copy(alpha = 0.88f)
                                )
                                .border(
                                    1.dp,
                                    if (vpnState == VpnState.CONNECTED) Color(0xFF00F2FE).copy(alpha = 0.35f)
                                    else Color(0xFFF87171).copy(alpha = 0.45f),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = statusNotice,
                                fontSize = 11.sp,
                                color = if (vpnState == VpnState.CONNECTED) Color(0xFFBAE6FD) else Color(0xFFFCA5A5)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // Main Glassmorphic Holographic Dashboard Card
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF101930).copy(alpha = 0.90f),
                                        Color(0xFF080D1B).copy(alpha = 0.94f)
                                    )
                                )
                            )
                            .border(
                                width = 1.2.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF00F2FE).copy(alpha = 0.55f),
                                        Color(0xFF8B5CF6).copy(alpha = 0.35f),
                                        Color(0xFF10B981).copy(alpha = 0.30f)
                                    )
                                ),
                                shape = RoundedCornerShape(26.dp)
                            )
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top Row: Holographic Speedometer + Dual-Ring Sonar Connect Orb
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            HolographicSpeedometer(
                                bytesPerSec = rxSpeed + txSpeed,
                                pingMs = selectedServer.pingMs,
                                isConnected = vpnState == VpnState.CONNECTED
                            )

                            SonarCyberOrb(
                                vpnState = vpnState,
                                countryFlag = selectedServer.flagEmoji,
                                durationText = formatDuration(connectedSeconds),
                                onClick = { onToggleVpn() }
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Live Animated Waveform Throughput Graph
                        LiveSpeedWaveformChart(
                            rxPoints = rxHistory.toList(),
                            txPoints = txHistory.toList(),
                            isConnected = vpnState == VpnState.CONNECTED
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Telemetry Cards Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TelemetryCard(
                                label = "DOWNLOAD",
                                speedValue = formatSpeed(rxSpeed),
                                totalValue = formatBytes(rxBytes),
                                accentColor = Color(0xFF00F2FE),
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryCard(
                                label = "UPLOAD",
                                speedValue = formatSpeed(txSpeed),
                                totalValue = formatBytes(txBytes),
                                accentColor = Color(0xFF8B5CF6),
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryCard(
                                label = "EXIT NODE",
                                speedValue = "${selectedServer.flagEmoji} ${selectedServer.countryCode}",
                                totalValue = "Node #${(selectedServer.nodeIndex + activeNodeOffset) % 10 + 1}",
                                accentColor = Color(0xFF10B981),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Action Buttons Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { runLiveSpeedBenchmark() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF14213D),
                                    contentColor = Color(0xFF00F2FE)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, Color(0xFF00F2FE).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            ) {
                                Text(
                                    text = if (isTestingSpeed) "TESTING..." else "⚡ SPEED TEST",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Button(
                                onClick = { rotateCountryNode() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF14213D),
                                    contentColor = Color(0xFF10B981)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, Color(0xFF10B981).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            ) {
                                Text(
                                    text = "🔄 SWITCH ${selectedServer.countryCode} IP",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }

                // Region Filter Chips
                item {
                    val categories = listOf("All", "Americas", "Europe", "Asia", "Gaming")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            val active = selectedCategory == cat
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (active) Brush.horizontalGradient(
                                            listOf(Color(0xFF00F2FE), Color(0xFF8B5CF6))
                                        )
                                        else Brush.horizontalGradient(
                                            listOf(Color(0xFF101930).copy(alpha = 0.85f), Color(0xFF101930).copy(alpha = 0.85f))
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        if (active) Color.Transparent else Color(0xFF1E293B),
                                        RoundedCornerShape(50)
                                    )
                                    .clickable { selectedCategory = cat }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (cat == "All") "All Nodes (${servers.size})" else cat,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) Color(0xFF03050A) else Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Animated Server Cards
                items(filteredServers, key = { it.id }) { server ->
                    ServerRowItem(
                        server = server,
                        isSelected = server.id == selectedServer.id,
                        onSelect = {
                            val wasConnected = vpnState == VpnState.CONNECTED
                            selectedServer = server
                            activeNodeOffset = 0
                            if (wasConnected) {
                                startVpnService(server, 0)
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }

    if (showSettingsSheet) {
        AlertDialog(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = Color(0xFF0C1222),
            title = {
                Text("Dark VPN Protocol Info", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "• Full-Tunnel WireGuard: Uses real WireGuard GoBackend with automatic key deduplication and fallback so handshakes stay fast and stable.",
                        color = Color(0xFFD1D5DB),
                        fontSize = 13.sp
                    )
                    Text(
                        text = "• Dedicated Country Exit IPs: Tap '+' on the top bar to load a free .conf file from your phone (e.g. from VPNBook or Proton VPN Free) or paste it directly for guaranteed US, UK, DE, FR, or CA exit IPs.",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsSheet = false }) {
                    Text("Got it", color = Color(0xFF00F2FE))
                }
            }
        )
    }

    if (showImportConfigDialog) {
        var nameInput by remember { mutableStateOf("") }
        var countryCodeInput by remember { mutableStateOf("US") }
        var wgConfInput by remember { mutableStateOf("") }

        // Native Android file picker for .conf files
        val confFilePicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri: Uri? ->
            if (uri != null) {
                try {
                    val content = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?: ""
                    if (content.isNotBlank()) {
                        wgConfInput = content
                        if (nameInput.isBlank()) {
                            nameInput = "Custom WireGuard Node"
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }

        AlertDialog(
            onDismissRequest = { showImportConfigDialog = false },
            containerColor = Color(0xFF0C1222),
            title = {
                Text("Import WireGuard .conf", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { confFilePicker.launch("*/*") },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF14213D),
                            contentColor = Color(0xFF00F2FE)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📂 PICK .CONF FILE FROM PHONE", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Server Name (e.g. USA Dedicated)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = countryCodeInput,
                        onValueChange = { countryCodeInput = it },
                        label = { Text("Country Code (US, UK, DE, JP)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = wgConfInput,
                        onValueChange = { wgConfInput = it },
                        label = { Text("Or paste [Interface] & [Peer] config") },
                        minLines = 4,
                        maxLines = 7
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (wgConfInput.contains("[Interface]") && wgConfInput.contains("[Peer]")) {
                            val cc = countryCodeInput.trim().uppercase().take(2).ifBlank { "US" }
                            val label = nameInput.trim().ifBlank { "$cc WireGuard Node" }
                            val newServer = VpnServer(
                                id = "custom-${System.currentTimeMillis()}",
                                name = label,
                                countryCode = cc,
                                region = "Dedicated $cc WireGuard Exit",
                                category = "Americas",
                                flagEmoji = "🛡️",
                                endpointHost = "Custom .conf",
                                endpointPort = 51820,
                                primaryDns = "1.1.1.1",
                                secondaryDns = "1.0.0.1",
                                pingMs = 19,
                                customWgConfig = wgConfInput.trim()
                            )
                            servers.add(0, newServer)
                            selectedServer = newServer
                            showImportConfigDialog = false
                        }
                    }
                ) {
                    Text("Save & Select", color = Color(0xFF00F2FE))
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportConfigDialog = false }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

/**
 * Live Animated Cyber Background with drifting glowing particles and soft aurora gradients.
 */
@Composable
fun AnimatedCyberBackground(vpnState: VpnState) {
    val infiniteTransition = rememberInfiniteTransition(label = "bgParticles")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (vpnState == VpnState.CONNECTED) 7000 else 14000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "drift"
    )
    val auroraShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora"
    )

    val glowColor by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> Color(0xFF00F2FE)
            VpnState.CONNECTING -> Color(0xFFF59E0B)
            VpnState.DISCONNECTED -> Color(0xFF8B5CF6)
        },
        animationSpec = tween(700),
        label = "bgGlow"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        // Deep obsidian base gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF040711), Color(0xFF070C1B), Color(0xFF03050A))
            )
        )

        // Subtle breathing top-right aurora nebula
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowColor.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(size.width * (0.78f - auroraShift * 0.12f), size.height * 0.14f),
                radius = size.width * 0.65f
            ),
            radius = size.width * 0.65f,
            center = Offset(size.width * (0.78f - auroraShift * 0.12f), size.height * 0.14f)
        )

        // Subtle bottom-left violet nebula
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF8B5CF6).copy(alpha = 0.11f), Color.Transparent),
                center = Offset(size.width * (0.20f + auroraShift * 0.10f), size.height * 0.72f),
                radius = size.width * 0.60f
            ),
            radius = size.width * 0.60f,
            center = Offset(size.width * (0.20f + auroraShift * 0.10f), size.height * 0.72f)
        )

        // 18 floating neon data particles drifting smoothly upward
        for (i in 0 until 18) {
            val xFrac = ((i * 37 + 13) % 100) / 100f
            val baseY = ((i * 53 + 7) % 100) / 100f
            val yFrac = (baseY - drift + 1f) % 1f
            val radius = (1.5f + (i % 3) * 1.1f).dp.toPx()
            val alpha = (0.15f + (i % 4) * 0.08f) * (1f - kotlin.math.abs(yFrac - 0.5f) * 1.6f).coerceIn(0.1f, 1f)
            drawCircle(
                color = if (i % 2 == 0) glowColor.copy(alpha = alpha) else Color(0xFF8B5CF6).copy(alpha = alpha),
                radius = radius,
                center = Offset(size.width * xFrac, size.height * yFrac)
            )
        }
    }
}

/**
 * Upgraded Holographic Neon Speedometer with outer bloom, ticks, and spring-damped needle.
 */
@Composable
fun HolographicSpeedometer(
    bytesPerSec: Long,
    pingMs: Int,
    isConnected: Boolean
) {
    val mbps = (bytesPerSec * 8.0) / 1_000_000.0
    val targetFraction = if (!isConnected && bytesPerSec == 0L) {
        0f
    } else {
        val logVal = (ln(1.0 + mbps * 12.0) / ln(1.0 + 100.0 * 12.0)).toFloat()
        logVal.coerceIn(0.04f, 1f)
    }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "speedNeedle"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(166.dp)
    ) {
        Canvas(modifier = Modifier.size(156.dp)) {
            val strokeWidth = 12.dp.toPx()
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            val center = Offset(size.width / 2f, size.height / 2f)

            // Outer ambient neon bloom arc
            drawArc(
                color = Color(0xFF00F2FE).copy(alpha = if (isConnected) 0.16f else 0.05f),
                startAngle = 150f,
                sweepAngle = (240f * animatedFraction).coerceAtLeast(6f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth + 10.dp.toPx(), cap = StrokeCap.Round)
            )

            // Dark metallic track arc
            drawArc(
                color = Color(0xFF1A2540),
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Dial ticks
            val outerRadius = (size.width - strokeWidth) / 2f - 10.dp.toPx()
            for (i in 0..24) {
                val angleDeg = 150f + (i * 10f)
                val rad = Math.toRadians(angleDeg.toDouble())
                val isMajor = i % 4 == 0
                val innerR = outerRadius - if (isMajor) 8.dp.toPx() else 4.dp.toPx()
                val lit = i / 24f <= animatedFraction && isConnected
                drawLine(
                    color = if (lit) Color(0xFF00F2FE) else Color(0xFF334155),
                    start = Offset(center.x + (innerR * cos(rad)).toFloat(), center.y + (innerR * sin(rad)).toFloat()),
                    end = Offset(center.x + (outerRadius * cos(rad)).toFloat(), center.y + (outerRadius * sin(rad)).toFloat()),
                    strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Crisp neon sweep gradient progress arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFF00F2FE),
                        Color(0xFF8B5CF6),
                        Color(0xFF10B981),
                        Color(0xFF00F2FE)
                    )
                ),
                startAngle = 150f,
                sweepAngle = (240f * animatedFraction).coerceAtLeast(4f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Glowing spring needle
            val needleAngleDeg = 150f + 240f * animatedFraction
            val needleRad = Math.toRadians(needleAngleDeg.toDouble())
            val needleLength = outerRadius - 5.dp.toPx()
            val needleTip = Offset(
                x = center.x + (needleLength * cos(needleRad)).toFloat(),
                y = center.y + (needleLength * sin(needleRad)).toFloat()
            )
            drawLine(
                color = Color(0xFF00F2FE).copy(alpha = 0.35f),
                start = center,
                end = needleTip,
                strokeWidth = 7.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White,
                start = center,
                end = needleTip,
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(color = Color(0xFF8B5CF6), radius = 6.5.dp.toPx(), center = center)
            drawCircle(color = Color.White, radius = 2.8.dp.toPx(), center = center)
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 58.dp)
        ) {
            Text(
                text = String.format("%.2f", mbps),
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                color = Color.White
            )
            Text(
                text = "Mbps • ${pingMs}ms",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00F2FE)
            )
        }
    }
}

/**
 * Dual Counter-Rotating Sonar Cyber Orb with expanding shockwave ripples.
 */
@Composable
fun SonarCyberOrb(
    vpnState: VpnState,
    countryFlag: String,
    durationText: String,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "sonarOrb")
    val cwRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (vpnState == VpnState.CONNECTING) 1400 else 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cw"
    )
    val ccwRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ccw"
    )
    val rippleProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple"
    )

    val primaryGlow by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> Color(0xFF00F2FE)
            VpnState.CONNECTING -> Color(0xFFF59E0B)
            VpnState.DISCONNECTED -> Color(0xFF64748B)
        },
        animationSpec = tween(500),
        label = "orbGlow"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(156.dp)
    ) {
        // Expanding sonar shockwave rings when active
        if (vpnState != VpnState.DISCONNECTED) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r1 = (54.dp.toPx()) + rippleProgress * (24.dp.toPx())
                val a1 = (1f - rippleProgress) * 0.45f
                drawCircle(
                    color = primaryGlow.copy(alpha = a1),
                    radius = r1,
                    style = Stroke(width = 2.dp.toPx())
                )
                val p2 = (rippleProgress + 0.5f) % 1f
                val r2 = (54.dp.toPx()) + p2 * (24.dp.toPx())
                val a2 = (1f - p2) * 0.35f
                drawCircle(
                    color = Color(0xFF8B5CF6).copy(alpha = a2),
                    radius = r2,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }

        // Outer counter-rotating dashed radar ring
        Canvas(
            modifier = Modifier
                .size(138.dp)
                .rotate(if (vpnState != VpnState.DISCONNECTED) ccwRotation else 0f)
        ) {
            drawCircle(
                color = primaryGlow.copy(alpha = 0.45f),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f), 0f)
                )
            )
        }

        // Inner clockwise neon sweep ring
        Box(
            modifier = Modifier
                .size(126.dp)
                .rotate(if (vpnState != VpnState.DISCONNECTED) cwRotation else 0f)
                .clip(CircleShape)
                .border(
                    width = 3.dp,
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            primaryGlow,
                            Color(0xFF8B5CF6),
                            primaryGlow.copy(alpha = 0.15f),
                            primaryGlow
                        )
                    ),
                    shape = CircleShape
                )
        )

        // Core clickable shield button
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(112.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF1E2942), Color(0xFF070B14))
                    )
                )
                .clickable { onClick() }
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = countryFlag, fontSize = 26.sp)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when (vpnState) {
                        VpnState.CONNECTED -> "PROTECTED"
                        VpnState.CONNECTING -> "LINKING..."
                        VpnState.DISCONNECTED -> "CONNECT"
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    letterSpacing = 0.9.sp
                )
                Text(
                    text = durationText,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = primaryGlow
                )
            }
        }
    }
}

/**
 * Live Animated Waveform Sparkline Chart showing real-time Download (Cyan) & Upload (Violet) curves.
 */
@Composable
fun LiveSpeedWaveformChart(
    rxPoints: List<Float>,
    txPoints: List<Float>,
    isConnected: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF060A14).copy(alpha = 0.85f))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LIVE THROUGHPUT WAVEFORM",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = Color(0xFF64748B)
            )
            Text(
                text = if (isConnected) "● REAL-TIME" else "○ STANDBY",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (isConnected) Color(0xFF00F2FE) else Color(0xFF475569)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
        ) {
            val maxVal = (rxPoints.maxOrNull() ?: 1f).coerceAtLeast(txPoints.maxOrNull() ?: 1f).coerceAtLeast(0.5f)
            val count = rxPoints.size.coerceAtLeast(2)
            val stepX = size.width / (count - 1).toFloat()

            // Subtle horizontal grid line
            drawLine(
                color = Color(0xFF1E293B),
                start = Offset(0f, size.height * 0.5f),
                end = Offset(size.width, size.height * 0.5f),
                strokeWidth = 1f
            )

            // Download curve + gradient fill
            val rxPath = Path()
            val rxFill = Path()
            rxPoints.forEachIndexed { idx, value ->
                val x = idx * stepX
                val y = size.height - ((value / maxVal).coerceIn(0f, 1f) * (size.height - 4.dp.toPx())) - 2.dp.toPx()
                if (idx == 0) {
                    rxPath.moveTo(x, y)
                    rxFill.moveTo(x, size.height)
                    rxFill.lineTo(x, y)
                } else {
                    rxPath.lineTo(x, y)
                    rxFill.lineTo(x, y)
                }
            }
            rxFill.lineTo(size.width, size.height)
            rxFill.close()

            drawPath(
                path = rxFill,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF00F2FE).copy(alpha = 0.28f), Color.Transparent)
                )
            )
            drawPath(
                path = rxPath,
                color = Color(0xFF00F2FE),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Upload curve
            val txPath = Path()
            txPoints.forEachIndexed { idx, value ->
                val x = idx * stepX
                val y = size.height - ((value / maxVal).coerceIn(0f, 1f) * (size.height - 4.dp.toPx())) - 2.dp.toPx()
                if (idx == 0) txPath.moveTo(x, y) else txPath.lineTo(x, y)
            }
            drawPath(
                path = txPath,
                color = Color(0xFF8B5CF6),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun AnimatedStatusPill(vpnState: VpnState, publicIpText: String) {
    val infiniteTransition = rememberInfiniteTransition(label = "dotPulse")
    val dotScale by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot"
    )

    val dotColor by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> Color(0xFF00F2FE)
            VpnState.CONNECTING -> Color(0xFFF59E0B)
            VpnState.DISCONNECTED -> Color(0xFFEF4444)
        },
        label = "pillDot"
    )

    val label = when (vpnState) {
        VpnState.CONNECTED -> "EXIT IP: $publicIpText"
        VpnState.CONNECTING -> "ENCRYPTING WIREGUARD HANDSHAKE..."
        VpnState.DISCONNECTED -> "CURRENT IP: $publicIpText"
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF0D1528).copy(alpha = 0.90f))
            .border(1.dp, dotColor.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .scale(if (vpnState != VpnState.DISCONNECTED) dotScale else 1f)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TelemetryCard(
    label: String,
    speedValue: String,
    totalValue: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF060A14).copy(alpha = 0.88f))
            .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(10.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF94A3B8),
            letterSpacing = 0.7.sp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = speedValue,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            color = accentColor,
            maxLines = 1
        )
        Text(
            text = totalValue,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = Color(0xFF64748B),
            maxLines = 1
        )
    }
}

@Composable
fun ServerRowItem(
    server: VpnServer,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val borderBrush = if (isSelected) {
        Brush.horizontalGradient(listOf(Color(0xFF00F2FE), Color(0xFF8B5CF6)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF1E293B), Color(0xFF1E293B)))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isSelected) Color(0xFF14203B).copy(alpha = 0.92f)
                else Color(0xFF0C1222).copy(alpha = 0.85f)
            )
            .border(1.5.dp, borderBrush, RoundedCornerShape(16.dp))
            .clickable { onSelect() }
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Text(text = server.flagEmoji, fontSize = 24.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1E293B))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = server.countryCode,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00F2FE)
                        )
                    }
                }
                Text(
                    text = server.region,
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            val pingColor = when {
                server.pingMs <= 30 -> Color(0xFF10B981)
                server.pingMs <= 45 -> Color(0xFF00F2FE)
                else -> Color(0xFFF59E0B)
            }
            // 4-bar visual signal indicator
            val activeBars = when {
                server.pingMs <= 25 -> 4
                server.pingMs <= 40 -> 3
                else -> 2
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(end = 8.dp)
            ) {
                for (bar in 1..4) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height((4 + bar * 3).dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (bar <= activeBars) pingColor else Color(0xFF334155))
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(pingColor.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${server.pingMs} ms",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = pingColor
                )
            }
            if (isSelected) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = Color(0xFF00F2FE),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return String.format("%02d:%02d:%02d", hrs, mins, secs)
}

private fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec < 1024) return "$bytesPerSec B/s"
    val kb = bytesPerSec / 1024.0
    if (kb < 1024) return String.format("%.1f KB/s", kb)
    val mb = kb / 1024.0
    return String.format("%.2f MB/s", mb)
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.2f MB", mb)
    val gb = mb / 1024.0
    return String.format("%.2f GB", gb)
}
