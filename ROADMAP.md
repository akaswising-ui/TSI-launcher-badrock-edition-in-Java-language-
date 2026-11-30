# TSI Voxel roadmap

## Implemented in development version 0.6.6

- [x] Five selectable modes: Survival, Creative, Hardcore, Adventure and Spectator.
- [x] Mode-specific movement, flight, damage, hunger, block-break and block-placement rules.
- [x] Saved Hardcore death lock and separate save paths for each mode/dimension.
- [x] Creative paged catalogue and unlimited block placement.
- [x] Generated 800+ namespaced block ID registry with wood, colour, stone, ore and functional variants.
- [x] Separate processing recipes for furnace, blast furnace, smoker, campfire, stonecutter, brewing stand and smithing table.
- [x] Station sessions track furnace fuel ticks and brewing charges, and commit inventory inputs/outputs only after validation.
- [x] In-game station recipe screens open when aiming at the matching processing block.
- [x] Unique renderer texture slot for every block, with an original procedural 16×16 pixel-art texture (2048 atlas slots).
- [x] Item-aware stack rules and wood/stone/iron/diamond/netherite equipment catalogue.
- [x] Data-driven Java crafting engine with 2×2 player and 3×3 table grids, shaped/shapeless matching, pattern offsets/mirroring, item/station tags and inventory output-capacity transactions.
- [x] Expanded recipes for materials, 12 wood families, common stone building variants, tools, armor, furniture, utility, redstone, paper/books, rails and beds.
- [x] Generated block IDs are registered as inventory items; common ore blocks produce their raw/material drops.
- [x] Placement planning validates target space, player collision, support blocks and two-part doors/beds/tall plants.
- [x] 80+ creature definitions across passive, neutral, hostile, boss and utility categories.
- [x] Per-dimension creature definitions and biome-aware spawn rules.
- [x] Creature AI primitives for movement, attacks, spawn rules, taming, breeding, follow/sit behavior and drops.
- [x] Basic articulated creature rendering and procedural gait animation.
- [x] Expanded biome taxonomy and cave biome sampling.
- [x] Deterministic core chunk generation API for 16×384 chunks at Y=-64..319, including negative coordinates, three dimension terrain generators and bounded chunk streaming.
- [x] Sparse block-edit export/restore API for generated chunks.
- [x] Active VoxelWorld now uses the chunk generator for rendering, collision, raycasting, mining and placement.
- [x] Player-relative chunk streaming with chunk mesh creation/disposal as the player explores; negative block coordinates are supported.
- [x] Version 5 world metadata references immutable, checksummed per-chunk snapshots grouped into 32×32-chunk region directories; version 4 sparse-edit JSON saves migrate on the next successful save.
- [x] In-game Bedrock-style world gamerule screen with boolean, integer and player-waypoint settings.
- [x] Live gameplay hooks for daylight/weather cycle, mob spawning/drops, tile drops, natural regeneration, fall damage, coordinate and day display.
- [x] Overworld structure templates including igloos, witch huts, shipwrecks, monuments, mansions, coral reefs, stronghold rooms and trial chambers.
- [x] Nether Fortress/Bastion and End City template generation.
- [x] Persistent world clock, weather, dimensions, game mode and mob save data.
- [x] Redstone network primitives for wires, repeaters, comparators, observers, target pulses, pistons, doors, lamps, hoppers and automation triggers.
- [x] LAN UDP discovery, versioned packet codec, peer expiry and discovery/join/welcome handshake.
- [x] Resource pack manifest registry, safe asset path validation and player-skin PNG dimension validation.
- [x] Tests for block count/registry, game modes, mobs, redstone, LAN packets, community content, save compatibility and world generation.
- [x] Java Edition-inspired title/menu, inventory, HUD, pause, chest, crafting and workstation presentation with desktop and Android input paths.
- [x] Android title-screen `.tmod` import with provider display-name lookup, an 8 MiB copy limit, archive validation, same-directory staging and preservation of the previous working archive.
- [x] Mod reload saves the active world before rebuilding the block registry and renderer; a mod with a colliding block ID is rejected before any of its blocks are registered.
- [x] World JSON saves are written to a synced and validated temporary file, retain the last valid backup, and can recover from a missing or invalid primary save.
- [x] Chunk edit restoration now indexes edits by chunk instead of scanning every saved edit for each newly generated chunk.

## Still incomplete

- [x] Add an immutable per-chunk disk snapshot backend grouped by region coordinates, with CRC32 validation, staging-directory publication, atomic metadata switching, snapshot retention for the primary save and its .bak, and legacy JSON migration.
- [x] Generate non-spawn chunks on a bounded CPU worker pool, deduplicate queued requests, bound completed-chunk memory, discard stale results and install generated data on the render thread.
- [ ] Add seed input, world creation/options UI and configurable render distance.
- [ ] Complete biome-specific decoration, rivers, beaches, full cave carving, lush-cave vegetation, dripstone formations, deep-dark gameplay and Bedrock-equivalent terrain noise.
- [ ] Full structure blueprints and loot: large villages, strongholds, mansions, monuments, trial chambers, bastions, fortresses and End Cities.
- [ ] Persist and render block-state properties: block facing, door halves/open state, bed halves, slabs, stairs, fences, trapdoors, signs, crop states and waterlogging.
- [ ] Full block-entity simulation: fluid flow, container screens and workstation screens.
- [ ] Handcrafted block textures, face-specific texture variants, texture animation and full block-state coverage; the current per-ID 16×16 art is procedural.
- [ ] Durability and enchantment state stored per inventory stack; armor slots and shield blocking in the live HUD.
- [ ] Finish station input/fuel/output slots, processing progress, animation and byproduct handling.
- [ ] Full recipe coverage, recipe unlock/discovery progression, manual drag-and-drop grid editing, potion variants/effects, armor trims and broader station UIs.
- [ ] Full food effects, potion effects, status effects, brewing UI and recipe data packs.
- [ ] Wire the remaining gamerule settings to their matching systems: fire, drowning, freezing, TNT, mob griefing, PvP, command feedback/blocks, random ticks, sleep percentage, spawn radius and projectile/block interactions.
- [ ] Redstone update order, repeaters/comparators as block entities, sticky-piston movement, observers wired to world changes, hoppers transferring actual item stacks, dispensers and real automated farm harvesting.
- [ ] Unique species-specific creature models, rigged animations, pathfinding, group behavior, spawn caps by chunk, baby growth, tame command UI and boss encounters.
- [ ] Proper Survival death item drops and world respawn anchors; Hardcore lock UI with explicit world-deletion/export controls.
- [ ] LAN server authority, direct peer addressing, player transform replication, chat delivery, block/inventory synchronization, reconnect and network security.
- [ ] Microsoft/Xbox account authentication, Bedrock protocol codecs, encrypted Bedrock session transport and Java/Bedrock cross-play.
- [ ] Full online servers/friends/account flows.
- [ ] Full .mcpack/.mcaddon import and asset loading, resource-pack texture replacement, skin model rendering, behavior-pack execution and a supported JavaScript scripting runtime; the current archive inspector is read-only and validates manifests.
- [ ] Full Forge/Fabric compatibility.
- [ ] Device QA, profiling and performance tests across supported Android devices.

## Crafting and building limits

- The in-game crafting screen is a paginated recipe-book auto-crafter. It chooses ingredients from inventory and matches a 2×2 or 3×3 pattern; a manual drag/drop crafting grid is not yet implemented.
- The original recipe subset includes the main construction/tool chains but is not a complete recipe list for every Bedrock release.
- Block placement plans can represent facing and multi-block halves, but VoxelWorld saves only integer block IDs. State properties are not fully stored or rendered yet.

## Compatibility and honesty notes

TSI Voxel is an independent voxel sandbox. It does not use Minecraft source code, textures, sounds or proprietary assets.

The local UDP protocol is a TSI-specific discovery and message format, not Bedrock networking. It is not yet safe for public internet play and does not synchronize the live world. The server metadata probe is not authenticated Bedrock login.

The active game uses deterministic 16×384 streamed chunks (Y=-64..319). Version 5 metadata stores the world seed and a UUID reference to an immutable chunk snapshot; the snapshot stores changed blocks in CRC32-checked binary chunk files under 32×32-chunk region directories. The ±30,000,000 block coordinate safety bound remains. Legacy version 4 JSON saves are read and migrate to the chunk backend on the next successful save. The spawn chunk is generated synchronously; the remaining stream window is generated by a bounded CPU worker pool and installed on the render thread. Mesh generation itself remains on the render thread. This is not exact Bedrock world-generation parity. The Bedrock-style rules catalogue is editable and saved, but only a subset of rules has live gameplay hooks. Full block/entity simulation, Bedrock protocol compatibility and network replication remain separate unfinished projects.

- [x] Persist placed-station fuel ticks and brewing charges with validated world-save records.
- [ ] Add independent station input/fuel/output slots, active recipe state and tick-by-tick processing progress with a dedicated UI.
