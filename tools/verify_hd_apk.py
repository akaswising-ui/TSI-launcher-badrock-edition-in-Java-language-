#!/usr/bin/env python3
"""Verify that the final APK contains the real HD pack and exceeds 500 MB."""
from __future__ import annotations

import argparse
import json
import sys
import zipfile
from pathlib import Path

PACK_PREFIX = "assets/packs/tsi-hd-content-1.0/"
MIN_APK_BYTES = 500_000_000
MIN_PNG_BYTES = 550_000_000


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("--minimum-apk-bytes", type=int, default=MIN_APK_BYTES)
    parser.add_argument("--minimum-png-bytes", type=int, default=MIN_PNG_BYTES)
    args = parser.parse_args()

    apk = args.apk
    if not apk.is_file():
        raise SystemExit("APK not found: " + str(apk))
    actual_size = apk.stat().st_size
    if actual_size < args.minimum_apk_bytes:
        raise SystemExit(f"APK is too small: {actual_size:,} < {args.minimum_apk_bytes:,} bytes")

    with zipfile.ZipFile(apk, "r") as archive:
        files = {entry.filename: entry for entry in archive.infolist()}
        manifest_name = PACK_PREFIX + "manifest.json"
        if manifest_name not in files:
            raise SystemExit("Bundled HD pack manifest is missing from the APK.")
        manifest = json.loads(archive.read(manifest_name).decode("utf-8"))
        pngs = [entry for entry in archive.infolist()
                if entry.filename.startswith(PACK_PREFIX) and entry.filename.lower().endswith(".png")]
        png_bytes = sum(entry.file_size for entry in pngs)
        if not pngs or png_bytes < args.minimum_png_bytes:
            raise SystemExit(f"APK HD texture payload too small: {png_bytes:,} bytes")
        compressed_pngs = [entry.filename for entry in pngs if entry.compress_type != zipfile.ZIP_STORED]
        if compressed_pngs:
            raise SystemExit("PNG assets were recompressed in APK: " + ", ".join(compressed_pngs[:5]))
        if png_bytes != int(manifest.get("totalPngBytes", -1)):
            raise SystemExit(
                f"APK PNG payload/manifest mismatch: {png_bytes:,} != "
                f"{manifest.get('totalPngBytes')!r}"
            )
        registries = manifest.get("registries", {})
        if int(registries.get("blocks", 0)) < 800:
            raise SystemExit("APK does not contain the required block texture coverage.")
        if int(registries.get("entities", 0)) < 70 or int(registries.get("biomes", 0)) < 30:
            raise SystemExit("APK does not contain the required entity/biome texture coverage.")

    print(f"APK verified: {actual_size:,} bytes ({actual_size / 1_000_000:.2f} MB)")
    print(f"HD PNG pack: {png_bytes:,} bytes ({png_bytes / (1024 * 1024):.2f} MiB)")
    print(f"Bundled PNG textures: {len(pngs):,}")
    print("Every HD PNG is stored without APK-level recompression.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
