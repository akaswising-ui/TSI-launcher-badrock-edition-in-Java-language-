# TSI Voxel

TSI Voxel is an independent Java voxel sandbox for Android and desktop JVM. It uses original code, namespaced content IDs and procedural artwork. It is not affiliated with, endorsed by, or associated with Minecraft, Mojang Studios or Microsoft. Minecraft source code and proprietary assets are not included.

## Development build

- App version: **0.6.5**
- Java 17, LibGDX renderer and LWJGL3 desktop backend
- Android debug APK for arm64-v8a and armeabi-v7a
- Desktop JVM install distribution, runnable on a supported desktop OS with JDK 17
- Runtime-generated block texture atlas with capacity for 2,048 registered texture tiles

## Java-inspired interface

The old prototype Bedrock-style screen layout has been replaced with an original Java-inspired GUI theme: raised grey buttons, inset slots, framed windows, a centered nine-slot hotbar and a title-screen world panorama. TSI-generated artwork is used; Minecraft logos, proprietary textures and proprietary fonts are not copied.

Current screens include the title menu, singleplayer mode selection, LAN tools, options, pause menu, world rules, death/respawn, survival and creative inventory, chest, manual crafting and workstation interfaces. Android retains touch movement/look and action controls; it does not use desktop mouse controls.

Survival inventory shows 27 storage slots, 9 hotbar slots, four armor equipment slots and a separate offhand. Press **F** on desktop to swap the selected hotbar stack with the offhand. Creative inventory has category tabs, search and paged results. Chest contents are stored per world and location.

## Gameplay systems

- **Modes:** Survival, Creative, Hardcore, Adventure and Spectator have distinct movement, damage, block interaction and inventory rules.
- **Player:** health, hunger, exhaustion, regeneration, starvation, fall damage, respawn and invulnerability.
- **Inventory:** 36 player slots, 9 hotbar slots, stack limits, armor equipment, offhand and per-stack item metadata.
- **Items:** the item model stores damage, enchantment levels and bounded custom components. Tool durability is applied when mining; weapon durability and Sharpness are applied in mob combat. Armor points reduce incoming damage and armor pieces lose durability. Not every enchantment effect is wired into gameplay.
- **Blocks:** the generated registry includes 800+ independently addressable block IDs and procedural texture tiles. Block state values include facing, multipart half, open/powered flags, waterlogging, age and fluid level. These properties are persisted, but every block does not yet have its complete behavior, collision shape or state-specific renderer.
- **Fluids:** water and lava use a bounded queued update simulation with level/falling state. This is not yet exact game fluid behavior, source regeneration or water/lava interaction parity.
- **Crafting:** manual 2×2 player and 3×3 crafting grids support shaped and shapeless recipes, offsets, mirroring, tags and transactional inventory changes. The recipe book also supports paged quick-craft results. The catalogue is expanded but not complete.
- **Stations:** furnace, blast furnace, smoker, campfire, stonecutter, brewing stand and smithing table recipes are registered in a data-driven system. The station block-entity interface has separate input slots (0–5), fuel slot (6), output slot (7) and byproduct slot (8). Processing ticks, fuel, brewing charges, active recipe and progress are saved with the world. Full recipe coverage and every station-specific rule are still incomplete.
- **Containers:** chest-like block entities have persistent slot inventories and item-stack metadata.
- **World rules:** the editable rule catalogue is persisted; only rules with corresponding live simulation hooks affect gameplay. A displayed rule is not automatically a fully implemented rule.

## World generation and storage

The world uses 16×16 horizontal chunks, vertical range Y=-64..319 and a safety border of ±30,000,000 blocks. Generation is deterministic from the world seed and includes terrain height, biome selection, cave pockets, ore layers, trees, dimension-specific terrain and structure templates. This is an independent generator, not Bedrock-exact world generation. Exact terrain distributions, lighting propagation, cross-region decoration, structure placement parity and other advanced generation rules remain unfinished.

Chunk generation runs on two bounded background workers. The game/render thread installs completed chunk data and builds OpenGL meshes; worker threads do not issue graphics calls. The world streams a 5×5 chunk area around the player and discards distant loaded meshes.

### Save format version 7

New worlds use two storage layers:

1. A small validated JSON metadata save for player state, inventory, time/weather, rules, mobs, block states, block entities and equipment.
2. Compressed binary region files for sparse chunk edits. Each region indexes 32×32 chunks; each changed chunk has a compact binary edit record. Region indexes use two generations, payload/index checksums and tombstones, with explicit compaction support.

This moves the large terrain edit list out of the JSON file, removing the old one-million-edit JSON-array ceiling from the normal world save path. JSON metadata still has a 64 MiB decoder safety limit. A single raw chunk edit payload is limited to 4 MiB, and total world size is ultimately limited by RAM, disk capacity and world-border bounds; storage is not literally unlimited.

The loader retains migration support for earlier finite-world and sparse-JSON save formats. Region files are stored under the local `saves/regions-...` directory, separated by dimension, game mode and seed. Keep that folder alongside the matching JSON metadata save when copying or backing up a world.

## Creatures

The catalogue contains passive, neutral, hostile, boss and utility creature definitions. Hostile and tamed creatures use bounded A* navigation over four-direction voxel paths, with one-block step-up, limited drops, a search budget and a target range. Passive creatures still use simpler wandering behavior.

Each creature kind has a procedural visual profile with species-dependent body proportions, palette, silhouette family and animation family (walking, running, flapping, swimming, crawling, hopping, floating or boss motion). The current renderer draws primitive articulated shapes; it is not a set of hand-authored rigged, textured models. Detailed species meshes, skeletal animation, complete pathfinding for every AI state, boss abilities and full behavior parity remain unfinished.

## Modding and multiplayer

- The independent **.tmod** data-defined block extension format remains supported.
- Full Forge and Fabric loader/runtime compatibility is not implemented. Their binary mods expect the Minecraft runtime and APIs.
- Full `.mcpack` and `.mcaddon` import, behavior/resource pack runtime, Bedrock Script API and JavaScript scripting compatibility are not implemented.
- LAN discovery uses UDP broadcast and a bounded peer directory. Discovery/join/welcome messaging exists, but authoritative world replication, synchronized inventories/entities, account authentication, encrypted multiplayer and internet play are not complete.
- TSI's packet format is independent. It is not the Bedrock RakNet protocol and does not provide authenticated Bedrock server login or Java/Bedrock cross-play.

## Desktop JVM

Requirements: 64-bit JDK 17, supported desktop OS and an OpenGL-capable GPU/driver.

Run directly from the repository root:

    gradle :desktop:run

Build a runnable desktop distribution:

    gradle :desktop:installDist

The install directory is:

    desktop/build/install/tsi-voxel/

Launch it with:

- Linux/macOS: `desktop/build/install/tsi-voxel/bin/tsi-voxel`
- Windows: `desktop/build/install/tsi-voxel/bin/tsi-voxel.bat`

Create a portable ZIP:

    gradle :desktop:distZip

The packaged application includes its JAR dependencies, but the target PC still needs JDK 17. Desktop launch is separate from Android; it does not mean an Android APK runs inside the desktop JVM.

## Android build and tests

Requirements: JDK 17, Android SDK Platform 36, Build Tools 36.0.0 and Gradle 9.6.0.

Run tests:

    gradle :core:test
    gradle :game:test

Build Android debug APK:

    gradle :app:assembleDebug

APK output:

    app/build/outputs/apk/debug/app-debug.apk

GitHub Actions runs both test suites, builds the Android debug APK, builds the desktop JAR and JVM install distribution, and uploads artifacts named `tsi-voxel-android-debug` and `tsi-voxel-desktop-jvm`.

## Verification limits

CI tests and builds do not replace physical Android QA. Touch behavior, pause/resume lifecycle, storage permissions, thermal throttling, memory pressure and sustained performance still require testing on real devices across Android versions and GPU drivers. The current code should be treated as an expanding independent voxel-game prototype, not complete parity with Minecraft Bedrock or Java Edition.
