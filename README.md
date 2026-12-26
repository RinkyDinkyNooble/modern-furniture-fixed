# Modern Furniture Forked [MFF] (Unofficial)

**Credit:** [MDM (Modern Decorations Mod)](https://www.curseforge.com/minecraft/mc-mods/m-d-m) is made by opaleq ([cookiecraftmods.com](https://cookiecraftmods.com/)). This is a fork of MDM 26.9, released with the original author's permission; the statement is at the bottom of the official mod's description.

A replacement for MDM on Minecraft 1.20.1 and Forge 47: **remove MDM, then add this mod**, on both the client and the server. It keeps MDM's mod id and every block id, so worlds and buildings made with MDM load with it.

![The hitbox of a plate in MDM and in Modern Furniture Forked](curseforge/images/hitboxes.png)

- **Hitboxes that follow the furniture**, for every block. No more full-cube couches or hitboxes beside the model.
- **Furniture larger than one block is split into one block per space it fills**, so it collides, lights and hides correctly instead of poking through walls. Placing it places every part, and breaking any part breaks the whole piece and drops one item.
- **Storage that opens as a vanilla chest**, so sorting buttons and inventory mods work. 108 pieces have storage, with a size you can set per block, a title that fits the screen, and barrel sounds when it opens and closes.
- **Repaired models**, such as the pouf that drew as a purple and black cube and desk cabinets whose doors faced the side.
- **Goes where you put it**: lamps hang from ceilings, pictures face away from walls, and large pieces shift until they fit.
- **Materials for shaders**: metal shines, glass reflects and bulbs glow, part by part, with shader packs that read LabPBR maps.
- **Your own furniture**, from files: see [below](#your-own-furniture).
- **Mines faster with an axe or a pickaxe.**
- The boots, shoe racks and electric guitars are removed, and five pieces no longer have storage: items in them in an existing world are lost ([which](FIXES.md#storage)).

Furniture placed before installing MFF keeps its old look until it is broken and placed again. The full list, block by block, is in [FIXES.md](FIXES.md); the versions are in the [changelog](curseforge/changelog.md).

![The furniture](curseforge/images/close_up_all_furniture.png)

## Your Own Furniture

A **furniture pack** is a folder or a zip in the game's `furniture_packs` folder, beside `mods`. A model and a small file make a piece:

```
furniture_packs/my_furniture/
  data/mypack/furniture/cupboard.json         what it does
  assets/mypack/models/block/cupboard.json    its model, from Blockbench
  assets/mypack/textures/block/...            its textures
```

```json
{
  "name": "Oak Cupboard",
  "storage": { "rows": 3 },
  "materials": { "handles": "chrome" }
}
```

Every field is optional: `{}` is a whole piece of furniture. The mod makes the rest from the model, from the hitbox and the split into blocks to the item and the loot table. Pieces can also go on walls and ceilings, join with their neighbours, give light, have sounds of their own and show an open model, and a pack can change the mod's own furniture.

- [docs/PACKS.md](docs/PACKS.md) is the guide, with every field.
- [examples/example_furniture](examples/example_furniture) is a small pack to copy from.
- A server and its players need the same packs.

## Settings

- `serverconfig/mdm-server.toml` (per world): `breakWholePiece` (breaking a part breaks the whole piece, default on) and `storageRows` (the storage size of each piece, 1 to 6 rows of 9 slots).
- `config/mdm-client.toml`: `furnitureSounds` (storage open and close sounds, default on) and `shaderMaterials` (materials for shader packs, default on; they cost video memory while a shader pack is on).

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
