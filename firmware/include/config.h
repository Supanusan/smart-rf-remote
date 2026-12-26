#pragma once

#include <Arduino.h>

// Provisional pin assignments for a classic ESP32 DevKit.
// Confirm these against the exact board revision before wiring.
constexpr uint8_t CONFIG_BUTTON_PIN = 25;
constexpr uint8_t RF_RECEIVER_DATA_PIN = 27;   // Reserved for RF milestone.
constexpr uint8_t RF_TRANSMITTER_DATA_PIN = 26; // Reserved for RF milestone.

// GPIO2 is commonly connected to the built-in LED on classic ESP32 DevKit boards.
// Check the board revision; some variants use a different pin or have no LED.
constexpr uint8_t BUILTIN_LED_PIN = 2;

constexpr uint32_t CONFIG_BUTTON_HOLD_MS = 3000;
constexpr uint32_t BUTTON_DEBOUNCE_MS = 40;

constexpr char WIFI_AP_SSID[] = "SmartRF-Setup";
// Development password only. Change before deployment.
constexpr char WIFI_AP_PASSWORD[] = "ChangeMe123!";
