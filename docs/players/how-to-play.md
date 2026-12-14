# How to Play (Player Guide)

**PokeDraft Arena** is a sealed-pack tournament mode where every trainer starts on equal footing. You do **not** battle with your personal survival Pokémon — your party, inventory, and location stay safely backed up and are restored automatically when matches end.

---

## Step 1: Join a Cup (`/pd`)
1. Run `/pd` (or `/draft` / `/pokedraft`) to open the **Lobby GUI**.
2. Choose one of the 3 Cups:
   - **Bronze Cup (`low`)** — Entry-level stakes
   - **Silver Cup (`medium`)** — Mid-tier stakes
   - **Grand Masters (`high`)** — High stakes
3. Clicking a cup deducts the entry fee and enters you into the queue.
4. Once enough players join, a global BossBar countdown opens so more challengers can join before drafting locks.

> **Refund Policy:** Running `/pd leave` during Queue or Countdown gives a **100% refund**. Running `/pd leave` after Draft Phase or Bracket begins counts as a **forfeit with no refund**.

---

## Step 2: Open 6 Draft Packs
- **Pack #1 (Captain Pack):** Draft your Lead/Captain from high-BST or whitelisted Pokémon.
- **Packs #2–#6 (Standard Packs):** Open 5 more 3-choice booster packs to complete your 6-Pokémon squad.
- **Accidentally closed the menu?** Right-click the **Draft Console** compass item given in your hotbar or run `/pd draft`.

---

## Step 3: Stack Chemistry Synergies
Every drafted Pokémon rolls a base Crest tier:
`Iron` → `Emerald` → `Sapphire` → `Amethyst` → `Apex`

Drafting teammates that share an **Elemental Type** (for example Dragon + Dragon) or **Generation** activates **Chemistry**:
- Each shared type gives `+1` stack.
- Sharing a generation gives `+1` stack.
- Each stack upgrades that Pokémon's effective tier by `+1` step (up to `Apex`), upgrading its IVs, EVs, moves, nature, and held item!

---

## Step 4: Tactical Squad Console (`/pd team`)
Once all 6 packs are drafted, run `/pd team` before your match locks:
- **Click-to-Swap Order:** Click any 2 Pokémon in Row 1 to swap them. Slot 1 (`Slot 10`) is always your **Battle Lead**.
- **Reroll Tokens:** Select a non-Captain Pokémon and click **REROLL** to spend 1 reroll token (when enabled on the server) for 3 fresh Standard choices. Chemistry recalculates automatically!

---

## Step 5: Battle, Spectate & Climb the Leaderboard
- Matches teleport both trainers into the arena with a brief Team Preview, Bag ban, Level Cap `100`, Full Heal, and Sudden Death tiebreaker timer.
- **Top 3 split the prize pot** dynamically (with optional server house cut), plus bonus items and **ELO** rating updates.
- Use `/pd spectate` while idle or eliminated to watch active matches, and `/pd stats` or `/pd top` to check your rank!

---

## Player Command Summary

| Command | Aliases | What It Does |
| :--- | :--- | :--- |
| `/pokedraft` | `/draft`, `/pd` | Open Lobby GUI or resume active Draft |
| `/pokedraft draft` | `/draft draft`, `/pd draft` | Re-open Draft Board / Pack Selection |
| `/pokedraft team` | `/draft team`, `/pd team` | Open Tactical Squad Console (swap order & reroll) |
| `/pokedraft leave` | `/draft leave`, `/pd leave` | Leave queue (refund) or forfeit match (no refund) |
| `/pokedraft status` | `/draft status`, `/pd status` | Check tournament phase, queues, pot & timer |
| `/pokedraft bracket` | `/draft bracket`, `/pd bracket` | View current round matchups & winners |
| `/pokedraft stats [player]` | `/draft stats`, `/pd stats` | View W/L, win rate, cups won, ELO, streak & earnings |
| `/pokedraft top [wins\|tournaments\|elo\|earnings]` | `/draft top`, `/pd top` | View ranked Top-10 server leaderboard |
| `/pokedraft spectate [player\|leave]` | `/draft spectate`, `/pd spectate` | Teleport to arena spectator stand or return safely |
