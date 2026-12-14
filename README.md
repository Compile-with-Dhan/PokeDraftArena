# PokeDraft Arena (`pokedraft`)

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.21.1-brightgreen.svg" alt="Minecraft Version">
  <img src="https://img.shields.io/badge/NeoForge-21.1.248-orange.svg" alt="NeoForge Version">
  <img src="https://img.shields.io/badge/Pixelmon-9.4.2%20%7C%209.4.3%20%7C%209.4.4-blue.svg" alt="Pixelmon Version">
  <img src="https://img.shields.io/badge/Java-21-red.svg" alt="Java Version">
  <img src="https://img.shields.io/badge/Version-1.0.0-purple.svg" alt="Version">
</p>

A commercial competitive sealed-pack PokeDraft Arena tournament mod for Pixelmon on **Minecraft 1.21.1 / NeoForge 21.1.248**, supporting **Pixelmon 9.4.2**, **9.4.3**, and **9.4.4** through a centralized compatibility layer (`PixelmonCompat`) and bundling all runtime dependencies via NeoForge `jarJar` (`SnakeYAML`, `HikariCP`, `sqlite-jdbc`). Works standalone on pure NeoForge servers as well as Arclight/hybrid servers with Vault, EssentialsX, LuckPerms, and PlaceholderAPI.

See [GUIDE.md](GUIDE.md) for the complete server-owner setup, PlaceholderAPI placeholders, LuckPerms nodes, Discord webhooks, and scheduler reference.

---

## Features

- **3 Cup Tiers, Dynamic Prize Pools & House Rake:** Bronze Cup (`low`), Silver Cup (`medium`), and Grand Masters (`high`) with custom `currencySymbol` formatting, normalized 1st/2nd/3rd payouts (`100%` of distributable pot paid out), optional `houseCutPercent` (`0%`–`50%`), and automatic refunds on leave, kick, reset, or shutdown.
- **Economy Bridge (Vault / EssentialsX / Pixelmon):** Reflective integration supporting Vault, EssentialsX `User`/`Economy` APIs (`2.22+` on Arclight), and native Pixelmon `BankAccount`, with zero eager Bukkit class dependencies on pure NeoForge servers.
- **6-Slot PokeDraft Engine, Tactical Squad & Draft Studio (`/pd editor`):** Slot 1 Captain pool (`captainMinBst` / `captainWhitelist`) + 5 Standard 3-choice packs, `IRON` → `EMERALD` → `SAPPHIRE` → `AMETHYST` → `APEX` presets + curated `loadouts/<tier>.json` sets, configurable `draftPoolMode` (`hybrid`, `custom_only`, `default_only`), per-tier `tierBstRanges` (`enforceTierBstRanges`) with live Pixelmon BST readouts & in-game `[min, max]` tuner, dynamic Type & Generation Chemistry upgrades, ESC re-open (Draft Console with `HIGHEST` spawn-safe priority), in-game **Admin Draft Studio** (Vaults, 1-Click Party Importer, Visual Set Inspector, Move/Nature/Held-Item Pickers, Weights & BST Tuner, Test Pack Simulator, and `/pd import` Pokepast.es/Pastebin/Showdown bulk importer), and **Player Tactical Squad Console** (`/pd team`) with Click-to-Swap Lead/Order and `draftRerollTokens` mulligans.
- **Automated Scheduler & Discord Webhooks:** Configurable `interval` or `fixed_times` cup scheduling (`TournamentScheduler`) and async Java 21 `HttpClient` Discord embeds for countdowns, winners, payouts, and the champion's 6 drafted Pokémon.
- **SQLite/MySQL Player Stats, ELO & Leaderboards:** Tracks W/L, K=32 ELO, win streaks, tournament victories, and total earnings with non-blocking in-memory top-10 caching (`/pd stats`, `/pd top`, `%pokedraft_...%`) and clean `ServerStoppedEvent` HikariCP shutdown.
- **Live Match Spectating, Edge-Case Hardening & Sudden Death:** `/pd spectate` with saved return coordinates, unloaded-dimension overworld fallbacks, draft-dodge non-refundable forfeit enforcement, `/pd cancel` emergency abort, arena damage/hunger/fire immunity, anti-theft party locks, pre-match external battle resolution, Sudden Death tiebreakers, and crash-safe `.dat` party/inventory backups.

---

## Quick Commands (`pokedraft`)

Primary command: `/pokedraft` (aliases: `/draft`, `/pd`).

| Command | Node | Description |
| :--- | :--- | :--- |
| `/pokedraft` / `/pd draft` | `pokedraft.play` | Opens Lobby GUI or re-opens your active Draft UI. |
| `/pd leave` | `pokedraft.play` | Refunds queue leave, or forfeits without refund during Draft/Bracket. |
| `/pd status` / `team` / `bracket` | `pokedraft.play` | Inspects phase/pot, Tactical Squad Console (swap order / reroll), or bracket. |
| `/pd stats [player]` | `pokedraft.play` | Shows W/L, win rate, cups won, ELO, streak, and earnings. |
| `/pd top [wins\|tournaments\|elo\|earnings]` | `pokedraft.play` | Displays ranked Top-10 leaderboard. |
| `/pd spectate [player\|leave]` | `pokedraft.play` | Teleports to arena spectator stand or returns safely. |
| `/pd editor` / `import <tier> <url\|file>` | `pokedraft.admin` | Opens Admin Draft Studio GUI or bulk-imports Showdown sets. |
| `/pd start [tier]` / `countdown <tier> [sec]` | `pokedraft.admin` | Force-starts a cup or global BossBar countdown. |
| `/pd scheduler <status\|trigger\|toggle>` | `pokedraft.admin` | Manages automated recurring tournaments. |
| `/pd setarena <name> <p1\|p2\|spec>` | `pokedraft.admin` | Sets Player 1, Player 2, or Spectator arena coordinates. |
| `/pd deletearena` / `listarenas` / `kick` | `pokedraft.admin` | Manages arenas and forfeits/refunds a player cleanly. |
| `/pd cancel` / `econdebug` / `reload` | `pokedraft.admin` | Emergency tournament abort/refund, economy diagnostics, or live reload. |

---

## Building from Source

Build the JAR matching your server's Pixelmon version (output appears in `build/libs/`):

```bash
./gradlew clean build -Ppixelmon_version=9.4.4
./gradlew clean build -Ppixelmon_version=9.4.3
./gradlew clean build -Ppixelmon_version=9.4.2
```

Pre-built JARs and the optional `PokeDraftArena-ResourcePack-1.21.1.zip` are available on Modrinth and GitHub Releases.
