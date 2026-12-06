# HEADING AI — 26-page UI implementation

## Working branch
`feature/heading-26-page-ui` (branched from `main`; no changes to main).

## Product constraints
- UI: HTML5, CSS3, Vanilla JavaScript, packaged as local Android WebView assets for offline rendering.
- Android platform services remain Kotlin. Keep the existing native bridge and permissions intact.
- Keep the persistent primary navigation to Home, Chat, Settings. Put feature destinations under Explore/More.
- Visual direction: dark navy surfaces, restrained cyan accents, clear hierarchy, touch-friendly controls, responsive layouts, reduced-motion support.
- Use purposeful motion and step-by-step visual onboarding; do not add decorative timers or excessive glow.
- Do not implement AURA's accidental-touch voice interruption behavior.
- Preserve existing working features. Integrate incrementally and verify native bridge contracts before replacing any screen.

## Required destinations
1. Home — Command Center
2. Chat — Main Intelligence
3. Voice Studio
4. Agent Hub
5. Workflow Studio
6. Task Manager
7. Models Hub
8. Device Intelligence
9. Offline AI Center
10. Memory Center
11. Tools & MCP Hub
12. HEADING Browser
13. Screen Context
14. Ubuntu System Agent
15. Desktop Connection
16. Desktop Agent
17. 3D Viewer
18. Projects Workspace
19. Automation & Schedule
20. Settings Home
21. AI Settings
22. Voice Settings
23. Device Settings
24. Privacy & Security
25. Notifications
26. About HEADING

## Implementation sequence
- Phase 0: inventory existing assets, Kotlin WebView entry points, JS bridge methods, permissions, and screen-specific dependencies.
- Phase 1: establish shared design tokens/components and navigation contract; migrate Home, Chat, Settings first.
- Phase 2: build feature destinations in groups (AI/agents, device/offline/memory, tools/browser/screen context, desktop, workspace/automation, settings subpages).
- Phase 3: add guided onboarding flows and motion states; all tutorials must work with local assets and explain permissions/API setup clearly.
- Phase 4: accessibility, small-screen layout, offline asset checks, WebView bridge tests, and Android regression tests.

## Acceptance checks
- All 26 destinations reachable without dead-end navigation.
- Home/Chat/Settings remain the only persistent primary tabs.
- No network dependency for rendering core UI.
- No feature claims or controls that are not wired to a real implementation; label planned/inactive capabilities honestly.
- No accidental-touch voice interruption behavior.
- Verify the existing app's Kotlin-JavaScript bridge before any bridge calls are added or changed.
