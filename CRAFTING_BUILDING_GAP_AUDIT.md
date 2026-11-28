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

## This patch

Adds an original Java shaped-crafting core with 2x2 and 3x3 grids, pattern offsets, horizontal mirror matching, validation and tests. It is not full crafting parity and is not yet connected to the game's crafting UI or inventory output handling.
