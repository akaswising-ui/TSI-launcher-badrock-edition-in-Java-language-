# TSI Voxel Desktop JVM

The desktop build runs the same LibGDX Java game module as the Android app through the LWJGL3 backend.

## Requirements

- 64-bit JDK 17
- A desktop operating system supported by LWJGL3 (Windows, Linux or macOS)
- A working OpenGL-capable GPU and graphics driver

## Run from the repository

From the repository root:

    gradle :desktop:run

This launches the title screen in a 1280×720 desktop window. Use the keyboard and mouse controls documented in the root README.

## Build a self-contained application distribution

From the repository root:

    gradle :desktop:installDist

The distribution is written to:

    desktop/build/install/tsi-voxel/

Launch it with:

- Linux/macOS: `desktop/build/install/tsi-voxel/bin/tsi-voxel`
- Windows: `desktop/build/install/tsi-voxel/bin/tsi-voxel.bat`

To create a ZIP for transfer:

    gradle :desktop:distZip

## Runtime notes

The distribution includes the application JAR and runtime dependency JARs; Java 17 must still be installed on the target PC. The first run creates the game's local files in the process working directory. Keep the world save folder when updating the game.

This is a development build. It has not been certified against every desktop GPU or OS/driver combination.
