#!/usr/bin/env python3
"""Checks that write-ups are in our own words, not the sources'.

  tools/overlap_check.py content/walkthroughs/wt_out_1.json [more files...]

For every row with a body, counts word runs the body shares with each saved source page (.cache/sources/*.md) and with
the operator's notes. A row fails when it shares any run of 9 words, or more than 4 runs of 6 words, with a single source.
Names and fixed terms make a few short shared runs unavoidable; long ones mean a sentence was lifted or barely changed.
Prints the shared runs for failing rows so they can be reworded. Exit status 1 if any row fails.
"""
import json, re, sys
from pathlib import Path

SOURCES = Path(__file__).resolve().parent.parent / ".cache/sources"
VAULT = Path.home() / "Documents/Obsidian Vault/Project DeepWeb 2"
MAX_SIX, MAX_NINE = 4, 0


def words(text: str) -> list[str]:
    return re.findall(r"[a-z0-9']+", text.lower())


def grams(w: list[str], n: int) -> set[str]:
    return {" ".join(w[i:i + n]) for i in range(len(w) - n + 1)}


def saved_sources() -> dict[str, list[str]]:
    """Every saved source page (and the operator's notes), as word lists. Checked offline: a long Steam thread spans
    several pages, so the saved copy is more complete than one fetch of its address."""
    out = {}
    for path in sorted(SOURCES.glob("*.md")):
        out[path.name] = words(path.read_text(errors="replace"))
    for path in sorted(VAULT.glob("*.md")) if VAULT.is_dir() else []:
        out["vault:" + path.name] = words(path.read_text(errors="replace"))
    return out


def main() -> int:
    failed = 0
    sources = {name: (grams(w, 6), grams(w, 9)) for name, w in saved_sources().items()}
    if not sources:
        print("no saved sources under .cache/sources: nothing to compare with")
        return 1
    for file in sys.argv[1:]:
        for row in json.loads(Path(file).read_text()):
            body = row.get("body", "") or row.get("requirement", "")
            if not body:
                continue
            bw = words(body + " " + row.get("summary", ""))
            b6, b9 = grams(bw, 6), grams(bw, 9)
            worst6, worst9, where = set(), set(), ""
            for name, (s6, s9) in sources.items():
                six, nine = b6 & s6, b9 & s9
                if (len(nine), len(six)) > (len(worst9), len(worst6)):
                    worst6, worst9, where = six, nine, name
            if len(worst9) > MAX_NINE or len(worst6) > MAX_SIX:
                failed += 1
                print(f"FAIL {row.get('title') or row.get('name')}: {len(worst9)} nine-word runs, {len(worst6)} six-word runs shared with {where}")
                for run in sorted(worst6):
                    print(f"    {run}")
    print(f"{failed} failing" if failed else "all clear")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
