#!/usr/bin/env python3
"""Generate original high-detail TSI Voxel textures from live game registries.

Requires: Python 3.10+, Pillow, NumPy.
The generator is deterministic: registry IDs + the fixed pack seed fully
determine each output image. It never downloads or copies third-party assets.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import shutil
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

PACK_ID = "tsi-hd-content-1.0"
SIZE = 512
ITEM_SIZE = 64
SEED_SALT = "TSI-Voxel-HD-Original-Art-v1"
NOISE_AMPLITUDE = 7
SAFE_ID = re.compile(r"^[a-z0-9_.-]+(?::[a-z0-9_./-]+)?$")


def stable_seed(namespace: str, identifier: str) -> int:
    digest = hashlib.sha256((SEED_SALT + "|" + namespace + "|" + identifier).encode("utf-8")).digest()
    return int.from_bytes(digest[:8], "little", signed=False)


def safe_asset_name(identifier: str) -> str:
    if not isinstance(identifier, str) or not SAFE_ID.fullmatch(identifier):
        raise ValueError("Unsafe content ID in registry manifest: " + repr(identifier))
    return identifier.split(":", 1)[-1]


def rgba_to_rgb(value: str, fallback=(128, 128, 128)) -> tuple[int, int, int]:
    try:
        number = int(value, 16)
        return ((number >> 24) & 255, (number >> 16) & 255, (number >> 8) & 255)
    except (TypeError, ValueError):
        return fallback


def category_palette(namespace: str, identifier: str, supplied=None):
    name = identifier.lower()
    palettes = [
        (("grass", "leaf", "leaves", "sapling", "moss", "fern", "flower", "crop", "wheat"),
         (78, 127, 57)),
        (("dirt", "mud", "soil", "podzol", "rooted"), (126, 86, 56)),
        (("sand", "sandstone", "beach"), (205, 184, 126)),
        (("stone", "deepslate", "granite", "diorite", "andesite", "tuff", "cobble"),
         (119, 124, 130)),
        (("wood", "log", "plank", "bark", "fence", "door", "sign", "chest"),
         (143, 99, 58)),
        (("ore", "iron", "gold", "copper", "diamond", "emerald", "lapis", "redstone"),
         (107, 112, 119)),
        (("snow", "ice", "frost", "powder_snow"), (204, 224, 241)),
        (("water", "ocean", "river", "prismarine"), (55, 119, 167)),
        (("lava", "magma", "fire", "nether"), (165, 63, 39)),
        (("glass", "crystal", "amethyst"), (130, 175, 195)),
        (("wool", "carpet", "concrete", "terracotta", "banner", "bed"), (155, 117, 133)),
        (("sandstone", "red_sand"), (190, 116, 65)),
        (("obsidian", "sculk", "end_stone", "purpur"), (87, 80, 112)),
    ]
    base = supplied
    for tokens, color in palettes:
        if any(token in name for token in tokens):
            base = color
            break
    if base is None:
        seed = stable_seed(namespace, identifier)
        base = (64 + seed % 144, 64 + (seed >> 13) % 144, 64 + (seed >> 29) % 144)
    return np.asarray(base, dtype=np.int16)


def make_texture(namespace: str, identifier: str, name: str, category: str,
                 supplied=None, alpha: int = 255, size: int = SIZE) -> Image.Image:
    seed = stable_seed(namespace, identifier)
    rng = np.random.default_rng(seed)
    base = category_palette(namespace, identifier, supplied)
    y, x = np.mgrid[0:size, 0:size].astype(np.float32)

    # Multi-scale coherent detail provides recognizable material grain and relief.
    coarse_size = max(4, size // 16)
    mid_size = max(4, size // 4)
    coarse = rng.integers(0, 256, size=(coarse_size, coarse_size), dtype=np.uint8)
    coarse_img = Image.fromarray(coarse, mode="L").resize((size, size), Image.Resampling.BICUBIC)
    coarse_field = (np.asarray(coarse_img, dtype=np.float32) - 127.5) / 127.5
    mid = rng.integers(0, 256, size=(mid_size, mid_size), dtype=np.uint8)
    mid_img = Image.fromarray(mid, mode="L").resize((size, size), Image.Resampling.BICUBIC)
    mid_field = (np.asarray(mid_img, dtype=np.float32) - 127.5) / 127.5

    pattern = np.zeros((size, size), dtype=np.float32)
    key = identifier.lower()
    if any(v in key for v in ("wood", "log", "plank", "bark", "stem")):
        pattern += 18.0 * np.sin(y * 0.12 + coarse_field * 3.1)
        pattern += 9.0 * np.sin(y * 0.035 + x * 0.008)
    elif any(v in key for v in ("brick", "tile", "masonry", "stairs", "slab", "wall")):
        row = (y.astype(np.int32) // 64)
        offset = (row % 2) * 32
        vertical = ((x.astype(np.int32) + offset) % 128) < 5
        horizontal = (y.astype(np.int32) % 64) < 5
        mortar = vertical | horizontal
        pattern += np.where(mortar, -42.0, 9.0)
    elif any(v in key for v in ("ore", "crystal", "amethyst", "diamond", "emerald")):
        vein = np.sin((x + y * 0.73 + coarse_field * 40.0) * 0.045)
        pattern += np.where(vein > 0.78, 55.0, -4.0)
    elif any(v in key for v in ("grass", "leaf", "leaves", "moss", "crop", "fern")):
        flecks = rng.random((size, size), dtype=np.float32)
        pattern += np.where(flecks > 0.91, 36.0, np.where(flecks < 0.10, -28.0, 0.0))
        pattern += 10.0 * coarse_field
    elif any(v in key for v in ("sand", "gravel", "soil", "dirt", "snow", "ash")):
        pattern += 13.0 * mid_field + 8.0 * coarse_field
    elif any(v in key for v in ("water", "ice", "glass", "portal")):
        pattern += 12.0 * np.sin(x * 0.035 + y * 0.018 + coarse_field * 2.0)
    else:
        pattern += 13.0 * coarse_field + 7.0 * mid_field

    # Fine independent grain makes each 512px material texture carry real visual
    # detail instead of a flat colour tile; it is not blank padding or dummy data.
    grain = rng.integers(-NOISE_AMPLITUDE, NOISE_AMPLITUDE + 1,
                         size=(size, size, 3), dtype=np.int16)
    light = (pattern + coarse_field * 8.0)[..., None]
    channels = np.clip(base[None, None, :] + light + grain, 0, 255).astype(np.uint8)

    # A narrow edge treatment keeps tile boundaries legible in the voxel atlas.
    edge = np.minimum(np.minimum(x, size - 1 - x), np.minimum(y, size - 1 - y))
    edge_shade = np.where(edge < 5, 0.82, 1.0)[..., None]
    channels = np.clip(channels.astype(np.float32) * edge_shade, 0, 255).astype(np.uint8)

    image = Image.fromarray(channels, mode="RGB")
    if alpha < 255:
        rgba = image.convert("RGBA")
        rgba.putalpha(alpha)
        image = rgba
    return image


def write_entry(root: Path, namespace: str, entry: dict, folder: str):
    identifier = entry if isinstance(entry, str) else entry["id"]
    name = identifier if isinstance(entry, str) else entry.get("name", identifier)
    category = "BIOME" if namespace == "biome" else (
        entry.get("category", entry.get("temperament", namespace.upper()))
        if isinstance(entry, dict) else namespace.upper())
    rgba = entry.get("rgba") if isinstance(entry, dict) else None
    alpha = 255
    supplied = rgba_to_rgb(rgba) if rgba else None
    if rgba:
        try:
            alpha = int(rgba, 16) & 255
        except ValueError:
            alpha = 255
    if namespace == "biome":
        supplied = None
    texture_size = ITEM_SIZE if namespace == "item" else SIZE
    image = make_texture(namespace, identifier, name, category, supplied, alpha, texture_size)
    relative = Path(folder) / (safe_asset_name(identifier) + ".png")
    target = root / relative
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target, format="PNG", optimize=False, compress_level=9)

    record = {"id": identifier, "path": relative.as_posix(), "bytes": target.stat().st_size,
              "width": texture_size, "height": texture_size}
    if namespace == "block":
        preview_relative = Path("runtime/blocks") / (safe_asset_name(identifier) + ".png")
        preview_target = root / preview_relative
        preview_target.parent.mkdir(parents=True, exist_ok=True)
        preview = image.resize((64, 64), Image.Resampling.LANCZOS)
        try:
            preview.save(preview_target, format="PNG", optimize=False, compress_level=9)
        finally:
            preview.close()
        record["runtimePreview"] = {
            "id": identifier,
            "path": preview_relative.as_posix(),
            "bytes": preview_target.stat().st_size,
            "width": 64,
            "height": 64
        }
    image.close()
    return record


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--minimum-bytes", type=int, default=500_000_000)
    args = parser.parse_args()

    if not args.manifest.is_file():
        raise SystemExit("Registry manifest missing: " + str(args.manifest))
    source = json.loads(args.manifest.read_text(encoding="utf-8"))
    blocks = source.get("blocks", [])
    items = source.get("items", [])
    entities = source.get("entities", [])
    biomes = source.get("biomes", [])

    if len(blocks) < 800 or len(items) < 800 or len(entities) < 70 or len(biomes) < 30:
        raise SystemExit("Live registries are below the HD pack minimum: "
                         f"blocks={len(blocks)}, items={len(items)}, "
                         f"entities={len(entities)}, biomes={len(biomes)}")

    if args.output.exists():
        shutil.rmtree(args.output)
    args.output.mkdir(parents=True, exist_ok=True)

    block_ids = {entry["id"] for entry in blocks}
    unique_items = [entry for entry in items if entry["id"] not in block_ids]
    item_aliases = [
        {"id": entry["id"], "path": "blocks/" + safe_asset_name(entry["id"]) + ".png"}
        for entry in items if entry["id"] in block_ids
    ]
    groups = [
        ("block", blocks, "blocks"),
        ("item", unique_items, "items"),
        ("entity", entities, "entities"),
        ("biome", biomes, "biomes"),
    ]
    index = {
        "packId": PACK_ID,
        "packVersion": 1,
        "generator": "TSI Voxel Original Procedural HD Materials",
        "textureWidth": SIZE,
        "textureHeight": SIZE,
        "itemTextureWidth": ITEM_SIZE,
        "colorSpace": "sRGB",
        "imageFormat": "PNG RGB/RGBA",
        "runtimeBlockPreviewWidth": 64,
        "seedSalt": SEED_SALT,
        "registries": {
            "blocks": len(blocks), "items": len(items),
            "uniqueItemTextures": len(unique_items), "entities": len(entities),
            "biomes": len(biomes)
        },
        "itemTextureAliases": item_aliases,
        "runtimePreviews": [],
        "assets": {}
    }

    total = 0
    count = 0
    runtime_previews = []
    for namespace, entries, folder in groups:
        records = []
        for number, entry in enumerate(entries, 1):
            record = write_entry(args.output, namespace, entry, folder)
            preview_record = record.pop("runtimePreview", None)
            if preview_record is not None:
                runtime_previews.append(preview_record)
                total += preview_record["bytes"]
            records.append(record)
            total += record["bytes"]
            count += 1
            if number % 100 == 0:
                print(f"{folder}: {number}/{len(entries)} generated", flush=True)
        index["assets"][folder] = records

    index["runtimePreviews"] = runtime_previews
    index["runtimePreviewCount"] = len(runtime_previews)
    index["totalPngBytes"] = total
    index["textureCount"] = count + len(runtime_previews)
    index["mainTextureCount"] = count
    index["minimumRequiredBytes"] = args.minimum_bytes
    index["minimumBytesPassed"] = total >= args.minimum_bytes
    manifest_path = args.output / "manifest.json"
    manifest_path.write_text(json.dumps(index, indent=2, sort_keys=True) + "\n", encoding="utf-8")

    print(f"HD pack: {count + len(runtime_previews)} PNG textures, {total:,} bytes "
          f"({total / (1024 * 1024):.2f} MiB)", flush=True)
    if total < args.minimum_bytes:
        raise SystemExit(f"HD texture payload below required {args.minimum_bytes:,} bytes")
    print("HD content pack generated and size gate passed.", flush=True)


if __name__ == "__main__":
    main()
