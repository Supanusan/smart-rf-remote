# Smart RF Remote

ESP32-based 433 MHz RF learning and replay controller with an Android app.

## Current milestone — RF capture and decoded-code replay

Firmware v0.6.0 adds:
- Physical RF reception on GPIO27 using the RC-Switch library while learning mode is active.
- Basic noise filtering: rejects zero values, short decodes below 12 bits, unsupported bit lengths, and implausible pulse delays.
- One-shot retrieval through `GET /api/signal/latest`; a retrieved capture is cleared so the app does not repeatedly import stale data.
- Persistent signal records in ESP32 Preferences/NVS.
- Decoded-code replay through `POST /api/signal/transmit`.
- Android signal-library transmit action for saved decoded signals.
- Android capture display and saving of the decoded value, protocol, bit length and pulse length.

## Hardware pinout

The initial assignments target a classic ESP32 DevKit. Confirm your exact board pinout.

| Function | ESP32 GPIO |
|---|---:|
| Configuration button (button to GND) | 25 |
| MX-RM-5V receiver DATA | 27 (through a voltage divider if DATA can reach 5 V) |
| FS1000A transmitter DATA | 26 |
| Built-in LED | 2 (board-dependent) |

- Receiver and ESP32 must share GND.
- Transmitter and ESP32 must share GND.
- Never connect a 5 V signal directly to an ESP32 GPIO. Use a correctly wired divider or level shifter.
- Power the RF modules according to their board markings and verified module specifications.
- A quarter-wave wire for 433.92 MHz is approximately 17.3 cm, connected only to the transmitter's marked antenna pad if present.

## Build and upload firmware

1. Open the `firmware` folder in VS Code with PlatformIO.
2. Build the `esp32dev` environment. PlatformIO installs `sui77/rc-switch` from `platformio.ini`.
3. Upload to the ESP32 and open Serial Monitor at 115200 baud.
4. Hold the configuration button for 3 seconds to start the `SmartRF-Setup` access point.
5. Connect the phone to `SmartRF-Setup` and open the Android app.

## Android workflow

1. Start learning in the app.
2. Press the button on your existing 433 MHz remote.
3. Tap **Retrieve Signal**.
4. Review the decoded value, protocol, bit length and pulse length.
5. Save the signal with its name and room.
6. Use **Transmit signal** on its saved card to request replay through the FS1000A.

## API

- `GET /api/status` — connection, learning and RF readiness status.
- `POST /api/learning/start` and `POST /api/learning/stop` — control capture mode.
- `GET /api/signal/latest` — retrieve one pending physical capture.
- `POST /api/signals` — save a signal record.
- `GET /api/signals` — list saved records.
- `DELETE /api/signals?id=<id>` — delete a saved record.
- `POST /api/signal/transmit` — transmit a decoded signal.

Transmit request example:

```json
{
  "value": "11242689",
  "bitLength": "24",
  "protocol": "1",
  "pulseLengthUs": "350"
}
```

## Important limitations

- This milestone captures RC-Switch decoded fixed-code signals, not the complete raw pulse waveform.
- The firmware currently assumes a 433.92 MHz RF module. The receiver/transmitter hardware itself does not provide software frequency agility.
- A successful HTTP response means the ESP32 completed the transmit command; it does not prove the target appliance accepted the signal.
- Rolling-code remotes, unsupported protocols, different frequencies, and devices requiring additional timing or framing may not replay.
- Manual entries without bit length/protocol/pulse data cannot be transmitted.
- The current JSON field extraction is intentionally lightweight and should be hardened before production.
- Test only with devices you own or are authorized to control.

## Security

Change the development access-point password in `firmware/include/config.h` before deployment. This is a hardware-development milestone, not a production-secure product.
