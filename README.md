# Modern Furniture Forked [MFF] (Unofficial)

**This mod is not maintained.**

**A replacement for [MDM](https://www.curseforge.com/minecraft/mc-mods/m-d-m): remove MDM, then add this mod.** Worlds made with MDM keep working. **The original mod is maintained and recommended over this fork.**

A forked version of MDM (Modern Decorations Mod) 26.9 by opaleq, for Minecraft 1.20.1 and Forge 47. It keeps MDM's mod id and every block id, so worlds and buildings made with MDM load with it.

- **Hitboxes that follow the furniture**, for every block. No more full-cube couches or hitboxes beside the model.
- **Furniture larger than one block is split into one block per space it fills**, so it collides, lights and hides correctly instead of poking through walls. Placing it places every part, and breaking any part breaks the whole piece and drops one item.
- **Storage that opens as a vanilla chest**, so sorting buttons and inventory mods work. 108 pieces have storage, with a size you can set per block, a title that fits the screen, and barrel sounds when it opens and closes.
- **Repaired models**, such as the pouf that drew as a purple and black cube and desk cabinets whose doors faced the side.
- **Goes where you put it**: lamps hang from ceilings, pictures face away from walls, and large pieces shift until they fit.
- **Materials for shaders**: metal shines, glass reflects and bulbs glow, part by part, with shader packs that read LabPBR maps.
- **Your own furniture**: a model and a small file in the `furniture_packs` folder make a piece. [docs/PACKS.md](docs/PACKS.md) is the guide, [examples/example_furniture](examples/example_furniture) a pack to copy from.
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
- `config/mdm-client.toml`: `furnitureSounds` (storage open and close sounds, default on) and `shaderMaterials` (materials for shader packs, default on; they cost video memory while a shader pack is on).

## Reason For Existing

MDM's furniture looks good, but its hitboxes, storage screens and some models are broken in version 26.9. This mod fixes them for modpacks that use it.

### Credit

MDM is made by opaleq ([cookiecraftmods.com](https://cookiecraftmods.com/)). The original author has given permission to release this mod; the statement is at the bottom of the description of the [official mod](https://www.curseforge.com/minecraft/mc-mods/m-d-m).

## How It Works

Every piece is a file, the mod's own in `src/main/resources/data/mdm/furniture/<id>.json`, a pack's in `data/<namespace>/furniture/`: the fields that aren't what the defaults say. `compile/FurnitureCompiler` reads that file and the models and makes the rest: a hitbox for every block state, the parts of furniture larger than a block with a model each, models without the faces nobody can see, the blockstate, item model, loot table and recipe. For the mod's own furniture this happens when the jar is built (the Gradle task `compileFurniture`), for packs when the game starts (`pack/FurniturePacks`), by the same code.

In the game there is one block class, `block/FurnitureBlock` (with `StorageFurnitureBlock` for storage), which takes everything from its `Furniture`.

## Building

`gradlew build` makes the jar in `build/libs/` and fails if a piece of furniture has a problem. Then:

- `python tools/servertest.py` tests the jar on a headless server (it needs ABZA's test server beside this repository); `--compare` lists what differs from 1.0.2, block state by block state.
- `python tools/check_pack.py <folder>` checks a furniture pack.
- `python tools/write_fixes.py` writes FIXES.md.
- `java curseforge/MakeIcon.java curseforge/icon.png` draws the icon.

## License

The mod's code is 0BSD (`LICENSE`). MDM's models, textures and names are ARR, used with the original author's permission (`NOTICE`).
