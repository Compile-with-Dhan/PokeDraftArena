# RareCandy Raffle Tournament

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.21.1-brightgreen.svg" alt="Minecraft Version">
  <img src="https://img.shields.io/badge/NeoForge-21.1.248-orange.svg" alt="NeoForge Version">
  <img src="https://img.shields.io/badge/Pixelmon-9.4.1-blue.svg" alt="Pixelmon Version">
  <img src="https://img.shields.io/badge/Java-21-red.svg" alt="Java Version">
  <img src="https://img.shields.io/badge/Version-1.0.1-purple.svg" alt="Version">
</p>

An automated, tier-based raffle tournament modification designed for Pixelmon on Minecraft 1.21.1 / NeoForge 21.1.248. Introduces multi-tier betting pools, dynamic automated brackets, multi-arena battle management, economic pot distribution, and full player data protection.

---

## Features

* **Multi-Tier Betting Pools:** Isolated matchmaking queues for Low, Medium, and High entry tiers with configurable fee structures.
* **Automated Tournament Brackets:** Handles matchups, rounds, byes, and arena teleportation without requiring admin intervention.
* **Economic Pot Distribution:** Pools entry fees and dynamically distributes winnings to 1st, 2nd, and 3rd place finishers according to configurable percentages.
* **Inventory & Position Protection:** Automatically backs up physical inventories, coordinates, and party data to prevent data loss or item duplication across server restarts or crashes.
* **Arena Management:** Admins can easily set spawn points for multiple custom battle arenas.
* **PlaceholderAPI Integration:** Exposes active tournament status and queue counts for scoreboards and TAB lists.

---

## Configuration (`config/rtourna/`)

* `config/rtourna/rtourna.yml`: Controls arena coordinates, tier entry fees, minimum player requirements, pot distribution percentages, and static bonus rewards.
* `config/rtourna/database.db`: Local SQLite database tracking tournament states and locked player teams.

> [!TIP]
> To prevent battles from defaulting to Pixelmon sky arenas, ensure `use-battle-arenas=false` is set in your server's `pixelmon.hocon`.

---

## Commands & Permissions

| Command | Permission | Default | Description |
|---|---|---|---|
| `/rtourna` | *None* | Everyone | Opens the tournament selection and queue GUI. |
| `/rtourna start [tier]` | OP (Level 2) | OP (Level 2) | Bypasses queue requirements and forcefully starts a tournament. |
| `/rtourna setarena <name> <p1/p2>` | OP (Level 2) | OP (Level 2) | Sets player 1 or player 2 spawn points for an arena at your feet. |
| `/rtourna listarenas` | OP (Level 2) | OP (Level 2) | Lists all configured arenas and current occupancy status. |
| `/rtourna kick <player>` | OP (Level 2) | OP (Level 2) | Kicks a player from active queue or match, advancing the opponent. |
| `/rtourna reload` | OP (Level 2) | OP (Level 2) | Reloads `rtourna.yml` from disk. |

---

## Building from Source

```bash
./gradlew build
```
Built jar output is placed in `build/libs/`.
