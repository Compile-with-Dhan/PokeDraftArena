# JSON Themes, Tier Presets & Loadouts

All JSON files under `config/pokedraft/` support **non-destructive auto-merging** on startup and `/pd reload`. If a JSON file has a syntax error, PokeDraft preserves a copy as `*.broken-<timestamp>` instead of overwriting your changes.

---

## `config/pokedraft/gui_theme.json`

Controls resource pack mode, booster pack peel duration, custom font glyphs, and every GUI icon/CMD mapping:

```json
{
  "useResourcePack": true,
  "packOpeningTicks": 42,
  "lobby": { "vanillaTitle": "§6§lPokeDraft §8| §fLobby", "resourcePackTitle": "\uF830\uE001" },
  "draftBoard": { "vanillaTitle": "§6§lPokeDraft §8| §fDraft Board", "resourcePackTitle": "\uF830\uE002" },
  "packSelection": { "vanillaTitle": "§6§lPokeDraft §8| §fPack Selection", "resourcePackTitle": "\uF830\uE003" },
  "teamPreview": { "vanillaTitle": "§6§lPokeDraft §8| §fTeam Preview", "resourcePackTitle": "\uF830\uE004" },
  "packOpening": { "vanillaTitle": "§6§lPokeDraft §8| §fOpening Pack...", "resourcePackTitle": "\uF830\uE005" },
  "studioHubTitle": { "vanillaTitle": "Draft Studio | Hub", "resourcePackTitle": "\uF830\uE006" },
  "studioBrowserTitle": { "vanillaTitle": "Draft Studio | Roster", "resourcePackTitle": "\uF830\uE007" },
  "studioInspectorTitle": { "vanillaTitle": "Draft Studio | Editor", "resourcePackTitle": "\uF830\uE008" },
  "tacticalTeamTitle": { "vanillaTitle": "PokeDraft | Your Squad", "resourcePackTitle": "\uF830\uE009" }
}
```

- `useResourcePack`: `false` by default; set to `true` once clients load `PokeDraftArena-ResourcePack-1.21.1.zip`.
- `packOpeningTicks`: `42` ticks (`2.1s`), matching the 12-frame animated `booster_pack.png.mcmeta`.
- `tierIcons`, `tierGlassPanes`, and `IconSpec` entries (`vanillaItemId`, `packModelData`, `glint`): customize any vanilla fallback item or CustomModelData ID without recompiling.

---

## `config/pokedraft/tier_presets.json`

Defines IVs, EVs, Hidden Ability odds, shiny odds, nature optimization, move power floors, and held-item pools per Crest tier:

| Tier | `minIv` | `perfectIvCount` | `totalEvs` | `hiddenAbilityChance` | `shinyChance` | `optimizeNature` | `minMovePower` | Default `heldItemPool` |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| `iron` | `10` | `1` | `128` | `0.10` | `0.00` | `false` | `45` | `pixelmon:oran_berry`, `pixelmon:sitrus_berry` |
| `emerald` | `15` | `2` | `252` | `0.25` | `0.01` | `true` | `60` | `pixelmon:sitrus_berry`, `pixelmon:leftovers`, `pixelmon:rocky_helmet` |
| `sapphire` | `20` | `3` | `380` | `0.45` | `0.02` | `true` | `70` | `pixelmon:leftovers`, `pixelmon:heavy_duty_boots`, `pixelmon:expert_belt`, `pixelmon:focus_sash` |
| `amethyst` | `26` | `4` | `508` | `0.65` | `0.05` | `true` | `80` | `pixelmon:life_orb`, `pixelmon:choice_band`, `pixelmon:choice_specs`, `pixelmon:choice_scarf`, `pixelmon:assault_vest` |
| `apex` | `31` | `6` | `510` | `0.85` | `0.10` | `true` | `90` | `pixelmon:life_orb`, `pixelmon:choice_band`, `pixelmon:choice_specs`, `pixelmon:choice_scarf`, `pixelmon:leftovers`, `pixelmon:focus_sash` |

---

## `config/pokedraft/loadouts/<tier>.json`

One JSON vault per Crest tier (`iron.json`, `emerald.json`, `sapphire.json`, `amethyst.json`, `apex.json`). Managed visually via `/pd editor` and `/pd import`, or edited manually:

```json
{
  "Garchomp": {
    "species": "Garchomp",
    "form": "",
    "moves": ["Earthquake", "Outrage", "Swords Dance", "Stone Edge"],
    "ability": "Rough Skin",
    "nature": "Jolly",
    "heldItem": "pixelmon:life_orb",
    "ivs": { "hp": 31, "attack": 31, "defense": 31, "spatk": 31, "spdef": 31, "speed": 31 },
    "evs": { "attack": 252, "speed": 252, "hp": 4 },
    "shiny": false,
    "captainOnly": false,
    "weight": 1.0
  }
}
```

When a custom loadout is rolled (`hybrid` or `custom_only`), its exact moves, EVs, IVs, ability, nature, held item, form, and shiny flag are preserved faithfully across Draft builds and Chemistry tier upgrades.
