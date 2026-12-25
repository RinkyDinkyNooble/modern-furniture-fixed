# Changelog

## 1.1.0 (2026-12-25)

- **Your own furniture.** Put a furniture pack in the furniture_packs folder: a model and a small file make a piece, with its hitbox, its split into blocks, storage, sounds, light and shader materials. Pieces can go on floors, walls and ceilings, join with their neighbours into one, and show an open model. A pack can also change the mod's own furniture. A server and its players need the same packs; the game says so when they differ. docs/PACKS.md on GitHub is the guide.
- **Materials for shaders.** Taps shine, glass reflects and bulbs glow with shader packs that read LabPBR maps, part by part. Turn it off with shaderMaterials in config/mdm-client.toml.
- Placing: ceiling lamps hang from the ceiling and are refused without one, what goes on a wall faces away from the wall you click, and a large piece moves up, down or sideways until it fits. Furniture is no longer placed into players or mobs.
- Faster: furnished places draw about 40% fewer faces, the potted tree alone a fifth of what it did. Aiming at the busiest pieces costs less, storage takes less memory, and the mod loads faster.
- Fixed: left and right parts of large furniture swapped places in structures, and storage lost its loot.
- Fixed: explosions left parts of large furniture behind.
- Fixed: mobs walked into furniture and got stuck. They walk round it.
- Fixed: water washed small furniture away.
- Fixed: the blue, green and grey curtains lay flat in the air. Place flat ones again.
- Fixed: TV stands that floated, sinks and chandeliers that reached into the wall and the ceiling, curtain rails drawn in cloth, and the wenge wardrobe's knobs.
- Fixed: a steel shelf half in water copied the water to its other half.
- Fixed: 25 pieces sounded like stone, the pouf wasn't in the creative tab, items were held far too large, and names had typos or were shared.
- Existing worlds keep their furniture, its contents and its look.

## 1.0.2 (2026-10-11)

- Renamed to Modern Furniture Forked. The mod list shows the new name, a new icon and an updated description.
- The licence notice now says MDM's code and assets are All Rights Reserved, and that the original author gave permission to release this fork.
- No gameplay changes.

## 1.0.1 (2026-10-07)

- The potted tree's leaves share one hitbox box instead of one box per leaf (465 boxes down to 7), so it costs less to collide with and to aim at. The pot and trunk keep their own boxes. Potted trees already placed get the new hitbox too.

## 1.0.0 (2026-10-03)

First version, for Minecraft 1.20.1 and Forge 47, made from MDM 26.9. It replaces MDM and keeps its mod id and block ids.

- Hitboxes follow the model for every block, including tilted parts.
- 91 pieces of furniture larger than one block are split into one block per space they fill. Placing places every part; breaking any part breaks the whole piece (server setting `breakWholePiece`).
- 108 pieces have storage that opens as a vanilla chest, with a size per block (`storageRows`), a short title, and barrel sounds that each player can turn off (`furnitureSounds`). Beds open from their long sides.
- Every block mines faster with an axe or a pickaxe.
- Repaired: the pouf model, the office desk ends' cabinets, the left office desk variant 3's model, the wenge wardrobe's colour, the wenge nightstand's facing, the end of bathroom shelf 2, and the x-ray next to set 1 corner cabinet 2.
- Removed: the boots, shoe racks and electric guitars. Storage removed from the white loveseat, the kitchen islands, the set 2 corner counter and the set 2 hanging shelf.
