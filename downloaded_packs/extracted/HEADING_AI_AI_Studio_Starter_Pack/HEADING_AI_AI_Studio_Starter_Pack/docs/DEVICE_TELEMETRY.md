# Device, Network & Context Awareness

## Wi-Fi / internet bridge
Distinguish:
- Wi-Fi connected.
- Network has internet capability.
- DNS/HTTP endpoint reachable.
- Latency to a named endpoint.
- Measured download/upload throughput.

Android NetworkCapabilities is not a speed-test API. A speed test requires controlled transfer to a test endpoint/provider and consumes user data. Show test size, timestamp, endpoint and approximate measurement. Never run repeated background tests without consent.

## Temperature / thermal information
Android devices do not necessarily expose a safe, public API for exact CPU/battery temperature to ordinary apps. PowerManager thermal status can provide thermal severity/status, not necessarily degrees Celsius. Use only supported documented APIs or manufacturer-exposed sensors with permission. If exact temperature is unavailable, show “Not exposed by device” rather than inventing a number.

## Active app/window context
Android app usage access and accessibility have restrictions and do not provide unrestricted inspection of every app's private internal state. On desktop, a paired companion may report active window metadata under explicit permission. File inspection must be user-authorized and scoped.

## Context panel
Show:
- Active device.
- Active app/window if available.
- Current capture/inspection state.
- Source of information.
- Last updated time.
- Whether content is local or sent to cloud.
- Pause/stop control.

Do not implement covert surveillance, hidden activity tracking or keylogging.
