package com.supanusan.smartrfremote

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
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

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
    val id: Int,
    val name: String,
    val room: String,
    val isOn: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartRemoteDashboard() {
    val appliances = remember {
        mutableStateListOf(
            Appliance(1, "Living room light", "Living room"),
            Appliance(2, "Bedroom fan", "Bedroom"),
            Appliance(3, "TV", "Living room")
        )
    }
    var deviceStatus by remember { mutableStateOf("Not checked") }
    var deviceDetail by remember { mutableStateOf("Connect to SmartRF-Setup to check your ESP32.") }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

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
                actions = {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Settings",
                        modifier = Modifier.padding(end = 16.dp)
                    )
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
                    FilledTonalButton(onClick = { /* Appliance creation comes in the next milestone. */ }) {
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

            items(appliances, key = { it.id }) { appliance ->
                ApplianceCard(
                    appliance = appliance,
                    onToggle = {
                        val index = appliances.indexOfFirst { it.id == appliance.id }
                        if (index >= 0) {
                            appliances[index] = appliance.copy(isOn = !appliance.isOn)
                        }
                    }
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
}

@Composable
private fun ApplianceCard(appliance: Appliance, onToggle: () -> Unit) {
    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lightbulb,
                    contentDescription = null,
                    tint = if (appliance.isOn) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant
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
        "Not connected" to (error.message ?: "Could not reach the ESP32. Join SmartRF-Setup Wi-Fi and try again.")
    } finally {
        connection?.disconnect()
    }
}
