# TSI Voxel

TSI Voxel is an independent Java voxel sandbox for Android and desktop. It uses original game code, namespaced content IDs and runtime-generated pixel artwork. It is not affiliated with, endorsed by, or associated with Minecraft, Mojang Studios or Microsoft. It does not include their source code or proprietary assets.

## Development build

- App version: **0.6.6**
- Java 17 + LibGDX renderer
- Android debug APK, desktop JVM launcher and desktop developer JAR
- Android ABIs: arm64-v8a and armeabi-v7a
- Runtime-generated 2048-slot atlas; each registered block receives its own 16×16 procedural texture

## Java-style interface

- The previous prototype-style screen layout has been replaced with an original Java-inspired GUI theme: raised grey buttons, inset item slots, framed windows, a centered 9-slot hotbar, and a world panorama behind the title menu. It uses TSI artwork and does not copy Minecraft's proprietary textures, logo, or font.
- Main menu, singleplayer mode selection, multiplayer/LAN tools, options, pause menu, world rules, death/respawn, survival inventory, creative inventory, chest, crafting, and workstation screens use the same interface system.
- Android exposes `.tmod` import from the title screen instead of placing a native button over gameplay. Imports are staged, size-limited, parsed before replacement, and committed without deleting the existing working archive on validation failure.
- Import-triggered registry rebuilds save the active world first. World JSON saves are written to a verified temporary file and retain a previous valid `.bak` for recovery after an interrupted or corrupt save.
- Survival inventory presents 27 storage slots, 9 hotbar slots, and a separate saved offhand slot. Press **F** to swap the selected hotbar stack with the offhand.
- Creative inventory includes category tabs, text search, paged item results, and hotbar selection.
- Chest screens show 27 container slots and the player's 36 inventory slots. Tapping a slot transfers its full stack; container contents are saved separately per world/dimension/mode.
- Crafting and workstation screens use a recipe-book layout with recipe search and paging. Station recipes currently consume required ingredients and fuel from the player's inventory; these are not yet independent input/fuel/output block-entity slots.
- Desktop controls: **WASD** move, **Space** jump, left mouse button mine, right mouse button use/place, **E** inventory, **Esc** pause/close, **1–9** select hotbar slot, **F** offhand swap, mouse wheel change hotbar slot.
- Android keeps a touch movement/look overlay and touch action buttons; this is an adaptation for mobile input rather than a copy of Java Edition's desktop mouse controls.
- Inventory, chest, and crafting screens keep the singleplayer world simulation ticking. The Game Menu pauses the world.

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
- Chunk-backed world at 16×16 blocks per chunk and Y=-64..319, generated deterministically from a saved world seed across positive and negative coordinates.
- Player movement maintains a 5×5 chunk area. The spawn chunk is prepared synchronously; remaining terrain chunks are generated on a bounded CPU worker pool and installed/meshed on the LibGDX render thread. Stale worker results are discarded, and queued/completed work is bounded.
- Version 5 saves store player/environment metadata in JSON and sparse block edits in immutable, CRC32-checked chunk files grouped under 32×32-chunk region directories. Legacy version 1-4 saves are imported or migrated on load/save.
- Separate saves by dimension and game mode, including player position, inventory, environment, mobs and gamerule settings.
- Java-style World Rules screen exposing the TSI gamerule catalogue with 32 boolean rules, 5 integer rules and the player-waypoint setting.

## Blocks, items and crafting

- A generated registry with **800+ independently addressable block IDs**: natural blocks, ores, wood species/forms, 16 colour families, stone/building variants, functional blocks, crops, redstone components, Nether and End materials.
- Namespaced item catalogue with stack limits, wood/stone/iron/diamond/netherite tools, swords, armor, food, fuel, materials and brewing ingredients.
- Java crafting engine with 2×2 player and 3×3 crafting-table grids, shaped and shapeless matching, recipe offsets/mirroring, item tags, station tags, recipe priorities and atomic inventory transactions.
- Recipe set covers basic materials, 12 wood families, slabs, stairs, doors, trapdoors, fences, gates, signs, tools, armor, furnaces, chests, rails, minecarts, redstone, paper, books, beds and building-material blocks.
- Separate Java station recipe engine for furnace, blast furnace, smoker, campfire, stonecutter, brewing stand and smithing table, including fuel ticks, brew charges and output-capacity checks.
- Aiming at a processing station before opening the recipe screen opens that station's own paginated recipe list; aiming at a crafting table enables 3×3 crafting.
- Mining common ores converts them to raw iron/gold/copper, coal, redstone dust, lapis, diamond, emerald and quartz drops.
- Block placement validates empty/replaceable cells, player collision and basic support; placement plans include two-part doors, beds and tall plants.
- 36-slot inventory, 9-slot hotbar, item-aware stack limits and block drops/placement.

## Creatures

- **80+ creature definitions** across passive, neutral, hostile, boss and utility categories, including the commonly known Overworld, Nether and End creature families.
- Definitions contain temperament, health, movement and attack attributes, dimension classification, spawn eligibility, drops, breeding foods and tame foods.
- Core AI includes passive wandering, hostile chase/attack, neutral retaliation and tame follow/sit behavior.
- The current renderer uses simple coloured primitive shapes. It does not yet have a unique model, animation or complete pathfinding system for every creature.

## Automation and survival systems

- Health, hunger, exhaustion, starvation, healing, respawn and fall damage; natural regeneration and fall damage can be controlled by world rules.
- Implemented live rule hooks include daylight/weather cycle, mob spawning and drops, tile drops, coordinates/day display and natural regeneration. Other catalogued rules are saved and editable but need their matching simulation subsystems before they affect gameplay.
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

- The active game uses deterministic chunk generation for rendering, collision, raycasting, block edits and movement streaming. Version 5 world saves point to immutable binary chunk snapshots; the metadata JSON no longer embeds the block-edit list. The generated coordinate range is bounded by the game's ±30,000,000 block safety limit; this is not a claim of exact Bedrock world-generation parity.
- Chunk generation uses deterministic local terrain and structure templates. Terrain CPU generation is asynchronous, but mesh creation remains on the render thread. Cross-chunk structure placement, lighting propagation, full biome decoration, fluid simulation and Bedrock-exact terrain/structure distributions remain unfinished.
- Version 5 stores each edited chunk in its own binary file under a region directory. A chunk file is bounded by the physical 16×384×16 block capacity and CRC32-validated. There is no global one-million-edit or 64 MiB JSON edit-list ceiling. Snapshots are staged as complete directories and become visible only when the world metadata switches to their UUID; the primary save and its backup retain independent snapshots.
- The in-game world-rules screen exposes the public Bedrock-style gamerule catalogue (32 booleans, 5 integer rules and playerwaypoints). Only the rules listed above with live hooks affect current gameplay; rules for absent systems such as command blocks, full fire/fluid, TNT, PvP, projectiles and mob griefing are stored but do not yet have complete behavior.
- The renderer now generates one distinct 16×16 procedural tile for each registered block ID (atlas capacity 2048). These are unique generated pixel-art variations, not 800 hand-painted production textures or full block-state coverage.
- The creature catalogue remains 80+ definitions. Rendering now uses basic articulated multi-part primitive models and a procedural leg gait; these are not unique species-specific models. Detailed geometry, textures, rigged animation, navigation, boss fights and full AI remain unfinished.
- Station fuel ticks and brewing charges are persisted per placed station in version 5 world saves. Independent input/fuel/output slots, recipe selection state and tick-by-tick processing progress are not yet implemented.
- Crafting/building is still a partial implementation. The live recipe screen auto-arranges ingredients from inventory into a matching 2×2 or 3×3 pattern; it does not yet expose manual drag-and-drop grid editing or recipe discovery progression. Furnace/smoker/blast-furnace processing, brewing, smithing, stonecutting, all recipes and every station UI remain incomplete.
- Placement plans carry facing/half metadata, but VoxelWorld still stores block IDs only. Door/bed states are not fully persisted or rendered. Slabs, stairs, fence connections, open/closed doors, water flow and block entity interactions remain incomplete.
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

Run the desktop game directly in a Java 17 JVM:

    gradle :desktop:run

Create a self-contained desktop application distribution with launch scripts:

    gradle :desktop:installDist

Build desktop developer JAR:

    gradle :desktop:jar

APK output:

    app/build/outputs/apk/debug/app-debug.apk

GitHub Actions runs the core/game test suites, builds the Android debug APK and desktop JAR, creates a runnable desktop JVM distribution and uploads artifacts named `tsi-voxel-android-debug` and `tsi-voxel-desktop-jvm`. The Android APK runs on Android Runtime (ART); use `:desktop:run` to launch the same Java game module in a desktop JVM.

## Identity

TSI Voxel has its own code, naming, runtime-generated artwork and independent visual identity. Minecraft source code and proprietary assets are not included.
