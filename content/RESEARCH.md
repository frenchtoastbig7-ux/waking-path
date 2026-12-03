# Research format for Waking Path

Waking Path is an unofficial, offline Android companion for **Project DeepWeb: Eternal Nightmare** (NightCat Studios,
2026, PC; current build 1.0.3). The first game has its own guide, Silent Path. The game is a fake laptop (ReduxOS
Professional) and runs as a tutorial, then Chapter I, Chapter II and Chapter III, then one of three known endings.
The guide ships inside the app, so every page here is read by players with no network. Pages are written **for this
app, in our own words**. Start from `content/STRUCTURE.md` (the scout's map, with support marks and open questions).

## Sources

1. **The operator's own playthrough notes** (`~/Documents/Obsidian Vault/Project DeepWeb 2/Websites.md`). First-hand:
   addresses and what the opening hub links to. Cite as `"vault:Websites.md"`. Notes marked "?" are open questions.
2. Public pages saved in `.cache/sources/` (URL on the first line of each file). Cite the page URL, not the file.

A row backed by the vault **and** a public source, or by two independent posters, is `"confidence": "high"`; by one
of them `"medium"`; doubtful rows `"low"` (dropped from the build: use it rather than inventing).

**Not used as content:** anything a poster says they pulled from the game files (STRUCTURE.md marks it "datamined":
the FTP login list, redeem codes, hidden addresses, flag names). The studio's licence forbids decompiling, so the guide
only prints what a player can reach and check in play. The leftover developer chat with cheats gets no how-to.
A real phone number shown on one in-game site is never printed.

## Rules

1. **Own words.** Never copy sentences from a source. Addresses, codes, usernames, file names and site names are
   facts and may be given exactly. `python3 tools/overlap_check.py <file>` must say `all clear` (no shared 9-word run,
   at most four shared 6-word runs with any URL source).
2. **No guessing.** If sources disagree, say so. Addresses must be copied character for character (case matters in
   the game's addresses as the notes show them); if two spellings exist, give both and say which worked.
3. **Disturbing material.** The game uses red-room, suicide, self-harm and hate-group sites as story props,
   and shows invented personal data of fictional people. Name such places neutrally ("a site the game presents as
   a pay-per-view red room"), set `"warning"` on the row, say only what the player needs to progress (often: "nothing
   here, move on"), and **never** repeat the material itself or the invented personal data (names, phone numbers,
   addresses, e-mails of fictional victims). Wallet or forum logins that the game hands out as puzzle pieces are fine.
4. **Spoilers.** `summary` is one sentence that does not reveal answers. Puzzles give help in three steps
   (see below) so the app can reveal them one tap at a time.
5. Keep pages tight: a player reads them on a phone beside the PC.

## Row format (one JSON array per file, UTF-8)

```json
{
  "kind": "SITE",
  "layer": "Chapter I",
  "category": "Story path",
  "title": "The Passes",
  "address": "https://jrpGzngD284whdXsLNb5.ettdi",
  "summary": "One sentence, no answers.",
  "body": "Markdown, see below",
  "warning": "",
  "confidence": "high",
  "sources": ["vault:Websites.md", "https://..."]
}
```

- `kind`: `STORY` (one step of the main path, in play order), `SITE` (an .ettdi site), `FTP` (an FTP server),
  `FILE` (a file worth a page), `PUZZLE`, `PROGRAM` (desktop programs: browser, Payload, Rafflesia, Decryptor,
  S_Talk, the YIQ wallet, Scavenger 2.0, SHDWseeker), `REFERENCE` (users/characters, lore, mechanics, endings, tips).
- `layer`: how deep it is, one of `Tutorial`, `Chapter I`, `Chapter II`, `Chapter III`, `Endings`, or `""` when it
  does not belong to one.
- `category`: `Story path` for anything the main path needs; otherwise `Optional`, `Dead end`, `Secret`, or for
  REFERENCE a topic (`Users`, `Lore`, `Programs`, `Endings`, `Tips`).
- `address`: the address or IP exactly; `""` for things that have none.
- Rows are kept **in file order**. STORY rows are the walkthrough: their order is how the app knows where you are.

### Body layout for STORY, SITE, FTP

```
**How you get here:** which site, file or puzzle gives this address.

**What's here**
1. One thing per line: links, hidden files (the browser's scan), locks (Rafflesia), patches (Payload), what to download.

**Leads to:** the addresses this opens up.

**Where players get stuck**: the common trap.
```

### Body layout for PUZZLE

```
**Where:** the site or file that poses it.

**Nudge:** a hint that points the way without giving it away.

**Hint:** a stronger hint: which program or which pieces to combine.

**Answer:** the solution, with the exact code or password.
```

## Graph (`content/graph/*.json`)

The home screen draws the network. One object per file: `{"nodes": [...], "edges": [...]}`.

```json
{"id": "passes", "title": "The Passes", "type": "SITE|FTP|FILE|PROGRAM|CHAT|PUZZLE", "layer": "Chapter I",
 "address": "https://...", "summary": "one line", "main": true, "warning": "", "dead": false}
{"from": "deep_dive", "to": "passes", "via": "links.txt"}
```

- The **first node** is where the game starts; rows are laid out by hops from it.
- `title` must equal the `title` of the node's page row when it has one.
- `main: true` for nodes on the main path; `dead: true` for sites that cannot be reached.
- An edge means "something on `from` gives you `to`"; `via` says what (a link, a file, a password, a puzzle).

## Achievements (`content/research/achievements.json`)

`{"name", "requirement", "proves": {"story": "exact STORY title"} | {}, "confidence", "sources"}`.
