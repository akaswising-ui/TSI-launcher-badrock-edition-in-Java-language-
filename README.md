# TSI Voxel — Modding Edition

An independent Java voxel sandbox and third-party modding project.

This project is not affiliated with, endorsed by, or associated with Minecraft, Mojang Studios, or Microsoft. It does not use Minecraft source code or proprietary game assets. It aims for familiar sandbox controls and gameplay concepts while keeping its own implementation, code, and visual identity.

## Current build features

- Java 17 + LibGDX voxel world for Android and desktop development (app version 0.5.0).
- First-person camera, touch look, virtual movement pad and keyboard controls.
- Original runtime-generated 16x16 pixel-art texture atlas for grass, soil, stone, sand, bark, leaves, planks, cobble, water, wool, ores, brick and obsidian.
- Textured voxel faces with per-face grass textures and pixel-art hotbar icons.
- Expanded terrain with original deterministic cave pockets and coal, iron and gold ore deposits.
- Expanded block registry with additional building and mining materials.
- Basic gravity, jump, block collision, fall damage and world boundaries.
- Survival health and hunger, stamina/exhaustion, starvation and regeneration.
- 36-slot inventory with a 9-slot hotbar, block drops and placement.
- Basic crafting recipes for planks, sticks, crafting table and wooden tools.
- Sheep, cows and zombies with simple wander/chase/attack behavior.
- Local versioned world save/load including terrain, player, inventory and living mobs.
- Third-party `.tmod` JSON block definitions.
- Original main menu, pause, settings, inventory, crafting and server-check screens.

## Modding

A `.tmod` is a ZIP archive with `mod.json` and `blocks.json`. The sample project is under `mods/example-ruby/`. At this stage mods can add data-defined colored blocks; scripts, custom textures, items, entities, recipes and a full public Java plugin API are still roadmap work.

## Bedrock server compatibility

The app includes a NetherNet capability metadata probe for a server's `/v1/join` endpoint. It does **not** yet perform authenticated Bedrock player login, WebRTC session negotiation, Bedrock packet synchronization or multiplayer gameplay. A metadata response is not a connected game session.

Modern Bedrock dedicated-server networking uses NetherNet/WebRTC. A complete client requires SDP offer/answer signalling, data channels, signed identity assertions, account authentication, versioned Bedrock packet codecs and full world/entity/inventory replication. See `docs/BEDROCK_NETWORK.md`.

## Build

Requirements: JDK 17, Android SDK Platform 36, Build Tools 36.0.0 and Gradle 9.6.0.

- `gradle :core:test`
- `gradle :game:test`
- `gradle :app:assembleDebug`
- `gradle :desktop:run`

APK: `app/build/outputs/apk/debug/app-debug.apk`.

