# TSI Voxel roadmap

## Implemented in development version 0.6.2

- [x] Five selectable modes: Survival, Creative, Hardcore, Adventure and Spectator.
- [x] Mode-specific movement, flight, damage, hunger, block-break and block-placement rules.
- [x] Saved Hardcore death lock and separate save paths for each mode/dimension.
- [x] Creative paged catalogue and unlimited block placement.
- [x] Generated 800+ namespaced block ID registry with wood, colour, stone, ore and functional variants.
- [x] Unique renderer texture slot for every block, with an original procedural 16×16 pixel-art texture (2048 atlas slots).
- [x] Item-aware stack rules and wood/stone/iron/diamond/netherite equipment catalogue.
- [x] 2×2 player and 3×3 workbench crafting grid matcher for shaped and shapeless recipes.
- [x] Item tags, station tags, recipe priority/group metadata and transactional inventory crafting with output-space validation.
- [x] Expanded shaped recipes for tools, armor, furniture/building pieces, rail, minecart, material blocks, paper, books, bed and redstone.
- [x] Ore drop conversion for coal, raw metals, redstone dust, lapis, diamond, emerald and quartz.
- [x] Placement validation for target replacement, player collision, support blocks, door/bed/tall-plant multi-block plans.
- [x] 80+ creature definitions across passive, neutral, hostile, boss and utility categories.
- [x] Per-dimension creature definitions and biome-aware spawn rules.
- [x] Creature AI primitives for movement, attacks, spawn rules, taming, breeding, follow/sit behavior and drops.
- [x] Basic articulated creature rendering and procedural gait animation.
- [x] Expanded biome taxonomy and cave biome sampling.
- [x] Deterministic core chunk generation API for 16×384 chunks at Y=-64..319, including negative coordinates, three dimension terrain generators and bounded chunk streaming.
- [x] Sparse block-edit export/restore API for generated chunks.
- [x] Overworld structure templates including igloos, witch huts, shipwrecks, monuments, mansions, coral reefs, stronghold rooms and trial chambers.
- [x] Nether Fortress/Bastion and End City template generation.
- [x] Persistent world clock, weather, dimensions, game mode and mob save data.
- [x] Redstone network primitives for wires, repeaters, comparators, observers, target pulses, pistons, doors, lamps, hoppers and automation triggers.
- [x] LAN UDP discovery, versioned packet codec, peer expiry and discovery/join/welcome handshake.
- [x] Resource pack manifest registry, safe asset path validation and player-skin PNG dimension validation.
- [x] Tests for block count/registry, game modes, mobs, redstone, LAN packets, community content, save compatibility and world generation.

## Still incomplete

- [ ] Integrate ChunkSystems with the active VoxelGame renderer, collision, player/mob spawning and on-disk chunk saves; add seed-selection UI, world options and migration.
- [ ] Complete biome-specific decoration, rivers, beaches, full cave carving, lush-cave vegetation, dripstone formations and deep-dark gameplay.
- [ ] Full structure blueprints and loot: large villages, strongholds, mansions, monuments, trial chambers, bastions, fortresses and End Cities.
- [ ] Persist and render block-state properties: orientation, door upper/lower state, open/closed doors, bed facing/parts, slabs, stairs, fences, trapdoors, crop stages and waterlogging.
- [ ] Full block-entity simulation: fluid flow, container screens and workstation screens.
- [ ] Handcrafted block textures, face-specific texture variants, texture animation and full block-state coverage; the current per-ID 16×16 art is procedural.
- [ ] Durability and enchantment state stored per inventory stack; armor slots and shield blocking in the live HUD.
- [ ] Furnace/smoker/blast-furnace processing, brewing, smithing, stonecutter, recipe unlocks, recipe-book filters, manual grid editing and full recipe coverage.
- [ ] Full food effects, potion effects, status effects, brewing UI and recipe data packs.
- [ ] Redstone update order, repeaters/comparators as block entities, sticky-piston movement, observers wired to world changes, hoppers transferring actual item stacks, dispensers and real automated farm harvesting.
- [ ] Unique species-specific creature models, rigged animations, pathfinding, group behavior, spawn caps by chunk, baby growth, tame command UI and boss encounters.
- [ ] Proper Survival death item drops and world respawn anchors; Hardcore lock UI with explicit world-deletion/export controls.
- [ ] LAN server authority, direct peer addressing, player transform replication, chat delivery, block/inventory synchronization, reconnect and network security.
- [ ] Microsoft/Xbox account authentication, Bedrock protocol codecs, encrypted Bedrock session transport and Java/Bedrock cross-play.
- [ ] Full online servers/friends/account flows.
- [ ] Resource pack ZIP import/export, texture loading/replacement, skin model rendering, behavior-pack/script runtime and .mcpack/.mcaddon compatibility.
- [ ] Full Forge/Fabric compatibility.
- [ ] Device QA, profiling and performance tests across supported Android devices.

## Crafting and building limits

- The live crafting screen auto-arranges ingredients from inventory into a matching 2×2 or 3×3 pattern. It is not yet a manual drag-and-drop grid.
- Current output recipes cover common building and tool chains, not every recipe from every Bedrock game release.
- Placement plans include facing and upper/lower or foot/head metadata, but the active world currently writes block IDs only. Those states are not saved or rendered; the door/bed parts are therefore prototype cube placements rather than fully animated block entities.

## Compatibility and honesty notes

TSI Voxel is an independent voxel sandbox. It does not use Minecraft source code, textures, sounds or proprietary assets.

The local UDP protocol is a TSI-specific discovery and message format, not Bedrock networking. It is not yet safe for public internet play and does not synchronize the live world. The server metadata probe is not authenticated Bedrock login.

The active game world remains finite (32 x 32 x 32). A deterministic 16×384 chunk generator/manager now exists in the core SDK, but it is not yet connected to the live renderer, collision or disk save path. The next major engine work is that integration, then block/entity simulation and full network replication.
