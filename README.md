# TSI Voxel

TSI Voxel is an independent Java voxel sandbox for Android and desktop. It uses original game code, namespaced content IDs and runtime-generated pixel artwork. It is not affiliated with, endorsed by, or associated with Minecraft, Mojang Studios or Microsoft. It does not include their source code or proprietary assets.

## Development build

- App version: **0.6.2**
- Java 17 + LibGDX renderer
- Android debug APK and desktop developer JAR
- Android ABIs: arm64-v8a and armeabi-v7a
- Runtime-generated 2048-slot atlas; each registered block receives its own 16×16 procedural texture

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
- Data-driven 2×2 player and 3×3 workbench crafting with shaped and shapeless pattern matching, namespaced item tags, station tags, priority, recipe groups and atomic output-capacity checks.
- Expanded shaped recipes for planks, sticks, tools, armor, furnace, chest, doors, trapdoors, slabs, stairs, fences, rails, minecart, redstone, storage, paper, books, beds and material blocks.
- Ore block drops now convert to raw materials, coal, redstone dust, lapis, diamond, emerald and quartz instead of always returning the ore block.
- 36-slot inventory, 9-slot hotbar, item-aware stack limits and building placement validation.

## Crafting and building limits

- The live recipe screen is a recipe-book style auto-crafter. It fills a matching 2×2 or 3×3 grid from the inventory; it does not yet expose manual drag-and-drop grid slots.
- Smelting, smoking, blast-furnace processing, brewing, smithing, stonecutting, recipe unlock progression, multi-result recipes and full vanilla recipe coverage are not finished.
- Building validates free space, player collision and support for common attached blocks. Doors, beds and selected tall plants are planned as multi-block placements with facing/half metadata.
- The active world still stores integer block IDs only. Facing, open/closed state, slab/stair geometry, waterlogging, door animation and other block-state properties are not yet persisted or rendered. Placed blocks still appear as cubes.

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

- The active game renderer is still finite at **32 x 32 x 32**. A separate tested ChunkSystems core API now generates deterministic 16×384 chunks (Y=-64..319) in all three dimensions, supports negative coordinates, streams a bounded set around a target position and exports block edits. It is not yet wired into VoxelGame's renderer, collision, live saves or mob spawning, so the playable world is not infinite yet.
- Large-world lighting, full Bedrock terrain parity, all structure placements across chunk borders and legacy save migration remain unfinished.
- The renderer now generates one distinct 16×16 procedural tile for each registered block ID (atlas capacity 2048). These are unique generated pixel-art variations, not 800 hand-painted production textures or full block-state coverage.
- The creature catalogue remains 80+ definitions. Rendering now uses basic articulated multi-part primitive models and a procedural leg gait; these are not unique species-specific models. Detailed geometry, textures, rigged animation, navigation, boss fights and full AI remain unfinished.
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
