# TSI Voxel roadmap

## Implemented in development version 0.6.0

- [x] Five selectable modes: Survival, Creative, Hardcore, Adventure and Spectator.
- [x] Mode-specific movement, flight, damage, hunger, block-break and block-placement rules.
- [x] Saved Hardcore death lock and separate save paths for each mode/dimension.
- [x] Creative paged catalogue and unlimited block placement.
- [x] Generated 800+ namespaced block ID registry with wood, colour, stone, ore and functional variants.
- [x] Item-aware stack rules and wood/stone/iron/diamond/netherite equipment catalogue.
- [x] Expanded crafting recipes for starter blocks, tools, furnace, chest, door, torch, lever and bow.
- [x] 80+ creature definitions across passive, neutral, hostile, boss and utility categories.
- [x] Per-dimension creature definitions and biome-aware spawn rules.
- [x] Creature AI primitives for movement, attacks, spawn rules, taming, breeding, follow/sit behavior and drops.
- [x] Expanded biome taxonomy and cave biome sampling.
- [x] Overworld structure templates including igloos, witch huts, shipwrecks, monuments, mansions, coral reefs, stronghold rooms and trial chambers.
- [x] Nether Fortress/Bastion and End City template generation.
- [x] Persistent world clock, weather, dimensions, game mode and mob save data.
- [x] Redstone network primitives for wires, repeaters, comparators, observers, target pulses, pistons, doors, lamps, hoppers and automation triggers.
- [x] LAN UDP discovery, versioned packet codec, peer expiry and discovery/join/welcome handshake.
- [x] Resource pack manifest registry, safe asset path validation and player-skin PNG dimension validation.
- [x] Tests for block count/registry, game modes, mobs, redstone, LAN packets, community content, save compatibility and world generation.

## Still incomplete

- [ ] Infinite chunks, large world heights, seed selection UI, world options, chunk persistence and robust version migration.
- [ ] Complete biome-specific decoration, rivers, beaches, full cave carving, lush-cave vegetation, dripstone formations and deep-dark gameplay.
- [ ] Full structure blueprints and loot: large villages, strongholds, mansions, monuments, trial chambers, bastions, fortresses and End Cities.
- [ ] Full block-state and block-entity simulation: door halves, fluid flow, crop stages in the renderer, container screens and workstation screens.
- [ ] Full 800+ block art coverage; the current 24-tile atlas still reuses generated tile art and palette tints.
- [ ] Durability and enchantment state stored per inventory stack; armor slots and shield blocking in the live HUD.
- [ ] Full food effects, potion effects, status effects, brewing UI and recipe data packs.
- [ ] Redstone update order, repeaters/comparators as block entities, sticky-piston movement, observers wired to world changes, hoppers transferring actual item stacks, dispensers and real automated farm harvesting.
- [ ] Unique creature models, animations, pathfinding, group behavior, spawn caps by chunk, baby growth, tame command UI and boss encounters.
- [ ] Proper Survival death item drops and world respawn anchors; Hardcore lock UI with explicit world-deletion/export controls.
- [ ] LAN server authority, direct peer addressing, player transform replication, chat delivery, block/inventory synchronization, reconnect and network security.
- [ ] Microsoft/Xbox account authentication, Bedrock protocol codecs, encrypted Bedrock session transport and Java/Bedrock cross-play.
- [ ] Full online servers/friends/account flows.
- [ ] Resource pack ZIP import/export, texture loading/replacement, skin model rendering, behavior-pack/script runtime and .mcpack/.mcaddon compatibility.
- [ ] Full Forge/Fabric compatibility.
- [ ] Device QA, profiling and performance tests across supported Android devices.

## Compatibility and honesty notes

TSI Voxel is an independent voxel sandbox. It does not use Minecraft source code, textures, sounds or proprietary assets.

The local UDP protocol is a TSI-specific discovery and message format, not Bedrock networking. It is not yet safe for public internet play and does not synchronize the live world. The server metadata probe is not authenticated Bedrock login.

The current world size remains finite (32 x 32 x 32). The next major engine work is chunk streaming and persistence, followed by block/entity simulation and full network replication.
