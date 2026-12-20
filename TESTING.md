# Two-phone test plan

PHONE A runs Bluetooth Lab. PHONE B runs a BLE client such as nRF Connect (or any authorized test client).

| # | Step | Expected result |
|---|------|-----------------|
| 1 | A: open app, deny then grant permissions | Banner shows until granted; log shows PERMISSION events |
| 2 | A: Dashboard > START ADVERTISING | Status STARTING, then ADVERTISING only after the log shows ADVERTISING STARTED; ring pulses |
| 3 | B: scan | Device appears with the configured name; service UUID visible in advertisement |
| 4 | B: connect (A log: CLIENT CONNECTED) | A shows 1 client on Dashboard and Monitor; no pairing prompt is expected |
| 5 | B: discover services | Lab Test Service with 3 characteristics |
| 6 | B: read Temperature / Battery / Status | 24.5 / 85 / READY; A log shows CHARACTERISTIC READ |
| 7 | B: write "BUSY" to Device status | A log CHARACTERISTIC WRITE; GATT Lab shows BUSY; write to Temperature is refused (WRITE DENIED) |
| 8 | B: enable notifications on Temperature; A: GATT Lab, set 26.0, SET + NOTIFY | B receives the notification; A log shows SUBSCRIBED and NOTIFICATION |
| 9 | B: disconnect | A log CLIENT DISCONNECTED, connection state returns to none |
| 10 | A: STOP ADVERTISING | Pulse stops, B no longer sees the device, GATT SERVER CLOSED logged, adapter name restored |
| 11 | A: start, then turn Bluetooth off in system UI | Session terminated with a warning; turn on and start again works |
| 12 | A: set max clients = 1, connect two clients | Second is rejected (log warning) |
| 13 | A: add a second 128-bit UUID to advertised list | Blocking error about 31-byte packet; Start refused |
| 14 | A: Monitor: Pause, generate events, Resume; Export Log | Display freezes while events keep recording; share sheet contains the log |
| 15 | A: Settings > advertising timeout 1 min, start | Advertising stops after about 1 min with a log entry |

Run on real hardware only. Record phone model and Android version for each run; advertising limits vary by chipset.
