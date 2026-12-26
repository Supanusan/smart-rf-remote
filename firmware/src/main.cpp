#include <Arduino.h>
#include <WiFi.h>
#include <WebServer.h>

#include "config.h"

namespace {
WebServer server(80);

bool setupApActive = false;
bool lastRawButtonState = HIGH;
bool stableButtonState = HIGH;
bool longPressHandled = false;
uint32_t lastDebounceAt = 0;
uint32_t buttonPressedAt = 0;

void sendStatus() {
  String json = "{";
  json += "\"device\":\"Smart RF Remote\",";
  json += "\"firmwareVersion\":\"0.1.1\",";
  json += "\"setupApActive\":";
  json += setupApActive ? "true" : "false";
  json += ",\"ip\":";
  json += setupApActive ? "\"192.168.4.1\"" : "null";
  json += "}";

  server.send(200, "application/json", json);
}

void startSetupAccessPoint() {
  WiFi.mode(WIFI_AP);

  if (!WiFi.softAP(WIFI_AP_SSID, WIFI_AP_PASSWORD)) {
    Serial.println("[WiFi] Failed to start setup access point.");
    digitalWrite(BUILTIN_LED_PIN, LOW);
    WiFi.mode(WIFI_OFF);
    return;
  }

  setupApActive = true;
  digitalWrite(BUILTIN_LED_PIN, HIGH);

  server.on("/api/status", HTTP_GET, sendStatus);
  server.onNotFound([]() {
    server.send(404, "application/json",
                "{\"error\":\"not_found\",\"message\":\"Endpoint not found\"}");
  });
  server.begin();

  Serial.println("[WiFi] Setup access point started.");
  Serial.print("[WiFi] SSID: ");
  Serial.println(WIFI_AP_SSID);
  Serial.print("[WiFi] IP: ");
  Serial.println(WiFi.softAPIP());
  Serial.println("[LED] Built-in LED ON (setup Wi-Fi active).");
}

void stopSetupAccessPoint() {
  server.stop();
  WiFi.softAPdisconnect(true);
  WiFi.mode(WIFI_OFF);
  setupApActive = false;
  digitalWrite(BUILTIN_LED_PIN, LOW);
  Serial.println("[WiFi] Setup access point stopped.");
  Serial.println("[LED] Built-in LED OFF (setup Wi-Fi inactive).");
}

void toggleSetupAccessPoint() {
  if (setupApActive) {
    stopSetupAccessPoint();
  } else {
    startSetupAccessPoint();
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
    toggleSetupAccessPoint();
  }
}
} // namespace

void setup() {
  Serial.begin(115200);
  delay(200);

  pinMode(CONFIG_BUTTON_PIN, INPUT_PULLUP);
  pinMode(BUILTIN_LED_PIN, OUTPUT);
  digitalWrite(BUILTIN_LED_PIN, LOW);

  // RF pins are reserved; no RF hardware is initialized in this milestone.
  Serial.println();
  Serial.println("Smart RF Remote firmware v0.1.1");
  Serial.println("Hold the configuration button for 3 seconds to toggle setup Wi-Fi.");
  Serial.println("Built-in LED indicates whether setup Wi-Fi is active.");
}

void loop() {
  updateConfigButton();

  if (setupApActive) {
    server.handleClient();
  }

  delay(5);
}
