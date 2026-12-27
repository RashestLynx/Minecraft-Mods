"""Packs the Bedrock version into download/living-biomes-<version>-bedrock.mcaddon. Run: python3 tools/package.py"""
import json
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parent.parent
version = ".".join(map(str, json.loads((root / "bedrock/behavior/manifest.json").read_text())["header"]["version"]))
out = root / f"download/living-biomes-{version}-bedrock.mcaddon"
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as pack:
    for side in ("behavior", "resource"):
        for file in sorted((root / "bedrock" / side).rglob("*")):
            if file.is_file():
                pack.write(file, f"living_biomes_{side}/{file.relative_to(root / 'bedrock' / side)}")
print(out)
