#!/usr/bin/env python3
"""Checks that write-ups are in our own words, not the sources'.

  tools/overlap_check.py content/research/story.json [more files...]

For every row with a body, counts word runs the body shares with each saved source page (.cache/sources/*.md), with
the operator's notes, and with every URL the row cites. A cited URL is read from its saved copy when there is one (a
long Steam thread spans several pages, so the saved copy is more complete than one fetch of its address), otherwise
fetched (cached under .cache/pages). A row fails when it shares any run of 9 words, or more than 4 runs of 6 words,
with a single source. Names and fixed terms make a few short shared runs unavoidable; long ones mean a sentence was
lifted or barely changed. Prints the shared runs for failing rows so they can be reworded. Exit status 1 if any row
fails, 2 if every row passed but some cited page could not be fetched (a page that was not compared is not a pass).

Fandom wikis sit behind Cloudflare, which answers plain fetches with a short challenge page, so they are read through
the wiki's own API instead. A failed or too-short fetch is never cached, so the next run tries again; old cache files
that are too short to be a real page are ignored for the same reason.
"""
import hashlib, html, json, re, subprocess, sys, urllib.parse
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCES = ROOT / ".cache/sources"
CACHE = ROOT / ".cache/pages"
VAULT = Path.home() / "Documents/Obsidian Vault/Project DeepWeb 2"
MAX_SIX, MAX_NINE = 4, 0
MIN_WORDS = 300  # less than this from a plain fetch is an error page or a challenge, not the article
MIN_API_WORDS = 20  # an API answer is the article itself, so only an empty one is rejected


def words(text: str) -> list[str]:
    return re.findall(r"[a-z0-9']+", text.lower())


def grams(w: list[str], n: int) -> set[str]:
    return {" ".join(w[i:i + n]) for i in range(len(w) - n + 1)}


def saved_sources() -> tuple[dict[str, list[str]], dict[str, str]]:
    """Every saved source page and the operator's notes as word lists, and the saved file for each saved URL."""
    out, by_url = {}, {}
    for path in sorted(SOURCES.glob("*.md")):
        text = path.read_text(errors="replace")
        out[path.name] = words(text)
        first = text.split("\n", 1)[0].strip()
        if first.startswith("http"):
            by_url[first] = path.name
    for path in sorted(VAULT.glob("*.md")) if VAULT.is_dir() else []:
        out["vault:" + path.name] = words(path.read_text(errors="replace"))
    return out, by_url


def fetch_url(url: str) -> str:
    """The address to download: a Fandom article goes through the wiki's parse API, which Cloudflare lets through."""
    m = re.match(r"https?://([a-z0-9-]+\.fandom\.com)/wiki/([^?#]+)", url)
    if m:
        page = urllib.parse.unquote(m.group(2))
        return f"https://{m.group(1)}/api.php?action=parse&format=json&formatversion=2&prop=text&redirects=1&page={urllib.parse.quote(page)}"
    return url


_steam_news: dict[str, dict[str, str]] = {}


def steam_news(url: str) -> str | None:
    """A Steam news post's text. The store page builds it with JavaScript, so it is read from Steam's public news API."""
    m = re.match(r"https?://store\.steampowered\.com/news/app/(\d+)/view/(\d+)", url)
    if not m:
        return None
    app, gid = m.groups()
    if app not in _steam_news:
        api = f"https://api.steampowered.com/ISteamNews/GetNewsForApp/v2/?appid={app}&count=1000&maxlength=0&format=json"
        done = subprocess.run(["curl", "-sfL", "--max-time", "60", api], capture_output=True, text=True)
        try:
            items = json.loads(done.stdout)["appnews"]["newsitems"]
        except (ValueError, KeyError, TypeError):
            items = []
        _steam_news[app] = {i["gid"]: i.get("title", "") + " " + i.get("contents", "") for i in items}
    return _steam_news[app].get(gid)


def page_words(url: str) -> list[str] | None:
    """The page's words, or None when it could not be fetched (the row is then reported as unchecked, not clear)."""
    CACHE.mkdir(parents=True, exist_ok=True)
    path = CACHE / (hashlib.sha256(url.encode()).hexdigest()[:24] + ".txt")
    if path.exists():
        cached = path.read_text().split()
        if len(cached) >= (MIN_API_WORDS if fetch_url(url) != url else MIN_WORDS):
            return cached
    news = steam_news(url)
    if news is not None:
        got = words(html.unescape(re.sub(r"<[^>]+>|\[/?[a-z0-9*]+[^\]]*\]", " ", news)))
        if len(got) < MIN_API_WORDS:
            return None
        path.write_text(" ".join(got))
        return got
    target = fetch_url(url)
    done = subprocess.run(
        ["curl", "-sL", "--max-time", "30", "-A", "Mozilla/5.0", "-w", "\n%{http_code}", target],
        capture_output=True, text=True,
    )
    raw, _, status = done.stdout.rpartition("\n")
    if done.returncode != 0 or status != "200":
        return None
    if target != url:
        try:
            raw = json.loads(raw)["parse"]["text"]
        except (ValueError, KeyError, TypeError):
            return None
    text = html.unescape(re.sub(r"<[^>]+>", " ", re.sub(r"(?s)<(script|style).*?</\1>", " ", raw)))
    got = words(text)
    # A page from a wiki's API is the article itself, so a short one is a short article and still gets compared.
    if len(got) < (MIN_API_WORDS if target != url else MIN_WORDS):
        return None
    path.write_text(" ".join(got))
    return got


def main() -> int:
    failed, unchecked = 0, []
    saved, by_url = saved_sources()
    if not saved:
        print("no saved sources under .cache/sources: nothing to compare with")
        return 1
    sources = {name: (grams(w, 6), grams(w, 9)) for name, w in saved.items()}
    for file in sys.argv[1:]:
        for row in json.loads(Path(file).read_text()):
            body = row.get("body", "") or row.get("requirement", "")
            if not body:
                continue
            title = row.get("title") or row.get("name")
            bw = words(body + " " + row.get("summary", ""))
            b6, b9 = grams(bw, 6), grams(bw, 9)
            compare = dict(sources)
            for url in [u for u in row.get("sources", []) if isinstance(u, str) and u.startswith("http")]:
                if url in by_url:
                    continue  # its saved copy is already among the sources
                pw = page_words(url)
                if pw is None:
                    unchecked.append((title, url))
                    continue
                compare[url] = (grams(pw, 6), grams(pw, 9))
            worst6, worst9, where = set(), set(), ""
            for name, (s6, s9) in compare.items():
                six, nine = b6 & s6, b9 & s9
                if (len(nine), len(six)) > (len(worst9), len(worst6)):
                    worst6, worst9, where = six, nine, name
            if len(worst9) > MAX_NINE or len(worst6) > MAX_SIX:
                failed += 1
                print(f"FAIL {title}: {len(worst9)} nine-word runs, {len(worst6)} six-word runs shared with {where}")
                for run in sorted(worst6):
                    print(f"    {run}")
    for title, url in unchecked:
        print(f"UNCHECKED {title}: could not fetch {url}")
    if failed:
        print(f"{failed} failing")
        return 1
    if unchecked:
        print(f"incomplete: {len(unchecked)} source pages could not be fetched, so those comparisons did not run")
        return 2
    print("all clear")
    return 0


if __name__ == "__main__":
    sys.exit(main())
