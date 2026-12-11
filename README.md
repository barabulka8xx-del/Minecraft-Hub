# XworldHub

Android launcher project for Minecraft: Java Edition. The app is landscape-first and uses Jetpack Compose.

## Current implementation

- Official Mojang version manifest: releases, snapshots, old beta and alpha entries.
- Version metadata and client JAR download with SHA-1 and file-size checks.
- Library artifact and asset-index/object downloads for a selected version.
- Installed-version list and safe removal of a version's own folder.
- Local profiles with separate profile folders and per-profile Minecraft version selection.
- Local worlds list, ZIP world import with path traversal protection, and ZIP backup creation/restoration with an automatic safety snapshot.
- Import of mod JARs, resource packs and shader packs through Android's document picker.
- Enable/disable mod files by renaming them with a `.disabled` suffix.
- Modrinth mod search and compatible version download for Fabric, Forge, NeoForge and Quilt.
- Modrinth modpack search and `.mrpack` extraction into a separate modpack folder.
- Persisted launcher settings and a local crash/diagnostic log viewer.
- Landscape orientation and dark Compose interface.

## Important limitations

This is an active development build, not yet a complete playable launcher.

- Microsoft OAuth and Minecraft entitlement checks are not connected. The sign-in control is intentionally disabled rather than pretending to authenticate.
- Downloaded client, libraries and assets are not sufficient by themselves to launch Java Edition on Android.
- A compatible Android Java runtime, native-library extraction/patching, renderer integration, game process lifecycle and input bridge are still required.
- Modrinth mods are currently downloaded into the launcher's shared mods folder. Modpack archives are extracted separately; automatic profile binding and loader installation are not complete.
- Settings are saved locally, but RAM/renderer/graphics values are not yet applied to a running game process.
- The launcher currently stores game data in app-private storage. SAF import is available for individual mod/pack files and ZIP worlds.

## Build

The GitHub Actions workflow builds a debug APK:

1. Open the repository's **Actions** tab.
2. Select the latest **Build XworldHub APK** workflow run.
3. Download the **XworldHub-APK** artifact after the run succeeds.

The project uses Android Gradle Plugin 8.9.2, Gradle 8.11.1, Kotlin 2.0.21, Java 17 and compile SDK 35.

## Application

- Application ID: `com.xworldhub.launcher`
- Minimum Android: API 26 (Android 8.0)
- Orientation: landscape
