# TSI Voxel roadmap

## Phase 1 — Java voxel foundation

- [x] Java 17 multi-module structure.
- [x] libGDX renderer on Android and desktop.
- [x] Local 3D block world.
- [x] Visible-face chunk mesh generation.
- [x] Basic keyboard and mobile touch controls.
- [x] Local block break/place prototype.
- [x] Java mod archive format and validation.
- [x] Android mod import flow.
- [ ] Collision, gravity, jumping, underwater movement and reliable block raycasts.
- [ ] Chunk streaming, greedy meshing, lighting, textures and save/load.

## Phase 2 — Third-party modding

- [x] JSON block definitions in .tmod archives.
- [x] Mod IDs, names, versions, block IDs and color validation.
- [ ] Resource assets and texture atlas registration.
- [ ] Items, tools, recipes, entities, loot and world-generation definitions.
- [ ] Versioned public Java mod API.
- [ ] Event hooks and a permission-limited scripting layer.
- [ ] Mod dependency resolution, load order, crash isolation and in-game mod manager.
- [ ] Starter templates and mod developer documentation.

## Phase 3 — Game systems

- [ ] Player collision and physics.
- [ ] Survival/creative modes, health, hunger and respawn.
- [ ] Inventory, hotbar, crafting and block interaction.
- [ ] Terrain generation, caves, ores, structures and biomes.
- [ ] Entities, AI, animation and sound.
- [ ] World save format, backup and migration.
- [ ] Multiplayer for TSI Voxel's own server protocol.

## Phase 4 — Bedrock server interoperability

- [ ] Implement versioned Bedrock packet schemas.
- [ ] Implement modern NetherNet/WebRTC transport and HTTP signalling.
- [ ] Integrate legitimate player authentication and identity assertions.
- [ ] Implement login and encryption state machine.
- [ ] Implement resource-pack negotiation and compatibility checks.
- [ ] Implement chunks, blocks, entities, inventory, movement and events.
- [ ] Test against real Bedrock dedicated servers for each supported version.
- [ ] Add legacy RakNet only for server/client versions that still support it.

## Compatibility boundary

A Java-written game can speak Bedrock's network protocol, but it is not automatically a full Bedrock client. Current server connectivity requires transport, identity, packet, gameplay and version compatibility—not merely matching a protocol number. The project must not claim a Bedrock server connection until an end-to-end test passes.
