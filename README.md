# TSI Voxel

TSI Voxel is an independent Java voxel sandbox for Android and desktop development. It uses original code and runtime-generated pixel textures. It is not affiliated with, endorsed by, or associated with Minecraft, Mojang Studios, or Microsoft, and it does not include Minecraft source code or proprietary game assets.

## Current build

- App version: 0.5.1
- Java 17 + LibGDX voxel renderer
- Android APK and desktop developer target
- Original 16x16 tile artwork generated at runtime
- Android ABIs: arm64-v8a and armeabi-v7a

## Implemented game foundations

### World and dimensions
- Overworld, Nether and End terrain generators with separate local save files and a dimension-switch control.
- Seeded biome sampling: plains, forest, desert, savanna, snowy plains, jungle, swamp, mountains, ocean and deep ocean.
- Height variation, water fill, cave pockets and layered ore placement.
- Starter structure templates for small villages, desert ruins, ocean ruins, ruined portals and mine supports.
- Nether netherrack caverns, lava pockets, quartz and glowstone.
- End stone islands and obsidian pillars.
- Persistent day/night clock, seeded weather cycle, rain/thunder state and per-dimension save state.

### Blocks and items
- Expanded original block registry: terrain, stone variants, ores, water/lava, crops, glass, doors, chests, crafting/furnace stations, redstone parts, Nether and End materials.
- Namespaced item catalogue with categories, stack limits, durability, mining speed, food values, fuel values, armor and weapon attributes.
- 36-slot player inventory and 9-slot hotbar.
- Data-defined TSI block extensions using the independent tmod format.

### Survival and crafting
- Player health, hunger, exhaustion, regeneration, starvation, fall damage and respawn.
- Starter recipes, mining, block drops, placement, melee combat and food consumption.
- Core services for equipment, armor damage reduction, item durability, XP levels, enchantments, smelting, brewing and fuel.
- Core services for crop growth/harvest, chest storage, door state, redstone signal attenuation and fishing loot.

### Creatures
- Existing in-world prototype: sheep, cows and zombies with simple movement, attacks and drops.
- Additional creature catalogue and simulation APIs for passive, neutral, hostile and boss types, including spawn rules, taming, breeding, follow/sit behavior and drops.

### Menus and saves
- Main menu, pause, settings, inventory, crafting and server-check screens.
- Versioned local world saves preserve blocks, player state, inventory, mobs, day/time and weather.
- Version 1 world saves remain readable after the version 2 environment-save update.

## Compatibility status and limits

This is a playable prototype foundation, not a complete Minecraft replacement.

- The current world is a finite 32 x 32 x 32 voxel area. Infinite chunk streaming, large-scale structures, advanced lighting and world migration remain incomplete.
- The new item, farming, redstone, furnace, brewing, enchanting and expanded creature systems have tested core APIs, but not every system is connected to a finished in-game screen or full block interaction.
- The in-world mob renderer and spawn loop still use a small subset of the creature catalogue. Boss encounters, full pathfinding, detailed animations, full loot tables and advanced neutral behavior remain incomplete.
- The Bedrock screen only probes a server's NetherNet metadata endpoint. It does not yet perform Xbox/Microsoft account authentication, WebRTC session setup, Bedrock login, packet translation or multiplayer world synchronization.
- The tmod mod loader is an independent format. It is not Forge/Fabric compatibility or complete Bedrock mcpack/mcaddon runtime compatibility.
- Device testing is still required after the CI APK build. A successful source commit does not prove the APK has built or that it runs correctly on every phone.

## Build

Requirements:
- JDK 17
- Android SDK Platform 36 and Build Tools 36.0.0
- Gradle 9.6.0
- Android NDK/SDK components installed by Android Studio as required by the LibGDX Android backend

Run the core tests:

    gradle :core:test

Build the Android debug APK:

    gradle :app:assembleDebug

Build the desktop developer JAR:

    gradle :desktop:jar

APK output:

    app/build/outputs/apk/debug/app-debug.apk

GitHub Actions runs the core test suite, Android debug build and desktop JAR build. The Android debug artifact is named tsi-voxel-android-debug.

## Project identity

TSI Voxel has its own code, namespaced content IDs, generated textures and independent visual identity. Minecraft names and assets are not included.
