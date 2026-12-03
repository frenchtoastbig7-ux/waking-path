#!/usr/bin/env python3
"""Copies the guide's content into the fan website's data folder (the waking-path-site checkout).

  tools/build_web.py

Reads app/src/main/assets/content/{pack,achievements}.json, checks each parses and that the network graph only links
places it has, and writes a compact copy to the site's data/. Set WAKING_PATH_SITE to use a checkout elsewhere.
"""
import json
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/assets/content"
SITE = Path(os.environ.get("WAKING_PATH_SITE") or ROOT.parent / "waking-path-site")
OUT = SITE / "data"
FILES = ["pack.json", "achievements.json"]


def main() -> int:
    if not SITE.is_dir():
        print(f"{SITE} is not there: check out the site next to this repository or set WAKING_PATH_SITE", file=sys.stderr)
        return 1
    OUT.mkdir(parents=True, exist_ok=True)
    for name in FILES:
        data = json.loads((SRC / name).read_text(encoding="utf-8"))
        if name == "pack.json":
            graph = data.get("graph") or {}
            ids = {n["id"] for n in graph.get("nodes", [])}
            bad = [e for e in graph.get("edges", []) if e["from"] not in ids or e["to"] not in ids]
            if bad:
                print(f"pack.json: {len(bad)} graph edges name unknown places, e.g. {bad[0]}", file=sys.stderr)
                return 1
            print(f"pack v{data.get('version')}: {len(data['entries'])} pages, {len(ids)} places, {len(graph.get('edges', []))} links")
        text = json.dumps(data, ensure_ascii=False, separators=(",", ":"))
        (OUT / name).write_text(text, encoding="utf-8")
        print(f"site data/{name}: {len(text):,} bytes")
    return 0


if __name__ == "__main__":
    sys.exit(main())
