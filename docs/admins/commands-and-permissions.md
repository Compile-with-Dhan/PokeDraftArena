# Commands & Permissions

Primary root command: `/pokedraft`. Both `/draft` and `/pd` mirror every subcommand identically.

---

## Player Commands (`pokedraft.play`)

| Command | Aliases | Description |
| :--- | :--- | :--- |
| `/pokedraft` | `/draft`, `/pd` | Opens the Lobby GUI, or re-opens your active Draft UI if a draft is running. |
| `/pokedraft draft` | `/draft draft`, `/pd draft` | Re-opens your active Draft Board or Pack Selection menu after pressing `ESC`. |
| `/pokedraft leave` | `/draft leave`, `/pd leave` | Leaves queue with a full refund during Lobby/Countdown, or **forfeits with no refund** once Draft Phase or Bracket has started. |
| `/pokedraft status` | `/draft status`, `/pd status` | Prints current tournament phase (`IDLE`, `COUNTDOWN`, `DRAFTING`, `BRACKET`), queue counts, prize pot, and remaining timer. |
| `/pokedraft team` | `/draft team`, `/pd team` | Re-opens active Draft UI during Draft Phase, or opens the `54`-slot **Tactical Squad Console** to swap battle order and use `draftRerollTokens`. |
| `/pokedraft bracket` | `/draft bracket`, `/pd bracket` | Displays the current round number, active pairings, and advancing winners. |
| `/pokedraft stats [player]` | `/draft stats`, `/pd stats` | Displays matches won/lost, win rate, tournaments won, ELO rating, streak, and total earnings. |
| `/pokedraft top [wins\|tournaments\|elo\|earnings]` | `/draft top`, `/pd top` | Displays the ranked Top-10 leaderboard in chat. |
| `/pokedraft spectate [player\|leave]` | `/draft spectate`, `/pd spectate` | Teleports non-combatants to an active match's arena spectator point, or returns safely with `leave`. |

---

## Admin Commands (`pokedraft.admin` or OP Level 2)

| Command | Arguments | Description |
| :--- | :--- | :--- |
| `/pokedraft editor` | — | Opens the in-game **Admin Draft Studio** Hub (`StudioHubMenu`). |
| `/pokedraft import <tier> <url\|file> <target>` | `<tier>`: `iron`..`apex`; `<target>`: HTTPS URL or filename | Bulk-imports Pokémon Showdown / Pokepast.es / Pastebin sets into `loadouts/<tier>.json` and rebuilds draft pools live. |
| `/pokedraft start [tier]` | `low`, `medium`, `high` (default `low`) | Force-starts the specified cup immediately. |
| `/pokedraft countdown <tier> [seconds]` | `<tier>`: `low` \| `medium` \| `high`; `[seconds]`: `5`–`3600` | Starts or overrides the global BossBar countdown timer. |
| `/pokedraft scheduler <status\|trigger\|toggle>` | `status`, `trigger`, or `toggle` | Inspects recurring scheduler state, triggers the next cup countdown immediately, or toggles `schedulerEnabled`. |
| `/pokedraft cancel` | — | Emergency abort: ends active battles, cancels countdown/draft/bracket, refunds participants, returns spectators, restores backups, clears BossBars, and unlocks arenas. |
| `/pokedraft setarena <name> <p1\|p2\|spec>` | Arena name; `p1`, `p2`, or `spec` | Saves your current coordinates and dimension as Player 1 spawn, Player 2 spawn, or spectator point. |
| `/pokedraft listarenas` | — | Lists all registered arenas, availability, and spectator-point status. |
| `/pokedraft deletearena <name>` | Arena name | Removes `<name>` from `arenas` and saves `pokedraft.yml`. |
| `/pokedraft kick <playerName>` | Exact username | Removes `<playerName>` from queue or forfeits them cleanly from an active tournament, restoring their backup. |
| `/pokedraft econdebug` | — | Prints active `EconomyBridge` provider, detected Bukkit plugins (`Vault`, `Essentials`), and caller live balance. |
| `/pokedraft reload` | — | Reloads `pokedraft.yml`, `gui_theme.json`, `tier_presets.json`, `loadouts/*.json`, and refreshes `DraftPoolManager` & `TournamentScheduler`. |

---

## Permission Nodes (LuckPerms / NeoForge `PermissionAPI`)

On hybrid servers (Arclight), PokeDraft checks Bukkit/LuckPerms permissions reflectively before falling back to NeoForge `PermissionAPI`:

| Node | Default | Scope |
| :--- | :--- | :--- |
| `pokedraft.play` | Allow (`true`) | Use `/pokedraft` (`draft`, `leave`, `status`, `team`, `bracket`, `stats`, `top`, `spectate`). |
| `pokedraft.join.bronze` | Allow (`true`) | Join Bronze Cup queues (checked before entry fee withdrawal). |
| `pokedraft.join.silver` | Allow (`true`) | Join Silver Cup queues (checked before entry fee withdrawal). |
| `pokedraft.join.masters` | Allow (`true`) | Join Grand Masters queues (checked before entry fee withdrawal). |
| `pokedraft.admin` | OP Level `2` | Access Admin Panel, `/pd editor`, `/pd import`, `/pd cancel`, `/pd start`, `/pd countdown`, `/pd scheduler`, `/pd econdebug`, arena management, `/pd kick`, `/pd reload`, and bypass `allowSameIpJoin`. |
