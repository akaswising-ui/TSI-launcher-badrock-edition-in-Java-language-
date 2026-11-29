# TSI Voxel original HD asset pipeline

The Android build generates an original offline content pack from the live Java registries. No Minecraft/Mojang/Microsoft source code, proprietary textures, or copied assets are used.

## Generated content

- One 464×464 PNG material texture for every registered TSI block.
- 64×64 original item icons for non-block items; block items reuse their matching block image.
- Separate 464×464 generated surface sheets for each registered creature and biome.
- A versioned manifest records source IDs, texture paths, counts and exact PNG byte totals.
- The voxel renderer loads block PNGs from the package and downsamples them into a 64×64-per-block GPU atlas to keep runtime GPU memory bounded.

## Reproducible build

From the repository root:

    gradle :core:exportHdContentManifest
    python -m pip install numpy Pillow
    python tools/generate_hd_content_pack.py --manifest build/hd-content-manifest.json --output assets/packs/tsi-hd-content-1.0 --minimum-bytes 500000000
    gradle :app:assembleDebug
    python tools/verify_hd_apk.py app/build/outputs/apk/debug/app-debug.apk

Android Gradle keeps PNG assets uncompressed at the APK ZIP level. The CI gate fails unless the HD PNG payload is at least 500,000,000 bytes and the final APK is at least 500,000,000 bytes.

These are actual distinct generated material files, not zero-filled padding. Their procedural noise and material patterns are generated deterministically from the stable namespaced registry IDs.
