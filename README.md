# TSI Voxel

TSI Voxel is an independent Java voxel sandbox for Android and desktop. It uses original game code, namespaced content IDs and runtime-generated pixel artwork. It is not affiliated with, endorsed by, or associated with Minecraft, Mojang Studios or Microsoft. It does not include their source code or proprietary assets.

## Development build

- App version: **0.6.0**
- Java 17 + LibGDX renderer
- Android debug APK and desktop developer JAR
- Android ABIs: arm64-v8a and armeabi-v7a
- Runtime-generated 24-tile original texture atlas

## Game modes

- **Survival:** health, hunger, starter inventory, resource gathering, block placement, crafting, hostile mobs, damage and respawn.
- **Creative:** invulnerability, flight, free block placement and a paged catalogue containing the registered blocks and items.
- **Hardcore:** Survival rules with a saved permanent world lock after player death.
- **Adventure:** block breaking checks tool category; placement is restricted to an explicit allowlist.
- **Spectator:** noclip flight without mining, placing or attacking.

## World and dimensions

- Seeded Overworld biomes: plains, forest, desert, savanna, snowy plains/taiga, taiga, jungle, bamboo jungle, swamp, mangrove swamp, mountains, meadow, grove, cherry grove, badlands, ocean variants and mushroom fields.
- Cave biome selection data for normal, dripstone, lush-cave and deep-dark regions.
- Terrain height variation, water fill, cave pockets, ore layers and tree generation.
- Small template structures: villages, desert ruins, igloos, witch huts, shipwrecks, ocean monuments, mansions, coral reefs, stronghold rooms, trial chambers and ruined portals.
- Separate Nether terrain with generated fortress and bastion templates.
- End islands, obsidian pillars and End City templates.
- Persistent day/night clock and seeded clear/rain/thunder weather.
- Separate saves by dimension and game mode, with version 1 and 2 saves still readable.

## Blocks, items and crafting

- A generated registry with **800+ independently addressable block IDs**: natural blocks, ores, wood species/forms, 16 colour families, stone/building variants, functional blocks, crops, redstone components, Nether and End materials.
- Namespaced item catalogue with stack limits, wood/stone/iron/diamond/netherite tools, swords, armor, food, fuel, materials and brewing ingredients.
- Survival recipes for planks, sticks, crafting table, wood/stone/iron/diamond tools, furnace, chest, doors, torches, levers and bow.
- 36-slot inventory, 9-slot hotbar, item-aware stack limits and block drops/placement.

## Creatures

- **80+ creature definitions** across passive, neutral, hostile, boss and utility categories, including the commonly known Overworld, Nether and End creature families.
- Definitions contain temperament, health, movement and attack attributes, dimension classification, spawn eligibility, drops, breeding foods and tame foods.
- Core AI includes passive wandering, hostile chase/attack, neutral retaliation and tame follow/sit behavior.
- The current renderer uses simple coloured primitive shapes. It does not yet have a unique model, animation or complete pathfinding system for every creature.

## Automation and survival systems

- Health, hunger, exhaustion, starvation, healing, respawn and fall damage.
- Core armor mitigation, item durability, XP levels, enchanting, smelting/fuel and brewing systems.
- Crop growth/harvest, storage containers, doors and fishing loot tables.
- Redstone circuit API for wire attenuation, repeaters, comparators, observers, target pulses, lamps, doors, pistons, hoppers, dispensers, droppers and automation triggers.

## Multiplayer and community foundations

- UDP broadcast-based local network discovery and a bounded peer directory.
- Versioned TSI packet messages for discover/advertise/join/welcome, player state, block change, chat, leave and heartbeat.
- LAN screen can discover advertised peers and exchange a join/welcome handshake.
- Resource-pack manifest and priority registry, safe asset-path validation and 64x32/64x64 skin metadata validation.
- Existing .tmod data-defined block extensions remain supported.

## Important limits

This is an expanded prototype, not a complete Minecraft replacement.

- The world is still finite at **32 x 32 x 32**. Infinite chunk streaming, large world heights, advanced lighting and world-generation migration are not implemented.
- The block registry has more than 800 distinct IDs, but the current renderer still uses a 24-tile generated atlas with palette/tile reuse. This is not 800 unique finished textures or full block-state coverage.
- The full creature catalogue is defined, but the world has a small spawn budget and the creatures use simple primitive rendering. Complete models, animation, navigation, boss fights and full AI are unfinished.
- Farming, storage, furnace, brewing, enchanting and redstone are reusable core systems; not every component has a polished in-world UI or complete block update behavior.
- LAN discovery and packet handshake are implemented, but authoritative world replication, synchronized inventories/entities, encrypted channels, account authentication and internet multiplayer are not.
- The server check only reads NetherNet signalling metadata. It does not complete Bedrock login or prove compatibility with a Bedrock server.
- This independent TSI packet protocol is **not** the Bedrock protocol. Xbox/Microsoft account authentication, Bedrock packet codecs and Java/Bedrock cross-play are not implemented.
- Resource-pack and skin registries validate metadata; full ZIP import, texture replacement in the live renderer, skin-model rendering and Bedrock .mcpack/.mcaddon runtime compatibility are unfinished.
- .tmod is an independent format, not Forge/Fabric compatibility.
- CI build success does not replace real-device QA across Android versions and chipsets.

## Build

Requirements:
- JDK 17
- Android SDK Platform 36 and Build Tools 36.0.0
- Gradle 9.6.0

Run core tests:

    gradle :core:test

Run game module tests:

    gradle :game:test

Build Android debug APK:

    gradle :app:assembleDebug

Build desktop developer JAR:

    gradle :desktop:jar

APK output:

    app/build/outputs/apk/debug/app-debug.apk

GitHub Actions runs both test suites, builds the Android debug APK and desktop JAR, and uploads an artifact named tsi-voxel-android-debug.

## Identity

TSI Voxel has its own code, naming, runtime-generated artwork and independent visual identity. Minecraft source code and proprietary assets are not included.
