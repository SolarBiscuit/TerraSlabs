<p align="center">
  <img src=".github/readme/terraslabs-banner.png" alt="TerraSlabs: natural terrain slabs for Minecraft Forge 1.20.1" width="100%">
</p>

<p align="center">
  <a href="https://github.com/SolarBiscuit/TerraSlabs/wiki/Custom-slab-sources"><img src=".github/readme/badge-custom-sources.png" height="26" alt="Docs: custom slab sources"></a>
</p>

# TerraSlabs

TerraSlabs smooths out Minecraft's terrain with natural slabs. Wherever the ground steps up by one block, a matching slab fills the step, so hills, beaches and Nether floors become slopes you can walk up without jumping. It works in vanilla **and modded** terrain, and torches, plants, rails and redstone sit properly on the slabs.

> **Minecraft 1.20.1, Forge 47.x.** Needed on both the client and the server. No other mods are required. Slabs generate in new chunks only; terrain you have already explored stays as it is.

## Features

<p align="center">
  <img src=".github/readme/slab-cycle.gif" alt="Animated: 32 kinds of terrain slab shown one after another, each named in the corner, with a torch, a plant or decoration, and redstone parts standing on them" width="100%">
</p>

*32 of the slabs, 16 from vanilla and 16 from other mods, and some of what can stand on them.*

### Terrain

- **Slabs for natural blocks.** Grass, dirt, sand, gravel, snow, mud, terracotta, netherrack, nylium, soul sand, end stone and more: 47 terrain slabs with vanilla alone. Stone, sandstone and other blocks that already have a slab use that one.
- **Every dimension.** The Overworld, Nether, End and modded dimensions all get slabs. You can switch off any dimension, biome or block in the config.
- **Caves too.** Cave floors in the Overworld and other open-sky dimensions get slabs as well. Slabs hanging from cave ceilings are available but off by default.
- **Plants grow on them.** Flowers, grass, berry bushes and modded wild crops (Farmer's Delight, Croptopia, Nirvana, Tobacconist...) generate on terrain slabs just as on the full block. Pumpkins and other full blocks are kept off them so nothing floats.
- **Your resource pack still applies.** Slab models are cut from the full block's own model, so textures, grass overlays and biome colours match.
- **They behave like the real block.** Grass slabs spread and die back, sand and gravel slabs fall, and a hoe turns grass and dirt slabs into farmland slabs that grow crops.
- **Sensible drops.** Drops follow the full block's own loot table: snow slabs give snowballs, gravel slabs can give flint, and ice slabs need Silk Touch.

### Building

- **Mixed slabs.** Put two different slabs in the same block space, from any mod.
- **Break one half.** Breaking a double or mixed slab removes only the half you are looking at, and the outline shows which one.

### Things on slabs

- **Lights and decoration.** Torches, lanterns, candles, flower pots, carpets, fences, walls and lecterns sit on bottom slabs. Lanterns and chains hang from top slabs.
- **Signs, banners and more.** Signs, banners, heads, bells, cakes, turtle and sniffer eggs, pointed dripstone and big dripleaf sit on bottom slabs; hanging signs, bells and dripstone hang from top slabs.
- **Plants.** Grass, flowers, mushrooms, sugar cane and cactus sit on the slab instead of floating above it.
- **Fences.** A fence line follows the ground onto a slab: the rails slant to meet, with no gap at the step.
- **Rails.** Track on a slab sits half a block lower and slopes gently to meet the next rail.
- **Redstone.** Dust, repeaters, comparators, buttons, levers and pressure plates work on slabs, and dust climbs up and down slab steps.

<p align="center">
  <img src=".github/readme/rails.gif" alt="Animated: a minecart runs a figure-eight track over a hill of grass slabs and grass blocks, on vanilla, UtilitiX and copper rails" width="100%">
</p>

*Vanilla, UtilitiX and Everything Is Copper rails on one track, over slabs and full blocks.*

<p align="center">
  <img src=".github/readme/redstone.gif" alt="Animated: a pulse runs round a redstone circuit built on slabs and full blocks, lighting lamps in turn, switching a two-lamp signal and moving two pistons" width="100%">
</p>

*A repeater clock on slabs and full blocks, driving lamps, a two-lamp signal and two pistons.*

## Mod compatibility

**Modded terrain gets its own slabs, with no add-ons or data packs.** With the first seven mods below installed, TerraSlabs goes from 47 terrain slabs to 83. It also places the slabs those mods already have, such as depthrock and holystone.

| Mod | Terrain covered |
|---|---|
| **Biomes O' Plenty** | Origin grass; white, orange, black and mossy black sand and their sandstones; dried salt, brimstone, flesh, and the algal, null and unmapped end stones |
| **Atmospheric** | Arid and red arid sand and sandstone, crustose, all four travertines |
| **The Aether** | Aether grass, enchanted grass, dirt and farmland, quicksoil, holystone, icestone |
| **Deep Aether** | Golden Heights grass, coarse dirt, mud, packed mud, moss, nimbus stone |
| **The Undergarden** | Deepturf (also frozen and ashen), deepsoil, coarse deepsoil and farmland, sediment, depthrock, shiverstone |
| **Deeper and Darker** | Echo soil, sculk grime, gloomy sculk, sculk stone, blooming sculk stone, gloomslate |
| **Twigs** | Silt, rocky dirt, rhyolite, schist, bloodstone, calcite, tuff |
| **Quark** | Jasper, limestone, shale, myalite, permafrost, soul sandstone |
| **Botania** | Livingrock, including in MythicBotany's Alfheim |
| **Ad Astra** | Moon, Mars, Venus, Mercury and Glacio terrain. |

Other supported mods:

| Mod | What works |
|---|---|
| **Alternate Current** | Redstone dust carries power up and down slab steps |
| **UtilitiX, Everything Is Copper** | Their rails sit on slabs and join normal track |
| **Diagonal Fences** | Diagonal rails slant at slab steps too |
| **Quark** | Vertical slabs break one half at a time |
| **Let's Do Vinery** | Vinery's grass, dirt and coarse dirt slab recipes make TerraSlabs slabs, and old Vinery slabs convert one for one |
| **Supplementaries, Twigs, Ecologics, Beachparty, Glow Sticks, Additional Lights, The Undergarden, Magnum Torch** | Their small decorations and lights sit on slabs: seashells, sandcastles, pebbles, twigs, sconces, candle holders, paper lanterns, globes, book piles... |
| **Farmer's Delight, Croptopia and other plant mods** | Their wild crops and plants generate on terrain slabs |
| **Jade** | Shows the block you are looking at, not the slab under it |
| **Embeddium-based renderers** | Blocks on slabs are drawn at the right height, and fence rails slant |

To add slabs for another mod's blocks, list them in [`extra_sources.json`](#adding-blocks-from-other-mods). To make another mod's decorations sit on slabs, add them to `[blocks] lowersOnSlabs` in the server config (or the `terraslabs:lowers_on_slabs` block tag).

## Performance

TerraSlabs takes about **0.05 ms per Overworld chunk** to place its slabs.

<p align="center">
  <img src="https://raw.githubusercontent.com/SolarBiscuit/TerraSlabs/master/docs/img/terraslabs-benchmark.png" alt="Bar chart of the cost of TerraSlabs against Countered's Terrain Slabs; the same figures are in the table below" width="90%">
</p>

| Metric | TerraSlabs 0.4.0 | Countered's Terrain Slabs 4.1.2-beta |
|---|---|---|
| **Slab generation, Overworld** | **0.048 ms** per chunk | 4.92 ms per chunk |
| **Slab generation, Nether** | **0.61 ms** per chunk | 4.30 ms per chunk |
| **Time per slab placed**, Overworld / Nether | **3.6 / 4.7 µs** | 22 / 29 µs |
| **Slabs on the Overworld surface**, 1,681 chunks | **about 22,400** | about 14,350 |
| **Slabs in the Overworld**, all heights | 13 per chunk | 220 per chunk |
| **Block states added** | **374** | 1,770 |
| **Memory added after startup** | **9.3 MB** | 33.8 MB, with its required library Architectury |

**These figures are from TerraSlabs 0.4.0, before cave slabs.** Back then TerraSlabs covered only the surface in open-sky dimensions and the floors in dimensions with a roof, such as the Nether, while Countered's also placed slabs in Overworld caves and on ceilings. That is part of why it was faster, so the table also gives the time per slab. Since 0.6.0 TerraSlabs also places slabs on Overworld cave floors (on by default) and, if you turn it on, on cave ceilings. Its scan skips every 16×16×16 section with no air, but the extra cost has not been measured yet.

### In modded dimensions

Terrain slabs generated in the same 441 chunks of each dimension, with the same mods installed and no compatibility add-ons:

| Dimension | TerraSlabs | Countered's Terrain Slabs |
|---|---|---|
| **The Aether** | **18,417** | 0 |
| **The Undergarden** | **111,265** | 0 |
| **The Otherside** (Deeper and Darker) | **69,020** | 0 |

<details>
<summary>How this was measured</summary>

- Dedicated Forge 47.4.23 server on Java 25 with a 6 GB heap and a Ryzen 7 5800X3D. Both mods ran separately on the same seed with their default settings.
- Cost figures are the mean of three runs per mod, in rotated order, with only the slab mod, its required libraries and Chunky installed. The modded-dimension counts come from one run per mod.
- Generation time is Java Flight Recorder's timing of each mod's slab feature over 1,849 chunks per dimension, after a warm-up. Across the three runs TerraSlabs ranged from 0.031 to 0.062 ms in the Overworld and 0.50 to 0.71 ms in the Nether; Countered's ranged from 4.08 to 6.33 ms and 3.85 to 4.66 ms.
- Slabs were counted in the saved world files. Slabs that belong to vanilla structures are left out.
- Block states and memory are compared with the same server without a slab mod, after a full garbage collection.
- Another program was running on the PC, and total world generation time varied too much between runs to compare, so no figure is given for it. Frame rate was not measured.

</details>

## Configuration

All files live in `config/SolConfig/terraslabs/`, like other SolarBiscuit mods. Files from older versions move there on their own the first time 0.6.0 runs.

| File | Options |
|---|---|
| `terraslabs-common.toml` | World generation: on or off; supported dimensions (listed in the file) and dimensions to skip; biomes to skip, everywhere or per dimension; blocks to skip; slab density; snowy slabs; plants on generated slabs; surface, cave floor and cave ceiling slabs, with a height range; floors and ceilings in Nether-style dimensions |
| `<world>/serverconfig/SolConfig/terraslabs/terraslabs-server.toml` | Half-breaking, mixed slabs, lights, plants and decorations on slabs, falling slabs; extra blocks that sit on, hang from or never touch slabs; other mods' slabs that stand for a full block |
| `terraslabs-client.toml` | The half-slab outline |
| `extra_sources.json` | More blocks that get a terrain slab |

The **[configuration page on the wiki](https://github.com/SolarBiscuit/TerraSlabs/wiki/Configuration)** explains every option.

### Adding blocks from other mods

The `sources` list in `config/SolConfig/terraslabs/extra_sources.json` holds one entry per full block. Only `source` is required:

```json
{
  "sources": [
    { "source": "biomeswevegone:white_sand" },
    { "source": "biomeswevegone:lush_grass_block", "cover": true, "partner": "biomeswevegone:lush_dirt", "spreads": true }
  ]
}
```

**[Read the full guide](https://github.com/SolarBiscuit/TerraSlabs/wiki/Custom-slab-sources)** for every key, how to find block ids and fixes for common problems. The file itself also explains the syntax.

Restart the game after editing the file. On a server, the server and every player need the same entries. Slabs only appear in newly generated chunks.

## Coming from RatSlabs

TerraSlabs is the new name of RatSlabs. Existing worlds, items and settings carry over on their own.

## Licence

TerraSlabs is licensed under the **GNU Lesser General Public License v3.0** ([`LICENSE`](https://github.com/SolarBiscuit/TerraSlabs/blob/master/LICENSE)). Copyright (C) 2026 SolarBiscuit. It is an independent project, not affiliated with Mojang Studios, Microsoft, Minecraft Forge, Countered or the authors of the mods it works with.

## Reporting issues

Please use the [TerraSlabs issue tracker](https://github.com/SolarBiscuit/TerraSlabs/issues), and include the TerraSlabs version, your mod list and `latest.log`.
