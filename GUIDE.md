# PokeDraft Arena (`pokedraft`) — Server Owner Guide

PokeDraft Arena is a server-side competitive drafting tournament mod for **Minecraft 1.21.1 (NeoForge)** built around sealed 6-pack drafting, Type/Generation Chemistry tier upgrades, elimination brackets, crash-safe player backups, and an optional arcade-cabinet server resource pack.

---

## 1. Overview & Compatibility

- **Mod ID / Name:** `pokedraft` (**PokeDraft Arena**, version `1.0.0`)
- **Output Artifacts:**
  - `PokeDraftArena-1.21.1-Pixelmon9.4.4-1.0.0.jar`
  - `PokeDraftArena-1.21.1-Pixelmon9.4.3-1.0.0.jar`
  - `PokeDraftArena-1.21.1-Pixelmon9.4.2-1.0.0.jar`
- **Minecraft:** `1.21.1` (`[1.21.1, 1.22)`)
- **Mod Loader:** NeoForge `21.1.248` (`[21.1.0,)`)
- **Java:** Java `21`
- **Pixelmon:** Compatible with **Pixelmon 9.4.2**, **9.4.3**, and **9.4.4** (all Pixelmon APIs isolated in `PixelmonCompat`)
- **Bundled Runtime Dependencies (`jarJar`):** `SnakeYAML 2.6`, `HikariCP 5.1.0`, and `sqlite-jdbc 3.46.0.0` (runs out of the box on pure NeoForge 1.21.1 servers as well as hybrid servers)
- **Optional Integrations:** PlaceholderAPI (`%pokedraft_*%` placeholders on hybrid servers), Vault / EssentialsX Economy (auto-detected via reflection at `ServerStartedEvent`), MySQL/MariaDB (falls back automatically to embedded SQLite)

### Building from Source

```bash
./gradlew clean build -Ppixelmon_version=9.4.4
./gradlew clean build -Ppixelmon_version=9.4.3
./gradlew clean build -Ppixelmon_version=9.4.2
```

---

## 2. Installation & Server Resource Pack Setup

1. Drop `PokeDraftArena-1.21.1-Pixelmon9.4.4-1.0.0.jar` (or the `9.4.3` / `9.4.2` JAR matching your server) into your server's `mods/` folder and start the server once to generate `config/pokedraft/`.
2. Upload `PokeDraftArena-ResourcePack-1.21.1.zip` (from Modrinth or GitHub Releases) to a direct-download host (for example Dropbox with `?dl=1`, PebbleHost Web Upload / Assets, or a CDN).
3. Configure `server.properties`:

```properties
resource-pack=https://your-host.example/PokeDraftArena-ResourcePack-1.21.1.zip
resource-pack-sha1=05c8235ee5d2ace4bccd37f96a943296e6120a89
require-resource-pack=true
```

4. Enable the custom GUI mode in `config/pokedraft/gui_theme.json`:

```json
{
  "useResourcePack": true
}
```

5. Restart the server or run `/pokedraft reload` as OP.

> Leaving `useResourcePack` set to `false` renders a complete vanilla-friendly dark/stained-glass GUI layout with item icons—no resource pack required.

### Merging with ItemsAdder / Oraxen / Nexo & Hybrid WorldGuard Notes

`pokedraft` uses isolated namespaces (`pokedraft`) so it merges cleanly with existing server resource packs:

- **Textures & Models:** Copy `assets/pokedraft/` directly into your master pack.
- **Custom Fonts (`assets/pokedraft/font/gui.json`):** Negative-space offsets (`\uF801`: `-1`, `\uF808`: `-8`, `\uF810`: `-16`, `\uF830`: `-48`) and all nine `256x256` GUI glyphs (`ascent: 61`, `height: 256`):
  - `\uE001` -> `pokedraft:gui/lobby.png` (`lobby`)
  - `\uE002` -> `pokedraft:gui/draft_board.png` (`draftBoard`)
  - `\uE003` -> `pokedraft:gui/pack_selection.png` (`packSelection`)
  - `\uE004` -> `pokedraft:gui/team_preview.png` (`teamPreview`)
  - `\uE005` -> `pokedraft:gui/pack_opening.png` (`packOpening`)
  - `\uE006` -> `pokedraft:gui/studio_hub.png` (`studioHubTitle`)
  - `\uE007` -> `pokedraft:gui/studio_browser.png` (`studioBrowserTitle`)
  - `\uE008` -> `pokedraft:gui/studio_inspector.png` (`studioInspectorTitle`)
  - `\uE009` -> `pokedraft:gui/tactical_team.png` (`tacticalTeamTitle`)
- **CustomModelData Overrides (`assets/minecraft/models/item/paper.json`):** Merge all `9000`–`9015` predicates below into your merged `minecraft:item/paper` model JSON:
  - `9000`: `pokedraft:item/invisible`
  - `9001`: `pokedraft:item/crest_iron`
  - `9002`: `pokedraft:item/crest_emerald`
  - `9003`: `pokedraft:item/crest_sapphire`
  - `9004`: `pokedraft:item/crest_amethyst`
  - `9005`: `pokedraft:item/crest_apex`
  - `9006`: `pokedraft:item/crest_chem_boost`
  - `9007`: `pokedraft:item/chemistry_core`
  - `9008`: `pokedraft:item/capsule_captain`
  - `9009`: `pokedraft:item/capsule_standard`
  - `9010`: `pokedraft:item/capsule_locked`
  - `9011`: `pokedraft:item/lead_crown`
  - `9012`: `pokedraft:item/trophy_bronze`
  - `9013`: `pokedraft:item/trophy_silver`
  - `9014`: `pokedraft:item/trophy_masters`
  - `9015`: `pokedraft:item/booster_pack` (12-frame animated card peel, `42` ticks)

- **WorldGuard / GriefPrevention Arena Notes:**
  1. PokeDraft handles its own match safety (invulnerability, hunger/fire/fall reset), and listens to Draft Console item right-clicks at `EventPriority.HIGHEST` so spawn-protection regions never block opening the Draft UI.
  2. In arena regions, keep PvP and Pixelmon battle interactions allowed so `/pokedraft setarena` matches start cleanly without region blocks.
  3. If an arena or return dimension is unloaded or deleted, PokeDraft logs a warning and falls back safely to the overworld world spawn instead of throwing errors.

Anytime you customize textures or fonts inside the pack, re-zip it (with `pack.mcmeta` at the root) and recompute its lowercase 40-character SHA-1 hash (for example with `sha1sum` or `Get-FileHash -Algorithm SHA1`).

---

## 3. Complete Command Reference

Primary root command: `/pokedraft` (aliases: `/draft` and `/pd` forward all subcommands and direct invocations identically).

### Player Commands

| Command | Aliases | Description |
| :--- | :--- | :--- |
| `/pokedraft` | `/draft`, `/pd` | Opens the PokeDraft Lobby GUI, or re-opens your active Draft menu if a draft is already running. |
| `/pokedraft draft` | `/draft draft`, `/pd draft` | Re-opens your active Draft Board or Pack Selection menu if you pressed `ESC` during drafting. |
| `/pokedraft leave` | `/draft leave`, `/pd leave` | Leaves queue with a full refund during Lobby/Countdown, or **forfeits with no refund** once Draft Phase or Bracket has started (restores party/inventory and advances opponent). |
| `/pokedraft status` | `/draft status`, `/pd status` | Prints current tournament phase (`IDLE`, `COUNTDOWN`, `DRAFTING`, `BRACKET`), queue counts, prize pot, and remaining timer. |
| `/pokedraft team` | `/draft team`, `/pd team` | Re-opens your active Draft UI during Draft Phase, or opens the `54`-slot **Tactical Squad Console** (`TacticalTeamMenu`) to swap battle slot order (Lead in Slot 1), inspect Chemistry boosts, and spend `draftRerollTokens` on non-Captain slots. |
| `/pokedraft bracket` | `/draft bracket`, `/pd bracket` | Displays the current round number, active pairings, and advancing winners. |
| `/pokedraft stats [player]` | `/draft stats`, `/pd stats` | Displays matches won/lost, win rate, tournaments won, ELO rating, streak, and total earnings. |
| `/pokedraft top [wins\|tournaments\|elo\|earnings]` | `/draft top`, `/pd top` | Displays the ranked top-10 PokeDraft leaderboard in chat. |
| `/pokedraft spectate [player\|leave]` | `/draft spectate`, `/pd spectate` | Teleports non-combatants to an active match's arena spectator point, or returns to your saved location with `leave`. |

Players in an active draft also receive a **Draft Console** compass item—right-clicking it re-opens their draft UI immediately.

### Admin / Permission Commands (`pokedraft.admin` or OP level 2)

| Command | Arguments | Description |
| :--- | :--- | :--- |
| `/pokedraft start [tier]` | `low`, `medium`, `high` (default `low`) | Force-starts the specified cup immediately (when run by a player, closes menu cleanly and pulls the queued players). |
| `/pokedraft countdown <tier> [seconds]` | `<tier>`: `low` \| `medium` \| `high`; `[seconds]`: `5`–`3600` | Starts or overrides the global BossBar countdown timer (defaults to `lobbyCountdownSeconds`). |
| `/pokedraft scheduler <status\|trigger\|toggle>` | `status`, `trigger`, or `toggle` | Inspects recurring scheduler state, triggers the next cup countdown immediately, or toggles `schedulerEnabled`. |
| `/pokedraft econdebug` | — | Prints active EconomyBridge provider, detected Bukkit plugins (`Vault`, `Essentials`), and caller live balance. |
| `/pokedraft setarena <name> <p1\|p2\|spec>` | Arena name; `p1`, `p2`, or `spec` | Saves your current coordinates and dimension as Player 1 spawn, Player 2 spawn, or spectator point for `<name>`. |
| `/pokedraft listarenas` | — | Lists all registered arenas, availability, and spectator-point status. |
| `/pokedraft deletearena <name>` | Arena name | Removes `<name>` from `arenas` and saves `config/pokedraft/pokedraft.yml`. |
| `/pokedraft kick <playerName>` | Exact username | Removes `<playerName>` from queue or forfeits them cleanly from an active tournament, restoring their backup. |
| `/pokedraft editor` | — | Opens the in-game **Admin Draft Studio** Hub (`StudioHubMenu`) for managing tier rosters, party imports, whitelist/blacklist, roll weights, and test packs. |
| `/pokedraft import <tier> <url\|file> <target>` | `<tier>`: `iron`..`apex`; `<target>`: HTTPS URL or filename | Bulk-imports Pokémon Showdown / Pokepaste / Pastebin sets into `<tier>` (`config/pokedraft/loadouts/<tier>.json`) and rebuilds draft pools live. |
| `/pokedraft cancel` | — | Emergency abort: ends active battles, cancels countdown/draft/bracket, refunds all participants, returns spectators, restores swapped backups, clears BossBars, and unlocks all arenas. |
| `/pokedraft reload` | — | Reloads `pokedraft.yml`, `gui_theme.json`, `tier_presets.json`, and `loadouts/*.json` from `config/pokedraft/`. |

### Permission Nodes (LuckPerms / NeoForge `PermissionAPI`)

PokeDraft Arena registers 5 NeoForge permission nodes and checks Bukkit/LuckPerms permissions reflectively on hybrid servers (Arclight) before falling back to NeoForge `PermissionAPI`:

| Node | Default | Scope |
| :--- | :--- | :--- |
| `pokedraft.play` | Allow (`true`) | Open `/pokedraft` / `/draft` / `/pd` and use player subcommands (`draft`, `leave`, `status`, `team`, `bracket`, `stats`, `top`, `spectate`). |
| `pokedraft.join.bronze` | Allow (`true`) | Join Bronze Cup queues (checked before entry fee withdrawal). |
| `pokedraft.join.silver` | Allow (`true`) | Join Silver Cup queues (checked before entry fee withdrawal). |
| `pokedraft.join.masters` | Allow (`true`) | Join Grand Masters queues (checked before entry fee withdrawal). |
| `pokedraft.admin` | OP Level `2` | Access Admin Panel, `/pokedraft editor`, `/pokedraft import`, `/pokedraft cancel`, `/pokedraft start/countdown/scheduler/econdebug/setarena/deletearena/listarenas/kick/reload`, and bypass `allowSameIpJoin`. |

### PlaceholderAPI Placeholders (Optional)

| Placeholder | Output |
| :--- | :--- |
| `%pokedraft_status%` | Global status (`Waiting` or `Running (<tier>)`) |
| `%pokedraft_status_<tier>%` | Status for `low`, `medium`, or `high` |
| `%pokedraft_players_joined_<tier>%` | Queued player count for `<tier>` |
| `%pokedraft_players_needed_<tier>%` | Remaining players needed to reach required minimum |
| `%pokedraft_wins%` | Player's total match wins |
| `%pokedraft_losses%` | Player's total match losses |
| `%pokedraft_tournaments_won%` | Player's tournament victories |
| `%pokedraft_earnings%` | Player's cumulative prize earnings |
| `%pokedraft_streak%` | Player's current match win streak |
| `%pokedraft_best_streak%` | Player's best match win streak |
| `%pokedraft_elo%` | Player's current PokeDraft ELO rating (starts at `1000`) |
| `%pokedraft_top_name_<N>%` | Username of rank `1`..`10` (`---` if empty) |
| `%pokedraft_top_wins_<N>%` | Match wins for rank `1`..`10` |
| `%pokedraft_top_tournaments_<N>%` | Tournament wins for rank `1`..`10` |
| `%pokedraft_top_elo_<N>%` | ELO rating for rank `1`..`10` |
| `%pokedraft_top_earnings_<N>%` | Total earnings for rank `1`..`10` |

---

## 4. Canonical File & Folder Structure

All configuration, database storage, and crash-safe player backups live exclusively inside `config/pokedraft/` (managed by `ModPaths`):

```text
config/pokedraft/
├── pokedraft.yml
├── gui_theme.json
├── tier_presets.json
├── imports/
│   └── <showdown-export>.txt
├── loadouts/
│   ├── iron.json
│   ├── emerald.json
│   ├── sapphire.json
│   ├── amethyst.json
│   └── apex.json
└── data/
    ├── pokedraft.db
    └── backups/
        └── <player-uuid>.dat
```

On startup, `ModPaths.ensureDirectoriesAndMigrate()` creates all folders and safely moves legacy config, database, loadout, and backup files from earlier versions into their canonical `config/pokedraft/` locations only when the new destination file does not already exist.

---

## 5. Complete Configuration Reference

### `config/pokedraft/pokedraft.yml`

| Key | Default | Description |
| :--- | :--- | :--- |
| `lowPlayersRequired` | `2` | Minimum players required to trigger Bronze (`low`) cup countdown. |
| `mediumPlayersRequired` | `2` | Minimum players required to trigger Silver (`medium`) cup countdown. |
| `highPlayersRequired` | `2` | Minimum players required to trigger Grand Masters (`high`) cup countdown. |
| `lowBet` | `1000` | Entry fee for `low` cup. |
| `mediumBet` | `5000` | Entry fee for `medium` cup. |
| `highBet` | `10000` | Entry fee for `high` cup. |
| `firstPlaceCut` | `60.0` | Percentage weight of distributable pot awarded to 1st place. |
| `secondPlaceCut` | `30.0` | Percentage weight of distributable pot awarded to 2nd place. |
| `thirdPlaceCut` | `10.0` | Percentage weight of distributable pot awarded to 3rd place. |
| `houseCutPercent` | `0.0` | Optional server house rake percentage (`0.0`–`50.0`) deducted from pots with `2+` participants before podium distribution. |
| `schedulerEnabled` | `false` | Enables automated recurring tournament scheduling via `TournamentScheduler`. |
| `schedulerMode` | `"interval"` | Scheduling mode: `"interval"` (every N minutes) or `"fixed_times"` (`HH:mm` clock schedule). |
| `schedulerIntervalMinutes` | `120` | Minutes between scheduled cups when `schedulerMode` is `"interval"`. |
| `schedulerFixedTimes` | `["12:00", "16:00", "20:00"]` | Daily `24h` (`HH:mm`) trigger times used when `schedulerMode` is `"fixed_times"`. |
| `schedulerTimezone` | `"UTC"` | Timezone ID (e.g., `"UTC"`, `"America/New_York"`) used by `fixed_times` scheduler mode. |
| `schedulerCupRotation` | `["low", "medium", "high"]` | Ordered cup tiers cycled on each scheduled trigger. |
| `schedulerMinOnlinePlayers` | `2` | Minimum online server player count required for a scheduled cup to trigger. |
| `discordWebhookEnabled` | `false` | Enables asynchronous Discord webhook embed announcements (`java.net.http.HttpClient`). |
| `discordWebhookUrl` | `""` | Discord webhook endpoint URL (`https://discord.com/api/webhooks/...`). |
| `discordAnnounceCountdown` | `true` | Posts an embed when a cup queue countdown opens. |
| `discordAnnounceWinner` | `true` | Posts an embed showing the Champion, podium payouts, participant count, and 6 drafted Pokémon when a tournament ends. |
| `discordServerName` | `"PokeDraft Arena"` | Username and footer name shown on Discord webhook embeds. |
| `discordEmbedColor` | `16498468` | Decimal RGB accent color for Discord embeds. |
| `shinyChance` | `4096` | Legacy global fallback value stored in config (`tier_presets.json` controls per-tier shiny odds during drafting). |
| `sendRestoreMessage` | `true` | Sends confirmation message when pre-match inventory, party, and location are restored. |
| `economyProvider` | `"auto"` | Economy backend selection: `"auto"` (Vault → EssentialsX → Pixelmon), `"vault"`, `"essentials"`, or `"pixelmon"`. |
| `currencySymbol` | `"$"` | Currency prefix used in Lobby lore, withdrawal prompts, refunds, and prize payout messages. |
| `dbUrl` | `jdbc:sqlite:<server>/config/pokedraft/data/pokedraft.db` | JDBC URL. Defaults to embedded SQLite; switch to `jdbc:mysql://host:3306/db` for MySQL. |
| `dbUser` | `root` | Database username (used for MySQL). |
| `dbPass` | `password` | Database password (used for MySQL). |
| `captainMinBst` | `580` | Minimum Base Stat Total required for Slot 1 Captain Pack pool. |
| `standardMinBst` | `420` | Minimum Base Stat Total required for Standard Packs (Slots 2–6). |
| `enforceTierBstRanges` | `true` | When `true`, default pixelmon pool rolls are filtered into the rolled tier's `tierBstRanges` `[min, max]` band (auto-widens cleanly if fewer than 3 unused matches remain). |
| `tierBstRanges` | `iron: 420-485`, `emerald: 485-525`, `sapphire: 525-565`, `amethyst: 565-600`, `apex: 600-999` | Configurable per-tier BST `[min, max]` ranges for default rolls and Draft Studio advisories (never excludes admin custom sets). |
| `draftPoolMode` | `"hybrid"` | Controls draft pack sourcing: `"hybrid"` (custom vaults first, default fills gaps), `"custom_only"` (exclusively custom `loadouts/*.json` sets), or `"default_only"` (ignore custom vaults). |
| `lobbyCountdownSeconds` | `300` | Global BossBar countdown duration (in seconds) once minimum players join. |
| `lobbyBroadcastMilestones` | `[300, 180, 60, 30, 10]` | Seconds remaining at which server-wide chat announcements trigger. |
| `autoStartAtMinPlayers` | `true` | Automatically starts lobby countdown when queue hits required player count. |
| `draftTimeoutSeconds` | `120` | Total time allowed per player to finish drafting 6 Pokémon before auto-draft triggers. |
| `draftRerollTokens` | `1` | Tactical reroll tokens granted per player after drafting (`0`–`5`; set `0` to disable non-Captain mulligans). |
| `previewSeconds` | `15` | Team Preview & Lead selection duration before battle countdown begins. |
| `interRoundSeconds` | `10` | Break duration between bracket rounds. |
| `reconnectGraceSeconds` | `15` | Base disconnect grace period reference value. |
| `offlineMatchGraceSeconds` | `30` | Seconds before an offline paired player forfeits their match. |
| `inBattleDisconnectGraceSeconds` | `15` | Seconds an active battle participant has to reconnect before forfeiting. |
| `maxBattleDurationSeconds` | `360` | Sudden Death battle time limit (`360s` = 6 minutes). |
| `battleTurnTimeSeconds` | `45` | Per-turn Pixelmon battle timer to prevent stalling. |
| `revealOpponentSets` | `false` | If `true`, reveals opponent moves/items during Team Preview; otherwise shows species + effective tiers only. |
| `allowSameIpJoin` | `true` | Allows multiple accounts sharing the same IP address to join tournaments. Set `false` to block alt farming (bypassed by `pokedraft.admin`). |
| `blockedCommands` | `[pc, gts, trade, poketrade, ah, ec, enderchest, home, tpa, tp, spawn, warp, pokeheal]` | Commands blocked while a player is locked inside an active tournament (`/pokedraft`, `/draft`, and `/pd` are always allowed). |
| `captainTierWeights` | `{iron: 0.0, emerald: 0.15, sapphire: 0.35, amethyst: 0.35, apex: 0.15}` | Tier roll weights for Slot 1 Captain Pack. |
| `standardTierWeights` | `{iron: 0.35, emerald: 0.30, sapphire: 0.20, amethyst: 0.12, apex: 0.03}` | Tier roll weights for Standard Packs (Slots 2–6). |
| `speciesBlacklist` | `[]` | Lowercase species names excluded from all draft pools (e.g., `["arceus", "eternatus"]`). |
| `captainWhitelist` | `[]` | Species allowed in the Captain pool regardless of `captainMinBst`. |
| `lowTierLore` / `mediumTierLore` / `highTierLore` | Tier lore lines | Lore shown on the Bronze, Silver, and Masters lobby cards (`%amount%` expands to entry fee). |
| `arenas` | `[Arena 1]` | List of `{name, dimension, p1x, p1y, p1z, p2x, p2y, p2z}` objects managed by `/pokedraft setarena`. |
| `rewards` | See example below | Console commands executed silently (`withSuppressedOutput()`) for the tournament winner per cup tier (`%player%` expands to winner username). |

#### Example `rewards` Section in `pokedraft.yml`

Always namespace Minecraft and Pixelmon commands (`minecraft:give` and `pixelmon:*`) so plugin suites like EssentialsX on Arclight do not hijack `/give`:

```yaml
rewards:
  low:
    - "minecraft:give %player% pixelmon:rare_candy 1"
  medium:
    - "minecraft:give %player% pixelmon:rare_candy 3"
  high:
    - "minecraft:give %player% minecraft:diamond 5"
    - "minecraft:give %player% pixelmon:master_ball 1"
```

---

### `config/pokedraft/gui_theme.json`

Controls resource pack mode, animation duration, custom font menu titles, and every item/CMD icon mapping:

```json
{
  "useResourcePack": true,
  "packOpeningTicks": 42,
  "lobby": { "vanillaTitle": "§6§lPokeDraft §8| §fLobby", "resourcePackTitle": "\uF830\uE001" },
  "draftBoard": { "vanillaTitle": "§6§lPokeDraft §8| §fDraft Board", "resourcePackTitle": "\uF830\uE002" },
  "packSelection": { "vanillaTitle": "§6§lPokeDraft §8| §fPack Selection", "resourcePackTitle": "\uF830\uE003" },
  "teamPreview": { "vanillaTitle": "§6§lPokeDraft §8| §fTeam Preview", "resourcePackTitle": "\uF830\uE004" },
  "packOpening": { "vanillaTitle": "§6§lPokeDraft §8| §fOpening Pack...", "resourcePackTitle": "\uF830\uE005" },
  "studioHubTitle": { "vanillaTitle": "Draft Studio | Hub", "resourcePackTitle": "\uF830\uE006" },
  "studioBrowserTitle": { "vanillaTitle": "Draft Studio | Roster", "resourcePackTitle": "\uF830\uE007" },
  "studioInspectorTitle": { "vanillaTitle": "Draft Studio | Editor", "resourcePackTitle": "\uF830\uE008" },
  "tacticalTeamTitle": { "vanillaTitle": "PokeDraft | Your Squad", "resourcePackTitle": "\uF830\uE009" }
}
```

- `useResourcePack`: `false` by default; set to `true` once clients receive `PokeDraftArena-ResourcePack-1.21.1.zip`.
- `packOpeningTicks`: `42` by default (2.1 seconds, matching the 12-frame weighted `booster_pack.png.mcmeta` animation with keyframe audio at ticks `0`, `10`, `22`, `36`).
- `tierIcons`, `tierGlassPanes`, and named `IconSpec` entries (`vanillaItemId`, `packModelData`, `glint`): allow swapping any vanilla fallback item or custom model data ID without recompiling.

---

### `config/pokedraft/tier_presets.json`

Defines stat, ability, move power, shiny chance, and held-item pools for each of the 5 Crest tiers:

| Tier | `minIv` | `perfectIvCount` | `totalEvs` | `hiddenAbilityChance` | `shinyChance` | `optimizeNature` | `minMovePower` | Default `heldItemPool` |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| `iron` | `10` | `1` | `128` | `0.10` | `0.00` | `false` | `45` | `pixelmon:oran_berry`, `pixelmon:sitrus_berry` |
| `emerald` | `15` | `2` | `252` | `0.25` | `0.01` | `true` | `60` | `pixelmon:sitrus_berry`, `pixelmon:leftovers`, `pixelmon:rocky_helmet` |
| `sapphire` | `20` | `3` | `380` | `0.45` | `0.02` | `true` | `70` | `pixelmon:leftovers`, `pixelmon:heavy_duty_boots`, `pixelmon:expert_belt`, `pixelmon:focus_sash` |
| `amethyst` | `26` | `4` | `508` | `0.65` | `0.05` | `true` | `80` | `pixelmon:life_orb`, `pixelmon:choice_band`, `pixelmon:choice_specs`, `pixelmon:choice_scarf`, `pixelmon:assault_vest` |
| `apex` | `31` | `6` | `510` | `0.85` | `0.10` | `true` | `90` | `pixelmon:life_orb`, `pixelmon:choice_band`, `pixelmon:choice_specs`, `pixelmon:choice_scarf`, `pixelmon:leftovers`, `pixelmon:focus_sash` |

---

### `config/pokedraft/loadouts/<tier>.json`

One JSON file per Crest tier (`iron.json`, `emerald.json`, `sapphire.json`, `amethyst.json`, `apex.json`). Managed automatically by Admin Draft Studio (`/pd editor`) and `/pd import`, or edited manually as curated sets:

```json
{
  "Garchomp": {
    "species": "Garchomp",
    "form": "",
    "moves": ["Earthquake", "Outrage", "Swords Dance", "Stone Edge"],
    "ability": "Rough Skin",
    "nature": "Jolly",
    "heldItem": "pixelmon:life_orb",
    "ivs": { "hp": 31, "attack": 31, "defense": 31, "spatk": 31, "spdef": 31, "speed": 31 },
    "evs": { "attack": 252, "speed": 252, "hp": 4 },
    "shiny": false,
    "captainOnly": false,
    "weight": 1.0
  }
}
```

If a drafted species has a curated entry in its effective tier's loadout file, that exact moveset/EV/IV/held item/form/shiny spread is applied; otherwise the mod auto-builds a set scaled to `tier_presets.json`.

---

## 6. Admin Draft Studio & Player Tactical Squad Console

### Admin Draft Studio (`/pokedraft editor` / `/pd editor`)
- **Studio Hub (`StudioHubMenu`):** Overview of all 5 Tier Vaults (entry counts + live Captain/Standard weight percentages), Captain Whitelist (`WL`), Species Blacklist (`BL`), Weights & BST Tuner (`WTS`), Test Pack Simulator (`TEST`), and Live Reload (`pokedraft.yml`, `gui_theme.json`, `loadouts/*.json`, and `DraftPoolManager`).
- **Tier Roster Browser (`StudioTierBrowserMenu`):** Paginated 28-slot browser with live chat search, sorting (`Name A-Z`, `Weight High-Low`, `Captain First`), 1-Click Party Importer, Quick-Add starter generator, Right-Click Clone, and Shift+Right-Click Delete.
- **1-Click Party Importer (`StudioPartyImportMenu`):** Extracts exact species, form, ability, nature, held item ID, IVs, EVs, moves, and shiny status straight from your party slots `1`–`6` into any Tier Vault or Whitelist/Blacklist.
- **Visual Set Inspector (`StudioSetInspectorMenu`) & Sub-Pickers:** Edit Move Slots `1`–`4` (`StudioMovePickerMenu`), Nature (`StudioNaturePickerMenu`), Held Item (`StudioHeldItemPickerMenu` including "Use Item In My Hand"), Ability, Form/Shiny, EV/IV spreads, Target Tier promotion/demotion, Roll Weight, Captain-Only flag, and live Dry-Run Build Validation before clicking `SAVE`.
- **Showdown / Pokepaste Bulk Importer (`/pokedraft import <tier> <url|file> <target>`):**
  - Supports single-set or multi-set Showdown exports (`Pokepast.es` `/raw` and `Pastebin.com` `/raw/` URLs fetched asynchronously up to 256 KB, or `.txt` files placed inside `config/pokedraft/imports/`).
  - Automatically parses nicknames, genders, forms (`-Alola`, `-Galar`, `-Hisui`, `-Paldea`, `-Mega`, `-Therian`, `-Wash`, etc.), `@ Held Item`, `Ability:`, `Shiny: Yes`, `EVs:`, `IVs:`, `<Nature> Nature`, and 4 moves, validates against Pixelmon species registries, and refreshes `DraftPoolManager` immediately.
- **Draft Pool Mode & Tier BST Range Toggles (`StudioWeightsMenu` Slots 38 & 40 / `pokedraft.yml`):**
  - `Tier BST Ranges` (Slot `38`, `enforceTierBstRanges`): **Left-Click** toggles ON/OFF whether default pool rolls stay within each tier's `tierBstRanges` `[min, max]` band (`Iron: 420–485`, `Emerald: 485–525`, `Sapphire: 525–565`, `Amethyst: 565–600`, `Apex: 600–999`), auto-widening cleanly to `standardMinBst` / `captainMinBst` if `< 3` unused species remain. **Right-Click** opens `StudioBstRangesMenu` to customize every tier's `[min, max]` BST bounds directly in-game! Custom sets in `loadouts/*.json` are always allowed regardless of BST.
  - **Live Pixelmon BST Readouts:** All Draft Studio menus (`StudioHubMenu`, `StudioTierBrowserMenu`, `StudioSetInspectorMenu`, `StudioPartyImportMenu`, and `StudioTestPackMenu`) compute and show each species/form's exact live Pixelmon BST and flag out-of-range sets with an advisory warning.
  - `HYBRID` (`"hybrid"`, default): Prioritizes your curated `loadouts/<tier>.json` sets in the rolled tier by weight, and fills any remaining slots in a 3-card pack from the BST-filtered default Pixelmon pool.
  - `CUSTOM ONLY` (`"custom_only"`): Rolls exclusively from your custom `loadouts/*.json` vaults (falling back across other custom tiers if the rolled tier runs out of unique species, and warning only if all 5 vaults combined have fewer than 3 unused unique species remaining). **Recommended minimum custom roster for `custom_only`:** at least `18` unique species total across the 5 vaults (ideally `5–10+` entries per tier) so every player receives unique 3-card packs without shortages.
  - `DEFAULT ONLY` (`"default_only"`): Ignores `loadouts/*.json` completely and rolls purely from the BST-filtered default Pixelmon pool (`captainMinBst`, `standardMinBst`, `captainWhitelist`, `speciesBlacklist`).

### Player Tactical Squad Console (`/pokedraft team` / `/pd team`)
- During Draft Phase, `/pd team` re-opens your active Draft UI; after Draft Phase completes, it opens the `54`-slot **Tactical Squad Console**.
- **Click-to-Swap Battle Order:** Click any two drafted Pokémon slots (when not in `COUNTDOWN` or `IN_BATTLE`) to swap battle order—keeping Battle Slot #1 (`Slot 10`) synced cleanly as your active Lead while preserving each Pokémon's Captain/Chemistry metadata.
- **Tactical Mulligan Rerolls (`draftRerollTokens`):** Select any non-Captain Pokémon and click `REROLL` to spend 1 token (`PackOpeningMenu` → `PackSelectionMenu` in reroll mode) for 3 fresh Standard choices; Chemistry recalculates automatically after picking, or closing early preserves your original Pokémon safely.

---

## 7. Gameplay Mechanics Reference

1. **Lobby Queue & Global 5-Minute Countdown:** Once enough players join a cup (`Bronze`, `Silver`, or `Masters`), a global BossBar (`lobbyCountdownSeconds = 300s`) counts down while other players can still enter the same cup.
2. **Captain Slot (`Slot 1`) vs Standard Packs (`Slots 2–6`):**
   - Slot 1 pulls from high-BST or whitelisted Pokémon (`captainMinBst = 580` / `captainWhitelist`) using `captainTierWeights`.
   - Slots 2–6 pull from `standardMinBst = 420` using `standardTierWeights`.
   - Clicking a pack plays the 42-tick (`2.1s`) grey-tone card peel animation before opening the 3-choice Pack Selection screen.
3. **5-Tier Crest Scaling & Type/Gen Chemistry:**
   - Every Pokémon rolls a base tier (`Iron` → `Emerald` → `Sapphire` → `Amethyst` → `Apex`).
   - Whenever drafted teammates share an **Elemental Type** or **Generation**, each distinct shared type adds `+1` Chemistry stack and sharing a generation adds `+1` Chemistry stack.
   - Each Chemistry stack upgrades a Pokémon's effective tier by `+1` step (capped at `Apex`), automatically rebuilding its IVs, EVs, moves, nature, and held item to match the higher tier preset or curated loadout.
   - Selecting any Pokémon on the Draft Board's Chemistry/Lead row swaps your active Lead Pokémon cleanly, or you can pick your Lead during the pre-battle Team Preview.
4. **ESC Re-open & Draft Console:** Closing the draft GUI early (`ESC`/`E`) pauses without forfeiting; players receive a clickable chat link (`/pokedraft draft`) and (when an empty inventory slot is available) a temporary **Draft Console** compass item without touching or clearing their existing inventory (spawn protection bypassed via `EventPriority.HIGHEST`). After drafting completes, players manage battle order and rerolls anytime via `/pokedraft team`.
5. **Battle-Only Party Swap, Anti-Dupe, Theft Locks & Instant Restore:**
   - Players keep their **real Pixelmon party and real inventory** untouched throughout Lobby, Draft Phase, and between bracket rounds.
   - Pre-match inventory, Pixelmon party, and coordinates are backed up to `config/pokedraft/data/backups/<uuid>.dat` **only when a match enters `COUNTDOWN`** right before arena teleport (guarded against overwriting existing backups).
   - Every temporary tournament Pokémon receives `untradeable`, `unbreedable`, and `pokedraft_temp` flags (plus Pixelmon `9.4.3+` `setLocked(true)` via reflection). While a player's party is swapped, changing held items (`HeldItemChangedEvent.Pre`), outside-battle send-outs (`PokemonSendOutEvent.Pre`), trading, PokéBall throws/impacts, item drops, containers, item frames, armor stands, `pixelmon:poke_ball_stand`, PCs, healers, cloning machines, and trade machines are blocked.
   - **Pre-Match Battle Resolver & Arena Protection:** Before entering arena countdown, non-PvP battles (wild/NPC) are automatically closed cleanly; active external PvP battles grant a `10s` grace window before forfeiting. During arena countdown and battle, players are invulnerable to environmental/entity damage, fall damage/fire is cleared on teleport, and food/saturation stay topped up. Failed synchronous battle launches retry once after `1s`, or cancel cleanly with instant party restore and arena release.
   - **Draft-Dodge Forfeit & Clean Shutdown:** `/pokedraft leave` refunds the entry fee ONLY during Lobby Queue / Countdown; once Draft Phase or Bracket begins, `/pokedraft leave` forfeits with **no refund** (keeping the fee in the tournament pot), immediately restores any swapped backup, removes Draft Console items, and advances opponents. HikariCP connection pools shut down cleanly at `ServerStoppedEvent` (`DatabaseManager.shutdown()`) so SQLite files never remain locked on Windows servers.
   - **Immediately when any battle ends** (normal win/loss, Sudden Death timeout, flee, forfeit, `/pd kick`, `/pd cancel`, tournament completion, or server stop), **both the winner and the loser** are immediately restored to their real party (all 6 slots synced via `setNeedsSaving()` + `sendClientUpdatePacket()`), real inventory, and pre-match position, and online `.dat` backups are cleared. Offline players keep their `.dat` backup safely on disk and restore automatically on next login.
   - Dropping items and economy/storage commands (`blockedCommands`) are blocked during active tournaments; if the `draftTimeoutSeconds` timer expires, unpicked slots are auto-completed, and `offlineMatchGraceSeconds` (`30s`) / `inBattleDisconnectGraceSeconds` (`15s`) handle match disconnects cleanly.
6. **Normalized Prize Pool Splits:** At tournament completion, prize percentages normalize dynamically over active podium placements so `100%` of `currentPot` is always paid out (e.g., default `60/30/10` becomes `67%/33%` in a 2-player tournament with rounding remainder awarded to 1st place; `3`-player tournaments pay `1st`, `2nd`, and `3rd`; `4+` player tournaments split `3rd` evenly between semifinalists).
7. **Bag Ban & Sudden Death Tiebreaker:** Tournament battles strictly ban Bag opening and Bag item usage using BOTH native Pixelmon `pixelmon:bag` `BattleRule` (`ContextKeys.BAG_CLAUSE` + `sync_context`) and server event cancellation (`BagItemEvent.CollectItems.Pre`, `BagItemEvent.SelectItem.Pre`, `UseBattleItemEvent`), alongside Level Cap 100, Full Heal, 6v6, and `battleTurnTimeSeconds`. Battles display a **Sudden Death** BossBar & actionbar timer (`maxBattleDurationSeconds`, default `360s`). If time expires, the winner is decided cleanly by:
   1. More remaining alive Pokémon
   2. Higher combined remaining HP percentage
   3. Higher total damage dealt in the match

---

## 8. Quick Troubleshooting

- **Resource pack fails to download on PebbleHost / Dropbox:**
  - Dropbox links must end with `?dl=1` (change `?dl=0` to `?dl=1`).
  - Always update `resource-pack-sha1` in `server.properties` whenever you update `PokeDraftArena-ResourcePack-1.21.1.zip`. If clients keep an older cached version after a pack update, delete `.minecraft/downloads` or change the ZIP filename/URL slightly to force clients to re-fetch.
- **Custom GUI textures look misaligned or show white boxes:**
  - Verify `useResourcePack` is `true` in `config/pokedraft/gui_theme.json` and run `/pokedraft reload`.
  - Confirm `resource-pack-sha1` matches the lowercase 40-character SHA-1 hash of your uploaded resource pack ZIP (`05c8235ee5d2ace4bccd37f96a943296e6120a89` for the v1.0.0 release pack).
- **EssentialsX `/give` fails on winner rewards (Arclight / hybrid servers):**
  - Replace `give %player% rare_candy ...` with `minecraft:give %player% pixelmon:rare_candy <amount>` in `config/pokedraft/pokedraft.yml` (`BracketManager` also auto-normalizes legacy `give %player% rare_candy` defaults and suppresses console feedback).
- **MySQL errors on startup:**
  - Leave `dbUrl` on the default SQLite path (`config/pokedraft/data/pokedraft.db`) unless you intentionally run a dedicated MySQL/MariaDB server with the MySQL JDBC driver installed.
