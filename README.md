# Modern Furniture Forked [MFF] (Unofficial)

**This mod is not maintained.**

**A replacement for [MDM](https://www.curseforge.com/minecraft/mc-mods/m-d-m): remove MDM, then add this mod.** Worlds made with MDM keep working. **The original mod is maintained and recommended over this fork.**

A forked version of MDM (Modern Decorations Mod) 26.9 by opaleq, for Minecraft 1.20.1 and Forge 47. It keeps MDM's mod id and every block id, so worlds and buildings made with MDM load with it.

- **Hitboxes that follow the furniture**, for every block. No more full-cube couches or hitboxes beside the model.
- **Furniture larger than one block is split into one block per space it fills**, so it collides, lights and hides correctly instead of poking through walls. Placing it places every part, and breaking any part breaks the whole piece and drops one item.
- **Storage that opens as a vanilla chest**, so sorting buttons and inventory mods work. 108 pieces have storage, with a size you can set per block, a title that fits the screen, and barrel sounds when it opens and closes.
- **Repaired models**, such as the pouf that drew as a purple and black cube and desk cabinets whose doors faced the side.
- **Mines faster with an axe or a pickaxe.**
- The boots, shoe racks and electric guitars are removed.

The full list, block by block, is in [FIXES.md](FIXES.md).

![All the furniture](curseforge/images/all_furniture.png)

| MDM | Modern Furniture Forked |
|---|---|
| ![Hitboxes in MDM](curseforge/images/Before-Hitbox.png) | ![Hitboxes in Modern Furniture Forked](curseforge/images/After-Hitbox.png) |

- Needed on both the client and the server.
- Furniture placed before installing MFF keeps its old look until it is broken and placed again.

## Settings

- `serverconfig/mdm-server.toml` (per world): `breakWholePiece` (breaking a part breaks the whole piece, default on) and `storageRows` (the storage size of each piece, 1 to 6 rows of 9 slots).
- `config/mdm-client.toml`: `furnitureSounds` (storage open and close sounds, default on).

## Reason For Existing

MDM's furniture looks good, but its hitboxes, storage screens and some models are broken in version 26.9. This mod fixes them for modpacks that use it.

### Credit

MDM is made by opaleq ([cookiecraftmods.com](https://cookiecraftmods.com/)). The original author has given permission to release this mod; the statement is at the bottom of the description of the [official mod](https://www.curseforge.com/minecraft/mc-mods/m-d-m).

## How It Works

`tools/furniture_data.py` reads the models and writes `src/main/resources/mff/`: a hitbox for every block state, the parts of split furniture with their own models and offsets, and the storage settings from `tools/furniture_spec.json`. `FurnitureBlock` reads that data for every block. `tools/write_fixes.py` writes FIXES.md from the same data.

## Building

Run `gradlew build`. After changing a model or `tools/furniture_spec.json`, run `python tools/furniture_data.py` and `python tools/write_fixes.py` first (they need Python 3 and numpy). `java curseforge/MakeIcon.java curseforge/icon.png` draws the icon.

## License

The changes and additions are 0BSD (`LICENSE`). MDM's own code and assets are ARR, used with the original author's permission (`NOTICE`).
