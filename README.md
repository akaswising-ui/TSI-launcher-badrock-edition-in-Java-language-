# TSI Launcher — Bedrock Edition (Rust)

A separate Bedrock-focused launcher project. The Rust workspace is the native core; a thin Android layer will handle Android lifecycle, document picking, permissions, and hand-off to Minecraft.

## Current status

This repository was empty when this foundation was added. This first commit creates a testable Rust core, not a finished Minecraft client or APK.

Implemented:
- Bedrock-oriented protocol primitives: bounded unsigned VarInt codec.
- Read-only add-on archive inspection for .mcpack and .mcaddon files.
- Manifest validation for pack header/module UUIDs and three-part versions.
- Automated Rust tests in GitHub Actions.

Not implemented yet:
- RakNet UDP transport, Bedrock login/authentication, encryption, or a game packet state machine.
- Minecraft rendering/gameplay engine or a Bedrock server connection.
- Android UI, SAF file picker, install/import flow, or APK.
- Importing a pack into the official Minecraft app. The manager currently inspects archives only; it does not modify another app's private data.

## Build the native core

Requires Rust stable and Cargo.

    cargo test --workspace
    cargo check --workspace

## Add-on file support plan

- .mcpack: inspect its root manifest.json.
- .mcaddon: inspect a root manifest or nested .mcpack archives.
- .mcworld: planned separately because a world archive is not the same thing as a resource/behavior pack.

The Android import flow will use Android's Storage Access Framework. It will not silently write to another app's private storage.

## Architecture

    Android UI / document picker
              |
              v
         JNI boundary
              |
              v
           Rust core
          /          \
         v            v
    Add-on manager   Bedrock protocol
                     (RakNet + packets, next phase)

See ROADMAP.md for the staged implementation plan.
