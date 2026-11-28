# Java implementation roadmap

## Phase 1 — Java foundation

- [x] Replace the Rust workspace with a Java Gradle project.
- [x] Add a portable Java SDK module.
- [x] Add bounded Bedrock unsigned VarInt primitives.
- [x] Inspect .mcpack and .mcaddon archives without extracting files.
- [x] Validate manifest header/module UUIDs and three-part versions.
- [x] Generate starter Behavior Pack, Resource Pack, and bundled .mcaddon.
- [x] Add Android document picker and installed-game launch action.
- [x] Add unit tests and Android CI.

## Phase 2 — Mod developer experience

- [ ] Project workspace and file browser for pack folders.
- [ ] JSON editor with schema-aware validation and useful error locations.
- [ ] Templates for blocks, items, entities, recipes, loot tables, functions, and resource assets.
- [ ] Script API editor/templates for supported Bedrock JavaScript APIs.
- [ ] UUID/dependency manager and cross-pack reference checks.
- [ ] Pack version and min-engine-version compatibility checks.
- [ ] Export, backup, compare, and rollback.

## Phase 3 — Android integration

- [ ] Import/export history and pack metadata screens.
- [ ] Safer pack sharing/open-with flow across Android versions.
- [ ] Pack profiles per world, using user-selected folders where Android permissions allow.
- [ ] Device testing across Android API levels.

## Phase 4 — Bedrock networking research

- [ ] Document target Bedrock protocol versions.
- [ ] Implement and test RakNet UDP transport independently.
- [ ] Add protocol-version-specific packet registry and codecs.
- [ ] Design login, authentication, encryption, LAN discovery, and session lifecycle.
- [ ] Only claim server connectivity after end-to-end tests.

## Compatibility boundary

Java is the language used to build this app and its developer tools. Official Bedrock add-ons still need Bedrock pack formats and supported APIs. A launcher cannot make arbitrary Java Edition mods or Java .class files load inside the official Bedrock client. This repository is not a full reimplementation of Minecraft Bedrock.
