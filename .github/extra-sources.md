# Adding blocks from other mods

TerraSlabs supports vanilla and a number of mods out of the box. For any other mod, list its terrain blocks in `extra_sources.json`. Each block you list gets its own slab, which generates wherever that block forms a one-block step in the terrain, in any dimension.

This needs **TerraSlabs 0.6.5 or newer** as I didn't properly set it up until 0.7 and <0.6.2 never shipped with it. Older versions skip the blocks of some mods, such as Oh The Biomes We've Gone and Immersive Weathering, even when the file is correct.

## Quick start

1. Start the game once with TerraSlabs installed, then close it.
2. Open `config/SolConfig/terraslabs/extra_sources.json` in a text editor. The file starts with a short version of this guide.
3. Add one entry per block to the `sources` list at the bottom. You can keep or delete the `_comment` and `_example` above it:

   ```json
   {
     "sources": [
       { "source": "biomeswevegone:white_sand" },
       { "source": "biomeswevegone:lush_dirt", "tool": "shovel" },
       { "source": "biomeswevegone:lush_grass_block", "cover": true, "partner": "biomeswevegone:lush_dirt", "spreads": true }
     ]
   }
   ```

4. Save, start the game and explore new terrain. Slabs never appear in chunks that already exist.

**Playing on a server?** The server and every player need the same entries, so share the finished file with your players.

## Finding a block's id

Press F3 and look at the block. Its id is on the right, under **Targeted Block**, for example `biomeswevegone:white_sand`. The part before the colon is the mod, the part after it is the block.

List the full block, not a slab. Pick blocks the terrain is made of, such as soil, sand and stone. Slabs only generate where the block is part of the ground.

## Keys

| Key | Value | Meaning |
|---|---|---|
| `source` | `"mod:block"` | **Required.** The full block that gets a slab |
| `tool` | `"shovel"`, `"pickaxe"`, `"axe"` or `"hoe"` | The tool that mines the slab. Left out, TerraSlabs picks one from the block's sound, and a pickaxe when the sound says nothing |
| `cover` | `true` | The block is grass-like: a top layer over another block. Needs `partner`; without it the block is treated as a plain one |
| `partner` | `"mod:block"` | The block under the cover, such as dirt for grass. The cover turns into it when smothered or waterlogged, and so does the ground below a generated slab |
| `spreads` | `true` | The cover spreads onto its partner, as grass does onto dirt. Leave it out for covers that don't spread, such as podzol |
| `tills_to` | `"mod:block"` | What a hoe turns the slab into, such as `"minecraft:farmland"`. That block needs a slab too |

## Which keys to use

**Sand, stone and other plain blocks** only need `source`. Add `tool` if the wrong tool mines the slab:

```json
{ "source": "immersive_weathering:silt", "tool": "shovel" }
```

**Grass-like blocks** need `cover` and `partner`, and `spreads` if the block spreads. List the partner as well, so it has a slab the cover can spread onto and turn back into:

```json
{ "source": "immersive_weathering:silt", "tool": "shovel" },
{ "source": "immersive_weathering:grassy_silt", "cover": true, "partner": "immersive_weathering:silt", "spreads": true }
```

**Soil you can farm** can use `tills_to`:

```json
{ "source": "biomeswevegone:lush_dirt", "tool": "shovel", "tills_to": "minecraft:farmland" }
```

## What you get

- A slab named after the mod and the block: `biomeswevegone:white_sand` becomes `terraslabs:biomeswevegone_white_sand_slab`. It uses the full block's look.
- Recipes: 3 blocks make 6 slabs, and 2 slabs make the block again. Slabs mined with a pickaxe can also be cut in a stonecutter.
- The slabs are in the **Natural Blocks** creative tab by default.

To keep a slab for building but stop it from generating, add its source block to `disabledSources` in `terraslabs-common.toml`.

## Writing the file

- Place a comma after every entry except the last one. Ids and tool names are in quotes. Write `true` without quotes.
- The file is plain JSON, which has no comments. Keys that start with `_` are ignored instead, so you can write notes in the file or in an entry:

  ```json
  { "_comment": "Beaches", "source": "biomeswevegone:white_sand" }
  ```

- Files from 0.6.4 and older, a bare `[ ]` list with or without `//` comments, still work.

## If a slab is missing

Search `logs/latest.log` for `TerraSlabs`:

| Log message | What to do |
|---|---|
| `source block ... does not exist; no slab for it` | The id is misspelled, or the mod no longer has that block |
| `source block ... is unbreakable; no slab for it` | Unbreakable blocks can't have a slab |
| `could not read ... extra_sources.json` | There is a mistake in the file. A missing comma or quote, or no `sources` list, skips the whole file. A comma after the last entry, or an entry without `source`, skips everything from that point on |

No message at all?

- Entries of mods that aren't installed are skipped silently, so check the part before the colon.
- Blocks TerraSlabs already supports keep their built-in slab, and your entry is ignored.
- Make sure you are looking at newly generated chunks.
- Check `disabledDimensions`, `disabledBiomes` and `disabledSources` in `terraslabs-common.toml`.

**Before you remove an entry:** its slabs disappear from your worlds, including the ones you built with.

## Examples with some mods

Oh The Biomes We've Gone, Immersive Weathering, Regions Unexplored, Allthemodium, Tropicraft and Stargate Journey. Entries for mods you don't have are ignored.

<details>
<summary>Show the list (8 blocks)</summary>

```json
{
  "sources": [
    {"source": "biomeswevegone:lush_grass_block", "cover": true, "partner": "biomeswevegone:lush_dirt", "spreads": true, "tool": "shovel"},
    {"source": "biomeswevegone:lush_dirt", "tool": "shovel"},
    {"source": "immersive_weathering:silt", "tool": "shovel"},
    {"source": "immersive_weathering:grassy_earthen_clay", "cover": true, "partner": "immersive_weathering:earthen_clay", "spreads": true, "tool": "shovel"},
    {"source": "regions_unexplored:ashen_dirt", "tool": "shovel"},
    {"source": "allthemodium:ancient_grass", "cover": true, "partner": "allthemodium:ancient_dirt", "spreads": true, "tool": "shovel"},
    {"source": "tropicraft:purified_sand", "tool": "shovel"},
    {"source": "sgjourney:sulfur_sand", "tool": "shovel"}
  ]
}
```

</details>
