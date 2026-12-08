# Waking Path

An unofficial, fan-made Android companion for **Project DeepWeb: Eternal Nightmare** (NightCat Studios, 2026). The guide ships inside
the app and works offline: the main path in play order, every site, FTP server and file worth opening, the puzzles
with help that opens one step at a time, and a map of the game's fake internet that lights up as you go. AI is an
optional extra on top, never a requirement. The app contains no game artwork.

It covers the sequel only. The first game has its own guide, [Silent Path](https://github.com/frenchtoastbig7-ux/silent-path).

The game is new and little has been written about it, so this guide is honest about its gaps: pages say when
something is not known yet, and nothing in it was taken from the game's files.

> Not affiliated with, endorsed by or sponsored by NightCat Studios. Project DeepWeb: Eternal Nightmare is the property of its owners.

## On the onion

Because a guide to a game about the deep web ought to have one: both guides, as web pages and as app downloads, are
also on a Tor onion address. Open it in [Tor Browser](https://www.torproject.org/download/):

    http://deepweb6tagkr7ggp6ryrvsb42ec5mjr6rlaprksqxudyedtqwbuetqd.onion

The door is locked. Getting in is a small puzzle in the spirit of the games, with hints if you want them. It guards
nothing secret; everything behind it is also in this repository and its releases.

## What it does

- **Network (home).** The game's sites, servers, files and programs drawn as a graph, one chapter at a time (Tutorial,
  Chapter I, II, III, Endings) or all at once. Lines show what leads where: a link, an address in a file, a password.
  The main path runs down the middle; side places hang off to either side. Places you have found are lit, and with
  "hide the path ahead" on, places you haven't reached stay unnamed. Tap a node for its address (tap to copy), what
  leads to it, and its page.
- **Now.** The next step on the main path, where you get it from, and side places worth opening in the chapter you
  are in.
- **Walkthrough.** 24 steps from the tutorial to the three known endings, one objective at a time if you want, with later
  steps covered until you tap them.
- **Puzzles.** Each puzzle opens as a nudge, then a hint, then the answer, a tap at a time. A playthrough's setup
  decides how much shows at first.
- **Content warnings.** The game uses disturbing sites as props. Pages for them are written neutrally, say only what
  you need to move on, and sit behind a warning you tap through.
- **Playthroughs.** A short setup asks how you want to play, which ending you are going for and how much puzzle help
  you want. Progress, found places and a journal are kept per playthrough.
- **Steam sync (optional).** Catch a playthrough up from a public Steam profile's achievements, with no sign-in.
- **AI button (optional).** Hands your question, with your playthrough, to the assistant you already use.

## What's in the guide

137 pages: 24 walkthrough steps, 47 sites, 11 FTP servers, 7 files, 17 puzzles, 10 programs and 21 reference pages
(endings, tips, money, versions, dead ends). The network map has 48 places and 54 links. 37 pages carry a content
warning. All 20 achievements are listed; only four have a known requirement so far. The guide follows version 1.0.3.

## How accurate it is

The guide was written from a first-hand playthrough's notes and from what players have posted publicly, mostly on
the Steam discussion board; no full walkthrough of the game exists yet. Pages backed by two independent sources are
marked high confidence; pages with one source say so, and sources are listed at the foot of each page. A lot is still
open: what the tutorial holds, how most achievements are earned, whether there is a fourth ending, one password on
the main path that players only hint at, and where many side sites are reached from. Facts that players pulled out of
the game's files are left out on purpose, as are the leftover developer cheats. Addresses are copied exactly, but some may differ between game versions. Every page can be edited in
the app.

## The built-in guide

`app/src/main/assets/content/pack.json` is loaded into the database on first run and again whenever an update carries
a newer version. An update refreshes built-in pages only: ticks, found places, notes and entries the player added are
kept.

Research lives in `content/research/` and the network in `content/graph/`, in the formats described in
`content/RESEARCH.md`. Build the pack with `tools/build_pack.py VERSION <files...>`, walkthrough files first in play
order; it also writes `achievements.json` beside the pack. `tools/overlap_check.py` checks that text is in the
project's own words.

## Building

JDK 21 and the Android SDK. `./gradlew :app:assembleFullDebug`, tests with
`./gradlew :app:testFullDebugUnitTest :app:testPlayDebugUnitTest`.

There are two editions with the same app id and key. `full` is the whole guide and is what F-Droid and GitHub Releases
ship. `play` is the Google Play edition (`./gradlew :app:bundlePlayRelease`): its pack is built from the full one by
`tools/build_play_pack.py` with the rules in `tools/play_pack.json`, which leave out a few optional dead-end pages and
reword some content warnings. Rerun that script whenever the pack changes; a unit test fails if it is out of date.

Release signing reads `wakingpath.storeFile`, `wakingpath.storePassword`, `wakingpath.keyAlias` and `wakingpath.keyPassword`
from `~/.gradle/gradle.properties`.

## Licence

Apache License 2.0. © 2026 Sovereign Edge Inc. See LICENSE and NOTICE.
