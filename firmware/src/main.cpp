#include <Arduino.h>
#include <WiFi.h>
#include <WebServer.h>

#include "config.h"

namespace {
WebServer server(80);

bool setupApActive = false;
bool learningActive = false;
bool lastRawButtonState = HIGH;
bool stableButtonState = HIGH;
bool longPressHandled = false;
uint32_t lastDebounceAt = 0;
uint32_t buttonPressedAt = 0;

const char *currentMode() {
  if (!setupApActive) return "normal";
  return learningActive ? "learning" : "setup";
}

void sendStatus() {
  String json = "{";
  json += "\"device\":\"Smart RF Remote\",";
  json += "\"firmwareVersion\":\"0.2.0\",";
  json += "\"mode\":\"";
  json += currentMode();
  json += "\",";
  json += "\"setupApActive\":";
  json += setupApActive ? "true" : "false";
  json += ",\"learningActive\":";
  json += learningActive ? "true" : "false";
  json += ",\"rfHardwareReady\":false";
  json += ",\"captureStatus\":\"";
  json += learningActive ? "waiting_for_rf_hardware" : "idle";
  json += "\",\"ip\":";
  json += setupApActive ? "\"192.168.4.1\"" : "null";
  json += "}";
  server.send(200, "application/json", json);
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
    digitalWrite(BUILTIN_LED_PIN, LOW);
    WiFi.mode(WIFI_OFF);
    setupApActive = false;
    learningActive = false;
    return;
  }

  setupApActive = true;
  digitalWrite(BUILTIN_LED_PIN, HIGH);

  server.begin();

  Serial.println("[WiFi] Setup access point started.");
  Serial.print("[WiFi] SSID: ");
  Serial.println(WIFI_AP_SSID);
  Serial.print("[WiFi] IP: ");
  Serial.println(WiFi.softAPIP());
  Serial.println("[LED] Built-in LED ON (setup Wi-Fi active).");
}

void stopSetupAccessPoint() {
  learningActive = false;
  server.stop();
  WiFi.softAPdisconnect(true);
  WiFi.mode(WIFI_OFF);
  setupApActive = false;
  digitalWrite(BUILTIN_LED_PIN, LOW);
  Serial.println("[WiFi] Setup access point stopped.");
  Serial.println("[LED] Built-in LED OFF (setup Wi-Fi inactive).");
}

void toggleLearningMode() {
  if (!setupApActive) {
    startSetupAccessPoint();
    if (setupApActive) {
      learningActive = true;
      Serial.println("[Learning] Started from physical button.");
    }
    return;
  }

  learningActive = !learningActive;
  Serial.println(learningActive ? "[Learning] Started from physical button."
                                : "[Learning] Stopped from physical button.");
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
    toggleLearningMode();
  }
}
} // namespace

void setup() {
  Serial.begin(115200);
  delay(200);

  pinMode(CONFIG_BUTTON_PIN, INPUT_PULLUP);
  pinMode(BUILTIN_LED_PIN, OUTPUT);
  digitalWrite(BUILTIN_LED_PIN, LOW);

  // Register routes once; the server is stopped and restarted with the AP.
  server.on("/api/status", HTTP_GET, sendStatus);
  server.on("/api/learning/start", HTTP_POST, []() {
    if (!setupApActive) {
      sendLearningResponse(503, "Setup Wi-Fi is not active.");
      return;
    }
    learningActive = true;
    Serial.println("[Learning] Started. Waiting for RF receiver hardware.");
    sendLearningResponse(200, "Learning mode started; RF hardware is not connected yet.");
  });
  server.on("/api/learning/stop", HTTP_POST, []() {
    learningActive = false;
    Serial.println("[Learning] Stopped.");
    sendLearningResponse(200, "Learning mode stopped.");
  });
  server.onNotFound([]() {
    server.send(404, "application/json",
                "{\"error\":\"not_found\",\"message\":\"Endpoint not found\"}");
  });

  Serial.println();
  Serial.println("Smart RF Remote firmware v0.2.0");
  Serial.println("Hold the configuration button for 3 seconds to start/stop learning.");
  Serial.println("The setup Wi-Fi stays active while learning mode is running.");
  Serial.println("RF capture is not available until receiver hardware is connected.");
}

void loop() {
  updateConfigButton();

  if (setupApActive) {
    server.handleClient();
  }

  delay(5);
}
