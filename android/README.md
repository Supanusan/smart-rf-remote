# Smart RF Remote — Android app

Native Android application built with Kotlin and Jetpack Compose.

## Current milestone

The Android app is a **configuration and monitoring tool**, not an appliance ON/OFF remote.

- Add, edit and delete device profiles with a device name and room
- Add named RF functions to each device (labels are not RF codes)
- Persist device profiles and signal names locally using Android SharedPreferences
- Check ESP32 connection and firmware status
- Display the ESP32 Wi-Fi access point state and the corresponding built-in LED state
- Start and stop RF learning mode while connected to the ESP32
- Display the latest signal payload returned by the ESP32
- Generate clearly marked simulated test data to verify ESP32-to-app data transfer
- GPIO reference screen for a classic ESP32-WROOM DevKit

## Wi-Fi and built-in LED behavior

Firmware version 0.3.0 uses the built-in LED as the setup Wi-Fi access point indicator:

| ESP32 state | Built-in LED |
|---|---|
| Setup Wi-Fi access point ON | ON |
| Setup Wi-Fi access point OFF | OFF |

Hold the physical ESP32 button for 3 seconds to toggle the setup Wi-Fi access point. Turning it on from the physical button also starts learning mode. Turning it off stops learning mode.

When connected to SmartRF-Setup, the app can request Wi-Fi shutdown using **Turn Wi-Fi OFF**. To turn Wi-Fi back on, use the physical ESP32 button; the phone must then reconnect to SmartRF-Setup.

The app's LED state is read from the ESP32 status endpoint. GPIO2 is the provisional LED pin for a classic ESP32 DevKit and must be checked against the actual board. This firmware assumes an active-HIGH LED, matching the existing board setup.

## ESP32 HTTP endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| GET | /api/status | Wi-Fi, LED, learning and firmware status |
| POST | /api/learning/start | Start learning mode |
| POST | /api/learning/stop | Stop learning mode |
| POST | /api/wifi/stop | Stop the setup Wi-Fi access point |
| GET | /api/signal/latest | Read the latest signal payload |
| POST | /api/test/signal | Publish a simulated test payload |

The phone app reads signal data from /api/signal/latest. While the app is connected to the ESP32 access point, it polls for a new signal payload every 1.5 seconds. You can also tap **Refresh signal** to request it immediately. This uses HTTP polling rather than a true server push connection.

## Test ESP32-to-app data transfer

1. Flash firmware version 0.3.0 to the ESP32.
2. Hold the physical button for 3 seconds. The Wi-Fi access point should start and the built-in LED should turn ON.
3. Connect the Android phone to SmartRF-Setup. Keep the connection even if Android says the network has no internet.
4. Open the app and tap **Refresh status**. Confirm Wi-Fi AP and built-in LED both show ON.
5. Tap **Generate test data**. The app asks the ESP32 to publish a simulated sample, then reads it from /api/signal/latest.
6. Confirm the app displays the sample name, source, protocol, value and raw timing list.
7. Another test path: open the ESP32 Serial Monitor at 115200 baud and enter t. The ESP32 publishes the test payload; while the app is connected, it should appear automatically within about 1.5 seconds. You can also tap **Refresh signal**.
8. Tap **Turn Wi-Fi OFF**. The access point should stop and the built-in LED should turn OFF. Alternatively, hold the physical button for 3 seconds to toggle Wi-Fi off.

The test payload is explicitly marked simulated_test / TEST_ONLY. It is not a real RF capture and does not prove that an external remote was received or transmitted.

## RF hardware and signal limitations

Signal names saved under device profiles are labels/metadata only. This milestone verifies transfer of a sample JSON signal payload from the ESP32 to the Android app. It does **not** capture, decode, store, or transmit real RF signals.

When the receiver hardware is integrated, the firmware can publish decoded protocol information and/or raw pulse timings through the same /api/signal/latest response. Real RF compatibility depends on the remote's frequency, modulation, encoding and security scheme. Rolling-code remotes generally cannot be copied by simple fixed-code replay.

## Current project pin assignments

| GPIO | Planned role | Notes |
|---|---|---|
| 25 | Configuration button | INPUT_PULLUP; button connects to GND |
| 27 | RF receiver DATA | Reserved for receiver data output |
| 26 | RF transmitter DATA | Reserved for transmitter data input |
| 2 | Built-in LED | Board-dependent; confirm actual board and LED polarity |

Candidate general-purpose pins shown in the app are GPIO4, 13, 14, 16, 17, 18, 19, 21, 22, 23, 32 and 33, subject to the exact board and wiring. GPIO34, 35, 36 and 39 are input-only. GPIO6–11 are normally used by flash. GPIO0, 2, 5, 12 and 15 are strapping pins and require care.

The pin map is illustrative for a classic ESP32-WROOM DevKit. Board variants differ; check the silkscreen and board documentation before wiring. The app does not detect physical pin availability from the ESP32.

## Device data storage

Device profiles and signal labels are currently stored only on this Android device using SharedPreferences. They are not synchronized with the ESP32 or another phone. The latest signal payload is currently kept in ESP32 RAM and is lost when the ESP32 restarts.

## Requirements

- Android Studio with JDK 17
- Android SDK 35
- Android device or emulator running Android 8.0 (API 26) or later

## Open the project

Open the android directory in Android Studio and allow Gradle sync to complete.

## Security note

The ESP32 setup Wi-Fi password in the current firmware is a development password. Replace it before real-world deployment.
