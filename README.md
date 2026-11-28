# TSI Bedrock Launcher and Add-on Toolkit (Java)

A Java-first Android project for building and managing Minecraft Bedrock add-ons. It is separate from the Java Edition launcher.

## First milestone

- Create starter Behavior Pack, Resource Pack, and bundled .mcaddon projects.
- Inspect .mcpack and .mcaddon manifests without extracting untrusted archives.
- Validate pack/module UUIDs and three-part versions.
- Export packages through Android's Storage Access Framework.
- Open the installed Minecraft Bedrock app when it is available.
- Keep the portable add-on SDK in a plain Java module with unit tests.

## Compatibility boundary

The Android app and SDK are written in Java. That does **not** mean the official Bedrock game can load arbitrary Java classes as mods. Bedrock add-ons use Bedrock pack formats: JSON definitions, textures, sounds, other assets, and (where supported) the Bedrock JavaScript Script API. Generated starter packs therefore contain Bedrock-compatible files, not Java .class files.

This project does not contain Mojang/Microsoft's game client and does not replace the installed Minecraft app. It does not access another app's private storage. Exported .mcpack/.mcaddon files are saved using Android's document picker and can then be opened with Minecraft.

## Implemented in this foundation

- Java 17 Gradle multi-module project.
- Android app shell with create, inspect, and launch actions.
- Java SDK for writing starter .mcpack and .mcaddon archives.
- Bounded, read-only archive inspection with manifest validation.
- Bedrock unsigned VarInt codec primitive and unit tests.
- GitHub Actions test/build workflow with debug APK artifact.

## Not implemented yet

- Standalone Bedrock client, renderer, or gameplay engine.
- RakNet/UDP sessions, Bedrock login, Microsoft/Xbox authentication, encryption, or a complete packet state machine.
- Java runtime inside the official Bedrock game.
- Automatic installation into Minecraft's private data directory.
- Full visual editors for entities, blocks, items, animations, textures, or Script API code.

## Build

Requirements: JDK 17, Android SDK Platform 37, and Gradle 9.8.2 (or Android Studio with a compatible Gradle installation).

Run SDK tests: `gradle :core:test`

Build debug APK: `gradle :app:assembleDebug`

APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Safety

Archives are inspected without extracting files. Manifest and total uncompressed archive sizes are bounded. Minecraft version/API compatibility still needs to be checked against the target game version.
