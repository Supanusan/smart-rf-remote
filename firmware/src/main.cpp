#include <Arduino.h>
#include <WiFi.h>
#include <WebServer.h>
#include <Preferences.h>
#include <RCSwitch.h>
#include <stdlib.h>

#include "config.h"

namespace {
WebServer server(80);
Preferences signalStore;
RCSwitch rfReceiver;
RCSwitch rfTransmitter;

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
String serialInputLine;
uint32_t lastRfCaptureAt = 0;
uint32_t latestSignalCapturedAt = 0;
const uint32_t LATEST_SIGNAL_TTL_MS = 30000;

void clearTemporarySignal() {
  hasLatestSignal = false;
  latestSignalJson = "";
  latestSignalCapturedAt = 0;
}

void expireTemporarySignal() {
  if (hasLatestSignal && latestSignalCapturedAt != 0 &&
      (uint32_t)(millis() - latestSignalCapturedAt) >= LATEST_SIGNAL_TTL_MS) {
    clearTemporarySignal();
    Serial.println("[RF] Temporary capture expired after 30 seconds.");
  }
}

const char *currentMode() {
  if (!setupApActive) return "normal";
  return learningActive ? "learning" : "setup";
}

void setWifiLed(bool wifiEnabled) {
  digitalWrite(BUILTIN_LED_PIN, wifiEnabled ? HIGH : LOW);
}

String jsonEscape(const String &input) {
  String escaped;
  escaped.reserve(input.length() + 8);
  for (size_t i = 0; i < input.length(); i++) {
    const char ch = input[i];
    if (ch == '"' || ch == '\\') {
      escaped += '\\';
      escaped += ch;
    } else if (ch == '\n') {
      escaped += "\\n";
    } else if (ch == '\r') {
      escaped += "\\r";
    } else if (ch == '\t') {
      escaped += "\\t";
    } else {
      escaped += ch;
    }
  }
  return escaped;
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

String extractJsonValue(const String &json, const char *field) {
  const String key = String("\"") + field + "\"";
  int index = json.indexOf(key);
  if (index < 0) return "";

  index = json.indexOf(':', index + key.length());
  if (index < 0) return "";
  index++;
  while (index < json.length() && (json[index] == ' ' || json[index] == '\t' ||
         json[index] == '\r' || json[index] == '\n')) {
    index++;
  }
  if (index >= json.length()) return "";

  if (json[index] == '"') {
    const int end = json.indexOf('"', index + 1);
    if (end < 0) return "";
    return json.substring(index + 1, end);
  }

  int end = index;
  while (end < json.length() && json[end] != ',' && json[end] != '}') end++;
  String value = json.substring(index, end);
  value.trim();
  return value;
}

bool isUnsignedNumber(const String &value) {
  if (value.length() == 0) return false;
  for (size_t i = 0; i < value.length(); i++) {
    if (value[i] < '0' || value[i] > '9') return false;
  }
  return true;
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

void publishSerialSignal(const String &line) {
  // Format: SIGNAL|RemoteName|Protocol|DecodedValue|BitLength|FrequencyHz|RawTimingsUs
  String fields[7];
  int start = 0;

  for (int fieldIndex = 0; fieldIndex < 6; fieldIndex++) {
    const int separator = line.indexOf('|', start);
    if (separator < 0) {
      Serial.println("[Serial] Invalid format. Type HELP for the expected format.");
      return;
    }
    fields[fieldIndex] = line.substring(start, separator);
    start = separator + 1;
  }
  fields[6] = line.substring(start);

  for (int i = 0; i < 7; i++) fields[i].trim();

  if (fields[0] != "SIGNAL" || fields[1].length() == 0 ||
      fields[2].length() == 0 || fields[3].length() == 0 ||
      !isUnsignedNumber(fields[4]) || !isUnsignedNumber(fields[5]) ||
      fields[6].length() == 0) {
    Serial.println("[Serial] Missing or invalid fields. Type HELP for the expected format.");
    return;
  }

  const long bitLength = fields[4].toInt();
  if (bitLength > 128) {
    Serial.println("[Serial] Bit length must be between 0 and 128.");
    return;
  }

  const unsigned long frequencyHz = strtoul(fields[5].c_str(), nullptr, 10);

  String rawTimingsJson = "[";
  int timingStart = 0;
  int timingCount = 0;
  while (timingStart < fields[6].length()) {
    int timingEnd = fields[6].indexOf(',', timingStart);
    if (timingEnd < 0) timingEnd = fields[6].length();

    String timing = fields[6].substring(timingStart, timingEnd);
    timing.trim();
    if (!isUnsignedNumber(timing) || timing.toInt() <= 0) {
      Serial.println("[Serial] Raw timings must be comma-separated positive integers.");
      return;
    }

    if (timingCount > 0) rawTimingsJson += ",";
    rawTimingsJson += timing;
    timingCount++;
    if (timingCount > 200) {
      Serial.println("[Serial] Too many raw timing values (maximum 200).");
      return;
    }
    timingStart = timingEnd + 1;
  }
  rawTimingsJson += "]";

  if (timingCount == 0) {
    Serial.println("[Serial] At least one raw timing value is required.");
    return;
  }

  const uint32_t capturedAt = millis();
  const String captureId = String("serial-") + String(capturedAt);

  latestSignalJson = "{";
  latestSignalJson += "\"available\":true,";
  latestSignalJson += "\"id\":\"" + captureId + "\",";
  latestSignalJson += "\"captureId\":\"" + captureId + "\",";
  latestSignalJson += "\"name\":\"Unlabelled capture\",";
  latestSignalJson += "\"remoteName\":\"" + jsonEscape(fields[1]) + "\",";
  latestSignalJson += "\"source\":\"serial_injected\",";
  latestSignalJson += "\"protocol\":\"" + jsonEscape(fields[2]) + "\",";
  latestSignalJson += "\"frequencyHz\":";
  if (frequencyHz == 0) {
    latestSignalJson += "null,";
  } else {
    latestSignalJson += String(frequencyHz) + ",";
  }
  latestSignalJson += "\"bitLength\":" + String(bitLength) + ",";
  latestSignalJson += "\"value\":\"" + jsonEscape(fields[3]) + "\",";
  latestSignalJson += "\"rawTimingsUs\":" + rawTimingsJson + ",";
  latestSignalJson += "\"capturedAtMs\":" + String(capturedAt);
  latestSignalJson += "}";

  hasLatestSignal = true;
  latestSignalCapturedAt = capturedAt;
  Serial.println("[Serial] Signal accepted and made available to the Android app for 30 seconds.");
  Serial.print("[Serial] Remote name: ");
  Serial.println(fields[1]);
  Serial.print("[Serial] Decoded value: ");
  Serial.println(fields[3]);
}

void processSerialLine(String line) {
  line.trim();
  if (line.length() == 0) return;

  if (line == "HELP" || line == "help") {
    Serial.println("Send one line using this format:");
    Serial.println("SIGNAL|Remote Name|Protocol|DecodedValue|BitLength|FrequencyHz|RawTimingsUs");
    Serial.println("Example:");
    Serial.println("SIGNAL|Generic 433MHz Remote|EV1527|0xA1B2C3|24|433920000|450,1350,450,450,450,1350");
    Serial.println("Use 0 for FrequencyHz if unknown. Raw timings must be comma-separated.");
    Serial.println("This is serial-injected test data, not a physical RF receiver capture.");
    return;
  }

  if (line.startsWith("SIGNAL|")) {
    publishSerialSignal(line);
    return;
  }

  Serial.println("[Serial] Unknown command. Type HELP.");
}

void updateSerialInput() {
  while (Serial.available() > 0) {
    const char ch = static_cast<char>(Serial.read());

    if (ch == '\r') continue;

    if (ch == '\n') {
      processSerialLine(serialInputLine);
      serialInputLine = "";
    } else if (serialInputLine.length() < 1400) {
      serialInputLine += ch;
    } else {
      serialInputLine = "";
      Serial.println("[Serial] Input line too long; discarded.");
    }
  }
}

void captureRfSignal() {
  expireTemporarySignal();
  if (!learningActive || hasLatestSignal || !rfReceiver.available()) return;
  const unsigned long value = rfReceiver.getReceivedValue();
  const unsigned int bits = rfReceiver.getReceivedBitlength();
  const unsigned int protocol = rfReceiver.getReceivedProtocol();
  const unsigned int pulse = rfReceiver.getReceivedDelay();
  rfReceiver.resetAvailable();
  if (value == 0 || bits < 12 || bits > 32 || protocol == 0 || pulse < 100 || pulse > 1000) return;
  const uint32_t now = millis();
  if (now - lastRfCaptureAt < 350) return;
  lastRfCaptureAt = now;
  const String captureId = String("rf-") + String(now);
  latestSignalJson = "{";
  latestSignalJson += "\"available\":true,";
  latestSignalJson += "\"id\":\"" + captureId + "\",";
  latestSignalJson += "\"captureId\":\"" + captureId + "\",";
  latestSignalJson += "\"name\":\"Unlabelled capture\",";
  latestSignalJson += "\"remoteName\":\"433 MHz remote\",";
  latestSignalJson += "\"source\":\"physical_rf\",";
  latestSignalJson += "\"protocol\":\"" + String(protocol) + "\",";
  latestSignalJson += "\"frequencyHz\":433920000,";
  latestSignalJson += "\"bitLength\":" + String(bits) + ",";
  latestSignalJson += "\"value\":\"" + String(value) + "\",";
  latestSignalJson += "\"pulseLengthUs\":" + String(pulse) + ",";
  latestSignalJson += "\"rawTimingsUs\":[],";
  latestSignalJson += "\"capturedAtMs\":" + String(now) + "}";
  hasLatestSignal = true;
  latestSignalCapturedAt = now;
  Serial.println("[RF] Physical signal captured; available for 30 seconds.");
  Serial.printf("[RF] Value=%lu Bits=%u Protocol=%u Pulse=%u us\n", value, bits, protocol, pulse);
}

void transmitSignal() {
  const String body = server.arg("plain");
  // Accept standard JSON numbers and quoted numeric strings from older app builds.
  const String valueText = extractJsonValue(body, "value");
  const String bitsText = extractJsonValue(body, "bitLength");
  const String protocolText = extractJsonValue(body, "protocol");
  const String pulseText = extractJsonValue(body, "pulseLengthUs");
  if (!isUnsignedNumber(valueText) || !isUnsignedNumber(bitsText) ||
      !isUnsignedNumber(protocolText) || !isUnsignedNumber(pulseText)) {
    server.send(400, "application/json", "{\"success\":false,\"message\":\"Signal parameters must be unsigned integers.\"}");
    return;
  }
  const unsigned long value = strtoul(valueText.c_str(), nullptr, 10);
  const int bits = bitsText.toInt(), protocol = protocolText.toInt(), pulse = pulseText.toInt();
  if (value == 0 || bits < 1 || bits > 32 || protocol < 1 || protocol > 12 || pulse < 100 || pulse > 1000) {
    server.send(400, "application/json", "{\"success\":false,\"message\":\"Signal parameters are outside supported limits.\"}");
    return;
  }
  rfTransmitter.setProtocol(protocol, pulse);
  rfTransmitter.setRepeatTransmit(8);
  rfTransmitter.send(value, bits);
  Serial.printf("[RF] TX value=%lu bits=%d protocol=%d pulse=%d us\n", value, bits, protocol, pulse);
  server.send(200, "application/json", "{\"success\":true,\"message\":\"Transmission command completed; target-device acceptance is not confirmed.\"}");
}

void sendStatus() {
  expireTemporarySignal();
  String json = "{";
  json += "\"device\":\"Smart RF Remote\",";
  json += "\"firmwareVersion\":\"0.6.0\",";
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
  json += ",\"rfHardwareReady\":true";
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
  expireTemporarySignal();
  if (hasLatestSignal) {
    server.send(200, "application/json", latestSignalJson);
    clearTemporarySignal();
  } else {
    server.send(200, "application/json",
                "{\"available\":false,\"message\":\"No newly received signal is available.\"}");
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
  String remoteName = extractJsonString(body, "remoteName");
  if (remoteName.length() == 0) {
    remoteName = extractJsonString(body, "deviceName"); // Backward compatibility.
  }

  if (!isValidSignalId(id) || captureId.length() == 0 ||
      name.length() == 0 || remoteName.length() == 0) {
    server.send(400, "application/json",
                "{\"success\":false,\"message\":\"Signal id, captureId, name and remoteName are required.\"}");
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
    clearTemporarySignal();
    rfReceiver.resetAvailable();
    learningActive = true;
    Serial.println("[Learning] Started from physical button; old temporary capture cleared.");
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
  pinMode(RF_RECEIVER_DATA_PIN, INPUT);
  rfReceiver.enableReceive(digitalPinToInterrupt(RF_RECEIVER_DATA_PIN));
  rfTransmitter.enableTransmit(RF_TRANSMITTER_DATA_PIN);
  rfTransmitter.setRepeatTransmit(8);

  server.on("/api/status", HTTP_GET, sendStatus);
  server.on("/api/learning/start", HTTP_POST, []() {
    if (!setupApActive) {
      sendLearningResponse(503, "Setup Wi-Fi is not active.");
      return;
    }
    clearTemporarySignal();
    rfReceiver.resetAvailable();
    learningActive = true;
    Serial.println("[Learning] Started from Android app; old temporary capture cleared.");
    sendLearningResponse(200, "Learning mode started; awaiting signal data.");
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
  server.on("/api/signal/transmit", HTTP_POST, transmitSignal);
  server.on("/api/signals", HTTP_GET, sendSavedSignals);
  server.on("/api/signals", HTTP_POST, saveSignalRecord);
  server.on("/api/signals", HTTP_PUT, saveSignalRecord);
  server.on("/api/signals", HTTP_DELETE, deleteSignalRecord);

  server.onNotFound([]() {
    server.send(404, "application/json",
                "{\"error\":\"not_found\",\"message\":\"Endpoint not found\"}");
  });

  Serial.println();
  Serial.println("Smart RF Remote firmware v0.5.0");
  Serial.println("Hold the configuration button for 3 seconds to toggle Wi-Fi access point.");
  Serial.println("Built-in LED is ON only while the setup Wi-Fi access point is active.");
  Serial.println("Saved signal records are stored persistently in ESP32 NVS flash.");
  Serial.println("Connect PC Serial Monitor at 115200 baud; line ending = Newline.");
  Serial.println("Type HELP for the serial signal input format.");
  Serial.println("Physical RF capture enabled on GPIO27 while learning mode is active.");
  Serial.println("Decoded-code replay available through POST /api/signal/transmit on GPIO26.");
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

  updateSerialInput();
  captureRfSignal();

  delay(2);
}
