# Gameplay Mechanics & Troubleshooting

---

## Core Tournament Mechanics

### 1. Battle-Only Party Swaps & Crash-Safe `.dat` Backups
- Players keep their **real Pixelmon party and inventory** untouched during Lobby, Draft Phase, and between rounds.
- Pre-match party, inventory, and coordinates are backed up to `config/pokedraft/data/backups/<uuid>.dat` **right when a match enters `COUNTDOWN`** before arena teleport (guarded against overwriting existing backups).
- Every temporary tournament Pokémon receives `untradeable`, `unbreedable`, and `pokedraft_temp` flags (plus Pixelmon `9.4.3+` `setLocked(true)` via reflection). While swapped, changing held items, outside-battle send-outs, trading, PokéBall impacts, drops, containers, item frames, armor stands, `poke_ball_stand`, PCs, healers, cloning machines, and trade machines are blocked.
- Immediately after any match resolves — with a `20`-tick (`1s`) battle teardown delay and camera/movement reset (`resetPlayerCameraAndState`) to avoid Pixelmon camera lock bugs — both players restore cleanly to their real party, inventory, and saved coordinates. Offline players keep their `.dat` backup safely and restore automatically on next login.

### 2. Normalized Prize Pools & House Rake
- When `initialParticipantCount >= 2` and `houseCutPercent > 0`, `houseFee = floor(currentPot * (houseCutPercent / 100.0))` is deducted before splitting `distributablePot` using normalized `firstPlaceCut / secondPlaceCut / thirdPlaceCut` weights so `100%` of the distributable pot pays out.
- Single-player (`1`-participant) edge cases refund `100%` with zero house rake.

### 3. Bag Ban & Sudden Death Tiebreaker
- Tournament battles enforce Level Cap `100`, Full Heal, `battleTurnTimeSeconds`, and a strict Bag ban via both Pixelmon `pixelmon:bag` rules and server event cancellation.
- If `maxBattleDurationSeconds` (`360s`) expires, the winner is determined by:
  1. More remaining alive Pokémon
  2. Higher combined remaining HP percentage
  3. Higher total damage dealt during the match

---

## Troubleshooting

- **Resource pack fails to download (Dropbox / PebbleHost):**
  - Change Dropbox `?dl=0` to `?dl=1`.
  - Confirm `resource-pack-sha1` in `server.properties` matches `05c8235ee5d2ace4bccd37f96a943296e6120a89`. If players have an old pack cached, delete `.minecraft/downloads` or adjust the ZIP filename/URL slightly.
- **Custom GUI textures show white boxes or vanilla chests:**
  - Set `"useResourcePack": true` in `config/pokedraft/gui_theme.json` and run `/pd reload`.
- **Matches fail to start or arenas look busy:**
  - Verify at least one arena has valid `p1` and `p2` coordinates via `/pd listarenas` (and `spec` if using `/pd spectate`), and make sure WorldGuard/protection flags allow Pixelmon battles inside the arena region.
- **EssentialsX `/give` fails on Arclight winner rewards:**
  - Namespace vanilla/Pixelmon commands in `pokedraft.yml`: `minecraft:give %player% pixelmon:rare_candy 1`.
- **MySQL connection errors:**
  - Leave `dbUrl` on the default embedded SQLite path unless you run a dedicated MySQL/MariaDB server with its JDBC driver installed.
