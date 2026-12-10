#!/usr/bin/env python3
"""Builds the Google Play edition of the guide pack from the full one.

  tools/build_play_pack.py

Reads app/src/main/assets/content/pack.json and tools/play_pack.json, and writes
app/src/play/assets/content/pack.json for the `play` product flavor. The Play edition leaves out the optional dead-end
pages listed under "drop" (with their map nodes and links) and rewords text with the "replace" rules. The F-Droid and
GitHub builds (`full` flavor) keep the whole guide. The build fails if any "forbid" pattern is still present.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/assets/content/pack.json"
OUT = ROOT / "app/src/play/assets/content/pack.json"
RULES = ROOT / "tools/play_pack.json"


def rewrite(value, rules):
    if isinstance(value, str):
        for pattern, repl in rules:
            value = pattern.sub(repl, value)
        return value
    if isinstance(value, list):
        return [rewrite(v, rules) for v in value]
    if isinstance(value, dict):
        return {k: rewrite(v, rules) for k, v in value.items()}
    return value


def main() -> int:
    pack = json.loads(SRC.read_text(encoding="utf-8"))
    cfg = json.loads(RULES.read_text(encoding="utf-8"))
    drop = set(cfg["drop"])
    rules = [(re.compile(p, re.I), r) for p, r in cfg["replace"]]

    missing = drop - {e["title"] for e in pack["entries"]}
    if missing:
        print(f"play_pack.json drops titles that are not in the pack: {sorted(missing)}", file=sys.stderr)
        return 1
    pack["entries"] = [e for e in pack["entries"] if e["title"] not in drop]
    gone = {n["id"] for n in pack["graph"]["nodes"] if n["title"] in drop}
    pack["graph"]["nodes"] = [n for n in pack["graph"]["nodes"] if n["id"] not in gone]
    pack["graph"]["edges"] = [e for e in pack["graph"]["edges"] if e["from"] not in gone and e["to"] not in gone]
    pack = rewrite(pack, rules)

    text = json.dumps(pack, ensure_ascii=False)
    left = sorted({m.group(0) for p in cfg["forbid"] for m in re.finditer(p, text, re.I)})
    if left:
        print(f"Play pack still contains forbidden wording: {left}", file=sys.stderr)
        return 1

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(pack, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"{OUT.relative_to(ROOT)}: {len(pack['entries'])} pages, {len(pack['graph']['nodes'])} map nodes "
          f"(dropped {len(drop)} pages, {len(gone)} nodes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
