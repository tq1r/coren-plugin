#!/usr/bin/env python3
"""Validate that Java and Geyser/Bedrock ring assets match Coren's ring definitions."""
from __future__ import annotations

import argparse
import json
import re
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "src/main/java/com/coren/CorenPlugin.java"
JAVA_PACK = ROOT / "Coren-Rings-Resource-Pack.zip"
BUNDLED_JAVA_PACK = ROOT / "src/main/resources/Coren-Rings-Resource-Pack.zip"
BEDROCK_PACK = ROOT / "src/main/resources/Coren-Rings-Bedrock.mcpack"
GEYSER_MAPPING = ROOT / "src/main/resources/Coren-Geyser-Custom-Items.json"


def fail(message: str) -> None:
    raise SystemExit(f"Ring asset validation failed: {message}")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, help="also verify that the built plugin JAR embeds the ring assets")
    args = parser.parse_args()
    if JAVA_PACK.read_bytes() != BUNDLED_JAVA_PACK.read_bytes():
        fail("repository Java resource pack and bundled plugin resource pack differ")

    source = SOURCE.read_text(encoding="utf-8")
    # Capture stable ring ID, Bedrock-compatible custom model data, and vanilla Java item.
    definitions = re.findall(
        r'^\s{8}[A-Z_]+\("([a-z0-9_]+)",\s*(\d+),\s*"[^"]+",\s*Material\.([A-Z_]+),',
        source,
        re.MULTILINE,
    )
    rings = {ring_id: (int(model_data), material.lower()) for ring_id, model_data, material in definitions}
    if len(rings) != 10:
        fail(f"expected 10 unique ring definitions, found {len(rings)}")

    mapping = json.loads(GEYSER_MAPPING.read_text(encoding="utf-8"))
    if mapping.get("format_version") != 1:
        fail("Geyser mapping format_version must be 1")
    mapped: dict[str, tuple[int, str]] = {}
    for java_item, entries in mapping.get("items", {}).items():
        if not isinstance(entries, list):
            fail(f"mapping for {java_item} must be an array")
        for entry in entries:
            name = entry.get("name", "")
            prefix = "coren_"
            suffix = "_ring"
            if not name.startswith(prefix) or not name.endswith(suffix):
                fail(f"unexpected Geyser custom item name {name!r}")
            ring_id = name[len(prefix):-len(suffix)]
            if ring_id in mapped:
                fail(f"duplicate Geyser mapping for {ring_id}")
            mapped[ring_id] = (int(entry.get("custom_model_data", -1)), java_item.removeprefix("minecraft:"))
    if set(mapped) != set(rings):
        fail(f"Geyser mapping IDs differ from plugin rings: missing={sorted(set(rings)-set(mapped))}, extra={sorted(set(mapped)-set(rings))}")
    for ring_id, expected in rings.items():
        if mapped[ring_id] != expected:
            fail(f"Geyser mapping for {ring_id} is {mapped[ring_id]}, expected {expected}")

    with zipfile.ZipFile(JAVA_PACK) as pack:
        bad_file = pack.testzip()
        if bad_file:
            fail(f"Java resource pack ZIP contains a corrupt file: {bad_file}")
        for ring_id in rings:
            item_path = f"assets/coren/items/ring/{ring_id}.json"
            model_path = f"assets/coren/models/item/ring/{ring_id}.json"
            texture_path = f"assets/coren/textures/item/ring/{ring_id}.png"
            for path in (item_path, model_path, texture_path):
                if path not in pack.namelist():
                    fail(f"Java pack is missing {path}")
            item = json.loads(pack.read(item_path))
            model = json.loads(pack.read(model_path))
            if item.get("model", {}).get("model") != f"coren:item/ring/{ring_id}":
                fail(f"Java item definition for {ring_id} points to the wrong model")
            if model.get("textures", {}).get("layer0") != f"coren:item/ring/{ring_id}":
                fail(f"Java model for {ring_id} points to the wrong texture")

    with zipfile.ZipFile(BEDROCK_PACK) as pack:
        bad_file = pack.testzip()
        if bad_file:
            fail(f"Bedrock resource pack contains a corrupt file: {bad_file}")
        manifest = json.loads(pack.read("manifest.json"))
        if manifest.get("format_version") != 2:
            fail("Bedrock manifest format_version must be 2")
        atlas = json.loads(pack.read("textures/item_texture.json"))
        atlas_entries = atlas.get("texture_data", {})
        for ring_id in rings:
            icon = f"coren_{ring_id}_ring"
            if icon not in atlas_entries:
                fail(f"Bedrock texture atlas is missing {icon}")
            texture_names = atlas_entries[icon].get("textures", [])
            expected_path = f"textures/items/{icon}.png"
            if expected_path.removesuffix(".png") not in texture_names:
                fail(f"Bedrock atlas entry {icon} does not point to {expected_path}")
            if expected_path not in pack.namelist():
                fail(f"Bedrock pack is missing {expected_path}")

    if args.jar:
        if not args.jar.is_file():
            fail(f"plugin JAR does not exist: {args.jar}")
        expected_resources = {
            "Coren-Rings-Resource-Pack.zip": BUNDLED_JAVA_PACK,
            "Coren-Rings-Bedrock.mcpack": BEDROCK_PACK,
            "Coren-Geyser-Custom-Items.json": GEYSER_MAPPING,
        }
        with zipfile.ZipFile(args.jar) as plugin_jar:
            bad_file = plugin_jar.testzip()
            if bad_file:
                fail(f"built plugin JAR contains a corrupt file: {bad_file}")
            for entry, source_path in expected_resources.items():
                if entry not in plugin_jar.namelist():
                    fail(f"built plugin JAR is missing {entry}")
                if plugin_jar.read(entry) != source_path.read_bytes():
                    fail(f"built plugin JAR has stale or altered resource {entry}")

    print("Validated all 10 ring item models, textures, Geyser mappings, and Bedrock icons.")


if __name__ == "__main__":
    main()
