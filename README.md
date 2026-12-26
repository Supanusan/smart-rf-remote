# Smart RF Remote

ESP32-based Wi-Fi and RF remote controller for compatible existing appliances.

## Current milestone

The current firmware foundation includes:
- PlatformIO project targeting the classic ESP32 DevKit (`esp32dev`).
- A 3-second configuration-button press toggles the setup Wi-Fi access point.
- The built-in LED indicates setup Wi-Fi state: ON when the access point starts successfully, OFF when it is stopped or fails to start.
- HTTP `GET /api/status` reports firmware and setup-mode status.

RF learning/transmission and the Android application are intentionally out of scope until the setup-mode behavior is verified on hardware.

## Hardware

The initial pin assignments are provisional and must be checked against the exact DevKit board and wiring before connecting hardware:

| Function | ESP32 GPIO |
|---|---:|
| Configuration button (button to GND) | 25 |
| RF receiver DATA (reserved) | 27 |
| RF transmitter DATA (reserved) | 26 |
| Built-in LED (commonly used on classic ESP32 DevKit) | 2 |

GPIO2 is common for the built-in LED on classic ESP32 DevKit boards, but board variants differ. Confirm the board pinout; some variants use another LED pin or have no built-in LED. ESP32 GPIO is 3.3 V logic and is not 5 V tolerant. Do not connect a 5 V signal directly to a GPIO.

## Build and test

1. Install Visual Studio Code and the PlatformIO IDE extension.
2. Open the `firmware` folder as a PlatformIO project.
3. Build the `esp32dev` environment and upload it to the board.
4. Open the serial monitor at 115200 baud.
5. Hold the configuration button for approximately 3 seconds.

When the setup access point starts successfully, the built-in LED should turn ON. When setup Wi-Fi is stopped, it should turn OFF. Connect to `SmartRF-Setup` using the development password defined in `firmware/include/config.h`, then request `http://192.168.4.1/api/status`.

**Security:** Change the development access-point password in `config.h` before deployment. This milestone is a development foundation, not a production-secure product.
