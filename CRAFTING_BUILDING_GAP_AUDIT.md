# TSI Voxel crafting and building gap audit

Audit basis: repository Java sources and README/ROADMAP for version 0.6.5. This is a source-level audit, not a claim of full in-game parity.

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
- Active gameplay now uses streamed generated chunks for rendering, collision, raycasting, mining and placement. Version 4 saves keep sparse edits and the seed. Persistent storage remains one JSON file (64 MiB / one-million-edit safety limit), not a region-file backend.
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

## Implemented in 0.6.4

- Chunk-backed `VoxelWorld` replaces the 32×32×32 live array; the game streams chunks around player movement and keeps generated terrain deterministic from a saved seed.
- Chunk mesh sections are generated/disposed as the streamed area changes; collision, raycasts, mining and placement query the chunk world.
- Version 4 saves persist sparse edits, seed and Bedrock-style rules. Legacy version 1-3 worlds migrate from the old fixed-size block array.
- In-game gamerule screen exposes the Bedrock-style bool/integer/waypoint catalogue; daylight/weather, mob spawning/drops, tile drops, natural regeneration, fall damage, coordinates and day display have live hooks.

## Additional runtime audit fixes in 0.6.5

- The Android title screen now owns the `.tmod` import action; the old native overlay button no longer covers gameplay.
- Import resolves the document-provider display name, validates the archive before replacing a file, stages it beside the destination, enforces the 8 MiB archive limit and preserves/restores the previous file when a rename transaction is interrupted.
- Registry reload saves the active world before rebuilding it. A mod with a duplicate or already registered block ID is rejected as a whole instead of leaving a partially registered mod behind.
- Primary world saves now use a synced temporary file, JSON verification and a last-valid `.bak` rotation. Loading falls back to the backup when the primary file is missing or invalid.
- Chunk edits are indexed by owning chunk during live edits and save restoration; chunk generation no longer scans the entire global edit map for every new chunk.
- Removed a duplicate `Application` import from `VoxelGame.java`; updated README and roadmap version metadata to 0.6.5.

## Still open

- Manual drag-and-drop grid inventory, recipe discovery/unlock progression and full recipe catalogue.
- Persist station-session fuel/charges and processing progress as world block-entity data.
- Full live station input/output slots, progress animation, byproducts, recipe unlocks, potion variants/effects and armor trims.
- Full saved/rendered block state for facing, doors, beds, slabs, stairs, fences, fluids, waterlogging and block entities.
- Chunk storage still needs a per-chunk/region-file backend, background generation, crash-safe writes, and a larger-world corruption recovery strategy. Not all saved Bedrock-style rules are connected to live simulation yet.

This is an original Java implementation based on public mechanics documentation. It is not full parity with a commercial game and does not copy its source code or proprietary assets.
