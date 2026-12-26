# Smart RF Remote — Android app

Native Android application built with Kotlin and Jetpack Compose. The app is primarily a **signal learning and library manager** for the ESP32. It is not an appliance ON/OFF remote and does not manually create signal codes.

## Main workflow

1. Connect the phone to the ESP32 setup Wi-Fi network, SmartRF-Setup.
2. Start learning mode from the app or hold the ESP32 hardware button for 3 seconds.
3. Press a button on a compatible existing RF remote.
4. The ESP32 receiver will capture/decode the signal when RF hardware support is integrated.
5. The app receives the signal data from the ESP32 and displays the technical details.
6. The received signal appears first as a preview only. The user must explicitly tap **Add New** to open the save form. The form asks only for the signal label and room/location. The remote name is prefilled from the signal metadata; if the ESP32 does not provide one, the app uses the generic value Remote.
7. The app sends the full record—including the received RF data and user labels—back to the ESP32.
8. The ESP32 stores the record in non-volatile flash storage. The app retrieves the library from the ESP32 and can delete saved records.

There is no manual entry of hexadecimal RF values or raw timings in the main workflow. Signal data is expected to come from the ESP32.

## Current implementation status

### Implemented in firmware 0.4.0

- Wi-Fi access point on/off state drives the built-in LED state.
- Hold the physical button for 3 seconds to toggle the Wi-Fi access point. Starting Wi-Fi from the physical button also starts learning mode.
- HTTP endpoints for status, learning control, latest signal, saved signal library, saving/updating a record, and deleting a record.
- Saved signal records are stored in ESP32 NVS flash using the built-in Preferences library.
- Maximum of 40 records in this initial NVS-backed implementation.
- Serial Monitor command t publishes clearly marked simulated test data.

### Implemented in Android app

- Connection status, Wi-Fi AP state and built-in LED state.
- Start/stop learning controls.
- Automatic polling for a newly available signal payload while connected.
- A received-signal preview that does not open the save form automatically.
- An explicit **Add New** button to open the save form.
- A save form with only signal name and room/location fields; remote name is prefilled from incoming metadata (or defaults to Remote).
- Save the complete received signal record to ESP32.
- Retrieve and display the saved ESP32 signal library.
- Delete a saved signal from ESP32 flash.
- A secondary GPIO reference screen.
- Simulated test-data control kept in a developer test section, not as the main learning workflow.

## ESP32 HTTP API

| Method | Endpoint | Purpose |
|---|---|---|
| GET | /api/status | Wi-Fi, LED, learning state and saved record count |
| POST | /api/learning/start | Start learning mode |
| POST | /api/learning/stop | Stop learning mode |
| POST | /api/wifi/stop | Stop the setup Wi-Fi access point |
| GET | /api/signal/latest | Get the latest captured/test signal payload |
| GET | /api/signals | List saved records from ESP32 flash |
| POST | /api/signals | Save a new signal record |
| PUT | /api/signals | Update an existing signal record |
| DELETE | /api/signals?id=... | Delete a saved signal record |
| POST | /api/test/signal | Publish a simulated test payload |

Signal record fields include id, captureId, name, deviceName, room, source, protocol, frequencyHz, bitLength, value, rawTimingsUs and capturedAtMs.

The signal library is owned by the ESP32. Android refreshes it from the ESP32; the app does not use its own local device/signal database as the source of truth.

## Test the current software workflow

The actual RF receiver modules have not yet been integrated, so the current firmware does not capture a physical remote. Use the simulated test data to verify the rest of the workflow:

1. Flash firmware 0.4.0 to the ESP32.
2. Hold the physical button for 3 seconds. The access point should start and the built-in LED should turn ON.
3. Connect the phone to SmartRF-Setup. Keep the phone connected to this network even if Android says it has no internet.
4. Open the app and tap Refresh status.
5. Tap Generate test signal in the developer test section, or enter the character t in the ESP32 Serial Monitor at 115200 baud.
6. The sample signal should appear in the Signal received section.
7. Wait for the received-signal preview. Tap **Add New** to open the form. Enter a signal name and room/location only; the remote name is prefilled as Remote for the test sample. Tap **Save signal to ESP32**.
8. Confirm the record appears in the ESP32 Signal Library.
9. Restart the ESP32, reconnect the phone and refresh the library. The saved record should still be present.
10. Delete the test record from the app and confirm it disappears from the library.

The test sample is marked simulated_test / TEST_ONLY. It is not a real 433 MHz capture and does not prove reception or replay of a physical remote.

## Wi-Fi and built-in LED

| Setup Wi-Fi AP | Built-in LED |
|---|---|
| ON | ON |
| OFF | OFF |

GPIO2 is still a provisional built-in LED pin for a classic ESP32-WROOM DevKit. Confirm the exact board LED pin and polarity before relying on it.

## RF hardware and limitations

GPIO25 is the configuration button, GPIO27 is the planned RF receiver DATA input, and GPIO26 is the planned transmitter DATA output. These assignments are provisional and must be checked against the exact board and modules.

When connecting a receiver whose DATA output is 5V, do not connect it directly to an ESP32 GPIO. The ESP32 GPIO is 3.3V logic and is not 5V tolerant; use an appropriate level shifter or voltage divider.

Real capture support still needs to be implemented against the purchased receiver hardware and an RF decoding strategy. Common fixed-code 433 MHz ASK/OOK remotes may be supported by suitable libraries, but compatibility is not universal. Rolling-code systems generally cannot be copied by simple fixed-code replay.

The current rfHardwareReady status is false. The signal transfer, labeling, storage and library API can be tested using simulated data, but real RF capture/transmission is not yet implemented.

## Requirements

- Android Studio with JDK 17
- Android SDK 35
- Android device or emulator running Android 8.0 (API 26) or later

Open the android directory in Android Studio and allow Gradle sync to complete.

## Security note

The ESP32 setup Wi-Fi password in the current firmware is a development password. Replace it before real-world deployment.
