# Prompt 05 — VISION, VOICE AND DEVICE CAPABILITIES

Before coding, verify current official Android APIs and provider docs. Implement one approved capability at a time:
1. MediaProjection with system consent, required foreground service, visible indicator and reliable stop.
2. Local OCR/frame processing before optional cloud vision.
3. STT/TTS provider interfaces and Android fallback.
4. USB Host metadata detection.
5. Network state and opt-in speed testing.
6. Thermal status only where supported.
7. Active app/window context only through permitted APIs.

Do not claim offline visual understanding unless a compatible local vision model is installed and tested. Do not claim exact device temperature if the OS does not expose it. Do not capture or inspect unrelated private app content covertly.
