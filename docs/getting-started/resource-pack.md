# Resource Pack & Hybrid Servers

PokeDraft Arena works with clean vanilla GUIs by default (`"useResourcePack": false`), or with custom arcade-cabinet artwork via **`PokeDraftArena-ResourcePack-1.21.1.zip`**.

---

## Enabling the Server Resource Pack

1. Upload `PokeDraftArena-ResourcePack-1.21.1.zip` to a direct-download host (for example Dropbox with `?dl=1`, PebbleHost Assets, or a CDN).
2. Add these lines to `server.properties`:

```properties
resource-pack=https://your-host.example/PokeDraftArena-ResourcePack-1.21.1.zip
resource-pack-sha1=05c8235ee5d2ace4bccd37f96a943296e6120a89
require-resource-pack=true
resource-pack-prompt=PokeDraft Arena Arcade UI Resource Pack
```

3. Open `config/pokedraft/gui_theme.json` and enable custom pack mode:

```json
{
  "useResourcePack": true
}
```

4. Run `/pd reload` (or restart the server).

> **Note:** If clients keep a cached older version after updating the pack, update `resource-pack-sha1` and change the ZIP URL/filename slightly or clear `.minecraft/downloads`.

---

## Merging with ItemsAdder / Oraxen / Nexo

`pokedraft` uses isolated namespaces (`assets/pokedraft/`) so it merges cleanly into existing master resource packs:

- **Textures & Models:** Copy `assets/pokedraft/` directly into your master pack.
- **Custom Fonts (`assets/pokedraft/font/gui.json`):** Negative-space offsets (`\uF801`: `-1`, `\uF808`: `-8`, `\uF810`: `-16`, `\uF830`: `-48`) and nine `256x256` GUI glyphs (`ascent: 61`, `height: 256`):
  - `\uE001` → `pokedraft:gui/lobby.png` (`lobby`)
  - `\uE002` → `pokedraft:gui/draft_board.png` (`draftBoard`)
  - `\uE003` → `pokedraft:gui/pack_selection.png` (`packSelection`)
  - `\uE004` → `pokedraft:gui/team_preview.png` (`teamPreview`)
  - `\uE005` → `pokedraft:gui/pack_opening.png` (`packOpening`)
  - `\uE006` → `pokedraft:gui/studio_hub.png` (`studioHubTitle`)
  - `\uE007` → `pokedraft:gui/studio_browser.png` (`studioBrowserTitle`)
  - `\uE008` → `pokedraft:gui/studio_inspector.png` (`studioInspectorTitle`)
  - `\uE009` → `pokedraft:gui/tactical_team.png` (`tacticalTeamTitle`)

### CustomModelData Overrides (`assets/minecraft/models/item/paper.json`)

Merge these `9000`–`9015` `custom_model_data` predicates into your master `minecraft:item/paper` model JSON:

| CustomModelData | Model Path | Usage |
| :---: | :--- | :--- |
| `9000` | `pokedraft:item/invisible` | Invisible button hitboxes over painted GUI buttons |
| `9001` | `pokedraft:item/crest_iron` | Iron Tier Crest |
| `9002` | `pokedraft:item/crest_emerald` | Emerald Tier Crest |
| `9003` | `pokedraft:item/crest_sapphire` | Sapphire Tier Crest |
| `9004` | `pokedraft:item/crest_amethyst` | Amethyst Tier Crest |
| `9005` | `pokedraft:item/crest_apex` | Apex Tier Crest |
| `9006` | `pokedraft:item/crest_chem_boost` | Chemistry Tier-Up Crest |
| `9007` | `pokedraft:item/chemistry_core` | Chemistry Core Centerpiece |
| `9008` | `pokedraft:item/capsule_captain` | Captain Pack Capsule |
| `9009` | `pokedraft:item/capsule_standard` | Active Standard Pack Capsule |
| `9010` | `pokedraft:item/capsule_locked` | Locked Pack Capsule |
| `9011` | `pokedraft:item/lead_crown` | Active Lead Crown Indicator |
| `9012` | `pokedraft:item/trophy_bronze` | Bronze Cup Trophy |
| `9013` | `pokedraft:item/trophy_silver` | Silver Cup Trophy |
| `9014` | `pokedraft:item/trophy_masters` | Grand Masters Trophy |
| `9015` | `pokedraft:item/booster_pack` | 12-frame animated card peel (`42` ticks) |

---

## WorldGuard / GriefPrevention & Hybrid Notes

1. **Draft Console Priority:** PokeDraft listens to Draft Console item right-clicks at `EventPriority.HIGHEST`, so spawn-protection regions do not block players from re-opening their Draft UI.
2. **Arena PvP / Battles:** Keep PvP and Pixelmon battle interactions allowed inside your arena WorldGuard regions. PokeDraft handles invulnerability, hunger, fire, and fall protection automatically during match countdowns and battles.
3. **Deleted/Unloaded Worlds:** If an arena or player return dimension is unloaded or deleted, PokeDraft logs a warning and falls back safely to the Overworld spawn instead of crashing.
4. **Arclight `/give` Hijacking:** Always namespace reward commands in `pokedraft.yml` (for example `minecraft:give %player% pixelmon:rare_candy 1`) so EssentialsX does not intercept `/give`.
