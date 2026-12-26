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
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PowerSettingsNew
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
import androidx.compose.ui.graphics.Color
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
private const val APPLIANCES_KEY = "appliances"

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

private data class Appliance(
    val id: Long,
    val name: String,
    val room: String,
    val isOn: Boolean = false
)

private fun loadAppliances(context: Context): List<Appliance> {
    val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(APPLIANCES_KEY, null)
    if (stored == null) {
        return listOf(
            Appliance(1, "Living room light", "Living room"),
            Appliance(2, "Bedroom fan", "Bedroom"),
            Appliance(3, "TV", "Living room")
        )
    }

    return try {
        val array = JSONArray(stored)
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            Appliance(
                id = item.getLong("id"),
                name = item.getString("name"),
                room = item.getString("room"),
                isOn = item.optBoolean("isOn", false)
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveAppliances(context: Context, appliances: List<Appliance>) {
    val array = JSONArray()
    appliances.forEach { appliance ->
        array.put(
            JSONObject()
                .put("id", appliance.id)
                .put("name", appliance.name)
                .put("room", appliance.room)
                .put("isOn", appliance.isOn)
        )
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(APPLIANCES_KEY, array.toString())
        .apply()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartRemoteDashboard() {
    val context = LocalContext.current
    val appliances = remember {
        mutableStateListOf<Appliance>().apply {
            addAll(loadAppliances(context))
        }
    }
    var deviceStatus by remember { mutableStateOf("Not checked") }
    var deviceDetail by remember {
        mutableStateOf("Connect to SmartRF-Setup to check your ESP32.")
    }
    var checking by remember { mutableStateOf(false) }
    var editorTarget by remember { mutableStateOf<Appliance?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Appliance?>(null) }
    val scope = rememberCoroutineScope()

    fun persist() = saveAppliances(context, appliances.toList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Smart RF Remote")
                        Text(
                            "Your home, one remote",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Spacer(Modifier.height(4.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text("DEVICE CONNECTION", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(deviceStatus, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(deviceDetail, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            enabled = !checking,
                            onClick = {
                                scope.launch {
                                    checking = true
                                    val result = checkEsp32Status()
                                    deviceStatus = result.first
                                    deviceDetail = result.second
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
                    Text("My appliances", style = MaterialTheme.typography.titleLarge)
                    FilledTonalButton(onClick = {
                        editorTarget = null
                        showEditor = true
                    }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text(" Add")
                    }
                }
                Text(
                    "Demo controls — changes are local and do not transmit RF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (appliances.isEmpty()) {
                item {
                    Text(
                        "No appliances yet. Tap Add to create your first appliance.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                }
            }

            items(appliances, key = { it.id }) { appliance ->
                ApplianceCard(
                    appliance = appliance,
                    onToggle = {
                        val index = appliances.indexOfFirst { it.id == appliance.id }
                        if (index >= 0) {
                            appliances[index] = appliance.copy(isOn = !appliance.isOn)
                            persist()
                        }
                    },
                    onEdit = {
                        editorTarget = appliance
                        showEditor = true
                    },
                    onDelete = { deleteTarget = appliance }
                )
            }

            item {
                Text(
                    "RF control will be enabled after the 433 MHz hardware and a compatible remote are tested.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 24.dp)
                )
            }
        }
    }

    if (showEditor) {
        ApplianceEditorDialog(
            initial = editorTarget,
            onDismiss = { showEditor = false },
            onSave = { name, room ->
                val existing = editorTarget
                if (existing == null) {
                    val nextId = (appliances.maxOfOrNull { it.id } ?: 0L) + 1L
                    appliances.add(Appliance(nextId, name, room))
                } else {
                    val index = appliances.indexOfFirst { it.id == existing.id }
                    if (index >= 0) {
                        appliances[index] = existing.copy(name = name, room = room)
                    }
                }
                persist()
                showEditor = false
            }
        )
    }

    deleteTarget?.let { appliance ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete appliance?") },
            text = { Text("Remove ${appliance.name} from your appliance list?") },
            confirmButton = {
                TextButton(onClick = {
                    appliances.removeAll { it.id == appliance.id }
                    persist()
                    deleteTarget = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ApplianceEditorDialog(
    initial: Appliance?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var room by remember(initial) { mutableStateOf(initial?.room.orEmpty()) }
    val valid = name.isNotBlank() && room.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add appliance" else "Edit appliance") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Appliance name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("Room") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onSave(name.trim(), room.trim()) }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ApplianceCard(
    appliance: Appliance,
    onToggle: () -> Unit,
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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lightbulb,
                        contentDescription = null,
                        tint = if (appliance.isOn) Color(0xFFFFB300)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column {
                        Text(appliance.name, style = MaterialTheme.typography.titleMedium)
                        Text(appliance.room, style = MaterialTheme.typography.bodySmall)
                    }
                }
                FilledTonalButton(onClick = onToggle) {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null)
                    Text(if (appliance.isOn) " ON" else " OFF")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit appliance")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete appliance")
                }
            }
        }
    }
}

private suspend fun checkEsp32Status(): Pair<String, String> = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        connection = (URL("http://192.168.4.1/api/status").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4000
            readTimeout = 4000
        }
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            return@withContext "Connection failed" to "ESP32 returned HTTP ${connection.responseCode}."
        }
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val active = json.optBoolean("setupApActive", false)
        val version = json.optString("firmwareVersion", "unknown")
        if (active) {
            "ESP32 connected" to "Firmware $version is responding at 192.168.4.1."
        } else {
            "ESP32 reachable" to "The setup access point is not reported as active."
        }
    } catch (error: Exception) {
        "Not connected" to (error.message
            ?: "Could not reach the ESP32. Join SmartRF-Setup and try again.")
    } finally {
        connection?.disconnect()
    }
}
