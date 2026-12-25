# Furniture packs

Add your own furniture to Modern Furniture Forked with files alone: models, textures, sounds and one small file per piece. The mod works out the rest from the model: the hitbox, the split into blocks, the blockstate, the item, the loot table.

## Where a pack goes

In the `furniture_packs` folder of the game (beside `mods`), as a folder or a zip. The mod makes the folder the first time the game starts. The server and every player need the same packs, as with mods: a player whose packs give other blocks, block states or hitboxes can't join. Different textures, names or sounds don't matter.

If two packs have the same file, the last pack by name counts. Language files, sounds and tags of all packs are read together. In the game's resource pack list, all furniture packs are one entry, "Furniture Packs"; a resource pack above it can change how they look.

Blocks are registered before any world loads, so an ordinary data pack in a world comes too late to add one. Apart from its place, a furniture pack **is** a resource pack and a data pack in one:

```
furniture_packs/my_furniture/
  data/mypack/furniture/stool.json         one file per piece of furniture
  assets/mypack/models/block/stool.json    its model (Blockbench: Java Block/Item)
  assets/mypack/textures/block/...         its textures
  assets/mypack/sounds.json, sounds/...    its sounds, if it has any
  assets/mypack/lang/...                   names in other languages, if you want them
  data/mypack/recipes/..., loot_tables/... anything else a data pack can hold
```

`mypack` is your namespace: lowercase letters, numbers, `_`, `-` and `.`. The piece above is the block and item `mypack:stool`. [examples/example_furniture](../examples/example_furniture) is a small pack to copy from.

## The smallest piece of furniture

An empty file, `{}`, and a model with the same name. It faces the player who places it, its hitbox follows the model, and if the model is larger than a block, it is split into one block per space it fills.

Draw the model so its **front faces north**. Models can reach from -16 to 32 on each axis, so a piece can be up to three blocks wide, high and deep.

After changing a model or texture, F3 + T shows it. A change to a file in `data/<namespace>/furniture/`, or to a hitbox, needs a restart.

## If something is wrong

The game's log (`logs/latest.log`) says what, with the pack, the piece and the reason. A piece whose file has a mistake (an unknown field, a bad id, a material that doesn't exist) is left out, or, if it changes one of the mod's own pieces, that piece stays as it was. A piece with a problem in its model (a missing model, a box Minecraft can't draw, a piece that touches nothing) loads as well as it can. The rest of the pack loads either way.

## Fields

All of them are optional.

| Field | Default | What it does |
|---|---|---|
| `name` | from the file's name | `"Oak Stool"`, or by language: `{"en_us": "Oak Stool", "fr_fr": "Tabouret"}` |
| `model` | `<namespace>:block/<id>` | the block model to draw. Give the namespace; without one it is Minecraft's |
| `facing` | `true` | turns to face the player. `false` for something round, but not for what goes on a wall |
| `mounts` | none | the surfaces it goes on, see [Floors, walls and ceilings](#floors-walls-and-ceilings) |
| `joins` | none | blocks of it become one drawing side by side, see [Joining](#joining) |
| `split` | `true` | `false` keeps a large model in one block |
| `hitbox` | `"model"` | `"model"` follows the model, `"box"` is one box round it, `"full"` a whole block, or your own boxes in pixels: `[[0, 0, 0, 16, 8, 16], ...]` |
| `hitbox_limit` | none | the most boxes the hitbox may have. Fewer cost less to aim at and to walk into |
| `hitbox_merge` | none | textures (`["mypack:block/leaves"]`) whose boxes count as one, for a plant's leaves |
| `passable` | `false` | players and mobs walk through it |
| `solid` | `false` | a full, opaque block that hides what is behind it and stops light |
| `light` | `0` | light it gives, 0 to 15 |
| `glowing` | `false` | drawn at full brightness in the dark |
| `sound` | `"oak_planks"` | see [Sounds](#sounds) |
| `hardness`, `resistance` | `1`, `10` | how long it takes to break, and what blast it stands |
| `tools` | `["axe", "pickaxe"]` | what breaks it faster: `axe`, `pickaxe`, `shovel`, `hoe` |
| `burns` | `false` | lava sets it on fire |
| `waterloggable` | `false` | can stand in water |
| `storage` | none | see [Storage](#storage) |
| `materials` | none | see [Materials for shaders](#materials-for-shaders) |
| `recipe` | none | `{"cut_from": "minecraft:oak_planks", "count": 1}`: a stonecutter recipe. `cut_from` can be a `#tag`. For any other recipe, add a recipe file |
| `drops` | `true` | drops itself. For anything else, add a loot table file |

A field that starts with `_` is a note, and the mod skips it.

The hitbox comes from the boxes in your pack's models, or in another mod's. Minecraft's own models can't be read on a server, so a model that has its boxes from one (`"parent": "minecraft:block/slab"`) gets a whole block as its hitbox. Copy that model into your pack, or list the boxes in `hitbox`.

## Floors, walls and ceilings

Without `mounts`, a piece is drawn where its model is drawn, whatever it is placed on. With it, the piece knows the surface that was clicked, and its model is moved until it touches it.

```json
{ "mounts": ["floor", "wall", "ceiling"] }
```

- **floor**: moved up or down until its lowest point is on the floor.
- **ceiling**: moved until its highest point is at the ceiling. It can't be placed without one.
- **wall**: moved back until its back is at the wall, and faces away from the wall that was clicked.

One surface is enough for a chandelier (`["ceiling"]`) or a painting (`["wall"]`). To give a surface a model of its own, or a gap:

```json
{
  "mounts": {
    "floor": {},
    "ceiling": { "model": "mypack:block/lamp_hanging" },
    "wall": { "gap": 1 }
  }
}
```

`"fit": false` leaves a model where it was drawn. With two or more surfaces, the block has the property `face` (`floor`, `wall`, `ceiling`).

## Joining

```json
{
  "joins": {
    "kind": "row",
    "ends": { "left": "mypack:block/counter_left", "right": "mypack:block/counter_right" }
  }
}
```

| `kind` | Joins | Block state properties | `ends` |
|---|---|---|---|
| `row` | left and right, facing the same way | `left`, `right` | `left`, `right` |
| `column` | up and down | `up`, `down` | `up`, `down` |
| `flat` | its four sides | `north`, `east`, `south`, `west` | `side` (drawn for the north side), `corner` (for the north-east corner) |

The piece's `model` is always drawn; the `ends` are drawn where nothing follows. Left and right are as seen by someone looking at its front, so on a model that faces north, left is east (x = 16). `with` lists other blocks to join to (`["mypack:sink", "#mypack:counters"]`).

For anything more, add a blockstate file (`assets/<namespace>/blockstates/<id>.json`, variants or multipart) with the properties above, and `facing`, `face` and `open` if the piece has them. The mod then draws what the file says and makes each state's hitbox from it. A joined piece isn't split, so keep it within a block.

## Storage

```json
{
  "storage": {
    "rows": 3,
    "title": "Cupboard",
    "opens_from": ["front"],
    "open_model": "mypack:block/cupboard_open",
    "open_sound": "mypack:cupboard.open",
    "close_sound": "mypack:cupboard.close"
  }
}
```

It opens as a chest, and works with loot tables and, at the block that keeps the items, with hoppers and comparators. All fields are optional; `"storage": {}` is enough.

- `rows`: 1 to 6 rows of 9. Without it, the size comes from how much of its space the furniture fills. Servers can change it in `serverconfig/mdm-server.toml`, where the piece is listed by its whole id (`"mypack:cupboard"`). A world writes that file when it first loads and goes by it from then on, so a new number here only counts in new worlds, or once the line is changed there too.
- `parts`: for furniture larger than a block, the parts that open it (`["main", "left"]`). The first keeps the items, so a loot table goes there. Without it, every part the furniture fills well opens it.
- `opens_from`: `front`, `back`, `left`, `right`, `top`, `bottom`.
- `open_model`: drawn while somebody has it open. The block then has the property `open`.

## Sounds

`sound` names a block of Minecraft's to sound like: `"iron_block"`, `"white_wool"`, `"glass"`. Or give it sounds of its own; what you leave out comes from `like`:

```json
{
  "sound": {
    "like": "oak_planks",
    "break": "mypack:stool.break",
    "place": "mypack:stool.place",
    "step": "mypack:stool.step",
    "hit": "mypack:stool.hit",
    "fall": "mypack:stool.fall",
    "volume": 1.0,
    "pitch": 0.9
  }
}
```

The names are sound events in the pack's `assets/mypack/sounds.json`, as in any resource pack. Players can turn storage sounds off with `furnitureSounds` in `config/mdm-client.toml`; that works for your pack's own sounds, not for one of Minecraft's.

## Materials for shaders

Say what each part is made of, and shader packs that read LabPBR maps (most do) make its metal shine, its glass reflect and its bulbs glow. Without a shader pack, nothing changes.

```json
{ "materials": { "legs": "chrome", "seat": "leather", "bulb": "glow" } }
```

The names on the left are the texture names in the model, or texture ids (`"mypack:block/chrome"`). A material belongs to a texture, so give each material a texture of its own. Textures of Minecraft's can't be changed; copy one into your pack.

Materials: `glass`, `ice`, `gel`, `polished`, `glazed`, `concrete`, `obsidian`, `gem`, `iron`, `gold`, `aluminum`, `chrome`, `copper`, `exposed_copper`, `silver`, `metal`, `dark_metal`, `paint` (these are Shaders Companion's, with its values), `wood`, `varnish`, `plastic`, `leather`, `cloth`, `paper`, `plant`, `mirror`, `screen`, `glow`.

Your own, by LabPBR's numbers, each from 0 to 255: `{ "like": "metal", "smoothness": 200, "reflectance": 255, "porosity": 0, "glow": 0 }`.

One texture with two materials, told apart by how bright its pixels are: `{ "dark": "dark_metal", "bright": "glow", "at": 0.7 }`.

A pack that has its own `<texture>_s.png` maps keeps them. Players can turn the mod's maps off with `shaderMaterials` in `config/mdm-client.toml`; the maps cost video memory while a shader pack is on.

## For the whole pack

Three files in `data/<namespace>/furniture/` apply to all of its furniture:

- `_defaults.json`: fields that every piece starts from, such as `{"sound": "iron_block", "recipe": {"cut_from": "minecraft:iron_ingot"}}`. A piece turns a recipe off with `"recipe": false`.
- `_materials.json`: materials by texture id.
- `_tabs.json`: the creative tabs. Without it, the pack gets one tab with its folder's name, for the pieces that aren't in a tab yet. A tab that is there already, from another pack of the same namespace, keeps its name and icon and gets the new pieces.

```json
{
  "kitchen": { "name": "My Kitchen", "icon": "counter", "items": ["counter", "cupboard"] }
}
```

## Changing the mod's own furniture

A file for a piece that is there already changes only the fields it has. `data/mdm/furniture/boxes.json` with `{"light": 4, "storage": {"rows": 6}}` makes MDM's boxes glow a little and hold more. `false` takes something away: `"storage"`, `"recipe"`, `"drops"`. Keep to fields that don't change the block's states (`mounts`, `joins`, `split`, `facing`, `waterloggable`, `open_model`) in a world that already has the furniture.

## Tags

The mod adds every piece, packs' included, to the block tags `mdm:furniture` and, with storage, `mdm:storage`.

## Checking a pack without the game

`python tools/check_pack.py <pack folder>` in the mod's repository compiles a pack and lists what is wrong with it. Models from other mods can't be looked up there and are listed as missing.
