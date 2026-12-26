#include <Arduino.h>
#include <WiFi.h>
#include <WebServer.h>

#include "config.h"

namespace {
WebServer server(80);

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
  // This LED indicates the ESP32 setup Wi-Fi access point state.
  digitalWrite(BUILTIN_LED_PIN, wifiEnabled ? HIGH : LOW);
}

void publishTestSignal() {
  // Clearly marked test data. This is NOT a real RF capture.
  latestSignalJson = "{";
  latestSignalJson += "\"available\":true,";
  latestSignalJson += "\"id\":\"test-";
  latestSignalJson += String(millis());
  latestSignalJson += "\",";
  latestSignalJson += "\"name\":\"ESP32 Test Signal\",";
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
  Serial.println("[Signal] Published simulated test data. No RF transmission/capture occurred.");
}

void sendStatus() {
  String json = "{";
  json += "\"device\":\"Smart RF Remote\",";
  json += "\"firmwareVersion\":\"0.3.0\",";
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
                "{\"available\":false,\"message\":\"No signal data received yet.\"}");
  }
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
    // Preserve the agreed physical-button workflow: starting Wi-Fi also enters learning mode.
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

  // Register routes once; the server is started/stopped with the access point.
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
    // Stop after the HTTP response has had a chance to leave the ESP32.
    wifiStopRequested = true;
  });

  server.on("/api/signal/latest", HTTP_GET, sendLatestSignal);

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
  Serial.println("Smart RF Remote firmware v0.3.0");
  Serial.println("Hold the configuration button for 3 seconds to toggle Wi-Fi access point.");
  Serial.println("Built-in LED is ON only while the setup Wi-Fi access point is active.");
  Serial.println("Serial Monitor: enter t to publish simulated signal test data.");
  Serial.println("Real RF capture is not available until receiver hardware is connected.");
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
