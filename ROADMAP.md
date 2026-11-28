# TSI Voxel Modding Edition roadmap

## Added in this build
- [x] Original generated pixel-art texture atlas and UV-mapped block meshes.
- [x] Per-face grass top/side/bottom textures and hotbar item icons.
- [x] Additional blocks: planks, cobblestone, water, wool, coal/iron/gold ore, bricks, obsidian and bedrock.
- [x] Deterministic underground cave pockets and ore deposits.

- [x] Gravity, jumping, basic player AABB collision and fall damage.
- [x] Health, hunger, exhaustion, starvation, healing and respawn.
- [x] 36-slot inventory and 9-slot hotbar.
- [x] Block pickup and inventory-backed block placement.
- [x] Starter crafting recipes.
- [x] Sheep/cow wander AI and zombie chase/attack AI.
- [x] Melee attack and simple mob drops.
- [x] Versioned local JSON save/load for world blocks, player, inventory and mobs.
- [x] Main menu, pause, inventory, crafting, settings and server-check screens.
- [x] NetherNet /v1/join metadata capability probe.
- [x] Java tests for inventory, crafting, player stats, mob behavior, save codec and server URL validation.

## Still incomplete
- [ ] Robust capsule/AABB physics, swimming, ladders, fluids, step-up and moving-block collision.
- [ ] Full item stack UI, armor, tools durability, furnace, enchanting and recipe data packs.
- [ ] Realistic mob models, animation, pathfinding, drops/loot tables, breeding, hostile variants and AI nav.
- [ ] Infinite procedural chunks, greedy meshing, lighting, biomes, caves, structures, weather, time and save migration.
- [ ] Expanded high-resolution original texture packs, sound, particles, animation, crafting tables/furnaces and UI accessibility.
- [ ] Bedrock authenticated login, Xbox identity token, NetherNet/WebRTC offer-answer, identity assertions, encrypted channels, versioned packet codecs and multiplayer state replication.
- [ ] Bedrock .mcpack/.mcaddon behavior/resource pack compatibility and full Script API emulation.
- [ ] Java Edition Forge/Fabric compatibility; it is not provided by the current .tmod API.

## Compatibility notes
The game is written in Java, but that does not make Forge/Fabric mods compatible automatically. Bedrock add-ons also need their own pack parser, API implementation, asset pipeline and script runtime. The current `.tmod` loader is an independent starter format.

The server check only reads NetherNet metadata. It must not be described as login or multiplayer until a real session passes account authentication, WebRTC negotiation, Bedrock login and end-to-end world synchronization tests.
