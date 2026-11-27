# HEADING AI — UI/UX Pro Max + 21st.dev design pass

## Research sources
- UI UX Pro Max (open-source design-system and UX-guideline skill): https://github.com/nextlevelbuilder/ui-ux-pro-max-skill
- 21st.dev agent skills (component search, installation, and UI review workflow): https://github.com/21st-dev/skill
- 21st.dev component library: https://21st.dev/

## Terminal download attempt
A direct `git clone --depth 1` was attempted from the terminal for both public repositories. The runtime could not resolve `github.com` (`Could not resolve host: github.com`), so a repository checkout could not be downloaded into the terminal in this session. The public repository README content was reviewed through the connected GitHub repository tool, and the relevant design principles were applied locally. This report intentionally does not claim a successful git clone or a full UI UX Pro Max CLI execution.

## Why 21st components were not copied verbatim
21st.dev's repository describes React, TypeScript, Tailwind and shadcn-style components. This app's screens are plain HTML/CSS/JavaScript loaded in Android WebView. Adding React/Tailwind solely to copy a component would increase app complexity and could break the existing Android bridge. Instead, the design pass adapts component-state patterns: clear hover/active/focus/disabled states, responsive component sizing, readable status badges, and reduced-motion support.

## Applied changes
- Added consistent accessible focus rings and clear disabled states across Home, Chat, Settings, and Remote Desktop.
- Added reduced-motion fallbacks for animation-heavy HUD visuals.
- Improved small-screen/landscape handling and safe-area padding.
- Improved chat transcript scrolling, text wrapping, input focus, and small-width header behavior.
- Improved settings card/profile link behavior while preserving the reference section order and both profile images.
- Improved remote desktop touch targets and narrow-width layout without changing honest disconnected/bridge-required behavior.
- Added a master design system and page-specific design constraints under `design-system/heading/`.

## Validation
- HTML parse, JavaScript syntax, local asset references, and ZIP integrity are checked in the final packaging step.
- Full Gradle build/device screenshot comparison is still environment-dependent; do not claim pixel-perfect identity until built and checked on the target phone.
