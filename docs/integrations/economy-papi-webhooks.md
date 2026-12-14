# Economy, PlaceholderAPI, Webhooks & Scheduler

---

## Economy Bridge (`Vault` / `EssentialsX` / `Pixelmon`)

`EconomyBridge` uses 100% reflection (zero hard Bukkit runtime dependencies, safe on pure NeoForge):

- **`economyProvider: "auto"`:** Detects **Vault** first, then **EssentialsX (`2.22+` via `getUser(UUID)` / `Economy`)**, then falls back cleanly to **Pixelmon `BankAccountProxy`**.
- **Safe Failure Handling:** If an active Vault/EssentialsX provider throws during a transaction, PokeDraft logs the exact exception and returns `false` cleanly instead of silently charging Pokédollars.
- **Diagnostics:** Run `/pd econdebug` in-game to inspect the active provider, detected Bukkit plugins (`Vault`, `Essentials`), and your live balance.

---

## PlaceholderAPI Placeholders (`%pokedraft_...%`)

Automatically registered on hybrid servers when PlaceholderAPI is installed. Personal and top-10 placeholders read from an in-memory cache refreshed safely on writes so they never block the server thread:

| Placeholder | Output |
| :--- | :--- |
| `%pokedraft_status%` | Global status (`Waiting` or `Running (<tier>)`) |
| `%pokedraft_status_<tier>%` | Queue/running status for `low`, `medium`, or `high` |
| `%pokedraft_players_joined_<tier>%` | Queued player count for `<tier>` |
| `%pokedraft_players_needed_<tier>%` | Remaining players needed to reach minimum requirement |
| `%pokedraft_wins%` | Player's total match wins |
| `%pokedraft_losses%` | Player's total match losses |
| `%pokedraft_tournaments_won%` | Player's tournament victories |
| `%pokedraft_earnings%` | Player's cumulative formatted earnings (`ConfigManager.formatCurrency`) |
| `%pokedraft_streak%` | Player's current match win streak |
| `%pokedraft_best_streak%` | Player's best match win streak |
| `%pokedraft_elo%` | Player's current K=32 ELO rating (starts at `1000`) |
| `%pokedraft_top_name_<N>%` | Username of rank `1`..`10` (`---` if empty) |
| `%pokedraft_top_wins_<N>%` | Match wins for rank `1`..`10` |
| `%pokedraft_top_tournaments_<N>%` | Tournament wins for rank `1`..`10` |
| `%pokedraft_top_elo_<N>%` | ELO rating for rank `1`..`10` |
| `%pokedraft_top_earnings_<N>%` | Formatted earnings for rank `1`..`10` |

---

## Async Discord Webhooks

Uses Java 21's built-in `java.net.http.HttpClient` (`sendAsync`, 8-second timeout, zero server thread blocking):
1. Set `discordWebhookEnabled: true` and paste your Discord webhook URL into `discordWebhookUrl` in `pokedraft.yml`.
2. **`discordAnnounceCountdown`:** Posts cup name, entry fee, starting prize pot, countdown duration, and `/pokedraft` join command when a countdown begins.
3. **`discordAnnounceWinner`:** Posts Champion name, 1st/2nd/3rd payouts, participant count, and all 6 drafted Pokémon (including effective tiers & Chemistry upgrades).

---

## Automated Tournament Scheduler

Run recurring cups without staff intervention (`schedulerEnabled: true` in `pokedraft.yml`):
- **`interval` mode:** Triggers every `schedulerIntervalMinutes` minutes.
- **`fixed_times` mode:** Triggers at exact `24h` `HH:mm` clock times in `schedulerTimezone`.
- Skips triggering if a tournament or countdown is already active, or if online players `< schedulerMinOnlinePlayers`.
- Manage live via `/pd scheduler status`, `/pd scheduler trigger`, and `/pd scheduler toggle`.
