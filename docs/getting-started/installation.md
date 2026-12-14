# Installation & Quick Setup

Follow these 4 steps to install **PokeDraft Arena** on a new or existing Pixelmon `1.21.1` server.

---

## Step 1: Install the Correct JAR
1. Download the JAR matching your Pixelmon build:
   - `PokeDraftArena-1.21.1-Pixelmon9.4.4-1.0.0.jar`
   - `PokeDraftArena-1.21.1-Pixelmon9.4.3-1.0.0.jar`
   - `PokeDraftArena-1.21.1-Pixelmon9.4.2-1.0.0.jar`
2. Place it inside your server's `mods/` folder.
3. Start the server once so `config/pokedraft/` and all default configuration files generate automatically.

---

## Step 2: Set Your First Arena
Stand at each location in your world and run:

1. Stand at **Player 1** spawn:
   ```text
   /pd setarena Arena1 p1
   ```
2. Stand at **Player 2** spawn:
   ```text
   /pd setarena Arena1 p2
   ```
3. Stand at the **Spectator** viewing point (optional, required for `/pd spectate`):
   ```text
   /pd setarena Arena1 spec
   ```

You can create multiple arenas (`Arena1`, `Arena2`, etc.) and run `/pd listarenas` to verify all coordinates and spectator flags.

---

## Step 3: Verify Economy & Permissions
- On **Arclight / hybrid** servers running Vault or EssentialsX, run `/pd econdebug` in-game to confirm `EconomyBridge` sees your live balance and provider.
- By default (`economyProvider: "auto"`), PokeDraft checks **Vault → EssentialsX → Pixelmon Pokédollars**.
- Give players `pokedraft.play` (enabled by default on NeoForge; add to your default LuckPerms group on hybrid servers if needed).

---

## Step 4: Optional Resource Pack
Vanilla stained-glass menus work immediately out of the box (`useResourcePack: false`). To unlock the custom arcade cabinet GUIs, animated pack peels, crests, and trophies, continue to [Resource Pack & Hybrid Servers](resource-pack.md).

---

## Canonical File & Folder Layout

All configuration, SQLite data, bulk imports, and crash-safe player backups live inside `config/pokedraft/`:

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

Both YAML and JSON configs use **non-destructive auto-merging** on startup and `/pd reload`: new default keys are appended automatically without overwriting your arenas, bets, webhooks, or custom sets.
