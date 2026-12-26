# Smart RF Remote — Android app

Native Android application built with Kotlin and Jetpack Compose.

## Current milestone

The Android app is a **configuration tool**, not a remote-control interface. It does not provide appliance ON/OFF controls.

- Compose dashboard and ESP32 HTTP status check at `http://192.168.4.1/api/status`
- Add, edit and delete device profiles with a device name and room
- Add named RF functions to each device (for example: Power, Speed 1, Speed 2, Light)
- Persist device profiles and signal names locally using Android SharedPreferences
- GPIO reference screen for a classic ESP32-WROOM DevKit, including project pin assignments, candidate GPIOs, input-only pins and boot-strapping cautions

## Current project pin assignments

| GPIO | Planned role | Notes |
|---|---|---|
| 25 | Configuration button | INPUT_PULLUP; button connects to GND |
| 27 | RF receiver DATA | Reserved for receiver data output |
| 26 | RF transmitter DATA | Reserved for transmitter data input |
| 2 | Built-in LED | Board-dependent; verify the actual board |

Candidate general-purpose pins shown in the app are GPIO4, 13, 14, 16, 17, 18, 19, 21, 22, 23, 32 and 33, subject to the exact board and wiring. GPIO34, 35, 36 and 39 are input-only. GPIO6–11 are normally used by flash. GPIO0, 2, 5, 12 and 15 are strapping pins and require care.

The pin map is illustrative for a classic ESP32-WROOM DevKit. Board variants differ; check the silkscreen and the board documentation before wiring. The app does not detect physical pin availability from the ESP32.

## RF status and limitations

Signal names saved in the app are labels/metadata only. The app does **not** capture, decode, store or transmit RF codes yet. Actual RF learning and transmission require compatible receiver/transmitter modules, a compatible remote, and hardware testing. GPIO assignments in the app are a reference, not a live pin configuration sent to the ESP32.

Device data is currently stored only on this Android device; it is not synchronized with the ESP32 or another phone.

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

## Test device and signal setup

1. Tap **Add**, enter a device name and room.
2. Enter signal labels separated by commas, for example: `Power, Speed 1, Speed 2, Light`.
3. Save the device. Use the edit icon to change its details and signal labels.
4. Use the delete icon to remove a device.
5. Close and reopen the app; the saved device profiles should remain.

Remember: these signal entries are names only until RF capture/transmission is implemented and tested.

## Security note

The ESP32 setup Wi-Fi password in the current firmware is a development password. Replace it before real-world deployment.
