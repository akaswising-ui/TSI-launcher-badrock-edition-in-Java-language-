# TSI Voxel crafting and building gap audit

Audit basis: repository Java sources and README/ROADMAP for version 0.6.1. This is a source-level audit, not a claim of full in-game parity.

## Crafting gaps found

- Existing SurvivalSystems.CraftingManager stores recipes as ingredient counts. It does not validate spatial pattern, recipe offset or mirror.
- Existing craft() consumes ingredients from Inventory and returns output into inventory, but the game does not expose a full shaped 2x2 player grid / 3x3 table recipe UX.
- Inventory item stacks currently hold ID and count; durability, enchantments and per-stack metadata are not represented as complete live stack state.
- Recipe set is a small TSI prototype subset, not a full independent recipe database.
- Recipe unlocks, recipe book, station-specific recipe categories, cooking/fuel UI and container byproducts need integration.

## Building gaps found

- Block placement and breaking exist, but complete block states and block entities are incomplete.
- Rotation/face-dependent placement, stairs/slabs, fences/walls connections, door halves, signs, beds, containers and redstone state updates need live integration.
- Fluids do not have full flow/source update simulation.
- Chunk generation API is not connected to active renderer/collision/saves. The playable world remains finite.
- Block texture tiles are procedural per ID; they are not hand-authored face textures or animated textures.

## Multiplayer and compatibility gaps

- LAN discovery/handshake exists, but authoritative world, inventory, entity and chunk synchronization do not.
- TSI packets are not Bedrock protocol. Microsoft/Xbox authentication and Java/Bedrock cross-play are absent.
- Full Forge/Fabric and .mcpack/.mcaddon runtime support are absent.

## Implemented in the 0.6.2 integration branch

- Java shaped and shapeless recipe engine with pattern offsets, horizontal mirror matching, item tags and station tags.
- 2x2 player and 3x3 crafting-table recipe filtering, recipe-book pagination and inventory output-capacity checks.
- Expanded original recipes for wood families, tools, armor, common building blocks, storage, utility and redstone.
- Ore drops converted to raw/material item IDs.
- Building placement validation and multi-block plans for doors, beds and tall plants.

## Implemented in 0.6.3

- Added Java station recipe registry and runtime sessions for furnace, blast furnace, smoker, campfire, stonecutter, brewing stand and smithing table.
- Fuel ticks, brewing charges, station-specific recipe lists and transactional inventory processing are covered by automated tests.
- The live UI opens a station recipe screen when the player aims at a supported station block.

## Still open

- Manual drag-and-drop grid inventory, recipe discovery/unlock progression and full recipe catalogue.
- Persist station-session fuel/charges and processing progress as world block-entity data.
- Full live station input/output slots, progress animation, byproducts, recipe unlocks, potion variants/effects and armor trims.
- Full saved/rendered block state for facing, doors, beds, slabs, stairs, fences, fluids, waterlogging and block entities.
- Chunk streaming remains separate from the live renderer and is not part of this crafting/building patch.

This is an original Java implementation based on public mechanics documentation. It is not full parity with a commercial game and does not copy its source code or proprietary assets.
