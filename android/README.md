# Smart RF Remote — Android app

Native Android application built with Kotlin and Jetpack Compose.

## Current milestone

- Compose dashboard and ESP32 HTTP status check at `http://192.168.4.1/api/status`
- Add appliances with a name and room
- Edit appliance names and rooms
- Delete appliances with a confirmation step
- Persist appliance list and demo toggle state locally using Android SharedPreferences
- Demo ON/OFF controls are local only; they do not transmit RF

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

## Test appliance management

1. Tap **Add**, enter an appliance name and room, then tap **Save**.
2. Use the edit icon to change its name or room.
3. Use the delete icon and confirm to remove it.
4. Toggle an appliance, close the app, and reopen it. The appliance list and demo toggle state should remain.

## Important limitations

Appliance data is stored locally on this Android device. It is not yet synchronized with ESP32 or another phone. Demo toggles do not send RF commands and do not prove the physical appliance is on or off. Real RF learning and transmission require the 433 MHz modules and a compatible remote to be tested.

The ESP32 setup Wi-Fi password in the current firmware is a development password. Replace it before real-world deployment.
