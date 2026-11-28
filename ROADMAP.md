# Implementation roadmap

This repository is being developed as a separate Bedrock project, not as a Java launcher with a renamed folder.

## Phase 1 — Native foundation (started)
- [x] Rust workspace and CI tests
- [x] Bounded VarInt codec primitives
- [x] Read-only .mcpack / .mcaddon manifest inspection
- [ ] Android document picker and import UI
- [ ] Persistent pack profiles and dependency/conflict checks

## Phase 2 — Android launcher shell
- [ ] Android shell for lifecycle, permissions, Storage Access Framework and intents
- [ ] JNI bridge to the Rust core
- [ ] ARM64 Android build and APK CI artifact
- [ ] Import hand-off to Minecraft using Android-supported file intents where available

## Phase 3 — Bedrock networking
- [ ] RakNet UDP transport and reliability layers
- [ ] Bedrock handshake and version negotiation
- [ ] Login, encryption and authentication
- [ ] Version-specific packet registry and codecs
- [ ] LAN discovery and session management

## Phase 4 — Mod / add-on experience
- [ ] .mcpack, .mcaddon, and .mcworld import flows
- [ ] Pack metadata, dependencies, UUID collision detection
- [ ] Per-world behavior/resource pack profiles
- [ ] Safe archive extraction with path traversal and size limits
- [ ] Enable/disable, export, backup and rollback

## Phase 5 — Game integration
- [ ] Decide whether this project launches the installed official Bedrock app or implements a separate client
- [ ] No claim of full Bedrock client compatibility until rendering, gameplay, authentication and protocol tests pass

## Important boundary

A launcher cannot turn Java Edition mods into Bedrock add-ons. Bedrock uses its own add-on formats and APIs. Writing the launcher core in Rust is a language/architecture choice; mod compatibility comes from implementing the relevant Bedrock pack formats and APIs.
