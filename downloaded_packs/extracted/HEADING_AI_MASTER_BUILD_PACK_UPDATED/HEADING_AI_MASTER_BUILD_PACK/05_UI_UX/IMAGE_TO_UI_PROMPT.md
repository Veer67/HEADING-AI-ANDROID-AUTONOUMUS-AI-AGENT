# Image-to-UI Prompt for Google AI Studio

Treat the two attached HEADING UI PNGs as visual design references, not as source code and not as pixel-perfect templates. Recreate their visual language as a responsive native Android Jetpack Compose UI inside the existing HEADING project.

Preserve: dark navy background, electric-blue/cyan outlines, subtle violet accents, a central glowing energy orb with layered HUD rings, professional compact status cards, clear Home/Chat/Settings navigation, readable typography and a restrained sci-fi aesthetic.

Build a real responsive mobile layout, not a desktop dashboard shrunk to phone size. Home should prioritize the orb and a small set of useful shortcuts. Chat should prioritize readable conversation and composer. Settings should be a scrollable list of real configuration sections. Add secondary Agent Tasks, Memory Center, Device Intelligence and Model Center pages using the same design system.

Implement the orb as a reusable state-driven Compose Canvas component, not a static image or full-screen GIF. It must support idle, listening, thinking, speaking, paused, offline and error states. Animate only while relevant and respect battery saver/reduced motion. Audio response may react to measured audio levels only.

Do not copy garbled text from generated reference images. Use accurate labels. Do not invent working features: wire controls to actual ViewModels/use cases, or mark them unavailable with a clear reason. Preserve existing working app logic and source assets. Do not introduce React, TSX, JSX, Next.js, Vue or Angular. First return a screen-by-screen design and file mapping; wait for approval before editing.
