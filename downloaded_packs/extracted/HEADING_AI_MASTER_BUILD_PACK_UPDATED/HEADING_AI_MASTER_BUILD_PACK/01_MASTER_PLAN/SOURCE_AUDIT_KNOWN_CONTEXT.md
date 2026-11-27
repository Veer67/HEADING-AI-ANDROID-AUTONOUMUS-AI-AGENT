# Known Context from Selected HEADING Archives — Verify Against Source

- The 10 Nov starter pack says it is a specification/research/AI Studio handoff, not the Android source or a compiled APK.
- The Milestone 2 archive README describes HEADING as an Android voice assistant using Gemini Live bidiGenerateContent WebSocket and an HTML Canvas orb in a transparent WebView.
- That README mentions 16 kHz mono PCM input, 24 kHz mono PCM playback, barge-in handling and proactive session renewal. Treat these as claims to verify in the actual source, not assumed facts.
- `TASK_AUTOMATION_V3.md` describes a persistent task journal and plan/act/inspect/verify workflow. Verify the implementation and tests in source.
- The same task document describes an optional read-only Termux diagnostic bridge. It is not required for this new plan and must not become an offline inference dependency.
- The milestone archive contains legacy Remote Desktop-related files. New scope excludes Remote Desktop; do not add it and do not delete legacy code during read-only audit.
- The milestone archive's notes say static checks were run but full Gradle build and real-device tests were not completed in that environment. Re-run build/tests if possible and report exact evidence.
- `CODE_PROVENANCE.md` says HEADING's own TAMCL v1.0 and third-party notices must be preserved. Review the actual license file and dependency notices before distribution.
- The AURA archive is AGPL-3.0 with separate exception/component notices. Keep clean-room reference-only; no copying/merging into HEADING.
