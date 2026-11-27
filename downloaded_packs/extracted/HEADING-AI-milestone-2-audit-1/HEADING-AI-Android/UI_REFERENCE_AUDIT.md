# HEADING AI — Reference UI integration audit

## Reference-driven changes in this source

- Home HUD: dark navy grid, cyan/gold reactor rings, compact HEADING/online/clock header, status caption, and the seven-item bottom control dock with the central microphone.
- Chat: reference-style compact header and model card, AI/user message avatars, quick-action chips, attachment/text/mic/send composer, and a genuine empty state until the live conversation repository provides messages. No canned sample replies are seeded.
- Remote Desktop: reference-style device rows, status pills and connect affordances, desktop viewport, device controls and the matching bottom dock. Because this source does not contain an RDP/VNC/SSH transport implementation, all device profiles remain offline and the viewport explicitly says no session is connected; no fake live desktop is shown.
- Settings: phone-width, vertically scrollable layout with API connection, Voice & Personality, Memory Core, System Permissions, Owner & Developer, then Connect With The Developer. The reference's two profile images are shipped with the app. Language, owner-voice and automation controls remain available in a collapsed Advanced Settings group so they do not displace the reference layout.
- Voice selection: the existing Gemini Live WebSocket configuration continues to receive the chosen Gemini voice name. Changing settings refreshes the active live session. Android TTS is not used as a replacement voice for Gemini responses.

## Checks performed in this environment

- Parsed all four HTML assets and their embedded CSS.
- Ran `node --check` against each inline JavaScript block.
- Checked duplicate IDs, local image/script/link references, expected Settings section order and the absence of canned chat transcript text.
- Inspected the Android JavaScript bridge targets for Home, Chat, Settings and Remote Desktop.
- Checked ZIP integrity before delivery.

## Important verification limits

- A full Android/Gradle build could not be completed because Gradle 8.9 could not be downloaded in this environment (`services.gradle.org` DNS/network unavailable).
- No on-device screenshot comparison was performed; therefore this audit does not claim pixel-perfect identity on every phone size. The assets are tuned to the supplied references, but device-side rendering should still be checked after building.
- Actual remote desktop control requires a real authorized RDP/VNC/SSH transport/bridge; the current UI does not pretend one is connected.
- Gemini audio still requires a valid API key, network connectivity and a successfully configured Gemini Live session.
