# TSI Voxel

TSI Voxel is an independent Java voxel sandbox for Android and desktop. It uses original game code, namespaced content IDs and runtime-generated pixel artwork. It is not affiliated with, endorsed by, or associated with Minecraft, Mojang Studios or Microsoft. It does not include their source code or proprietary assets.

## Development build

- App version: **0.6.11**
- Java 17 + LibGDX renderer
- Android debug APK and desktop developer JAR
- Android ABIs: arm64-v8a and armeabi-v7a
- 2048-slot GPU-adaptive runtime atlas (16/32/64px tiles) built from 64×64 runtime previews; full 512×512 HD master textures remain bundled.
- Android package includes the generated TSI HD texture pack (blocks, unique item assets, entity surface sheets and biome surfaces); the CI gate requires at least 500,000,000 PNG payload bytes and a final APK of at least 524,288,000 bytes.
- Android boot now decodes compact 64×64 runtime block previews instead of reading every 512×512 master block texture; renderer errors are surfaced in the native startup overlay.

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
- Player movement streams a 5×5 chunk area around the player; chunk meshes are created and disposed as the player explores.
- Version 4 saves store the seed and sparse block edits rather than serializing every generated terrain block. Legacy version 1-3 finite-world saves are imported into the new chunk world.
- Separate saves by dimension and game mode, including player position, inventory, environment, mobs and gamerule settings.
- In-game Bedrock-style world rules screen with 32 boolean rules, 5 integer rules and the player-waypoint setting.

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
- Dedicated persistent offhand stack with PC F-key and Android touch-button swapping; shield blocking, totem rescue, map position/biome readout and offhand block placement.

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
- Android Microsoft device-code sign-in, Xbox XSTS identity (XUID/Gamertag), Xbox People friends-list reader and an official Xbox profile shortcut for Add Friend / Follow.
- Resource-pack manifest and priority registry, safe asset-path validation and 64x32/64x64 skin metadata validation.
- Existing .tmod data-defined block extensions remain supported.

## Important limits

This is an expanded prototype, not a complete Minecraft replacement.

- The active game now uses the chunk generator for rendering, collision, raycasting, block edits, movement streaming and version 4 sparse saves. The generated coordinate range is bounded by the game's ±30,000,000 block safety limit; this is not a claim of exact Bedrock world-generation parity.
- Chunk generation uses deterministic local terrain and structure templates. Cross-chunk structure placement, lighting propagation, full biome decoration, fluid simulation and Bedrock-exact terrain/structure distributions remain unfinished.
- Version 4 save files keep a sparse list of up to 1,000,000 changed blocks in one JSON save (64 MiB safety ceiling). This is persistent chunk editing, not yet a separate region-file database or an unlimited-size storage backend.
- The in-game world-rules screen exposes the public Bedrock-style gamerule catalogue (32 booleans, 5 integer rules and playerwaypoints). Only the rules listed above with live hooks affect current gameplay; rules for absent systems such as command blocks, full fire/fluid, TNT, PvP, projectiles and mob griefing are stored but do not yet have complete behavior.
- The HD pack contains original procedural 512×512 block/entity/biome material textures and 64×64 item icons generated from the live registries. Block textures are loaded into a 64×64-per-tile GPU atlas (capacity 2048); 464px source assets are downsampled for the current renderer. These generated materials are not hand-painted art, species-specific UV models, or full block-state coverage.
- The creature catalogue remains 80+ definitions. Rendering now uses basic articulated multi-part primitive models and a procedural leg gait; these are not unique species-specific models. Detailed geometry, textures, rigged animation, navigation, boss fights and full AI remain unfinished.
- Station sessions currently retain fuel/brewing charges only in the active app process; block-entity station data is not yet included in world saves.
- Crafting/building is still a partial implementation. The live recipe screen auto-arranges ingredients from inventory into a matching 2×2 or 3×3 pattern; it does not yet expose manual drag-and-drop grid editing or recipe discovery progression. Furnace/smoker/blast-furnace processing, brewing, smithing, stonecutting, all recipes and every station UI remain incomplete.
- Placement plans carry facing/half metadata, but VoxelWorld still stores block IDs only. Door/bed states are not fully persisted or rendered. Slabs, stairs, fence connections, open/closed doors, water flow and block entity interactions remain incomplete.
- Farming, storage, furnace, brewing, enchanting and redstone are reusable core systems; not every component has a polished in-world UI or complete block update behavior.
- LAN discovery and packet handshake are implemented, but authoritative world replication, synchronized inventories/entities (including offhand), encrypted channels and internet multiplayer are not.
- Microsoft/Xbox sign-in and friends-list access are client integrations that require a developer-owned Microsoft Entra app registration, a valid public Client ID, and Xbox account privacy/service permissions. The app does not store Microsoft/Xbox access tokens. Adding a Gamertag opens the official Xbox profile so the signed-in user can complete the Add Friend / Follow action; Xbox mutual-friend status may require the other player to accept.
- Xbox friends-list integration does not itself join a Minecraft Bedrock world. Bedrock RakNet, Bedrock login/session join, Xbox multiplayer session discovery and authoritative gameplay replication are not implemented in this build.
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

Run Android account unit tests:

    gradle :app:testDebugUnitTest

Generate the original HD content pack and export the live registry manifest:

    gradle :core:exportHdContentManifest
    python -m pip install numpy Pillow
    python tools/generate_hd_content_pack.py --manifest build/hd-content-manifest.json --output assets/packs/tsi-hd-content-1.0 --minimum-bytes 500000000

The Android build verifies that pack and stores PNG files without APK-level recompression. Verify the final package with:

    python tools/verify_hd_apk.py app/build/outputs/apk/debug/app-debug.apk

Microsoft / Xbox: register a public-client app in Microsoft Entra with Personal Microsoft accounts enabled and Allow public client flows set to Yes. Copy its Application (client) ID into the app's Microsoft / Xbox button, then complete the device-code sign-in in the browser. The app keeps the Client ID and last displayed Gamertag only; Microsoft/Xbox access tokens remain in process memory. Use XBOX FRIENDS to read the Xbox People list. Add Gamertag opens that player's official Xbox profile so the account owner can complete Add Friend / Follow there. Xbox mutual-friend status requires the other player to accept the request.

Offhand controls: press **F** on desktop or tap **SWAP** on Android to exchange the selected hotbar stack with the dedicated offhand slot. Tap **USE ITEM** to raise/lower a shield, read the map position, or use a placeable offhand block. A totem in offhand activates automatically on lethal damage. The current renderer draws the offhand item in the HUD; animated first-person arm models are not yet implemented.

Build Android debug APK:

    gradle :app:assembleDebug

Build desktop developer JAR:

    gradle :desktop:jar

APK output:

    app/build/outputs/apk/debug/app-debug.apk

GitHub Actions runs core and game tests, exports the real registries, generates the HD content pack, enforces a 500 MB minimum APK size, verifies the packaged PNG payload, builds the Android debug APK and desktop JAR, and uploads an artifact named tsi-voxel-android-debug.

## Identity

TSI Voxel has its own code, naming, runtime-generated artwork and independent visual identity. Minecraft source code and proprietary assets are not included.
