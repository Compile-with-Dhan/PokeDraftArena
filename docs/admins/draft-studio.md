# Admin Draft Studio & Bulk Importer

PokeDraft Arena includes a full visual editor in-game (`/pd editor`) plus a Showdown / Pokepaste bulk importer (`/pd import`) so admins never have to hand-edit JSON by hand.

---

## Opening Draft Studio (`/pd editor`)

The **Studio Hub (`StudioHubMenu`)** displays:
- **5 Tier Vaults (`Iron`, `Emerald`, `Sapphire`, `Amethyst`, `Apex`):** Shows curated set count, configured BST Range, Captain roll %, and Standard roll %. Click any tier to open its **Roster Browser**.
- **Captain Whitelist (`WL`):** Force species into Captain Slot #1 eligibility regardless of `captainMinBst`.
- **Species Blacklist (`BL`):** Ban specific species from all default draft pools.
- **Weights & BST Tuner (`WTS`):** Adjust tier roll weights, BST floors, global shiny denominator, `draftPoolMode`, and `tierBstRanges`.
- **Test Pack Simulator (`TEST`):** Dry-run 3-choice Captain or Standard pack rolls live without touching any player state.
- **Live Reload:** Reloads `pokedraft.yml`, `gui_theme.json`, `tier_presets.json`, `loadouts/*.json`, and rebuilds pools immediately.

---

## Tier Roster Browser & 1-Click Party Importer

Inside any Tier Vault (`StudioTierBrowserMenu`):
- **Search / Filter (`Spyglass`):** Filter by species, form, ability, or move via private chat prompt (`Right-Click` clears filter).
- **Sort (`Hopper`):** Cycle `Name A-Z`, `Weight High-Low`, and `Captain First`.
- **1-Click Party Importer (`Ender Chest`):** Inspect your own 6 Pixelmon party slots and click any Pokémon to extract its **exact** species, form, ability, nature, held item ID, EVs, IVs, moves, shiny status, and live BST directly into the tier vault (or whitelist/blacklist).
- **Quick-Add (`Emerald`):** Type a species name to generate a starter competitive set using legal abilities and learnset moves.
- **Grid Actions:** `Left-Click` opens the Visual Set Inspector, `Right-Click` clones the entry, and `Shift+Right-Click` deletes it.

---

## Visual Set Inspector Workbench

Edit every competitive field visually (`StudioSetInspectorMenu`):
- **Moves Slots 1–4 (`StudioMovePickerMenu`):** Browse the species' legal learnset, search moves, type custom moves, or right-click to clear.
- **Ability & Nature (`StudioNaturePickerMenu`):** Cycle legal abilities or enter custom abilities; pick any of the 25 natures grouped by `+10% / -10%` stat modifiers.
- **Held Item (`StudioHeldItemPickerMenu`):** Choose from 28 competitive Pixelmon held items, click **Use Item In My Hand** (works for Mega Stones, Z-Crystals, Plates, etc.), or type any item ID.
- **Form, Shiny, EVs, IVs & Weight:** Cycle forms/shiny, apply competitive EV/IV presets or enter custom `HP/Atk/Def/SpA/SpD/Spe` spreads, adjust entry roll weight, toggle `captainOnly`, promote/demote tiers, and run a **Dry-Run Build Validator** before clicking `SAVE`.

---

## Draft Pool Modes & Per-Tier BST Ranges

Configure in `StudioWeightsMenu` (or `pokedraft.yml`):

### `draftPoolMode` (Slot `40`)
- **`HYBRID` (`"hybrid"`, default):** Prioritizes your curated `loadouts/<tier>.json` sets in the rolled tier by weight, and fills any remaining slots in a 3-choice pack from the BST-filtered default Pixelmon pool.
- **`CUSTOM ONLY` (`"custom_only"`):** Rolls exclusively from your custom `loadouts/*.json` vaults (falling back across other custom tiers if the rolled tier runs out of unused unique species, and warning only if all 5 vaults combined have fewer than 3 unused unique species remaining).
  > **Recommended Minimum Roster for `custom_only`:** Keep at least **18 unique species total** across the 5 vaults (ideally **5–10+ sets per tier**) so 3-choice packs never run short.
- **`DEFAULT ONLY` (`"default_only"`):** Ignores `loadouts/*.json` completely and rolls purely from Pixelmon's BST-filtered default pools.

### Per-Tier BST Ranges & Live Readouts (`StudioBstRangesMenu`, Slot `38`)
- **Left-Click Slot `38` (`enforceTierBstRanges`):** Toggle `ON` / `OFF` whether default pool rolls stay within each tier's configured `[min, max]` BST band:
  - `Iron`: `420 – 485`
  - `Emerald`: `485 – 525`
  - `Sapphire`: `525 – 565`
  - `Amethyst`: `565 – 600`
  - `Apex`: `600 – 999`
- If fewer than `3` unused species remain in a band, rolling automatically widens to `standardMinBst` / `captainMinBst` so packs never stall.
- **Right-Click Slot `38`:** Opens `StudioBstRangesMenu` to adjust every tier's `[min, max]` BST bounds directly in-game (`±10`, `Shift ±50`).
- **Live Pixelmon BST Readouts:** All Draft Studio screens compute exact form-aware Pixelmon BSTs live and flag sets outside a tier's configured range with an advisory badge (admin custom sets are always kept regardless of BST).

---

## Showdown / Pokepaste Bulk Importer (`/pd import`)

Import single or multi-set Pokémon Showdown exports directly into any tier:

- **From URL (async, up to `256 KB`):**
  ```text
  /pd import sapphire url https://pokepast.es/yourpasteid
  ```
  *(Automatically converts `pokepast.es/<id>` to `/raw` and `pastebin.com/<id>` to `/raw/<id>`, or accepts any direct HTTPS raw text URL.)*
- **From Local File (inside `config/pokedraft/imports/`):**
  ```text
  /pd import amethyst file ou_sets.txt
  ```

Automatically parses nicknames, genders, forms (`-Alola`, `-Galar`, `-Hisui`, `-Paldea`, `-Mega`, `-Therian`, `-Wash`, etc.), `@ Held Item`, `Ability:`, `Shiny: Yes`, `EVs:`, `IVs:`, `<Nature> Nature`, and 4 moves, validates against Pixelmon species registries, saves valid sets into `<tier>.json`, and refreshes `DraftPoolManager` immediately.
