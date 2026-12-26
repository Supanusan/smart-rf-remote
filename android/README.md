# Smart RF Remote — Android app

Native Android application built with Kotlin and Jetpack Compose.

## Current milestone

- Compose dashboard scaffold
- Sample appliance cards
- Local demo toggles (no RF transmission)
- HTTP status check for the ESP32 at `http://192.168.4.1/api/status`

## Requirements

- Android Studio with JDK 17
- Android SDK 35
- Android device or emulator running Android 8.0 (API 26) or later

## Open the project

Open the `android` directory in Android Studio and allow Gradle sync to complete.

## Test ESP32 connection

1. Hold the ESP32 configuration button for 3 seconds.
2. Connect the Android phone to the `SmartRF-Setup` Wi-Fi network.
3. Keep the phone connected even if Android reports that the network has no internet.
4. Open the app and tap **Check ESP32 connection**.

The phone must be connected to the ESP32 access point for the local status request to work.

## Important limitations

The appliance cards currently use local in-memory demo state. They do not send RF commands and their state resets when the app restarts. Real RF learning and transmission require the 433 MHz modules and a compatible fixed-code remote to be tested.

The ESP32 setup Wi-Fi password in the current firmware is a development password. Replace it before real-world deployment.
