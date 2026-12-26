#include <Arduino.h>
#include <WiFi.h>
#include <WebServer.h>
#include <Preferences.h>

#include "config.h"

namespace {
WebServer server(80);
Preferences signalStore;

bool setupApActive = false;
bool learningActive = false;
bool wifiStopRequested = false;
bool hasLatestSignal = false;
bool lastRawButtonState = HIGH;
bool stableButtonState = HIGH;
bool longPressHandled = false;
uint32_t lastDebounceAt = 0;
uint32_t buttonPressedAt = 0;
String latestSignalJson;

const char *currentMode() {
  if (!setupApActive) return "normal";
  return learningActive ? "learning" : "setup";
}

void setWifiLed(bool wifiEnabled) {
  digitalWrite(BUILTIN_LED_PIN, wifiEnabled ? HIGH : LOW);
}

String extractJsonString(const String &json, const char *field) {
  const String key = String("\"") + field + "\"";
  int index = json.indexOf(key);
  if (index < 0) return "";

  index = json.indexOf(':', index + key.length());
  if (index < 0) return "";
  index = json.indexOf('"', index + 1);
  if (index < 0) return "";

  const int end = json.indexOf('"', index + 1);
  if (end < 0) return "";
  return json.substring(index + 1, end);
}

bool isValidSignalId(const String &id) {
  if (id.length() < 1 || id.length() > 15) return false;
  for (size_t i = 0; i < id.length(); i++) {
    const char ch = id[i];
    if (!((ch >= 'a' && ch <= 'z') ||
          (ch >= 'A' && ch <= 'Z') ||
          (ch >= '0' && ch <= '9') ||
          ch == '_' || ch == '-')) {
      return false;
    }
  }
  return true;
}

String getStoredSignalIds() {
  return signalStore.getString("ids", "");
}

int countStoredSignals(const String &ids) {
  if (ids.length() == 0) return 0;
  int count = 1;
  for (size_t i = 0; i < ids.length(); i++) {
    if (ids[i] == ',') count++;
  }
  return count;
}

bool containsSignalId(const String &ids, const String &id) {
  int start = 0;
  while (start < ids.length()) {
    int end = ids.indexOf(',', start);
    if (end < 0) end = ids.length();
    if (ids.substring(start, end) == id) return true;
    start = end + 1;
  }
  return false;
}

void publishTestSignal() {
  latestSignalJson = "{";
  latestSignalJson += "\"available\":true,";
  latestSignalJson += "\"id\":\"test-";
  latestSignalJson += String(millis());
  latestSignalJson += "\",";
  latestSignalJson += "\"name\":\"ESP32 Test Signal\",";
  latestSignalJson += "\"remoteName\":\"Remote\",";
  latestSignalJson += "\"source\":\"simulated_test\",";
  latestSignalJson += "\"protocol\":\"TEST_ONLY\",";
  latestSignalJson += "\"frequencyHz\":null,";
  latestSignalJson += "\"bitLength\":24,";
  latestSignalJson += "\"value\":\"0xA1B2C3\",";
  latestSignalJson += "\"rawTimingsUs\":[450,1350,450,450,450,1350],";
  latestSignalJson += "\"capturedAtMs\":";
  latestSignalJson += String(millis());
  latestSignalJson += "}";
  hasLatestSignal = true;
  Serial.println("[Signal] Published simulated test data. This is not an RF capture.");
}

void sendStatus() {
  String json = "{";
  json += "\"device\":\"Smart RF Remote\",";
  json += "\"firmwareVersion\":\"0.4.0\",";
  json += "\"mode\":\"";
  json += currentMode();
  json += "\",";
  json += "\"setupApActive\":";
  json += setupApActive ? "true" : "false";
  json += ",\"wifiApActive\":";
  json += setupApActive ? "true" : "false";
  json += ",\"ledOn\":";
  json += setupApActive ? "true" : "false";
  json += ",\"learningActive\":";
  json += learningActive ? "true" : "false";
  json += ",\"rfHardwareReady\":false";
  json += ",\"captureStatus\":\"";
  json += hasLatestSignal ? "data_available" :
          (learningActive ? "waiting_for_rf_hardware" : "idle");
  json += "\",\"signalAvailable\":";
  json += hasLatestSignal ? "true" : "false";
  json += ",\"savedSignalCount\":";
  json += String(countStoredSignals(getStoredSignalIds()));
  json += ",\"ip\":";
  json += setupApActive ? "\"192.168.4.1\"" : "null";
  json += "}";
  server.send(200, "application/json", json);
}

void sendLatestSignal() {
  if (hasLatestSignal) {
    server.send(200, "application/json", latestSignalJson);
  } else {
    server.send(200, "application/json",
                "{\"available\":false,\"message\":\"No newly captured signal is available.\"}");
  }
}

void sendSavedSignals() {
  const String ids = getStoredSignalIds();
  String json = "{\"signals\":[";
  int start = 0;
  bool first = true;

  while (start < ids.length()) {
    int end = ids.indexOf(',', start);
    if (end < 0) end = ids.length();
    const String id = ids.substring(start, end);
    const String record = signalStore.getString(id.c_str(), "");
    if (record.length() > 0) {
      if (!first) json += ",";
      json += record;
      first = false;
    }
    start = end + 1;
  }

  json += "]}";
  server.send(200, "application/json", json);
}

void saveSignalRecord() {
  const String body = server.arg("plain");
  if (body.length() < 2 || body[0] != '{' || body[body.length() - 1] != '}') {
    server.send(400, "application/json",
                "{\"success\":false,\"message\":\"A JSON signal record is required.\"}");
    return;
  }

  const String id = extractJsonString(body, "id");
  const String captureId = extractJsonString(body, "captureId");
  const String name = extractJsonString(body, "name");
  const String deviceName = extractJsonString(body, "deviceName");

  if (!isValidSignalId(id) || captureId.length() == 0 ||
      name.length() == 0 || deviceName.length() == 0) {
    server.send(400, "application/json",
                "{\"success\":false,\"message\":\"Signal id, captureId, name and deviceName are required.\"}");
    return;
  }

  String ids = getStoredSignalIds();
  const bool alreadySaved = containsSignalId(ids, id);
  if (!alreadySaved && countStoredSignals(ids) >= 40) {
    server.send(507, "application/json",
                "{\"success\":false,\"message\":\"Signal storage limit reached (40 records).\"}");
    return;
  }

  signalStore.putString(id.c_str(), body);
  if (!alreadySaved) {
    if (ids.length() > 0) ids += ",";
    ids += id;
    signalStore.putString("ids", ids);
  }

  Serial.println(alreadySaved ? "[Library] Updated saved signal." : "[Library] Saved new signal to ESP32 flash.");
  server.send(200, "application/json",
              "{\"success\":true,\"message\":\"Signal saved on ESP32.\"}");
}

void deleteSignalRecord() {
  const String id = server.arg("id");
  if (!isValidSignalId(id)) {
    server.send(400, "application/json",
                "{\"success\":false,\"message\":\"A valid signal id is required.\"}");
    return;
  }

  String ids = getStoredSignalIds();
  if (!containsSignalId(ids, id)) {
    server.send(404, "application/json",
                "{\"success\":false,\"message\":\"Signal was not found.\"}");
    return;
  }

  String updatedIds;
  int start = 0;
  while (start < ids.length()) {
    int end = ids.indexOf(',', start);
    if (end < 0) end = ids.length();
    const String current = ids.substring(start, end);
    if (current != id) {
      if (updatedIds.length() > 0) updatedIds += ",";
      updatedIds += current;
    }
    start = end + 1;
  }

  signalStore.remove(id.c_str());
  signalStore.putString("ids", updatedIds);
  server.send(200, "application/json",
              "{\"success\":true,\"message\":\"Signal deleted from ESP32.\"}");
}

void sendLearningResponse(int statusCode, const char *message) {
  String json = "{\"success\":";
  json += statusCode == 200 ? "true" : "false";
  json += ",\"message\":\"";
  json += message;
  json += "\",\"learningActive\":";
  json += learningActive ? "true" : "false";
  json += "}";
  server.send(statusCode, "application/json", json);
}

void startSetupAccessPoint() {
  WiFi.mode(WIFI_AP);

  if (!WiFi.softAP(WIFI_AP_SSID, WIFI_AP_PASSWORD)) {
    Serial.println("[WiFi] Failed to start setup access point.");
    setupApActive = false;
    learningActive = false;
    setWifiLed(false);
    WiFi.mode(WIFI_OFF);
    return;
  }

  setupApActive = true;
  setWifiLed(true);
  server.begin();

  Serial.println("[WiFi] Setup access point started.");
  Serial.print("[WiFi] SSID: ");
  Serial.println(WIFI_AP_SSID);
  Serial.print("[WiFi] IP: ");
  Serial.println(WiFi.softAPIP());
  Serial.println("[LED] Built-in LED ON (Wi-Fi access point active).");
}

void stopSetupAccessPoint() {
  learningActive = false;
  wifiStopRequested = false;
  server.stop();
  WiFi.softAPdisconnect(true);
  WiFi.mode(WIFI_OFF);
  setupApActive = false;
  setWifiLed(false);
  Serial.println("[WiFi] Setup access point stopped.");
  Serial.println("[LED] Built-in LED OFF (Wi-Fi access point inactive).");
}

void toggleWifiAccessPointFromButton() {
  if (setupApActive) {
    stopSetupAccessPoint();
    return;
  }

  startSetupAccessPoint();
  if (setupApActive) {
    learningActive = true;
    Serial.println("[Learning] Started from physical button.");
  }
}

void updateConfigButton() {
  const uint32_t now = millis();
  const bool rawState = digitalRead(CONFIG_BUTTON_PIN);

  if (rawState != lastRawButtonState) {
    lastDebounceAt = now;
    lastRawButtonState = rawState;
  }

  if ((now - lastDebounceAt) >= BUTTON_DEBOUNCE_MS &&
      stableButtonState != rawState) {
    stableButtonState = rawState;

    if (stableButtonState == LOW) {
      buttonPressedAt = now;
      longPressHandled = false;
    } else {
      longPressHandled = false;
    }
  }

  if (stableButtonState == LOW && !longPressHandled &&
      (now - buttonPressedAt) >= CONFIG_BUTTON_HOLD_MS) {
    longPressHandled = true;
    toggleWifiAccessPointFromButton();
  }
}
} // namespace

void setup() {
  Serial.begin(115200);
  delay(200);

  pinMode(CONFIG_BUTTON_PIN, INPUT_PULLUP);
  pinMode(BUILTIN_LED_PIN, OUTPUT);
  setWifiLed(false);
  signalStore.begin("rf_signals", false);

  server.on("/api/status", HTTP_GET, sendStatus);
  server.on("/api/learning/start", HTTP_POST, []() {
    if (!setupApActive) {
      sendLearningResponse(503, "Setup Wi-Fi is not active.");
      return;
    }
    learningActive = true;
    Serial.println("[Learning] Started from Android app.");
    sendLearningResponse(200, "Learning mode started; waiting for RF hardware.");
  });
  server.on("/api/learning/stop", HTTP_POST, []() {
    learningActive = false;
    Serial.println("[Learning] Stopped from Android app.");
    sendLearningResponse(200, "Learning mode stopped.");
  });
  server.on("/api/wifi/stop", HTTP_POST, []() {
    if (!setupApActive) {
      server.send(503, "application/json",
                  "{\"success\":false,\"message\":\"Wi-Fi access point is already off.\"}");
      return;
    }
    learningActive = false;
    server.send(200, "application/json",
                "{\"success\":true,\"message\":\"Wi-Fi access point is shutting down. Use the physical button to turn it on again.\"}");
    wifiStopRequested = true;
  });

  server.on("/api/signal/latest", HTTP_GET, sendLatestSignal);
  server.on("/api/signals", HTTP_GET, sendSavedSignals);
  server.on("/api/signals", HTTP_POST, saveSignalRecord);
  server.on("/api/signals", HTTP_PUT, saveSignalRecord);
  server.on("/api/signals", HTTP_DELETE, deleteSignalRecord);

  server.on("/api/test/signal", HTTP_POST, []() {
    if (!setupApActive) {
      server.send(503, "application/json",
                  "{\"success\":false,\"message\":\"Setup Wi-Fi is not active.\"}");
      return;
    }
    publishTestSignal();
    server.send(200, "application/json",
                "{\"success\":true,\"message\":\"Simulated test data published. This is not a real RF capture.\"}");
  });

  server.onNotFound([]() {
    server.send(404, "application/json",
                "{\"error\":\"not_found\",\"message\":\"Endpoint not found\"}");
  });

  Serial.println();
  Serial.println("Smart RF Remote firmware v0.4.0");
  Serial.println("Hold the configuration button for 3 seconds to toggle Wi-Fi access point.");
  Serial.println("Built-in LED is ON only while the setup Wi-Fi access point is active.");
  Serial.println("Saved signal records are stored persistently in ESP32 NVS flash.");
  Serial.println("Serial Monitor: enter t to publish simulated signal test data.");
  Serial.println("RF capture is not available until the receiver module is integrated.");
}

void loop() {
  updateConfigButton();

  if (setupApActive) {
    server.handleClient();
    if (wifiStopRequested) {
      delay(150);
      stopSetupAccessPoint();
    }
  }

  while (Serial.available() > 0) {
    const char command = static_cast<char>(Serial.read());
    if (command == 't' || command == 'T') {
      publishTestSignal();
    }
  }

  delay(5);
}
