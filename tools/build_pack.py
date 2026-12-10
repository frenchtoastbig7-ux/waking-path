#!/usr/bin/env python3
"""Builds app/src/main/assets/content/pack.json, the guide that ships inside the app.

  tools/build_pack.py VERSION content/research/story.json content/research/sites.json ...

Input: JSON arrays of rows in the research format (content/RESEARCH.md). Rows are kept in argument order, then file
order: list the story file first, since STORY order is the walkthrough order.
The site graph in content/graph/*.json is merged into the pack's "graph" object (nodes by id, first wins).

Rules applied here so they are applied the same way every time:
  - rows marked low confidence are left out;
  - rows with only one source say so on the page;
  - web sources become a short "Sources" list at the foot of the page (the operator's notes are not listed);
  - duplicate titles within a kind are dropped (first one wins);
  - graph edges naming unknown nodes are dropped and reported.
The script prints what it kept and dropped; it never invents or rewrites content.
"""
import json, re, sys
from pathlib import Path

KINDS = {"STORY", "SITE", "FTP", "FILE", "PUZZLE", "PROGRAM", "REFERENCE"}
LAYERS = {"", "Tutorial", "Chapter I", "Chapter II", "Chapter III", "Endings"}
NODE_TYPES = {"SITE", "FTP", "FILE", "PROGRAM", "CHAT", "PUZZLE"}
ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/assets/content/pack.json"


def host(url: str) -> str:
    return re.sub(r"^www\.", "", re.sub(r"^https?://([^/]+).*$", r"\1", url))


def build_graph(titles: set[str]) -> dict:
    nodes, edges, ids, problems = [], [], set(), []
    files = sorted((ROOT / "content/graph").glob("*.json"))
    # main.json first: its first node is where the game starts.
    files.sort(key=lambda p: p.name != "main.json")
    raw_edges = []
    for path in files:
        data = json.loads(path.read_text(encoding="utf-8"))
        for n in data.get("nodes", []):
            nid = str(n.get("id", "")).strip()
            if not nid or nid in ids:
                continue
            if n.get("type", "SITE") not in NODE_TYPES or n.get("layer", "") not in LAYERS:
                problems.append(f"bad node {nid}")
                continue
            ids.add(nid)
            nodes.append({k: n[k] for k in ("id", "title", "type", "layer", "address", "summary", "main", "warning", "dead") if k in n})
        raw_edges += data.get("edges", [])
    seen = set()
    for e in raw_edges:
        key = (e.get("from"), e.get("to"))
        if key in seen:
            continue
        seen.add(key)
        if e.get("from") not in ids or e.get("to") not in ids:
            problems.append(f"edge {e.get('from')} -> {e.get('to')} names an unknown node")
            continue
        edges.append({"from": e["from"], "to": e["to"], "via": str(e.get("via", ""))})
    unpaged = [n["id"] for n in nodes if n.get("title", n["id"]) not in titles]
    for p in problems:
        print(f"graph: {p}")
    print(f"graph: {len(nodes)} nodes, {len(edges)} edges, {len(unpaged)} nodes without a page")
    return {"nodes": nodes, "edges": edges}


def main() -> None:
    version = int(sys.argv[1])
    entries, seen, dropped = [], set(), {"low": 0, "bad": 0, "duplicate": 0}
    for path in sys.argv[2:]:
        for row in json.loads(Path(path).read_text(encoding="utf-8")):
            kind, title = str(row.get("kind", "")), str(row.get("title", "")).strip()
            layer = str(row.get("layer", "")).strip()
            if kind not in KINDS or not title or layer not in LAYERS:
                print(f"bad row in {path}: {kind} {title!r} layer {layer!r}")
                dropped["bad"] += 1
                continue
            confidence = str(row.get("confidence", "medium")).lower()
            if confidence == "low":
                dropped["low"] += 1
                continue
            key = (kind, re.sub(r"[^a-z0-9]", "", title.lower()))
            if key in seen:
                dropped["duplicate"] += 1
                continue
            seen.add(key)
            body = str(row.get("body", "")).strip()
            if body and confidence != "high":
                body += "\n\n*Not yet cross-checked against a second source.*"
            sources = [s for s in row.get("sources", []) if isinstance(s, str) and s.startswith("http")][:3]
            if body and sources:
                body += "\n\n### Sources\n" + "\n".join(f"- [{host(s)}]({s})" for s in sources)
            entry = {
                "kind": kind, "region": layer, "category": str(row.get("category", "")).strip() or "General",
                "title": title, "summary": str(row.get("summary", "")).strip(), "body": body,
            }
            for extra in ("address", "warning"):
                if str(row.get(extra, "")).strip():
                    entry[extra] = str(row[extra]).strip()
            entries.append(entry)
    graph = build_graph({e["title"] for e in entries})
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps({"version": version, "entries": entries, "graph": graph}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    # The achievement table ships beside the pack, without its research fields. A rule naming a story step the pack
    # does not carry is kept, but proves nothing.
    table = ROOT / "content/research/achievements.json"
    if table.exists():
        story = {e["title"] for e in entries if e["kind"] == "STORY"}
        rules = []
        for row in json.loads(table.read_text(encoding="utf-8")):
            if str(row.get("confidence", "medium")).lower() == "low":
                continue
            rule = {"name": row["name"], "requirement": row.get("requirement", "")}
            step = (row.get("proves") or {}).get("story")
            if step in story:
                rule["proves"] = {"mission": step}
            rules.append(rule)
        (OUT.parent / "achievements.json").write_text(json.dumps(rules, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
        print(f"{len(rules)} achievements, {sum(1 for r in rules if 'proves' in r)} that prove progress")
    by_kind = {}
    for e in entries:
        by_kind[e["kind"]] = by_kind.get(e["kind"], 0) + 1
    print(f"pack v{version}: {len(entries)} entries {by_kind}; with a write-up: {sum(1 for e in entries if e['body'])}; dropped {dropped}")


if __name__ == "__main__":
    main()
