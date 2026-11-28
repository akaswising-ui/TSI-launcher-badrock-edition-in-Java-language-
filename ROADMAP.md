# TSI Voxel roadmap

## Implemented in the current 0.5.1 development branch

- [x] Original runtime-generated pixel-art texture atlas and UV-mapped chunk meshes.
- [x] Expanded block registry for ores, stone variants, fluids, crops, doors, containers, stations, redstone components and dimension materials.
- [x] Seeded biome sampling for plains, forest, desert, savanna, snowy plains, jungle, swamp, mountains, ocean and deep ocean.
- [x] Finite Overworld terrain with height variation, water, cave pockets, ore layers, vegetation and starter structure templates.
- [x] Separate Nether cavern/lava/ore generator and End island/obsidian-pillar generator.
- [x] In-game dimension switching and separate local saves for Overworld, Nether and End.
- [x] Persistent day/night clock and seeded clear/rain/thunder cycle.
- [x] Health, hunger, exhaustion, starvation, healing, respawn and fall damage.
- [x] 36-slot inventory and 9-slot hotbar, block drops/placement and starter crafting.
- [x] Item catalogue for blocks, tools, weapons, armor, food, crops, ores, materials and utilities.
- [x] Core equipment/armor mitigation, durability, XP and enchantment APIs.
- [x] Core furnace/smelting/fuel and brewing APIs.
- [x] Core crop growth/harvest, container storage, door state, redstone attenuation and fishing APIs.
- [x] Expanded creature catalogue for passive, neutral, hostile and boss types.
- [x] Creature simulation APIs for movement, attacks, spawn rules, taming, breeding, follow/sit behavior and drops.
- [x] Version 2 world-save fields for time, dimension and weather, with version 1 read compatibility.
- [x] Tests for world sampling, clock/weather, item catalogue, survival systems, farming, containers, redstone, fishing, creatures and save compatibility.

## Still incomplete

- [ ] Infinite chunk streaming, large world heights, save migration across world-generation versions, advanced lighting and more realistic biome blending.
- [ ] Full structure generation: strongholds, complete villages, temples, monuments, mineshaft networks, mansions and all generated structures.
- [ ] More complete fluid simulation, swimming, waterlogging, ladders, step-up collision, boats and minecarts.
- [ ] Wire the new farming, chest, furnace, enchanting, brewing, armor, redstone and fishing core APIs into complete in-game block screens and interactions.
- [ ] Full item-stack rendering, armor slots, tool wear UI, experience bar, enchantment feedback and crafting data packs.
- [ ] Full creature spawn loop and rendering for the expanded catalogue, boss encounters, navigation/pathfinding, animation, breeding cooldowns and tame companion commands.
- [ ] More crops, farm animals, fishing catches, food effects, status effects, potions and world hazards.
- [ ] Full redstone components and circuit semantics: repeaters, comparators, pistons, observers, dispensers, hoppers, clocks and update-order rules.
- [ ] Complete Nether and End gameplay, portal block activation, boss arenas, dimension-specific entity spawning and dimension travel rules.
- [ ] Authenticated Bedrock sign-in, Xbox identity, NetherNet/WebRTC negotiation, encrypted session channels, versioned Bedrock packet codecs and end-to-end multiplayer replication.
- [ ] Complete Java Edition Forge/Fabric compatibility and full Bedrock mcpack/mcaddon Script API compatibility.
- [ ] Device QA, performance profiling and APK testing across supported Android versions and chipsets.

## Compatibility notes

The project is an independent voxel sandbox. It does not use Minecraft source code, textures, sounds or proprietary assets. Shared sandbox concepts are implemented with original TSI Voxel code.

A successful NetherNet metadata probe is not a multiplayer login. The current server tool only reads the /v1/join metadata endpoint. The current tmod block loader is not a Forge/Fabric or full Bedrock add-on runtime.

The current world generator is intentionally finite (32 x 32 x 32). The next major engine step is chunk streaming and world persistence before adding large structure catalogues.
