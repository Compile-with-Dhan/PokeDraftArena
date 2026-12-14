# `pokedraft.yml` Configuration Reference

`config/pokedraft/pokedraft.yml` is written in an organized 9-section layout with explanatory `#` comments and supports **non-destructive auto-merging** on startup and `/pd reload`.

---

## 1. Economy & Prize Pool

| Key | Default | Description |
| :--- | :---: | :--- |
| `economyProvider` | `"auto"` | Backend selector: `"auto"` (Vault → EssentialsX → Pixelmon), `"vault"`, `"essentials"`, or `"pixelmon"`. |
| `currencySymbol` | `"$"` | Currency prefix formatted via `ConfigManager.formatCurrency` (e.g. `$25,000`). |
| `houseCutPercent` | `0.0` | Server house rake percentage (`0.0`–`50.0`) deducted from pots with `2+` participants before podium distribution. |
| `lowBet` | `1000` | Entry fee for Bronze (`low`) cup. |
| `mediumBet` | `5000` | Entry fee for Silver (`medium`) cup. |
| `highBet` | `10000` | Entry fee for Grand Masters (`high`) cup. |
| `firstPlaceCut` | `60.0` | Weight of distributable pot awarded to 1st place. |
| `secondPlaceCut` | `30.0` | Weight of distributable pot awarded to 2nd place. |
| `thirdPlaceCut` | `10.0` | Weight of distributable pot awarded to 3rd place. |

---

## 2. Queue, Lobby & Anti-Alt Protection

| Key | Default | Description |
| :--- | :---: | :--- |
| `lowPlayersRequired` | `2` | Minimum queued players to trigger Bronze (`low`) countdown. |
| `mediumPlayersRequired` | `2` | Minimum queued players to trigger Silver (`medium`) countdown. |
| `highPlayersRequired` | `2` | Minimum queued players to trigger Grand Masters (`high`) countdown. |
| `autoStartAtMinPlayers` | `true` | Automatically starts lobby countdown when queue hits minimum player count. |
| `allowSameIpJoin` | `true` | Allow multiple accounts on the same IP (`false` blocks alt farming; bypassed by `pokedraft.admin`). |
| `lobbyCountdownSeconds` | `300` | Global BossBar countdown duration (seconds) before drafting locks. |
| `lobbyBroadcastMilestones` | `[300, 180, 60, 30, 10]` | Seconds remaining at which clickable announcements + notification chimes trigger. |

---

## 3. Draft, Team Preview & Battle Timers

| Key | Default | Description |
| :--- | :---: | :--- |
| `draftTimeoutSeconds` | `120` | Seconds allowed per player to finish drafting 6 Pokémon before auto-draft completes remaining picks. |
| `draftRerollTokens` | `1` | Tactical reroll tokens granted per player after drafting (`0`–`5`; `0` disables rerolls). |
| `previewSeconds` | `15` | Team Preview & Lead selection duration (seconds) before match teleport. |
| `interRoundSeconds` | `10` | Pause duration (seconds) between bracket rounds. |
| `battleTurnTimeSeconds` | `45` | Per-turn Pixelmon battle timer (seconds). |
| `maxBattleDurationSeconds` | `360` | Sudden Death battle time limit (`360s` = 6 minutes) before tiebreaker resolution. |
| `reconnectGraceSeconds` | `15` | Base disconnect grace period reference value. |
| `inBattleDisconnectGraceSeconds` | `15` | Seconds an active battle participant has to reconnect before forfeiting. |
| `offlineMatchGraceSeconds` | `30` | Seconds before an offline paired player forfeits their match. |
| `revealOpponentSets` | `false` | If `true`, reveals opponent moves/items during Team Preview; otherwise shows species + effective tiers only. |
| `sendRestoreMessage` | `true` | Sends chat confirmation when pre-match inventory, party, and location restore. |

---

## 4. Draft Pool, Tiers & Shiny Odds

| Key | Default | Description |
| :--- | :--- | :--- |
| `draftPoolMode` | `"hybrid"` | `"hybrid"` (custom first, default fills gaps), `"custom_only"`, or `"default_only"`. |
| `enforceTierBstRanges` | `true` | Filter default pool rolls into each tier's `tierBstRanges` `[min, max]` band (auto-widens if `< 3` unused matches). |
| `tierBstRanges` | `420-485`, `485-525`, `525-565`, `565-600`, `600-999` | Per-tier `min` and `max` BST ranges for `iron`, `emerald`, `sapphire`, `amethyst`, `apex`. |
| `captainMinBst` | `580` | Minimum Base Stat Total for Slot 1 Captain Pack pool. |
| `standardMinBst` | `420` | Minimum Base Stat Total for Standard Packs (Slots 2–6). |
| `shinyChance` | `4096` | Legacy global fallback shiny denominator (`tier_presets.json` controls per-tier draft rates). |
| `captainTierWeights` | `{iron: 0.0, emerald: 0.15, sapphire: 0.35, amethyst: 0.35, apex: 0.15}` | Relative roll weights for Slot 1 Captain Pack. |
| `standardTierWeights` | `{iron: 0.35, emerald: 0.30, sapphire: 0.20, amethyst: 0.12, apex: 0.03}` | Relative roll weights for Standard Packs (Slots 2–6). |
| `captainWhitelist` | `[]` | Lowercase species allowed in Captain Pool regardless of `captainMinBst`. |
| `speciesBlacklist` | `[]` | Lowercase species excluded from all draft pools (e.g. `["arceus", "eternatus"]`). |

---

## 5. Automated Tournament Scheduler

| Key | Default | Description |
| :--- | :---: | :--- |
| `schedulerEnabled` | `false` | Enables automated recurring tournaments via `TournamentScheduler`. |
| `schedulerMode` | `"interval"` | `"interval"` (every N minutes) or `"fixed_times"` (`HH:mm` clock schedule). |
| `schedulerIntervalMinutes` | `120` | Minutes between triggers when `schedulerMode` is `"interval"`. |
| `schedulerTimezone` | `"UTC"` | Timezone ID (e.g. `"UTC"`, `"America/New_York"`) for `"fixed_times"`. |
| `schedulerFixedTimes` | `["12:00", "16:00", "20:00"]` | Daily `24h` (`HH:mm`) trigger times used when `schedulerMode` is `"fixed_times"`. |
| `schedulerCupRotation` | `["low", "medium", "high"]` | Ordered cup tiers cycled on each scheduled trigger. |
| `schedulerMinOnlinePlayers` | `2` | Minimum online server players required for a scheduled cup to trigger. |

---

## 6. Discord Webhook Announcements

| Key | Default | Description |
| :--- | :---: | :--- |
| `discordWebhookEnabled` | `false` | Enables async Discord webhook embed posts (`java.net.http.HttpClient`). |
| `discordWebhookUrl` | `""` | Discord webhook URL (`https://discord.com/api/webhooks/...`). |
| `discordServerName` | `"PokeDraft Arena"` | Author/footer label shown on embeds. |
| `discordEmbedColor` | `16498468` | Decimal RGB accent color for embeds. |
| `discordAnnounceCountdown` | `true` | Posts an embed when a cup lobby countdown opens. |
| `discordAnnounceWinner` | `true` | Posts an embed showing Champion, payouts, participant count, and 6 drafted Pokémon. |

---

## 7. Cup Rewards, Blocked Commands & Lobby Lore

- **`rewards`:** Console commands executed silently (`withSuppressedOutput()`) for the tournament winner per cup tier (`%player%` expands to winner username). Always namespace commands (`minecraft:give` / `pixelmon:*`) on Arclight:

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

- **`blockedCommands`:** Default `[pc, gts, trade, poketrade, ah, ec, enderchest, home, tpa, tp, spawn, warp, pokeheal]` (`/pokedraft`, `/draft`, `/pd` are always allowed).
- **`lowTierLore` / `mediumTierLore` / `highTierLore`:** Lore lines displayed on Lobby cup cards (`%amount%` expands using `currencySymbol` + comma grouping).

---

## 8. Database Storage

| Key | Default | Description |
| :--- | :--- | :--- |
| `dbUrl` | `jdbc:sqlite:<server>/config/pokedraft/data/pokedraft.db` | JDBC connection URL. Use `jdbc:mysql://host:3306/db` for MySQL. |
| `dbUser` | `root` | MySQL username. |
| `dbPass` | `password` | MySQL password. |

---

## 9. Arenas

Managed automatically by `/pd setarena <name> <p1|p2|spec>` and `/pd deletearena <name>`, storing `name`, `dimension`, `p1x/p1y/p1z`, `p2x/p2y/p2z`, and optional `hasSpec`, `specX/specY/specZ`.
