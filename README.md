# Smart RF Remote

ESP32-based Wi-Fi and RF remote controller for compatible existing appliances.

## Current milestone

Milestone 1 establishes the ESP32 firmware foundation:
- PlatformIO project targeting the classic ESP32 DevKit (`esp32dev`).
- A 3-second configuration-button press toggles the setup Wi-Fi access point.
- HTTP `GET /api/status` reports firmware and setup-mode status.

RF learning/transmission and the Android application are intentionally out of scope for this milestone.

## Hardware

The initial pin assignments are provisional and must be checked against the exact DevKit board and wiring before connecting hardware:

| Function | ESP32 GPIO |
|---|---:|
| Configuration button (button to GND) | 25 |
| RF receiver DATA (reserved) | 27 |
| RF transmitter DATA (reserved) | 26 |

ESP32 GPIO is 3.3 V logic and is not 5 V tolerant. Do not connect a 5 V signal directly to a GPIO.

## Build

1. Install Visual Studio Code and the PlatformIO IDE extension.
2. Open the `firmware` folder as a PlatformIO project.
3. Build the `esp32dev` environment and upload it to the board.
4. Open the serial monitor at 115200 baud.

Hold the configuration button for approximately 3 seconds to enable or disable the setup access point. When enabled, connect to `SmartRF-Setup` using the development password defined in `firmware/include/config.h`, then request `http://192.168.4.1/api/status`.

**Security:** Change the development access-point password in `config.h` before deployment. This milestone is a development foundation, not a production-secure product.

## Verification status

The source has not yet been compiled against a local PlatformIO toolchain or tested on physical hardware. Verify the exact board revision, button wiring, access-point behavior, and HTTP endpoint on the target device before proceeding to RF integration.
