# Runtime integration plan

## Why the game engine is not reimplemented here

XworldHub currently owns the launcher UI, profiles, version metadata, local content management and download orchestration. It does not yet own a working Android JVM/game process.

The practical next step is to integrate an established Android Java Edition engine rather than attempt to implement Android JVM loading, native libraries, OpenGL translation, audio, process lifecycle and touch input from scratch.

## Candidate engine

Evaluate the official Amethyst Android source:

- https://github.com/AngelAuraMC/Amethyst-Android
- It is based on Boardwalk and PojavLauncher.
- Its upstream project documents support for a broad range of Java Edition versions and Fabric/Forge modding.
- Its project license is LGPL-3.0; dependencies include components with their own licenses and notices.

PojavLauncher is another upstream reference:

- https://github.com/PojavLauncherTeam/PojavLauncher
- Its project license is LGPL-3.0.

## Integration requirements before vendoring

1. Pin an exact upstream commit or release; do not track a moving branch in production.
2. Review every submodule and bundled dependency license, including native renderers, OpenJDK builds and LWJGL compatibility layers.
3. Preserve required copyright notices and provide corresponding source/offers as required by LGPL and any other dependency licenses.
4. Build the upstream engine independently in CI first, including its NDK/native and JRE build steps.
5. Define a narrow XworldHub bridge for:
   - selected profile and game directory;
   - authenticated Minecraft account/session;
   - resolved version metadata, libraries and assets;
   - Java runtime and native library directories;
   - renderer and RAM settings;
   - game surface lifecycle and touch/keyboard/controller input;
   - stdout/stderr and exit-code reporting.
6. Only then connect the XworldHub UI to the engine and remove the current launch placeholders.

## Authentication gate

Microsoft sign-in must use a registered public client application and the official Microsoft/Xbox/Minecraft authentication sequence. The app must verify Minecraft ownership before allowing a launch. No shared credentials, token bypasses or offline-mode entitlement bypasses are acceptable.

## Current state

The current XworldHub app intentionally does not claim to launch Minecraft. It downloads version metadata, the client JAR, library artifacts and asset objects, but it does not yet provide the Android-compatible JRE/native runtime and engine bridge needed to start the game.
