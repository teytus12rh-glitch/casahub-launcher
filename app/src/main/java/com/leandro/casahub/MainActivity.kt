package com.leandro.casahub

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class KitchenTimer(
    val id: Long,
    val label: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val isRunning: Boolean = true
)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val gateStateFlow = mutableStateOf("FECHADO")
    private val gateTimeFlow = mutableStateOf("--:--")
    private val gateRawFlow = mutableStateOf("Aguardando leitura do eWeLink")

    private val gateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == GateNotificationListenerService.ACTION_GATE_UPDATE) {
                gateStateFlow.value = intent.getStringExtra(GateNotificationListenerService.EXTRA_STATE) ?: "FECHADO"
                gateTimeFlow.value = intent.getStringExtra(GateNotificationListenerService.EXTRA_TIME) ?: "--:--"
                gateRawFlow.value = intent.getStringExtra(GateNotificationListenerService.EXTRA_TEXT) ?: ""
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()
        tts = TextToSpeech(this, this)

        val filter = IntentFilter(GateNotificationListenerService.ACTION_GATE_UPDATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(gateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(gateReceiver, filter)
        }

        setContent {
            CasaHubScreen(
                gateState = gateStateFlow.value,
                gateTime = gateTimeFlow.value,
                gateRaw = gateRawFlow.value,
                onSpeak = { msg -> speakText(msg) },
                onPlayAlarm = { playAlarmBeep() },
                onLaunchApp = { pkgs, fallbackAction, label, kw -> launchTargetApp(pkgs, fallbackAction, label, kw) },
                onTestGate = { state ->
                    gateStateFlow.value = state
                    gateTimeFlow.value = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR")).format(Date())
                    gateRawFlow.value = "Teste manual do painel"
                    speakText(if (state == "ABERTO") "Atenção, o portão foi aberto." else "O portão foi fechado.")
                }
            )
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("pt", "BR")
            ttsReady = true
        }
    }

    private fun speakText(text: String) {
        if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "panel_${System.currentTimeMillis()}")
        }
    }

    private fun playAlarmBeep() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(applicationContext, uri)
            ringtone?.play()
        } catch (_: Exception) {
        }
    }

    private fun launchTargetApp(packages: List<String>, fallbackAction: String?, label: String, searchKeyword: String? = null) {
        for (pkg in packages) {
            if (pkg.isBlank()) continue
            val launch = packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                startActivity(launch)
                return
            }
        }
        if (!searchKeyword.isNullOrBlank()) {
            try {
                val installed = packageManager.getInstalledApplications(0)
                for (appInfo in installed) {
                    val appLabel = packageManager.getApplicationLabel(appInfo).toString()
                    if (appLabel.contains(searchKeyword, ignoreCase = true) ||
                        appInfo.packageName.contains(searchKeyword, ignoreCase = true)
                    ) {
                        val launch = packageManager.getLaunchIntentForPackage(appInfo.packageName)
                        if (launch != null) {
                            startActivity(launch)
                            return
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        if (fallbackAction != null) {
            try {
                startActivity(Intent(fallbackAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
        Toast.makeText(this, "$label não encontrado neste tablet.", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        unregisterReceiver(gateReceiver)
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
fun CasaHubScreen(
    gateState: String,
    gateTime: String,
    gateRaw: String,
    onSpeak: (String) -> Unit,
    onPlayAlarm: () -> Unit,
    onLaunchApp: (List<String>, String?, String, String?) -> Unit,
    onTestGate: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(GateNotificationListenerService.PREFS_NAME, Context.MODE_PRIVATE) }

    var cityName by remember { mutableStateOf(prefs.getString("city_name", "Ourinhos, SP") ?: "Ourinhos, SP") }
    var lat by remember { mutableDoubleStateOf(prefs.getFloat("lat", -22.9789f).toDouble()) }
    var lon by remember { mutableDoubleStateOf(prefs.getFloat("lon", -49.8706f).toDouble()) }
    var cameraPkg by remember { mutableStateOf(prefs.getString("camera_pkg", "com.xm.csee") ?: "com.xm.csee") }
    var voiceEnabled by remember { mutableStateOf(prefs.getBoolean(GateNotificationListenerService.KEY_VOICE_ENABLED, true)) }
    var ewelinkOnly by remember { mutableStateOf(prefs.getBoolean(GateNotificationListenerService.KEY_EWELINK_ONLY, true)) }

    var showSettings by remember { mutableStateOf(false) }
    var nowTime by remember { mutableStateOf(Date()) }
    var weather by remember { mutableStateOf<WeatherInfo?>(null) }
    var timers by remember { mutableStateOf(listOf<KitchenTimer>()) }

    val hasNotificationPermission = remember(showSettings) {
        isNotificationServiceEnabled(context)
    }

    LaunchedEffect(Unit) {
        while (true) {
            nowTime = Date()
            timers = timers.map { t ->
                if (t.isRunning && t.remainingSeconds > 0) {
                    val next = t.remainingSeconds - 1
                    if (next == 0) {
                        onPlayAlarm()
                        onSpeak("Atenção! O timer ${t.label} terminou.")
                    }
                    t.copy(remainingSeconds = next, isRunning = next > 0)
                } else {
                    t
                }
            }
            delay(1000L)
        }
    }

    LaunchedEffect(lat, lon) {
        while (true) {
            weather = WeatherRepository.fetchWeather(lat, lon)
            delay(15 * 60 * 1000L)
        }
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale("pt", "BR")) }
    val secFormat = remember { SimpleDateFormat("ss", Locale("pt", "BR")) }
    val dateFormat = remember { SimpleDateFormat("EEEE, dd 'de' MMMM", Locale("pt", "BR")) }

    val bgBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF0A0E17), Color(0xFF111827), Color(0xFF0F172A))
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .padding(20.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF38BDF8))
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "CENTRAL DA SALA • Diga "Ok Google" a qualquer momento",
                        color = Color(0xFF94A3B8),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!hasNotificationPermission) {
                        OutlinedButton(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFBBF24))
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ativar Leitura do eWeLink")
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Configurações", tint = Color(0xFFCBD5E1))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Main 2-column grid
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // LEFT COLUMN: Clock, Weather, Gate Sensor
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Clock + Weather Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.85f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = timeFormat.format(nowTime),
                                        color = Color.White,
                                        fontSize = 62.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = ":${secFormat.format(nowTime)}",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(bottom = 10.dp, start = 4.dp)
                                    )
                                }
                                Text(
                                    text = dateFormat.format(nowTime).replaceFirstChar { it.uppercase() },
                                    color = Color(0xFF94A3B8),
                                    fontSize = 16.sp
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = weather?.let { "${it.temperatureC.toInt()}°C" } ?: "--°C",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 42.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = weather?.description ?: "Carregando clima...",
                                    color = Color.White,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = weather?.let {
                                        "$cityName • Máx ${it.maxTempC.toInt()}° / Mín ${it.minTempC.toInt()}° • Chuva ${it.rainChance}%"
                                    } ?: cityName,
                                    color = Color(0xFF94A3B8),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    // Gate Sensor Card
                    val isOpen = gateState == "ABERTO"
                    val gateCardColor by animateColorAsState(
                        targetValue = if (isOpen) Color(0xFF7F1D1D) else Color(0xFF14532D).copy(alpha = 0.55f),
                        label = "gateColor"
                    )
                    val gateBorderColor = if (isOpen) Color(0xFFEF4444) else Color(0xFF22C55E)

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .border(2.dp, gateBorderColor, RoundedCornerShape(22.dp)),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = gateCardColor)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (isOpen) Icons.Default.MeetingRoom else Icons.Default.DoorFront,
                                        contentDescription = null,
                                        tint = gateBorderColor,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "SENSOR DO PORTÃO (eWeLink)",
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (isOpen) "PORTÃO ABERTO" else "PORTÃO FECHADO",
                                            color = Color.White,
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Text(
                                    text = gateTime,
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Text(
                                text = gateRaw,
                                color = Color(0xFFCBD5E1),
                                fontSize = 13.sp,
                                maxLines = 1
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        onLaunchApp(
                                            listOf(cameraPkg, "com.xm.csee", "com.xm.csee.pro"),
                                            null,
                                            "iCSee",
                                            "icsee"
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                                ) {
                                    Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Abrir iCSee")
                                }
                                OutlinedButton(
                                    onClick = { onTestGate("ABERTO") },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                ) {
                                    Text("Testar Aberto")
                                }
                                OutlinedButton(
                                    onClick = { onTestGate("FECHADO") },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                ) {
                                    Text("Testar Fechado")
                                }
                            }
                        }
                    }
                }

                // RIGHT COLUMN: Gemini Live Button + Kitchen Timers + Quick Shortcuts
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Gemini Live Hero Button
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onLaunchApp(
                                    listOf("com.google.android.apps.bard", "com.google.android.googlequicksearchbox"),
                                    Intent.ACTION_VOICE_COMMAND,
                                    "Gemini",
                                    null
                                )
                            },
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1D4ED8).copy(alpha = 0.85f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Conversar com o Gemini Live",
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Toque aqui ou diga "Ok Google" com sua assinatura",
                                        color = Color(0xFFDBEAFE),
                                        fontSize = 13.sp
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // Kitchen Timers Card
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.85f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "TIMERS DE COZINHA",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(5, 10, 15, 30).forEach { mins ->
                                        AssistChip(
                                            onClick = {
                                                val id = System.currentTimeMillis()
                                                timers = timers + KitchenTimer(
                                                    id = id,
                                                    label = "${mins} min",
                                                    totalSeconds = mins * 60,
                                                    remainingSeconds = mins * 60
                                                )
                                            },
                                            label = { Text("+${mins}m", color = Color.White) }
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            if (timers.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Toque em +5m, +10m, +15m ou +30m para iniciar um timer",
                                        color = Color(0xFF64748B),
                                        fontSize = 14.sp
                                    )
                                }
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(timers, key = { it.id }) { timer ->
                                        val mins = timer.remainingSeconds / 60
                                        val secs = timer.remainingSeconds % 60
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color(0xFF0F172A))
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(timer.label, color = Color(0xFF94A3B8), fontSize = 12.sp)
                                                Text(
                                                    text = String.format("%02d:%02d", mins, secs),
                                                    color = if (timer.remainingSeconds == 0) Color(0xFFEF4444) else Color.White,
                                                    fontSize = 24.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Row {
                                                IconButton(onClick = {
                                                    timers = timers.map {
                                                        if (it.id == timer.id) it.copy(isRunning = !it.isRunning) else it
                                                    }
                                                }) {
                                                    Icon(
                                                        imageVector = if (timer.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                        contentDescription = null,
                                                        tint = Color(0xFF38BDF8)
                                                    )
                                                }
                                                IconButton(onClick = {
                                                    timers = timers.filterNot { it.id == timer.id }
                                                }) {
                                                    Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFFEF4444))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4 Quick Shortcuts Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ShortcutTile("Google Home", Icons.Default.Home, Color(0xFF0EA5E9), Modifier.weight(1f)) {
                            onLaunchApp(listOf("com.google.android.apps.chromecast.app"), null, "Google Home", null)
                        }
                        ShortcutTile("Câmeras iCSee", Icons.Default.Videocam, Color(0xFF10B981), Modifier.weight(1f)) {
                            onLaunchApp(listOf(cameraPkg, "com.xm.csee", "com.xm.csee.pro"), null, "iCSee", "icsee")
                        }
                        ShortcutTile("Música", Icons.Default.MusicNote, Color(0xFFF43F5E), Modifier.weight(1f)) {
                            onLaunchApp(
                                listOf("com.google.android.apps.youtube.music", "com.spotify.music"),
                                null,
                                "YouTube Music / Spotify",
                                null
                            )
                        }
                        ShortcutTile("eWeLink", Icons.Default.Sensors, Color(0xFFF59E0B), Modifier.weight(1f)) {
                            onLaunchApp(listOf("com.coolkit"), null, "eWeLink", "ewelink")
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "Desenvolvido por Leandro Corrêa • Instagram: @teytus12",
                color = Color(0xFF475569),
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }

    if (showSettings) {
        var editCity by remember { mutableStateOf(cityName) }
        var editLat by remember { mutableStateOf(lat.toString()) }
        var editLon by remember { mutableStateOf(lon.toString()) }
        var editCamPkg by remember { mutableStateOf(cameraPkg) }

        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Configurações do Painel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = editCity, onValueChange = { editCity = it }, label = { Text("Cidade") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editLat,
                            onValueChange = { editLat = it },
                            label = { Text("Latitude") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editLon,
                            onValueChange = { editLon = it },
                            label = { Text("Longitude") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = editCamPkg,
                        onValueChange = { editCamPkg = it },
                        label = { Text("Pacote do app de Câmeras (ex: com.xm.csee)") }
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = voiceEnabled, onCheckedChange = { voiceEnabled = it })
                        Text("Falar aviso do portão em voz alta (TTS)")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = ewelinkOnly, onCheckedChange = { ewelinkOnly = it })
                        Text("Ler apenas notificações do eWeLink")
                    }
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                    }) {
                        Text("Definir como Launcher Padrão do Tablet")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    cityName = editCity
                    lat = editLat.toDoubleOrNull() ?: lat
                    lon = editLon.toDoubleOrNull() ?: lon
                    cameraPkg = editCamPkg.trim()
                    prefs.edit()
                        .putString("city_name", cityName)
                        .putFloat("lat", lat.toFloat())
                        .putFloat("lon", lon.toFloat())
                        .putString("camera_pkg", cameraPkg)
                        .putBoolean(GateNotificationListenerService.KEY_VOICE_ENABLED, voiceEnabled)
                        .putBoolean(GateNotificationListenerService.KEY_EWELINK_ONLY, ewelinkOnly)
                        .apply()
                    showSettings = false
                }) {
                    Text("Salvar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
fun ShortcutTile(
    title: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.9f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(4.dp))
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

fun isNotificationServiceEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    val cn = ComponentName(context, GateNotificationListenerService::class.java).flattenToString()
    return flat.contains(cn)
}
