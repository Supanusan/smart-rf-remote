package com.supanusan.smartrfremote

import android.content.Context
import android.os.Bundle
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val PREFS_NAME = "smart_rf_remote"
private const val DEVICES_KEY = "appliances"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

private data class RemoteDevice(
    val id: Long,
    val name: String,
    val room: String,
    val signals: List<String> = emptyList()
)

private data class Esp32Status(
    val connection: String,
    val detail: String,
    val wifiApActive: Boolean,
    val ledOn: Boolean,
    val learningActive: Boolean
)

private data class SignalPreview(
    val id: String,
    val name: String,
    val source: String,
    val protocol: String,
    val frequencyHz: Long?,
    val bitLength: Int,
    val value: String,
    val rawTimingsUs: String
)

private fun loadDevices(context: Context): List<RemoteDevice> {
    val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(DEVICES_KEY, null) ?: return emptyList()

    return try {
        val array = JSONArray(stored)
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            val signalArray = item.optJSONArray("signals") ?: JSONArray()
            RemoteDevice(
                id = item.getLong("id"),
                name = item.getString("name"),
                room = item.optString("room", "Unassigned"),
                signals = List(signalArray.length()) { signalArray.getString(it) }
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveDevices(context: Context, devices: List<RemoteDevice>) {
    val array = JSONArray()
    devices.forEach { device ->
        val signals = JSONArray()
        device.signals.forEach { signals.put(it) }
        array.put(
            JSONObject()
                .put("id", device.id)
                .put("name", device.name)
                .put("room", device.room)
                .put("signals", signals)
        )
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(DEVICES_KEY, array.toString())
        .apply()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartRemoteDashboard() {
    val context = LocalContext.current
    val devices = remember {
        mutableStateListOf<RemoteDevice>().apply { addAll(loadDevices(context)) }
    }
    var showingPins by remember { mutableStateOf(false) }
    var deviceStatus by remember { mutableStateOf("Not checked") }
    var deviceDetail by remember { mutableStateOf("Connect to SmartRF-Setup to check your ESP32.") }
    var checking by remember { mutableStateOf(false) }
    var wifiApActive by remember { mutableStateOf(false) }
    var ledOn by remember { mutableStateOf(false) }
    var wifiBusy by remember { mutableStateOf(false) }
    var learningActive by remember { mutableStateOf(false) }
    var learningBusy by remember { mutableStateOf(false) }
    var learningMessage by remember { mutableStateOf("Connect to the ESP32 to start learning mode.") }
    var signalBusy by remember { mutableStateOf(false) }
    var signalMessage by remember { mutableStateOf("No signal data loaded. Use the test button or refresh.") }
    var latestSignal by remember { mutableStateOf<SignalPreview?>(null) }
    var editorTarget by remember { mutableStateOf<RemoteDevice?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<RemoteDevice?>(null) }
    val scope = rememberCoroutineScope()

    fun persist() = saveDevices(context, devices.toList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Smart RF Remote")
                        Text(
                            if (showingPins) "ESP32 GPIO reference" else "Device and signal setup",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { showingPins = !showingPins }) {
                        Text(if (showingPins) "Devices" else "GPIO pins")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        if (showingPins) {
            GpioPinoutScreen(Modifier.fillMaxSize().padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Spacer(Modifier.height(2.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text("ESP32 CONNECTION", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(deviceStatus, style = MaterialTheme.typography.titleLarge)
                            Text(deviceDetail, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Wi-Fi AP: " + if (wifiApActive) "ON" else "OFF",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    "Built-in LED: " + if (ledOn) "ON" else "OFF",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (ledOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !checking && !wifiBusy,
                                    onClick = {
                                        scope.launch {
                                            checking = true
                                            val result = checkEsp32Status()
                                            deviceStatus = result.connection
                                            deviceDetail = result.detail
                                            wifiApActive = result.wifiApActive
                                            ledOn = result.ledOn
                                            learningActive = result.learningActive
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
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "To turn Wi-Fi ON again, hold the ESP32 button for 3 seconds. The LED should light while its setup access point is active.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                enabled = !checking,
                                onClick = {
                                    scope.launch {
                                        checking = true
                                        val result = checkEsp32Status()
                                        deviceStatus = result.connection
                                        deviceDetail = result.detail
                                        wifiApActive = result.wifiApActive
                                        ledOn = result.ledOn
                                        learningActive = result.learningActive
                                        checking = false
                                    }
                                }
                            ) {
                                Text(if (checking) "Checking..." else "Check ESP32 connection")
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
                            Text("My devices", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Create device profiles and name their RF functions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = {
                            editorTarget = null
                            showEditor = true
                        }) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Text(" Add")
                        }
                    }
                }
                if (devices.isEmpty()) {
                    item {
                        Text(
                            "No devices added yet. Add a fan, light, TV, or another RF-controlled device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 18.dp)
                        )
                    }
                }
                items(devices, key = { it.id }) { device ->
                    DeviceCard(
                        device = device,
                        onEdit = {
                            editorTarget = device
                            showEditor = true
                        },
                        onDelete = { deleteTarget = device }
                    )
                }
                item {
                    Card {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("RF learning mode", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (learningActive) "Learning mode is active" else "Learning mode is inactive",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (learningActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(learningMessage, style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !learningBusy && !learningActive && wifiApActive,
                                    onClick = {
                                        scope.launch {
                                            learningBusy = true
                                            val result = setEsp32LearningMode(true)
                                            learningActive = result.first
                                            learningMessage = result.second
                                            learningBusy = false
                                        }
                                    }
                                ) {
                                    Text(if (learningBusy && !learningActive) "Please wait..." else "Start learning")
                                }
                                FilledTonalButton(
                                    enabled = !learningBusy && learningActive && wifiApActive,
                                    onClick = {
                                        scope.launch {
                                            learningBusy = true
                                            val result = setEsp32LearningMode(false)
                                            learningActive = result.first
                                            learningMessage = result.second
                                            learningBusy = false
                                        }
                                    }
                                ) {
                                    Text("Stop")
                                }
                            }
                            Text(
                                "Physical control: hold the ESP32 button for 3 seconds. RF capture is not available yet; the receiver/transmitter modules have not been integrated.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
                item {
                    Card {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Signal data from ESP32", style = MaterialTheme.typography.titleMedium)
                            Text(
                                signalMessage,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = wifiApActive && !signalBusy,
                                    onClick = {
                                        scope.launch {
                                            signalBusy = true
                                            val result = generateAndReadTestSignal()
                                            latestSignal = result.first
                                            signalMessage = result.second
                                            signalBusy = false
                                        }
                                    }
                                ) {
                                    Text(if (signalBusy) "Sending..." else "Generate test data")
                                }
                                FilledTonalButton(
                                    enabled = wifiApActive && !signalBusy,
                                    onClick = {
                                        scope.launch {
                                            signalBusy = true
                                            val result = readLatestSignal()
                                            latestSignal = result.first
                                            signalMessage = result.second
                                            signalBusy = false
                                        }
                                    }
                                ) {
                                    Text("Refresh signal")
                                }
                            }
                            latestSignal?.let { signal ->
                                Text("Name: " + signal.name, style = MaterialTheme.typography.bodyMedium)
                                Text("Source: " + signal.source, style = MaterialTheme.typography.bodySmall)
                                Text("Protocol: " + signal.protocol, style = MaterialTheme.typography.bodySmall)
                                Text("Frequency: " + (signal.frequencyHz?.toString() ?: "Not provided"), style = MaterialTheme.typography.bodySmall)
                                Text("Bit length: " + signal.bitLength, style = MaterialTheme.typography.bodySmall)
                                Text("Value: " + signal.value, style = MaterialTheme.typography.bodyMedium)
                                Text("Raw timings (µs): " + signal.rawTimingsUs, style = MaterialTheme.typography.bodySmall)
                                Text("ID: " + signal.id, style = MaterialTheme.typography.labelSmall)
                            }
                            Text(
                                "The generated sample is simulated test data, not a real 433 MHz capture. Later the same API will carry data decoded by the RF receiver.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }

    if (showEditor) {
        DeviceEditorDialog(
            initial = editorTarget,
            onDismiss = { showEditor = false },
            onSave = { name, room, signals ->
                val existing = editorTarget
                if (existing == null) {
                    val nextId = (devices.maxOfOrNull { it.id } ?: 0L) + 1L
                    devices.add(RemoteDevice(nextId, name, room, signals))
                } else {
                    val index = devices.indexOfFirst { it.id == existing.id }
                    if (index >= 0) {
                        devices[index] = existing.copy(name = name, room = room, signals = signals)
                    }
                }
                persist()
                showEditor = false
            }
        )
    }

    deleteTarget?.let { device ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete device?") },
            text = { Text("Remove " + device.name + " and its saved signal names?") },
            confirmButton = {
                TextButton(onClick = {
                    devices.removeAll { it.id == device.id }
                    persist()
                    deleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DeviceEditorDialog(
    initial: RemoteDevice?,
    onDismiss: () -> Unit,
    onSave: (String, String, List<String>) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var room by remember(initial) { mutableStateOf(initial?.room.orEmpty()) }
    var signalsText by remember(initial) {
        mutableStateOf(initial?.signals?.joinToString(", ").orEmpty())
    }
    val valid = name.isNotBlank() && room.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add device" else "Edit device") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Device name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("Room") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = signalsText,
                    onValueChange = { signalsText = it },
                    label = { Text("Signal names") },
                    placeholder = { Text("Power, Speed 1, Speed 2, Light") },
                    supportingText = { Text("Separate names with commas. These are labels, not captured RF codes.") }
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    val signals = signalsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                    onSave(name.trim(), room.trim(), signals)
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun DeviceCard(
    device: RemoteDevice,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(device.name, style = MaterialTheme.typography.titleMedium)
                    Text(device.room, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit device")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete device")
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("RF signal names", style = MaterialTheme.typography.labelMedium)
            if (device.signals.isEmpty()) {
                Text(
                    "No signal names added",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                device.signals.forEach { signal ->
                    Text("• " + signal, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text(
                "Not learned / not transmitted",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

@Composable
private fun GpioPinoutScreen(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("ESP32 DevKit reference", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Illustrative pin map for a classic ESP32-WROOM DevKit. Confirm the labels on your exact board before wiring.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        item {
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Board layout (reference)", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("LEFT SIDE", style = MaterialTheme.typography.labelSmall)
                            listOf("3V3", "EN", "GPIO36*", "GPIO39*", "GPIO34*", "GPIO35*", "GPIO32", "GPIO33", "GPIO25 • CFG", "GPIO26 • TX", "GPIO27 • RX", "GPIO14", "GPIO12", "GND", "GPIO13").forEach {
                                PinLabel(it)
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("RIGHT SIDE", style = MaterialTheme.typography.labelSmall)
                            listOf("VIN", "GND", "GPIO23", "GPIO22", "GPIO1", "GPIO3", "GPIO21", "GPIO19", "GPIO18", "GPIO5", "GPIO17", "GPIO16", "GPIO4", "GPIO2 • LED", "GPIO15").forEach {
                                PinLabel(it)
                            }
                        }
                    }
                    Text("* Input-only pins", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item {
            Text("Assigned in this project", style = MaterialTheme.typography.titleMedium)
            PinInfo("GPIO25", "Configuration button", "INPUT_PULLUP; button connects to GND.")
            PinInfo("GPIO27", "RF receiver DATA", "Reserved for the receiver data output.")
            PinInfo("GPIO26", "RF transmitter DATA", "Reserved for the transmitter data input.")
            PinInfo("GPIO2", "Built-in LED", "Board-dependent; verify your board's LED connection.")
        }
        item {
            Text("Available GPIO candidates", style = MaterialTheme.typography.titleMedium)
            Text(
                "GPIO4, 13, 14, 16, 17, 18, 19, 21, 22, 23, 32 and 33 are candidate general-purpose pins if exposed and not used by another component.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        item {
            Text("Restrictions and cautions", style = MaterialTheme.typography.titleMedium)
            PinInfo("GPIO34, 35, 36, 39", "Input only", "These pins cannot be used as digital outputs and have no internal pull-up/pull-down.")
            PinInfo("GPIO6–11", "Avoid", "Normally connected to the module's SPI flash.")
            PinInfo("GPIO0, 2, 5, 12, 15", "Strapping pins", "Their levels during boot matter. Avoid assigning them casually; GPIO2 is shown for the board LED only.")
            Text(
                "This is a reference, not an automatic hardware detector. The app does not read actual pin availability from the ESP32 yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun PinLabel(label: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            label,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall
        )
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

private fun performEsp32Request(path: String, method: String = "GET"): Pair<Int, String> {
    var connection: HttpURLConnection? = null
    try {
        connection = (URL("http://192.168.4.1" + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 4000
            readTimeout = 4000
            if (method == "POST") {
                doOutput = true
            }
        }
        val responseCode = connection.responseCode
        val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        return responseCode to body
    } finally {
        connection?.disconnect()
    }
}

private suspend fun checkEsp32Status(): Esp32Status = withContext(Dispatchers.IO) {
    try {
        val (responseCode, body) = performEsp32Request("/api/status")
        if (responseCode != HttpURLConnection.HTTP_OK) {
            return@withContext Esp32Status(
                "Connection failed",
                "ESP32 returned HTTP " + responseCode + ".",
                false,
                false,
                false
            )
        }
        val json = JSONObject(body)
        val active = json.optBoolean("wifiApActive", json.optBoolean("setupApActive", false))
        val led = json.optBoolean("ledOn", active)
        val learning = json.optBoolean("learningActive", false)
        val version = json.optString("firmwareVersion", "unknown")
        Esp32Status(
            if (active) "ESP32 connected" else "ESP32 reachable",
            if (active) "Firmware " + version + " is responding at 192.168.4.1."
            else "The setup Wi-Fi access point is OFF. Hold the ESP32 button for 3 seconds to turn it on.",
            active,
            led,
            learning
        )
    } catch (error: Exception) {
        Esp32Status(
            "Not connected",
            error.message ?: "Could not reach the ESP32. Join SmartRF-Setup and try again.",
            false,
            false,
            false
        )
    }
}

private suspend fun stopEsp32Wifi(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    try {
        val (responseCode, body) = performEsp32Request("/api/wifi/stop", "POST")
        val message = JSONObject(body).optString(
            "message",
            "ESP32 returned HTTP " + responseCode + "."
        )
        (responseCode in 200..299) to message
    } catch (error: Exception) {
        false to (error.message ?: "Could not request Wi-Fi shutdown.")
    }
}

private suspend fun setEsp32LearningMode(start: Boolean): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    try {
        val endpoint = if (start) "/api/learning/start" else "/api/learning/stop"
        val (responseCode, body) = performEsp32Request(endpoint, "POST")
        val json = JSONObject(body)
        val active = json.optBoolean("learningActive", false)
        val message = json.optString("message", "ESP32 returned HTTP " + responseCode + ".")
        if (responseCode in 200..299) {
            active to message
        } else {
            active to ("Request failed: " + message)
        }
    } catch (error: Exception) {
        false to (error.message ?: "Could not send the learning-mode request. Check the ESP32 Wi-Fi connection.")
    }
}

private fun parseSignalPreview(body: String): SignalPreview? {
    val json = JSONObject(body)
    if (!json.optBoolean("available", false)) return null

    val timings = json.optJSONArray("rawTimingsUs") ?: JSONArray()
    val timingValues = List(timings.length()) { index -> timings.optLong(index).toString() }
    val frequency = if (json.isNull("frequencyHz")) null else json.optLong("frequencyHz")

    return SignalPreview(
        id = json.optString("id", "unknown"),
        name = json.optString("name", "Unnamed signal"),
        source = json.optString("source", "unknown"),
        protocol = json.optString("protocol", "unknown"),
        frequencyHz = frequency,
        bitLength = json.optInt("bitLength", 0),
        value = json.optString("value", "Not provided"),
        rawTimingsUs = timingValues.joinToString(", ")
    )
}

private suspend fun readLatestSignal(): Pair<SignalPreview?, String> = withContext(Dispatchers.IO) {
    try {
        val (responseCode, body) = performEsp32Request("/api/signal/latest")
        if (responseCode !in 200..299) {
            return@withContext null to "Signal request failed with HTTP " + responseCode + "."
        }
        val signal = parseSignalPreview(body)
        if (signal == null) {
            null to JSONObject(body).optString("message", "No signal data is available yet.")
        } else {
            signal to "Received signal data from the ESP32."
        }
    } catch (error: Exception) {
        null to (error.message ?: "Could not read signal data from the ESP32.")
    }
}

private suspend fun generateAndReadTestSignal(): Pair<SignalPreview?, String> = withContext(Dispatchers.IO) {
    try {
        val (postCode, postBody) = performEsp32Request("/api/test/signal", "POST")
        if (postCode !in 200..299) {
            return@withContext null to JSONObject(postBody).optString(
                "message",
                "ESP32 test request failed with HTTP " + postCode + "."
            )
        }
        val (getCode, getBody) = performEsp32Request("/api/signal/latest")
        if (getCode !in 200..299) {
            return@withContext null to "Test data was created, but reading it failed with HTTP " + getCode + "."
        }
        val signal = parseSignalPreview(getBody)
        if (signal == null) {
            null to "ESP32 did not return a signal sample."
        } else {
            signal to "ESP32 returned its simulated test signal successfully."
        }
    } catch (error: Exception) {
        null to (error.message ?: "Could not complete the ESP32 signal test.")
    }
}
