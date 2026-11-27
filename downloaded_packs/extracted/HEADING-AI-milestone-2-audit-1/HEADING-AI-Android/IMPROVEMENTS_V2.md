# HEADING AI UI Improvement Pass 2

## Changes
- Removed example private-network IP addresses from the Remote Desktop screen. The app no longer implies that a specific Windows/Linux/VNC host is configured.
- Separated remote-desktop status from Gemini assistant status. A Gemini Live session being online must not make Remote Desktop appear connected.
- Added an accessible in-page feedback message when remote actions are unavailable in a browser preview without the Android bridge.
- Added clearer remote-transport requirements and retained disabled/unavailable control messaging until a real RDP/VNC/SSH transport exists.
- Preserved the existing project structure, screen layouts, assets, Android package, and native bridge contracts.

## Known limitation
This pass improves UI honesty and interaction feedback; it does not add an RDP, VNC, or SSH transport implementation. Remote desktop streaming and keyboard/mouse control still require a real transport client/bridge. A Gradle/device build was not run as part of this pass.
