# Device Intelligence — USB, Thermal, Hardware and Network

## USB Center
- Listen for USB attach/detach using supported Android USB APIs.
- List device name/class/vendor/product identifiers only when exposed.
- Ask Android USB permission before opening/accessing a device.
- Distinguish device detection from actual read/write/keyboard/mouse/audio support.
- Show connection state, permission state, supported interface and last-seen time.
- Handle unplug during operation and revoke resources safely.

## Temperature and thermal state
- Battery temperature may be available through battery status intents; convert units correctly and label source/time.
- Use PowerManager thermal status where available for system thermal pressure.
- CPU/GPU temperature is not universally exposed to third-party apps. Only show a numeric CPU/GPU reading if a supported public/vendor API is actually available and validated. Otherwise show `Unavailable on this device`.
- Do not scrape protected sysfs nodes, require root, or invent values.
- Display warning based on supported thermal status, not a guessed temperature threshold alone.

## Battery and hardware
- Battery percentage, charging state and battery health/status only as exposed by supported APIs.
- RAM/storage and device/OS/ABI details through public APIs.
- CPU core count/architecture may be shown when safely discoverable; avoid claims about current clock speed unless measured through a supported API.
- Every metric includes source, unit, timestamp and status.

## Network monitor vs speed test
Passive monitor:
- Device network type/connectivity.
- Traffic rate calculated from supported byte counters over a measured interval.
- Label as device traffic, not maximum internet speed.

Active speed test:
- User taps Start.
- Explain approximate data use and selected test endpoint.
- Measure download/upload throughput with bounded payloads, ping/latency and jitter only if endpoint supports it.
- Record server, timestamp, network type, duration and bytes.
- Use TLS, timeouts, cancellation and no silent background tests.
- Do not claim ISP-grade accuracy or run huge tests by default.

## UI states
`MEASURED`, `ESTIMATED`, `UNAVAILABLE`, `UNSUPPORTED`, `PERMISSION_REQUIRED`, `TESTING`, `ERROR`. A missing sensor must never be rendered as 0.0°C or a fabricated number.

## Acceptance tests
- USB plug/unplug; denied permission; unsupported device; reconnect.
- Battery/thermal unavailable cases.
- Network test on Wi-Fi and mobile data; cancel mid-test; timeout; endpoint failure; data-use disclosure.
- Compare passive traffic rate against OS/network counters.
- Verify all displayed numbers have a real source and timestamp.
