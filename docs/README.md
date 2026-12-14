# PokeDraft Arena

**PokeDraft Arena** (`pokedraft`) is a competitive sealed-pack tournament mod for **Pixelmon (Minecraft 1.21.1 / NeoForge)** where players enter cup queues, open 6 randomized booster packs, stack Type & Generation Chemistry synergies, and battle in automated brackets — **without ever risking or using their personal survival Pokémon**.

---

## Requirements & Compatibility

| Component | Supported Version |
| :--- | :--- |
| **Minecraft** | `1.21.1` (`[1.21.1, 1.22)`) |
| **Mod Loader** | NeoForge `21.1.248+` (`[21.1.0,)`) |
| **Java** | Java `21` |
| **Pixelmon** | `9.4.2`, `9.4.3` & `9.4.4` (separate JARs on Modrinth / GitHub Releases) |
| **Server Type** | Pure **NeoForge 1.21.1** or **Arclight / Hybrid** |

### Bundled Dependencies (`jarJar`)
You do **not** need to install separate library mods — `SnakeYAML 2.6`, `HikariCP 5.1.0`, and `sqlite-jdbc 3.46.0.0` are bundled directly inside the mod JAR.

### Optional Server Integrations
- **Vault & EssentialsX (`2.22+`):** Reflective integration on Arclight/hybrid servers (automatically falls back to Pixelmon Pokédollars on pure NeoForge).
- **LuckPerms:** Checked reflectively alongside NeoForge `PermissionAPI`.
- **PlaceholderAPI:** Registers `%pokedraft_*%` personal stats, top-10 leaderboard, and live queue placeholders.
- **MySQL / MariaDB:** Configurable via `pokedraft.yml` (embedded SQLite works out of the box).

---

## Release Downloads

Pick the JAR matching your server's exact Pixelmon version:
- `PokeDraftArena-1.21.1-Pixelmon9.4.4-1.0.0.jar` — for **Pixelmon 9.4.4** (default)
- `PokeDraftArena-1.21.1-Pixelmon9.4.3-1.0.0.jar` — for **Pixelmon 9.4.3**
- `PokeDraftArena-1.21.1-Pixelmon9.4.2-1.0.0.jar` — for **Pixelmon 9.4.2**
- `PokeDraftArena-ResourcePack-1.21.1.zip` — optional server resource pack for custom arcade cabinet GUIs, animated booster packs, tier crests, and trophies (`SHA-1: 05c8235ee5d2ace4bccd37f96a943296e6120a89`)

> Start with [Installation & Quick Setup](getting-started/installation.md) to get your first arena running in under 5 minutes.
