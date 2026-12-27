package com.supanusan.smartrfremote

import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private data class Esp32Status(
    val connection: String,
    val detail: String,
    val reachable: Boolean,
    val wifiApActive: Boolean,
    val ledOn: Boolean,
    val learningActive: Boolean,
    val rfHardwareReady: Boolean,
    val savedSignalCount: Int
)

private data class SignalRecord(
    val id: String,
    val captureId: String,
    val name: String,
    val deviceName: String,
    val room: String,
    val source: String,
    val protocol: String,
    val frequencyHz: Long?,
    val bitLength: Int,
    val value: String,
    val pulseLengthUs: Int,
    val rawTimingsUs: List<Long>,
    val capturedAtMs: Long
)

private var appIsTamil by androidx.compose.runtime.mutableStateOf(false)

private val tamilLabels = mapOf(
    "Smart RF Remote" to "ஸ்மார்ட் RF ரிமோட்",
    "Signals" to "சிக்னல்கள்",
    "Hardware pin reference" to "வன்பொருள் பின் விவரம்",
    "RF signal manager" to "RF சிக்னல் மேலாளர்",
    "ESP32 CONNECTION" to "ESP32 இணைப்பு",
    "Not checked" to "சரிபார்க்கப்படவில்லை",
    "Refresh status" to "நிலையைப் புதுப்பிக்க",
    "Checking..." to "சரிபார்க்கிறது...",
    "Turning off..." to "நிறுத்தப்படுகிறது...",
    "Turn Wi-Fi OFF" to "Wi-Fi-ஐ அணைக்க",
    "1. LEARN A SIGNAL" to "1. சிக்னலைக் கற்றுக்கொள்ளுங்கள்",
    "Start learning" to "கற்றலைத் தொடங்கு",
    "Stop learning" to "கற்றலை நிறுத்து",
    "Please wait..." to "தயவுசெய்து காத்திருக்கவும்...",
    "2. RETRIEVE SIGNAL" to "2. சிக்னலைப் பெறுங்கள்",
    "Retrieving..." to "பெறப்படுகிறது...",
    "Retrieve Signal" to "சிக்னலைப் பெறு",
    "2. SIGNAL RECEIVED" to "2. சிக்னல் பெறப்பட்டது",
    "3. ESP32 SIGNAL LIBRARY" to "3. ESP32 சிக்னல் சேமிப்பு",
    "Loading..." to "ஏற்றப்படுகிறது...",
    "Refresh" to "புதுப்பிக்க",
    "Delete saved signal?" to "சேமித்த சிக்னலை நீக்கவா?",
    "Delete" to "நீக்கு",
    "Cancel" to "ரத்து செய்",
    "Add signal manually" to "சிக்னலை கைமுறையாகச் சேர்க்க",
    "Save retrieved signal" to "பெற்ற சிக்னலைச் சேமிக்க",
    "ENTER SIGNAL DATA" to "சிக்னல் தரவை உள்ளிடுங்கள்",
    "SIGNAL RECEIVED FROM ESP32" to "ESP32-இலிருந்து பெறப்பட்ட சிக்னல்",
    "Remote name" to "ரிமோட்டின் பெயர்",
    "Decoded signal value" to "டிகோட் செய்யப்பட்ட சிக்னல் மதிப்பு",
    "Decoded value" to "டிகோட் செய்யப்பட்ட மதிப்பு",
    "Protocol" to "புரோட்டோகால்",
    "Signal name" to "சிக்னலின் பெயர்",
    "Room / location" to "அறை / இடம்",
    "Save signal to ESP32" to "சிக்னலை ESP32-இல் சேமிக்க",
    "Saving to ESP32..." to "ESP32-இல் சேமிக்கப்படுகிறது...",
    "ESP32 is connected and ready to save." to "ESP32 இணைக்கப்பட்டுள்ளது; சேமிக்கத் தயார்.",
    "Phone is not connected to the ESP32. Connect to SmartRF-Setup before saving." to "தொலைபேசி ESP32-உடன் இணைக்கப்படவில்லை. சேமிப்பதற்கு முன் SmartRF-Setup Wi-Fi-இல் இணையுங்கள்.",
    "Connect to ESP32" to "ESP32-உடன் இணையுங்கள்",
    "Connect your phone to the ESP32 Wi-Fi network named SmartRF-Setup. Return to this page; the app checks the connection every 5 seconds." to "SmartRF-Setup என்ற ESP32 Wi-Fi வலையமைப்பில் தொலைபேசியை இணைக்கவும். பின்னர் இந்தப் பக்கத்திற்குத் திரும்புங்கள்; செயலி ஒவ்வொரு 5 விநாடிக்கும் இணைப்பைச் சரிபார்க்கும்.",
    "OK" to "சரி",
    "Classic ESP32-WROOM DevKit reference" to "Classic ESP32-WROOM DevKit விவரம்",
    "Source: " to "மூலம்: ",
    "Protocol: " to "புரோட்டோகால்: ",
    "Bit length: " to "பிட் நீளம்: ",
    "Frequency: " to "அதிர்வெண்: ",
    "Raw timings (µs): " to "Raw நேர அளவுகள் (µs): ",
    "DECODED VALUE" to "டிகோட் செய்யப்பட்ட மதிப்பு",
    "e.g. Living room remote" to "உதா: ஹால் ரிமோட்",
    "e.g. 0xA1B2C3" to "உதா: 0xA1B2C3",
    "e.g. EV1527" to "உதா: EV1527",
    "Power, Speed 1, Light..." to "Power, Speed 1, Light...",
    "Bedroom" to "படுக்கையறை",
    "Delete " to "நீக்கவும்: ",
    "Wi-Fi AP: " to "Wi-Fi AP: ",
    "ON" to "இயக்கத்தில்",
    "OFF" to "நிறுத்தப்பட்டுள்ளது"
)

@Composable
private fun tr(english: String): String = if (appIsTamil) tamilLabels[english] ?: english else english

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appIsTamil = getSharedPreferences("smart_rf_settings", Context.MODE_PRIVATE).getBoolean("tamil_language", false)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SmartRemoteDashboard()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartRemoteDashboard() {
    var deviceStatus by remember { mutableStateOf("Not checked") }
    var deviceDetail by remember { mutableStateOf("Connect your phone to SmartRF-Setup, then refresh the connection.") }
    var checking by remember { mutableStateOf(false) }
    var wifiApActive by remember { mutableStateOf(false) }
    var esp32Connected by remember { mutableStateOf(false) }
    var showConnectDialog by remember { mutableStateOf(false) }
    var ledOn by remember { mutableStateOf(false) }
    var wifiBusy by remember { mutableStateOf(false) }

    var learningActive by remember { mutableStateOf(false) }
    var rfHardwareReady by remember { mutableStateOf(false) }
    var learningBusy by remember { mutableStateOf(false) }
    var learningMessage by remember { mutableStateOf("Start learning to receive a signal from the ESP32.") }

    var latestSignal by remember { mutableStateOf<SignalRecord?>(null) }
    var retrievingSignal by remember { mutableStateOf(false) }
    var showAddSignalPage by remember { mutableStateOf(false) }
    var manualEntryMode by remember { mutableStateOf(false) }
    var manualRemoteName by remember { mutableStateOf("") }
    var manualDecodedValue by remember { mutableStateOf("") }
    var manualProtocol by remember { mutableStateOf("Unknown") }
    var signalName by remember { mutableStateOf("") }
    var roomName by remember { mutableStateOf("") }
    var savingSignal by remember { mutableStateOf(false) }
    var signalMessage by remember { mutableStateOf("No new signal received yet.") }

    var savedSignals by remember { mutableStateOf<List<SignalRecord>>(emptyList()) }
    var libraryMessage by remember { mutableStateOf("Connect to the ESP32 to load its saved signal library.") }
    var libraryBusy by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<SignalRecord?>(null) }
    var showingGpio by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    LaunchedEffect(wifiApActive) {
        if (wifiApActive) {
            val libraryResult = fetchSavedSignals()
            if (libraryResult.first != null) {
                savedSignals = libraryResult.first!!
                libraryMessage = libraryResult.second
            }
        }
    }

    // Check the actual phone-to-ESP32 HTTP connection, not just the phone's Wi-Fi toggle.
    LaunchedEffect(Unit) {
        while (true) {
            val result = checkEsp32Status()
            esp32Connected = result.reachable
            deviceStatus = result.connection
            deviceDetail = result.detail
            wifiApActive = result.wifiApActive
            ledOn = result.ledOn
            learningActive = result.learningActive
            rfHardwareReady = result.rfHardwareReady
            delay(5_000)
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                    onClick = {
                        latestSignal = null
                        manualEntryMode = true
                        manualRemoteName = ""
                        manualDecodedValue = ""
                        manualProtocol = "Unknown"
                        signalName = ""
                        roomName = ""
                        showAddSignalPage = true
                    }
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add signal manually")
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(tr("Smart RF Remote"))
                        Text(
                            if (showingGpio) "Hardware pin reference" else "RF signal manager",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    var languageMenuExpanded by remember { mutableStateOf(false) }
                    TextButton(onClick = { languageMenuExpanded = true }) {
                        Text(if (appIsTamil) "தமிழ்" else "English")
                    }
                    DropdownMenu(expanded = languageMenuExpanded, onDismissRequest = { languageMenuExpanded = false }) {
                        DropdownMenuItem(text = { Text("English") }, onClick = {
                            appIsTamil = false
                            context.getSharedPreferences("smart_rf_settings", Context.MODE_PRIVATE).edit().putBoolean("tamil_language", false).apply()
                            languageMenuExpanded = false
                        })
                        DropdownMenuItem(text = { Text("தமிழ்") }, onClick = {
                            appIsTamil = true
                            context.getSharedPreferences("smart_rf_settings", Context.MODE_PRIVATE).edit().putBoolean("tamil_language", true).apply()
                            languageMenuExpanded = false
                        })
                    }
                    TextButton(onClick = { showingGpio = !showingGpio }) {
                        Text(tr(if (showingGpio) "Signals" else "GPIO"))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        if (showingGpio) {
            GpioReferenceScreen(Modifier.fillMaxSize().padding(padding))
        } else if (showAddSignalPage) {
            AddSignalPage(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp),
                manualEntry = manualEntryMode,
                capturedSignal = latestSignal,
                remoteName = manualRemoteName,
                onRemoteNameChange = { manualRemoteName = it },
                decodedValue = manualDecodedValue,
                onDecodedValueChange = { manualDecodedValue = it },
                protocol = manualProtocol,
                onProtocolChange = { manualProtocol = it },
                signalName = signalName,
                onSignalNameChange = { signalName = it },
                roomName = roomName,
                onRoomNameChange = { roomName = it },
                saving = savingSignal,
                esp32Connected = esp32Connected,
                onCopyDecodedValue = {
                    val value = if (manualEntryMode) manualDecodedValue else latestSignal?.value.orEmpty()
                    clipboardManager.setText(AnnotatedString(value))
                    signalMessage = "Decoded signal value copied to clipboard."
                },
                onBack = { showAddSignalPage = false },
                onSave = {
                    if (!esp32Connected) {
                        showConnectDialog = true
                    } else {
                        val captured = if (manualEntryMode) {
                            SignalRecord(
                                id = "manual-" + System.currentTimeMillis(),
                                captureId = "manual-" + System.currentTimeMillis(),
                                name = signalName.trim(),
                                deviceName = manualRemoteName.ifBlank { "Remote" },
                                room = roomName.trim(),
                                source = "manual",
                                protocol = manualProtocol.ifBlank { "Unknown" },
                                frequencyHz = null,
                                bitLength = 0,
                                value = manualDecodedValue.trim(),
                                pulseLengthUs = 0,
                                rawTimingsUs = emptyList(),
                                capturedAtMs = System.currentTimeMillis()
                            )
                        } else latestSignal
                        if (captured != null) {
                            scope.launch {
                                savingSignal = true
                                val result = saveSignalToEsp32(captured, signalName.trim(), roomName.trim())
                                signalMessage = result.second
                                if (result.first) {
                                    latestSignal = null
                                    showAddSignalPage = false
                                    manualEntryMode = false
                                    val refreshed = fetchSavedSignals()
                                    if (refreshed.first != null) {
                                        savedSignals = refreshed.first!!
                                        libraryMessage = refreshed.second
                                    }
                                } else {
                                    // Recheck after a failed save to catch a connection lost between polling cycles.
                                    val status = checkEsp32Status()
                                    esp32Connected = status.reachable
                                    deviceStatus = status.connection
                                    deviceDetail = status.detail
                                    wifiApActive = status.wifiApActive
                                    ledOn = status.ledOn
                                    learningActive = status.learningActive
                                    rfHardwareReady = status.rfHardwareReady
                                    if (!status.reachable) showConnectDialog = true
                                }
                                savingSignal = false
                            }
                        }
                    }
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(tr("ESP32 CONNECTION"), style = MaterialTheme.typography.labelMedium)
                            Text(deviceStatus, style = MaterialTheme.typography.titleLarge)
                            Text(deviceDetail, style = MaterialTheme.typography.bodySmall)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(tr("Wi-Fi AP: ") + tr(if (wifiApActive) "ON" else "OFF"))
                                Text(
                                    "Built-in LED: " + if (ledOn) "ON" else "OFF",
                                    color = if (ledOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !checking,
                                    onClick = {
                                        scope.launch {
                                            checking = true
                                            val result = checkEsp32Status()
                                            esp32Connected = result.reachable
                                            deviceStatus = result.connection
                                            deviceDetail = result.detail
                                            wifiApActive = result.wifiApActive
                                            ledOn = result.ledOn
                                            learningActive = result.learningActive
                                            rfHardwareReady = result.rfHardwareReady
                                            checking = false
                                        }
                                    }
                                ) {
                                    Text(if (checking) "Checking..." else "Refresh status")
                                }
                                FilledTonalButton(
                                    enabled = wifiApActive && !wifiBusy,
                                    onClick = {
                                        scope.launch {
                                            wifiBusy = true
                                            val result = stopEsp32Wifi()
                                            if (result.first) {
                                                wifiApActive = false
                                                esp32Connected = false
                                                ledOn = false
                                                learningActive = false
                                                deviceStatus = "ESP32 Wi-Fi is OFF"
                                                deviceDetail = result.second
                                            } else {
                                                deviceDetail = result.second
                                            }
                                            wifiBusy = false
                                        }
                                    }
                                ) {
                                    Text(if (wifiBusy) "Turning off..." else "Turn Wi-Fi OFF")
                                }
                            }
                            Text(
                                if (rfHardwareReady) "RF receiver hardware is reported ready."
                                else "RF receiver hardware is not integrated yet. For a live software test, send a SIGNAL line from your PC Serial Monitor to the ESP32.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (rfHardwareReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                            Text(
                                "Turn Wi-Fi ON using the ESP32 button: hold it for 3 seconds. The built-in LED should turn ON with the access point.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    Card {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(tr("1. LEARN A SIGNAL"), style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (learningActive) "ESP32 is in learning mode." else "Put the ESP32 into learning mode, then press a button on your existing RF remote.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(learningMessage, style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = wifiApActive && !learningBusy && !learningActive,
                                    onClick = {
                                        scope.launch {
                                            // A new learning session must never display an old capture.
                                            latestSignal = null
                                            showAddSignalPage = false
                                            manualEntryMode = false
                                            signalMessage = "Waiting for a fresh signal. Temporary captures expire after 30 seconds."
                                            learningBusy = true
                                            val result = setLearningMode(true)
                                            learningActive = result.first
                                            learningMessage = result.second
                                            learningBusy = false
                                        }
                                    }
                                ) {
                                    Text(if (learningBusy) "Please wait..." else "Start learning")
                                }
                                FilledTonalButton(
                                    enabled = wifiApActive && !learningBusy && learningActive,
                                    onClick = {
                                        scope.launch {
                                            learningBusy = true
                                            val result = setLearningMode(false)
                                            learningActive = result.first
                                            learningMessage = result.second
                                            learningBusy = false
                                        }
                                    }
                                ) {
                                    Text(tr("Stop learning"))
                                }
                            }
                            Text(
                                "After capturing a signal with your physical remote, press Get Data to retrieve and display it from the ESP32.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    Card {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(tr("2. RETRIEVE SIGNAL"), style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Retrieval is available only while learning mode is active. Start learning, capture a signal, then retrieve it. Stop learning to disable retrieval.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                enabled = wifiApActive && learningActive && !learningBusy && !retrievingSignal,
                                onClick = {
                                    scope.launch {
                                        retrievingSignal = true
                                        val result = fetchLatestSignal()
                                        if (result.first != null) {
                                            latestSignal = result.first
                                            manualEntryMode = false
                                            signalName = ""
                                            roomName = ""
                                            showAddSignalPage = true
                                        }
                                        signalMessage = result.second
                                        retrievingSignal = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (retrievingSignal) "Retrieving..." else "Retrieve Signal")
                            }
                            Text(signalMessage, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if (latestSignal != null) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        ) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(tr("2. SIGNAL RECEIVED"), style = MaterialTheme.typography.titleMedium)
                                Text(signalMessage, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "Remote name: " + latestSignal!!.deviceName,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(tr("DECODED VALUE"), style = MaterialTheme.typography.labelSmall)
                                        Text(latestSignal!!.value, style = MaterialTheme.typography.titleMedium)
                                    }
                                    IconButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(latestSignal!!.value))
                                            signalMessage = "Decoded signal value copied to clipboard."
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy decoded signal value")
                                    }
                                }
                                SignalTechnicalDetails(latestSignal!!)
                            }
                        }
                    }

                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(tr("3. ESP32 SIGNAL LIBRARY"), style = MaterialTheme.typography.titleMedium)
                            Text(
                                savedSignals.size.toString() + " saved signal(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            enabled = wifiApActive && !libraryBusy,
                            onClick = {
                                scope.launch {
                                    libraryBusy = true
                                    val result = fetchSavedSignals()
                                    if (result.first != null) {
                                        savedSignals = result.first!!
                                    }
                                    libraryMessage = result.second
                                    libraryBusy = false
                                }
                            }
                        ) {
                            Text(if (libraryBusy) "Loading..." else "Refresh")
                        }
                    }
                    Text(libraryMessage, style = MaterialTheme.typography.bodySmall)
                }

                if (savedSignals.isEmpty()) {
                    item {
                        Text(
                            "No signals saved on the ESP32 yet. Learn a signal, add its label and save it here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }

                items(savedSignals, key = { it.id }) { signal ->
                    SavedSignalCard(
                        signal = signal,
                        onDelete = { deleteTarget = signal },
                        onTransmit = {
                            scope.launch {
                                val result = transmitSignalFromEsp32(signal)
                                libraryMessage = result.second
                            }
                        }
                    )
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showConnectDialog) {
        AlertDialog(
            onDismissRequest = { showConnectDialog = false },
            title = { Text(tr("Connect to ESP32")) },
            text = {
                Text(
                    tr("Connect your phone to the ESP32 Wi-Fi network named SmartRF-Setup. Return to this page; the app checks the connection every 5 seconds.")
                )
            },
            confirmButton = {
                TextButton(onClick = { showConnectDialog = false }) {
                    Text(tr("OK"))
                }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(tr("Delete saved signal?")) },
            text = {
                Text(tr("Delete ") + target.name + " from the ESP32 signal library?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            val result = deleteSignalFromEsp32(target.id)
                            libraryMessage = result.second
                            if (result.first) {
                                savedSignals = savedSignals.filterNot { it.id == target.id }
                            }
                            deleteTarget = null
                        }
                    }
                ) { Text(tr("Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(tr("Cancel")) }
            }
        )
    }
}

@Composable
private fun AddSignalPage(
    modifier: Modifier,
    manualEntry: Boolean,
    capturedSignal: SignalRecord?,
    remoteName: String,
    onRemoteNameChange: (String) -> Unit,
    decodedValue: String,
    onDecodedValueChange: (String) -> Unit,
    protocol: String,
    onProtocolChange: (String) -> Unit,
    signalName: String,
    onSignalNameChange: (String) -> Unit,
    roomName: String,
    onRoomNameChange: (String) -> Unit,
    saving: Boolean,
    esp32Connected: Boolean,
    onCopyDecodedValue: () -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                }
                Text(
                    if (manualEntry) "Add signal manually" else "Save retrieved signal",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        }
        item {
            Card {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        if (manualEntry) "ENTER SIGNAL DATA" else "SIGNAL RECEIVED FROM ESP32",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        tr(
                            if (esp32Connected) "ESP32 is connected and ready to save."
                            else "Phone is not connected to the ESP32. Connect to SmartRF-Setup before saving."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (esp32Connected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                    if (manualEntry) {
                        OutlinedTextField(
                            value = remoteName,
                            onValueChange = onRemoteNameChange,
                            label = { Text(tr("Remote name")) },
                            placeholder = { Text(tr("e.g. Living room remote")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = decodedValue,
                            onValueChange = onDecodedValueChange,
                            label = { Text(tr("Decoded signal value")) },
                            placeholder = { Text(tr("e.g. 0xA1B2C3")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = protocol,
                            onValueChange = onProtocolChange,
                            label = { Text(tr("Protocol")) },
                            placeholder = { Text(tr("e.g. EV1527")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (capturedSignal != null) {
                        OutlinedTextField(
                            value = capturedSignal.deviceName,
                            onValueChange = {},
                            label = { Text(tr("Remote name")) },
                            readOnly = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = capturedSignal.value,
                                onValueChange = {},
                                label = { Text(tr("Decoded value")) },
                                readOnly = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onCopyDecodedValue) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy decoded signal value")
                            }
                        }
                        OutlinedTextField(
                            value = capturedSignal.protocol,
                            onValueChange = {},
                            label = { Text(tr("Protocol")) },
                            readOnly = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = signalName,
                        onValueChange = onSignalNameChange,
                        label = { Text(tr("Signal name")) },
                        placeholder = { Text(tr("Power, Speed 1, Light...")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = onRoomNameChange,
                        label = { Text(tr("Room / location")) },
                        placeholder = { Text(tr("Bedroom")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = !saving &&
                            signalName.isNotBlank() &&
                            roomName.isNotBlank() &&
                            (manualEntry || capturedSignal != null) &&
                            (!manualEntry || decodedValue.isNotBlank()),
                        onClick = onSave,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (saving) "Saving to ESP32..." else "Save signal to ESP32")
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalTechnicalDetails(signal: SignalRecord) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("Source: " + signal.source, style = MaterialTheme.typography.bodySmall)
        Text("Protocol: " + signal.protocol, style = MaterialTheme.typography.bodySmall)
        Text(
            "Frequency: " + (signal.frequencyHz?.toString()?.plus(" Hz") ?: "Not supplied"),
            style = MaterialTheme.typography.bodySmall
        )
        Text("Bit length: " + signal.bitLength, style = MaterialTheme.typography.bodySmall)
        Text(
            "Raw timings (µs): " + signal.rawTimingsUs.joinToString(", "),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun SavedSignalCard(
    signal: SignalRecord,
    onDelete: () -> Unit,
    onTransmit: () -> Unit
) {
    Card {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(signal.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        signal.deviceName + " • " + signal.room,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete saved signal")
                }
            }
            Text(
                "Protocol: " + signal.protocol + "   Value: " + signal.value,
                style = MaterialTheme.typography.bodySmall
            )
            Text("Source: " + signal.source, style = MaterialTheme.typography.labelSmall)
            Button(
                enabled = signal.bitLength in 1..32 &&
                    (signal.protocol.toIntOrNull() ?: 0) in 1..12 &&
                    signal.value.toLongOrNull() != null,
                onClick = onTransmit,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Transmit signal") }
        }
    }
}

@Composable
private fun GpioReferenceScreen(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            Text(tr("Classic ESP32-WROOM DevKit reference"), style = MaterialTheme.typography.titleLarge)
            Text(
                "Check your exact board's pin labels before wiring. This is a reference, not an automatic hardware detector.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        item { PinInfo("GPIO25", "Configuration button", "INPUT_PULLUP; button connects to GND.") }
        item { PinInfo("GPIO27", "RF receiver DATA", "Planned receiver data input. Use level shifting if the module output is 5V.") }
        item { PinInfo("GPIO26", "RF transmitter DATA", "Planned transmitter data output.") }
        item { PinInfo("GPIO2", "Built-in LED", "Board-dependent; confirm the LED pin and polarity.") }
        item {
            Text(
                "GPIO34, 35, 36 and 39 are input-only. Avoid GPIO6–11 because they are normally used by flash. GPIO0, 2, 5, 12 and 15 are boot-strapping pins and need care.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun PinInfo(pin: String, role: String, detail: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(pin + " — " + role, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun performEsp32Request(
    path: String,
    method: String = "GET",
    body: String? = null
): Pair<Int, String> {
    var connection: HttpURLConnection? = null
    try {
        connection = (URL("http://192.168.4.1" + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 4000
            readTimeout = 4000
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        if (body != null) {
            connection.outputStream.use { output ->
                output.write(body.toByteArray(Charsets.UTF_8))
            }
        }
        val responseCode = connection.responseCode
        val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
        val responseBody = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        return responseCode to responseBody
    } finally {
        connection?.disconnect()
    }
}

private suspend fun checkEsp32Status(): Esp32Status = withContext(Dispatchers.IO) {
    try {
        val (code, body) = performEsp32Request("/api/status")
        if (code !in 200..299) {
            return@withContext Esp32Status(
                "Connection failed",
                "ESP32 returned HTTP " + code + ".",
                false,
                false,
                false,
                false,
                false,
                0
            )
        }
        val json = JSONObject(body)
        val active = json.optBoolean("wifiApActive", json.optBoolean("setupApActive", false))
        Esp32Status(
            if (active) "ESP32 connected" else "ESP32 reachable",
            if (active) "Firmware " + json.optString("firmwareVersion", "unknown") + " is responding."
            else "Wi-Fi is OFF. Hold the ESP32 button for 3 seconds to turn it on.",
            true,
            active,
            json.optBoolean("ledOn", active),
            json.optBoolean("learningActive", false),
            json.optBoolean("rfHardwareReady", false),
            json.optInt("savedSignalCount", 0)
        )
    } catch (error: Exception) {
        Esp32Status(
            "Not connected",
            error.message ?: "Could not reach 192.168.4.1. Join SmartRF-Setup and try again.",
            false,
            false,
            false,
            false,
            false,
            0
        )
    }
}

private fun parseSignalRecord(
    json: JSONObject,
    requireAvailable: Boolean
): SignalRecord? {
    if (requireAvailable && !json.optBoolean("available", false)) return null

    val id = json.optString("id", "")
    if (id.isBlank()) return null

    val timings = json.optJSONArray("rawTimingsUs") ?: JSONArray()
    val timingValues = List(timings.length()) { index -> timings.optLong(index) }
    val frequency = if (json.isNull("frequencyHz")) null else json.optLong("frequencyHz")

    val remoteName = json.optString("remoteName", json.optString("deviceName", "Remote"))

    return SignalRecord(
        id = id,
        captureId = json.optString("captureId", id),
        name = json.optString("name", "Unnamed signal"),
        deviceName = remoteName.ifBlank { "Remote" },
        room = json.optString("room", ""),
        source = json.optString("source", "unknown"),
        protocol = json.optString("protocol", "unknown"),
        frequencyHz = frequency,
        bitLength = json.optInt("bitLength", 0),
        value = json.optString("value", "Not provided"),
        pulseLengthUs = json.optInt("pulseLengthUs", 350),
        rawTimingsUs = timingValues,
        capturedAtMs = json.optLong("capturedAtMs", 0L)
    )
}

private suspend fun fetchLatestSignal(): Pair<SignalRecord?, String> = withContext(Dispatchers.IO) {
    try {
        val (code, body) = performEsp32Request("/api/signal/latest")
        if (code !in 200..299) {
            return@withContext null to "Signal request failed with HTTP " + code + "."
        }
        val json = JSONObject(body)
        val signal = parseSignalRecord(json, true)
        if (signal == null) null to "Waiting for a signal from the ESP32."
        else signal to "Signal data received."
    } catch (error: Exception) {
        null to (error.message ?: "Could not read signal data.")
    }
}

private suspend fun fetchSavedSignals(): Pair<List<SignalRecord>?, String> = withContext(Dispatchers.IO) {
    try {
        val (code, body) = performEsp32Request("/api/signals")
        if (code !in 200..299) {
            return@withContext null to "Could not load the ESP32 library. HTTP " + code + "."
        }
        val array = JSONObject(body).optJSONArray("signals") ?: JSONArray()
        val records = mutableListOf<SignalRecord>()
        for (index in 0 until array.length()) {
            val record = parseSignalRecord(array.getJSONObject(index), false)
            if (record != null) records.add(record)
        }
        records.reverse()
        records to "Loaded " + records.size + " saved signal(s) from ESP32 flash."
    } catch (error: Exception) {
        null to (error.message ?: "Could not load saved signals.")
    }
}

private suspend fun setLearningMode(start: Boolean): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    try {
        val endpoint = if (start) "/api/learning/start" else "/api/learning/stop"
        val (code, body) = performEsp32Request(endpoint, "POST", "{}")
        val json = JSONObject(body)
        val active = json.optBoolean("learningActive", false)
        val message = json.optString("message", "ESP32 returned HTTP " + code + ".")
        if (code in 200..299) active to message else active to ("Request failed: " + message)
    } catch (error: Exception) {
        false to (error.message ?: "Could not change learning mode.")
    }
}

private suspend fun stopEsp32Wifi(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    try {
        val (code, body) = performEsp32Request("/api/wifi/stop", "POST", "{}")
        val message = JSONObject(body).optString("message", "ESP32 returned HTTP " + code + ".")
        (code in 200..299) to message
    } catch (error: Exception) {
        false to (error.message ?: "Could not request Wi-Fi shutdown.")
    }
}

private suspend fun saveSignalToEsp32(
    captured: SignalRecord,
    name: String,
    room: String
): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    try {
        val recordId = "s" + (System.currentTimeMillis() % 10000000000L).toString()
        val timings = JSONArray()
        captured.rawTimingsUs.forEach { timings.put(it) }

        val payload = JSONObject()
            .put("id", recordId)
            .put("captureId", captured.id)
            .put("name", name)
            .put("remoteName", captured.deviceName.ifBlank { "Remote" })
            .put("room", room)
            .put("source", captured.source)
            .put("protocol", captured.protocol)
            .put("frequencyHz", captured.frequencyHz ?: JSONObject.NULL)
            .put("bitLength", captured.bitLength)
            .put("value", captured.value)
            .put("pulseLengthUs", captured.pulseLengthUs)
            .put("rawTimingsUs", timings)
            .put("capturedAtMs", captured.capturedAtMs)
            .toString()

        val (code, body) = performEsp32Request("/api/signals", "POST", payload)
        val message = JSONObject(body).optString("message", "ESP32 returned HTTP " + code + ".")
        (code in 200..299) to message
    } catch (error: Exception) {
        false to (error.message ?: "Could not save this signal to the ESP32.")
    }
}

private suspend fun transmitSignalFromEsp32(signal: SignalRecord): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    try {
        val payload = JSONObject()
            .put("value", signal.value)
            .put("bitLength", signal.bitLength)
            .put("protocol", signal.protocol.toIntOrNull() ?: 1)
            .put("pulseLengthUs", signal.pulseLengthUs.takeIf { it > 0 } ?: 350)
            .toString()
        val (code, body) = performEsp32Request("/api/signal/transmit", "POST", payload)
        val message = JSONObject(body).optString("message", "ESP32 returned HTTP " + code + ".")
        (code in 200..299) to message
    } catch (error: Exception) {
        false to (error.message ?: "Could not transmit this signal.")
    }
}

private suspend fun deleteSignalFromEsp32(id: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    try {
        val (code, body) = performEsp32Request("/api/signals?id=" + id, "DELETE")
        val message = JSONObject(body).optString("message", "ESP32 returned HTTP " + code + ".")
        (code in 200..299) to message
    } catch (error: Exception) {
        false to (error.message ?: "Could not delete this signal.")
    }
}
