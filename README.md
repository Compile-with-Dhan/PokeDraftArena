# RareCandy Raffle Tournament

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.21.1-brightgreen.svg" alt="Minecraft Version">
  <img src="https://img.shields.io/badge/Modloader-NeoForge-orange.svg" alt="Modloader">
  <img src="https://img.shields.io/badge/Pixelmon-9.3.16-blue.svg" alt="Pixelmon Version">
  <img src="https://img.shields.io/badge/License-MIT-yellow.svg" alt="License">
</p>

A server-side NeoForge modification designed for Pixelmon environments. This mod introduces an automated, tier-based raffle tournament system complete with dynamic matchmaking, multi-arena battle management, economic pot distribution, and native UI integrations.

## Features

* Multi-Tier System: Isolated matchmaking queues for Low, Medium, and High betting tiers.
* Automated Matchmaking: Handles player brackets, byes, and arena assignments without admin intervention.
* Economy Integration: Dynamically pools entry fees and distributes winnings to the top three placements based on configurable percentages.
* Secure Inventory Management: Backs up physical player inventories, world coordinates, and party data to the disk to prevent data loss during unexpected server crashes.
* In-Game Configuration: Admins can set spawn points for multiple arenas and execute forced tournament starts directly via commands or interactive GUI panels.
* PlaceholderAPI Support: Exposes queue metrics and active tournament statuses for server scoreboards.

## Prerequisites

* Java Development Kit (JDK) 21
* NeoForge 1.21.1
* Pixelmon Mod
* PlaceholderAPI (Optional, for scoreboard integration)

## Configuration

All configuration files are generated automatically in the server directory under `config/rtourna/`.

* `rtourna.yml`: Controls arena coordinates, tier-specific entry fees, player requirements, pot distribution percentages, and static item rewards.
* `database.db`: A local SQLite fallback database tracking locked player teams if MySQL is not configured.

To ensure battles do not default to Pixelmon's sky arenas, set `use-battle-arenas=false` in the server's `pixelmon.hocon` configuration file.

## Commands and Permissions

| Command | Permission Level | Description |
|---|---|---|
| `/rtourna` | Default | Opens the main entry and queue GUI. |
| `/rtourna start [tier]` | OP (Level 2) | Bypasses queue requirements and forces a tournament start. |
| `/rtourna setarena <name> <p1/p2>` | OP (Level 2) | Sets player spawn points for an arena at your current coordinates. |
| `/rtourna listarenas` | OP (Level 2) | Prints all registered arenas and their current occupancy status. |
| `/rtourna kick <player>` | OP (Level 2) | Kicks a player from the queue or an active match, advancing their opponent. |
| `/rtourna reload` | OP (Level 2) | Reloads the configuration file from disk. |

## Building from Source

This project utilizes Gradle and is configured for automated CI/CD deployment via GitHub Actions.

To compile manually via the terminal:

1. Clone the repository.
2. Navigate to the root directory.
3. Execute the Gradle wrapper:
   ```bash
   ./gradlew build