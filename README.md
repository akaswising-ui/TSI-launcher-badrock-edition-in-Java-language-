# TSI Voxel

An original Java voxel sandbox game and modding SDK. The project is designed around easy third-party content creation and a future Bedrock-server-compatible multiplayer client.

**This is not Minecraft, is not published by Mojang or Microsoft, and does not include Minecraft assets or source code.** "Minecraft Bedrock server compatibility" describes a target interoperability feature only.

## Implemented now

- Java 17 game module using libGDX 1.14.2.
- Android game entry point and desktop development launcher.
- A generated 3D block world with visible-face mesh culling.
- Keyboard movement and Android touch movement/look controls.
- Block breaking and placement in the local prototype world.
- Built-in block registry.
- A third-party `.tmod` format with a manifest and JSON block definitions.
- Android `.tmod` import button and local mod reload.
- Unit tests for mod archive validation and the existing portable toolkit.

## Modding: make a .tmod

A `.tmod` file is a ZIP archive renamed to `.tmod`. It contains two JSON files:

`mod.json`

    {
      "id": "example.ruby",
      "name": "Ruby Blocks",
      "version": "1.0.0"
    }

`blocks.json`

    {
      "blocks": [
        {
          "id": "example:ruby_ore",
          "name": "Ruby Ore",
          "color": "#C83F62",
          "hardness": 3.0
        }
      ]
    }

Zip those files at the archive root and name the archive `ruby-blocks.tmod`. On Android, tap **IMPORT MOD** and select the file. On desktop, put it in the game's local `mods/` folder and restart/reload the world. Mod blocks are registered as new block types; they are not Java Edition mods.

## Bedrock server compatibility status

**Not implemented in this game build.** The local world prototype does not yet log in to Bedrock servers.

Modern Bedrock dedicated servers are moving from legacy RakNet to NetherNet/WebRTC. A complete client also needs versioned Bedrock packet codecs, NetherNet signalling/data channels, authenticated player identity assertions, login, encryption, chunk/entity/inventory synchronization, and protocol-version tests. The project keeps this separate from rendering and mod loading so a future transport implementation cannot corrupt the local game engine.

See [docs/BEDROCK_NETWORK.md](docs/BEDROCK_NETWORK.md).

## Build

Requirements:
- JDK 17
- Android SDK Platform 36 and Build Tools 36.0.0
- Gradle 9.6.0

Run Java SDK tests:

    gradle :core:test

Build Android debug APK:

    gradle :app:assembleDebug

APK output:

    app/build/outputs/apk/debug/app-debug.apk

Run the desktop developer build:

    gradle :desktop:run

## Modules

- `app/`: Android game activity and mod import through the Storage Access Framework.
- `game/`: LibGDX voxel renderer, world, input and block registry.
- `core/`: portable mod archive SDK and validation.
- `desktop/`: LWJGL3 desktop development launcher.
