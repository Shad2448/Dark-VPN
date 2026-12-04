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
import kotlin.math.abs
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

// Normalized (x, y) coordinates on the stylized world map canvas [0f..1f]
private fun countryMapCoords(cc: String): Pair<Float, Float> = when (cc.uppercase()) {
    "US" -> Pair(0.20f, 0.42f)
    "CA" -> Pair(0.21f, 0.28f)
    "GB", "UK" -> Pair(0.47f, 0.31f)
    "FR" -> Pair(0.49f, 0.36f)
    "NL" -> Pair(0.50f, 0.31f)
    "DE" -> Pair(0.52f, 0.33f)
    "CH" -> Pair(0.51f, 0.37f)
    "PL" -> Pair(0.55f, 0.32f)
    "RO" -> Pair(0.57f, 0.38f)
    "IN" -> Pair(0.70f, 0.52f)
    "BD" -> Pair(0.73f, 0.51f)
    "SG" -> Pair(0.77f, 0.64f)
    "JP" -> Pair(0.86f, 0.41f)
    "AU" -> Pair(0.84f, 0.78f)
    "WARP" -> Pair(0.77f, 0.64f)
    else -> Pair(0.50f, 0.36f)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF00F2FE),
                    secondary = Color(0xFFD946EF),
                    tertiary = Color(0xFF10B981),
                    background = Color(0xFF03040A),
                    surface = Color(0xFF0B1120),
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
            VpnServer("warp-fast", "Turbo WARP+ (Auto-Fastest)", "WARP", "Verified Full-Speed Edge", "Asia", "⚡", "162.159.192.1", 2408, "1.1.1.1", "1.0.0.1", 9, 0),
            VpnServer("us-ny-1", "United States (New York)", "US", "US East Exit • Node #1", "Americas", "🇺🇸", "162.159.192.1", 2408, "1.1.1.1", "1.0.0.1", 39, 0),
            VpnServer("us-ca-2", "United States (Silicon Valley)", "US", "US West Exit • Node #2", "Americas", "🇺🇸", "162.159.193.1", 500, "1.1.1.1", "1.0.0.1", 44, 1),
            VpnServer("nl-ams-1", "Netherlands (Amsterdam #1)", "NL", "Dutch Exit • High-Speed", "Europe", "🇳🇱", "188.114.96.1", 4500, "1.1.1.1", "1.0.0.1", 31, 0),
            VpnServer("nl-ams-2", "Netherlands (AdBlock Shield)", "NL", "Dutch Exit • Blocks Ads", "Europe", "🇳🇱", "188.114.97.1", 1701, "94.140.14.14", "94.140.15.15", 33, 1),
            VpnServer("jp-tyo-1", "Japan (Tokyo Core #1)", "JP", "Japanese Exit • Low-Ping", "Asia", "🇯🇵", "162.159.192.1", 2408, "1.1.1.1", "1.0.0.1", 26, 0),
            VpnServer("jp-tyo-2", "Japan (Tokyo Gaming #2)", "JP", "Japanese Exit • Gaming", "Gaming", "🇯🇵", "162.159.193.1", 500, "1.0.0.1", "1.1.1.1", 28, 1),
            VpnServer("de-fra-1", "Germany (Frankfurt Core)", "DE", "German Exit • EU Backbone", "Europe", "🇩🇪", "188.114.96.1", 2408, "9.9.9.9", "1.1.1.1", 34, 0),
            VpnServer("gb-lon-1", "United Kingdom (London)", "GB", "UK Exit • Streaming Ready", "Europe", "🇬🇧", "162.159.192.1", 2408, "1.1.1.1", "1.0.0.1", 36, 0),
            VpnServer("sg-edge-1", "Singapore (Gaming Core)", "SG", "SEA Ultra-Low Latency", "Gaming", "🇸🇬", "162.159.192.1", 2408, "1.1.1.1", "1.0.0.1", 14, 0),
            VpnServer("ch-zrh-1", "Switzerland (Zurich Vault)", "CH", "Swiss Exit • Strict Privacy", "Europe", "🇨🇭", "162.159.195.1", 2408, "9.9.9.9", "1.1.1.1", 35, 0),
            VpnServer("fr-par-1", "France (Paris Core)", "FR", "French Exit • High-Speed", "Europe", "🇫🇷", "162.159.193.1", 2408, "1.1.1.1", "1.0.0.1", 38, 0),
            VpnServer("ca-tor-1", "Canada (Toronto Core)", "CA", "Canadian Exit • N. America", "Americas", "🇨🇦", "188.114.96.1", 2408, "1.1.1.1", "1.0.0.1", 43, 0),
            VpnServer("pl-waw-1", "Poland (Warsaw Core)", "PL", "Polish Exit • Fast EU", "Europe", "🇵🇱", "162.159.193.1", 2408, "1.1.1.1", "1.0.0.1", 37, 0),
            VpnServer("ro-otp-1", "Romania (Bucharest Vault)", "RO", "Romanian Exit • No-Log", "Europe", "🇷🇴", "188.114.96.1", 2408, "9.9.9.9", "149.112.112.112", 38, 0)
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
    var publicIpDisplay by remember { mutableStateOf("Detecting Location...") }
    var homeCountryCode by remember { mutableStateOf("BD") }
    var connectedCountryCode by remember { mutableStateOf("SG") }
    var statusNotice by remember { mutableStateOf("") }
    var isTestingSpeed by remember { mutableStateOf(false) }

    val rxHistory = remember { mutableStateListOf<Float>().apply { repeat(24) { add(0f) } } }
    val txHistory = remember { mutableStateListOf<Float>().apply { repeat(24) { add(0f) } } }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showImportConfigDialog by remember { mutableStateOf(false) }

    // Fetch initial ISP IP & Home Country when disconnected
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
                    val cc = json.optString("country_code", "BD").uppercase()
                    if (cc.length == 2) homeCountryCode = cc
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
                    if (!ipExtra.isNullOrBlank()) publicIpDisplay = ipExtra

                    val ccExtra = intent.getStringExtra(FreeVpnService.EXTRA_CONNECTED_CC)
                    if (!ccExtra.isNullOrBlank()) connectedCountryCode = ccExtra

                    statusNotice = intent.getStringExtra(FreeVpnService.EXTRA_ERROR_MSG) ?: ""
                }
            }
        }
        val filter = IntentFilter(FreeVpnService.ACTION_STATUS_BROADCAST)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose { context.unregisterReceiver(receiver) }
    }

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
        connectedCountryCode = server.countryCode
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
                    val conn = (URL("https://speed.cloudflare.com/__down?bytes=6000000").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 3000
                        readTimeout = 4000
                        setRequestProperty("User-Agent", "DarkVPN-SpeedBenchmark/6.0")
                    }
                    val buffer = ByteArray(16384)
                    conn.inputStream.use { input ->
                        val startMs = System.currentTimeMillis()
                        while (input.read(buffer) != -1) {
                            if (System.currentTimeMillis() - startMs > 3500) break
                        }
                    }
                    conn.disconnect()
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
                                            colors = listOf(Color(0xFFD946EF), Color(0xFF00F2FE))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Dark VPN",
                                    tint = Color(0xFF03040A),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "DARK VPN",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 18.sp,
                                    letterSpacing = 2.sp,
                                    color = Color.White
                                )
                                Text(
                                    text = "LIVE GLOBAL MAP • VERIFIED TUNNEL",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                    color = Color(0xFFD946EF)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { rotateCountryNode() }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Rotate Server Node",
                                tint = Color(0xFF00F2FE)
                            )
                        }
                        IconButton(onClick = { showImportConfigDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Import WireGuard .conf",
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
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(bottom = 30.dp)
            ) {
                // Status Pill + Diagnostic Notice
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
                                    if (vpnState == VpnState.CONNECTED) Color(0xFF151233).copy(alpha = 0.88f)
                                    else Color(0xFF2D1119).copy(alpha = 0.90f)
                                )
                                .border(
                                    1.dp,
                                    if (vpnState == VpnState.CONNECTED) Color(0xFFD946EF).copy(alpha = 0.45f)
                                    else Color(0xFFF87171).copy(alpha = 0.50f),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = statusNotice,
                                fontSize = 11.sp,
                                color = if (vpnState == VpnState.CONNECTED) Color(0xFFE9D5FF) else Color(0xFFFCA5A5)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // NEW: Live Animated World Connection Map Card
                item {
                    AnimatedWorldConnectionMapCard(
                        vpnState = vpnState,
                        originCc = homeCountryCode,
                        targetCc = if (vpnState == VpnState.CONNECTED) connectedCountryCode else selectedServer.countryCode,
                        targetLabel = selectedServer.name,
                        targetFlag = selectedServer.flagEmoji,
                        publicIpDisplay = publicIpDisplay
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // Holographic Speedometer + Plasma Orbit Connect Orb Dashboard Card
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF10182E).copy(alpha = 0.92f),
                                        Color(0xFF070B17).copy(alpha = 0.95f)
                                    )
                                )
                            )
                            .border(
                                width = 1.2.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFFD946EF).copy(alpha = 0.55f),
                                        Color(0xFF00F2FE).copy(alpha = 0.50f),
                                        Color(0xFF10B981).copy(alpha = 0.35f)
                                    )
                                ),
                                shape = RoundedCornerShape(26.dp)
                            )
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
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

                            PlasmaOrbitConnectOrb(
                                vpnState = vpnState,
                                countryFlag = selectedServer.flagEmoji,
                                durationText = formatDuration(connectedSeconds),
                                onClick = { onToggleVpn() }
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        LiveSpeedWaveformChart(
                            rxPoints = rxHistory.toList(),
                            txPoints = txHistory.toList(),
                            isConnected = vpnState == VpnState.CONNECTED
                        )

                        Spacer(modifier = Modifier.height(12.dp))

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
                                accentColor = Color(0xFFD946EF),
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryCard(
                                label = "ACTIVE MAP",
                                speedValue = "${selectedServer.flagEmoji} ${if (vpnState == VpnState.CONNECTED) connectedCountryCode else selectedServer.countryCode}",
                                totalValue = "${selectedServer.pingMs} ms ping",
                                accentColor = Color(0xFF10B981),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { runLiveSpeedBenchmark() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF141E38),
                                    contentColor = Color(0xFF00F2FE)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, Color(0xFF00F2FE).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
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
                                    containerColor = Color(0xFF1D1336),
                                    contentColor = Color(0xFFD946EF)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, Color(0xFFD946EF).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            ) {
                                Text(
                                    text = "🔄 SWITCH NODE",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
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
                                            listOf(Color(0xFFD946EF), Color(0xFF00F2FE))
                                        )
                                        else Brush.horizontalGradient(
                                            listOf(Color(0xFF10182E).copy(alpha = 0.85f), Color(0xFF10182E).copy(alpha = 0.85f))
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
                                    color = if (active) Color(0xFF03040A) else Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Server Cards
                items(filteredServers, key = { it.id }) { server ->
                    ServerRowItem(
                        server = server,
                        isSelected = server.id == selectedServer.id,
                        onSelect = {
                            val wasConnected = vpnState == VpnState.CONNECTED
                            selectedServer = server
                            activeNodeOffset = 0
                            if (wasConnected) startVpnService(server, 0)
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
            containerColor = Color(0xFF0B1120),
            title = {
                Text("Dark VPN v6.0 Auto-Verify", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "• Live Internet Verification: Every tunnel is tested with real internet packets before showing Connected. If a public node drops packets, Dark VPN automatically switches to a verified working high-speed tunnel.",
                        color = Color(0xFFD1D5DB),
                        fontSize = 13.sp
                    )
                    Text(
                        text = "• Dedicated Country Exit IPs: Tap '+' to pick a free .conf file from your phone (e.g. from VPNBook or Proton VPN Free) for dedicated US, UK, DE, FR, or JP exit IPs.",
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
                        if (nameInput.isBlank()) nameInput = "Custom WireGuard Node"
                    }
                } catch (_: Exception) {
                }
            }
        }

        AlertDialog(
            onDismissRequest = { showImportConfigDialog = false },
            containerColor = Color(0xFF0B1120),
            title = {
                Text("Import WireGuard .conf", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { confFilePicker.launch("*/*") },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF141E38),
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
                        label = { Text("Country Code (US, GB, DE, JP)") },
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
                            val label = nameInput.trim().ifBlank { "$cc Dedicated Node" }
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
 * Interactive Stylized Cyber World Map showing origin & connected country pin,
 * animated laser trajectory arc, traveling glowing data packets, and radar sweep.
 */
@Composable
fun AnimatedWorldConnectionMapCard(
    vpnState: VpnState,
    originCc: String,
    targetCc: String,
    targetLabel: String,
    targetFlag: String,
    publicIpDisplay: String
) {
    val infiniteTransition = rememberInfiniteTransition(label = "worldMap")
    val packetProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (vpnState == VpnState.CONNECTED) 1600 else 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "packet"
    )
    val radarPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar"
    )
    val scanlineX by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanline"
    )

    val originCoords = countryMapCoords(originCc)
    val destCoords = countryMapCoords(targetCc)

    val animDestX by animateFloatAsState(
        targetValue = destCoords.first,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "destX"
    )
    val animDestY by animateFloatAsState(
        targetValue = destCoords.second,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "destY"
    )

    val arcColor by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> Color(0xFF00F2FE)
            VpnState.CONNECTING -> Color(0xFFF59E0B)
            VpnState.DISCONNECTED -> Color(0xFFD946EF)
        },
        label = "arcColor"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(175.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0D1426).copy(alpha = 0.94f), Color(0xFF060914).copy(alpha = 0.96f))
                )
            )
            .border(
                1.dp,
                Brush.horizontalGradient(
                    listOf(Color(0xFF00F2FE).copy(alpha = 0.40f), Color(0xFFD946EF).copy(alpha = 0.45f))
                ),
                RoundedCornerShape(22.dp)
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Cyber lat/lon grid lines
            val gridColor = Color(0xFF1E293B).copy(alpha = 0.45f)
            for (i in 1..5) {
                drawLine(gridColor, Offset(0f, h * i / 6f), Offset(w, h * i / 6f), strokeWidth = 1f)
            }
            for (j in 1..9) {
                drawLine(gridColor, Offset(w * j / 10f, 0f), Offset(w * j / 10f, h), strokeWidth = 1f)
            }

            // Stylized Continent Polygons (World Map Silhouettes)
            val continentFill = Color(0xFF1E2D4A).copy(alpha = 0.72f)
            val continentStroke = Color(0xFF38BDF8).copy(alpha = 0.22f)

            fun drawContinent(points: List<Pair<Float, Float>>) {
                val p = Path()
                points.forEachIndexed { idx, (px, py) ->
                    if (idx == 0) p.moveTo(px * w, py * h) else p.lineTo(px * w, py * h)
                }
                p.close()
                drawPath(p, color = continentFill)
                drawPath(p, color = continentStroke, style = Stroke(width = 1.dp.toPx()))
            }

            // North America
            drawContinent(listOf(
                0.08f to 0.22f, 0.22f to 0.16f, 0.34f to 0.24f, 0.31f to 0.38f,
                0.24f to 0.48f, 0.20f to 0.54f, 0.14f to 0.45f, 0.11f to 0.33f
            ))
            // South America
            drawContinent(listOf(
                0.24f to 0.56f, 0.32f to 0.58f, 0.36f to 0.68f, 0.30f to 0.87f,
                0.26f to 0.86f, 0.23f to 0.69f
            ))
            // Europe
            drawContinent(listOf(
                0.45f to 0.24f, 0.55f to 0.19f, 0.61f to 0.27f, 0.59f to 0.39f,
                0.51f to 0.41f, 0.45f to 0.38f, 0.44f to 0.31f
            ))
            // Africa
            drawContinent(listOf(
                0.45f to 0.43f, 0.56f to 0.44f, 0.62f to 0.55f, 0.57f to 0.79f,
                0.51f to 0.80f, 0.47f to 0.62f, 0.43f to 0.52f
            ))
            // Asia
            drawContinent(listOf(
                0.60f to 0.22f, 0.82f to 0.18f, 0.90f to 0.30f, 0.86f to 0.47f,
                0.78f to 0.60f, 0.71f to 0.58f, 0.65f to 0.49f, 0.59f to 0.39f
            ))
            // Australia / Oceania
            drawContinent(listOf(
                0.78f to 0.71f, 0.88f to 0.70f, 0.91f to 0.81f, 0.82f to 0.86f, 0.76f to 0.79f
            ))

            // Animated vertical cyber radar scanline
            val scanPos = scanlineX * w
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, arcColor.copy(alpha = 0.10f), Color.Transparent),
                    startX = (scanPos - 40f).coerceAtLeast(0f),
                    endX = (scanPos + 40f).coerceAtMost(w)
                ),
                topLeft = Offset((scanPos - 40f).coerceAtLeast(0f), 0f),
                size = Size(80f, h)
            )

            // Origin & Destination points
            val startPt = Offset(originCoords.first * w, originCoords.second * h)
            val endPt = Offset(animDestX * w, animDestY * h)

            // Quadratic Bézier control point curving gracefully above the midpoint
            val midX = (startPt.x + endPt.x) / 2f
            val dist = kotlin.math.hypot(endPt.x - startPt.x, endPt.y - startPt.y)
            val ctrlY = (minOf(startPt.y, endPt.y) - (dist * 0.28f).coerceIn(18f, 65f)).coerceAtLeast(14f)
            val ctrlPt = Offset(midX, ctrlY)

            // Draw glowing tunnel arc trajectory
            val arcPath = Path().apply {
                moveTo(startPt.x, startPt.y)
                quadraticBezierTo(ctrlPt.x, ctrlPt.y, endPt.x, endPt.y)
            }
            drawPath(
                path = arcPath,
                color = arcColor.copy(alpha = 0.25f),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = arcPath,
                brush = Brush.horizontalGradient(listOf(Color(0xFFD946EF), arcColor)),
                style = Stroke(
                    width = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = if (vpnState == VpnState.DISCONNECTED)
                        PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                    else null
                )
            )

            // Animated glowing data packets zipping along the quadratic curve
            if (vpnState != VpnState.DISCONNECTED) {
                for (k in 0..2) {
                    val t = (packetProgress + k * 0.33f) % 1f
                    val inv = 1f - t
                    val px = inv * inv * startPt.x + 2 * inv * t * ctrlPt.x + t * t * endPt.x
                    val py = inv * inv * startPt.y + 2 * inv * t * ctrlPt.y + t * t * endPt.y
                    drawCircle(color = arcColor.copy(alpha = 0.4f), radius = 6.dp.toPx(), center = Offset(px, py))
                    drawCircle(color = Color.White, radius = 2.6.dp.toPx(), center = Offset(px, py))
                }
            }

            // Origin beacon (Home)
            drawCircle(color = Color(0xFFD946EF).copy(alpha = 0.35f), radius = 7.dp.toPx(), center = startPt)
            drawCircle(color = Color(0xFFD946EF), radius = 3.5.dp.toPx(), center = startPt)

            // Destination beacon (Connected VPN Country) with expanding sonar ripples
            val r1 = (6.dp.toPx()) + radarPulse * (22.dp.toPx())
            drawCircle(
                color = arcColor.copy(alpha = (1f - radarPulse) * 0.65f),
                radius = r1,
                center = endPt,
                style = Stroke(width = 2.dp.toPx())
            )
            val p2 = (radarPulse + 0.5f) % 1f
            val r2 = (6.dp.toPx()) + p2 * (22.dp.toPx())
            drawCircle(
                color = Color(0xFFD946EF).copy(alpha = (1f - p2) * 0.5f),
                radius = r2,
                center = endPt,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(color = arcColor, radius = 5.5.dp.toPx(), center = endPt)
            drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = endPt)
        }

        // Top-Left Map Legend Badge
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF060A14).copy(alpha = 0.78f))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (vpnState == VpnState.CONNECTED) "🌍 LIVE TUNNEL: $originCc ➔ $targetCc" else "🗺️ ROUTE PREVIEW: $originCc ➔ $targetCc",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF00F2FE)
            )
        }

        // Bottom Floating Glassmorphic Location Tag
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xFF040711).copy(alpha = 0.92f))
                    )
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$targetFlag $targetLabel",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = publicIpDisplay.substringBefore(" •"),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = if (vpnState == VpnState.CONNECTED) Color(0xFF10B981) else Color(0xFF94A3B8)
            )
        }
    }
}

/**
 * Live Animated Cyber Background with drifting neon particles and aurora glow.
 */
@Composable
fun AnimatedCyberBackground(vpnState: VpnState) {
    val infiniteTransition = rememberInfiniteTransition(label = "bgParticles")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (vpnState == VpnState.CONNECTED) 6500 else 13000,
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
            animation = tween(5500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora"
    )

    val glowColor by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> Color(0xFF00F2FE)
            VpnState.CONNECTING -> Color(0xFFF59E0B)
            VpnState.DISCONNECTED -> Color(0xFFD946EF)
        },
        animationSpec = tween(700),
        label = "bgGlow"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF040610), Color(0xFF080D1E), Color(0xFF03040A))
            )
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowColor.copy(alpha = 0.15f), Color.Transparent),
                center = Offset(size.width * (0.80f - auroraShift * 0.14f), size.height * 0.12f),
                radius = size.width * 0.65f
            ),
            radius = size.width * 0.65f,
            center = Offset(size.width * (0.80f - auroraShift * 0.14f), size.height * 0.12f)
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFD946EF).copy(alpha = 0.12f), Color.Transparent),
                center = Offset(size.width * (0.18f + auroraShift * 0.12f), size.height * 0.72f),
                radius = size.width * 0.60f
            ),
            radius = size.width * 0.60f,
            center = Offset(size.width * (0.18f + auroraShift * 0.12f), size.height * 0.72f)
        )

        for (i in 0 until 20) {
            val xFrac = ((i * 37 + 13) % 100) / 100f
            val baseY = ((i * 53 + 7) % 100) / 100f
            val yFrac = (baseY - drift + 1f) % 1f
            val radius = (1.5f + (i % 3) * 1.1f).dp.toPx()
            val alpha = (0.18f + (i % 4) * 0.08f) * (1f - abs(yFrac - 0.5f) * 1.6f).coerceIn(0.1f, 1f)
            drawCircle(
                color = if (i % 2 == 0) glowColor.copy(alpha = alpha) else Color(0xFFD946EF).copy(alpha = alpha),
                radius = radius,
                center = Offset(size.width * xFrac, size.height * yFrac)
            )
        }
    }
}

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
        modifier = Modifier.size(162.dp)
    ) {
        Canvas(modifier = Modifier.size(152.dp)) {
            val strokeWidth = 11.dp.toPx()
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            val center = Offset(size.width / 2f, size.height / 2f)

            drawArc(
                color = Color(0xFF00F2FE).copy(alpha = if (isConnected) 0.18f else 0.05f),
                startAngle = 150f,
                sweepAngle = (240f * animatedFraction).coerceAtLeast(6f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth + 10.dp.toPx(), cap = StrokeCap.Round)
            )

            drawArc(
                color = Color(0xFF1A2540),
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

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

            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFFD946EF),
                        Color(0xFF00F2FE),
                        Color(0xFF10B981),
                        Color(0xFFD946EF)
                    )
                ),
                startAngle = 150f,
                sweepAngle = (240f * animatedFraction).coerceAtLeast(4f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            val needleAngleDeg = 150f + 240f * animatedFraction
            val needleRad = Math.toRadians(needleAngleDeg.toDouble())
            val needleLength = outerRadius - 5.dp.toPx()
            val needleTip = Offset(
                x = center.x + (needleLength * cos(needleRad)).toFloat(),
                y = center.y + (needleLength * sin(needleRad)).toFloat()
            )
            drawLine(
                color = Color(0xFFD946EF).copy(alpha = 0.45f),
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
            drawCircle(color = Color(0xFFD946EF), radius = 6.5.dp.toPx(), center = center)
            drawCircle(color = Color.White, radius = 2.8.dp.toPx(), center = center)
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 56.dp)
        ) {
            Text(
                text = String.format("%.2f", mbps),
                fontSize = 19.sp,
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
 * Catchy Plasma Orbit Connect Orb with 3 orbiting neon electrons, dual radar rings,
 * and expanding sonar shockwaves.
 */
@Composable
fun PlasmaOrbitConnectOrb(
    vpnState: VpnState,
    countryFlag: String,
    durationText: String,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "plasmaOrb")
    val cwRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (vpnState == VpnState.CONNECTING) 1200 else 3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cw"
    )
    val ccwRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(4600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ccw"
    )
    val rippleProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple"
    )
    val breathe by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val primaryGlow by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> Color(0xFF00F2FE)
            VpnState.CONNECTING -> Color(0xFFF59E0B)
            VpnState.DISCONNECTED -> Color(0xFFD946EF)
        },
        animationSpec = tween(500),
        label = "orbGlow"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(156.dp)
    ) {
        // Expanding sonar shockwave rings + 3 orbiting plasma electrons
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)

            if (vpnState != VpnState.DISCONNECTED) {
                val r1 = 52.dp.toPx() + rippleProgress * 25.dp.toPx()
                drawCircle(
                    color = primaryGlow.copy(alpha = (1f - rippleProgress) * 0.5f),
                    radius = r1,
                    style = Stroke(width = 2.dp.toPx())
                )
                val p2 = (rippleProgress + 0.5f) % 1f
                val r2 = 52.dp.toPx() + p2 * 25.dp.toPx()
                drawCircle(
                    color = Color(0xFFD946EF).copy(alpha = (1f - p2) * 0.4f),
                    radius = r2,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // 3 Orbiting glowing plasma dots
            val orbitRadius = 67.dp.toPx()
            for (e in 0 until 3) {
                val deg = cwRotation + e * 120f
                val rad = Math.toRadians(deg.toDouble())
                val ox = center.x + (orbitRadius * cos(rad)).toFloat()
                val oy = center.y + (orbitRadius * sin(rad)).toFloat()
                val dotColor = if (e % 2 == 0) primaryGlow else Color(0xFFD946EF)
                drawCircle(color = dotColor.copy(alpha = 0.35f), radius = 6.dp.toPx(), center = Offset(ox, oy))
                drawCircle(color = Color.White, radius = 2.4.dp.toPx(), center = Offset(ox, oy))
            }
        }

        // Counter-rotating dashed cyber ring
        Canvas(
            modifier = Modifier
                .size(134.dp)
                .rotate(ccwRotation)
        ) {
            drawCircle(
                color = primaryGlow.copy(alpha = 0.45f),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f)
                )
            )
        }

        // Clockwise neon gradient ring
        Box(
            modifier = Modifier
                .size(122.dp)
                .rotate(cwRotation)
                .clip(CircleShape)
                .border(
                    width = 3.dp,
                    brush = Brush.sweepGradient(
                        colors = listOf(primaryGlow, Color(0xFFD946EF), primaryGlow.copy(alpha = 0.2f), primaryGlow)
                    ),
                    shape = CircleShape
                )
        )

        // Core breathing button
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(108.dp)
                .scale(if (vpnState == VpnState.CONNECTED) breathe else 1f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF1F2747), Color(0xFF070A15))
                    )
                )
                .clickable { onClick() }
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = countryFlag, fontSize = 25.sp)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when (vpnState) {
                        VpnState.CONNECTED -> "SECURED"
                        VpnState.CONNECTING -> "VERIFYING"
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
            .background(Color(0xFF060914).copy(alpha = 0.88f))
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
                text = if (isConnected) "● LIVE VERIFIED" else "○ STANDBY",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (isConnected) Color(0xFF10B981) else Color(0xFF475569)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
        ) {
            val maxVal = (rxPoints.maxOrNull() ?: 1f).coerceAtLeast(txPoints.maxOrNull() ?: 1f).coerceAtLeast(0.5f)
            val count = rxPoints.size.coerceAtLeast(2)
            val stepX = size.width / (count - 1).toFloat()

            drawLine(
                color = Color(0xFF1E293B),
                start = Offset(0f, size.height * 0.5f),
                end = Offset(size.width, size.height * 0.5f),
                strokeWidth = 1f
            )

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

            val txPath = Path()
            txPoints.forEachIndexed { idx, value ->
                val x = idx * stepX
                val y = size.height - ((value / maxVal).coerceIn(0f, 1f) * (size.height - 4.dp.toPx())) - 2.dp.toPx()
                if (idx == 0) txPath.moveTo(x, y) else txPath.lineTo(x, y)
            }
            drawPath(
                path = txPath,
                color = Color(0xFFD946EF),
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
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot"
    )

    val dotColor by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> Color(0xFF10B981)
            VpnState.CONNECTING -> Color(0xFFF59E0B)
            VpnState.DISCONNECTED -> Color(0xFFEF4444)
        },
        label = "pillDot"
    )

    val label = when (vpnState) {
        VpnState.CONNECTED -> "VERIFIED EXIT: $publicIpText"
        VpnState.CONNECTING -> "TESTING LIVE TUNNEL ROUTE..."
        VpnState.DISCONNECTED -> "CURRENT IP: $publicIpText"
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF0D1426).copy(alpha = 0.92f))
            .border(1.dp, dotColor.copy(alpha = 0.5f), RoundedCornerShape(50))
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
            .background(Color(0xFF060914).copy(alpha = 0.90f))
            .border(1.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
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
        Brush.horizontalGradient(listOf(Color(0xFFD946EF), Color(0xFF00F2FE)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF1E293B), Color(0xFF1E293B)))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isSelected) Color(0xFF151C36).copy(alpha = 0.94f)
                else Color(0xFF0B1120).copy(alpha = 0.86f)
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
                            color = Color(0xFFD946EF)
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
                server.pingMs <= 25 -> Color(0xFF10B981)
                server.pingMs <= 40 -> Color(0xFF00F2FE)
                else -> Color(0xFFF59E0B)
            }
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
