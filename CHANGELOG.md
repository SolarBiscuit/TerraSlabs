TerraSlabs changelog (formerly RatSlabs)
========================================

## Before each jar rebuild: bump mod_version in gradle.properties (+0.0.1 per change, +0.1.0 for 500+ changed
## lines, +1.0.0 only on request) and prepend an entry here.

0.6.5 (2026-12-31)
- Changed: extra_sources.json is now strictly valid JSON. The explanation moved from // comments to "_comment" and "_example"
  keys, and entries go in a "sources" list. Keys that start with _ are ignored, in the file and in entries.
- Files from 0.6.4 and older still load. One without any changes is replaced by the new version; one you edited is left alone.

0.6.4 (2026-12-30)
- Fixed: creating a world or exploring new terrain could hang forever ("Preparing spawn area" stuck at one percentage)
  when a new chunk held pointed dripstone. Other plants and decorations that can sit on slabs could cause it too. The light
  engine asked where such a block sits, and TerraSlabs waited for the server, which was itself waiting for the light.
  TerraSlabs no longer waits there. Blocks that were added to [blocks] neverOffset to avoid the hang can be taken out again.

0.6.3 (2026-12-30)
- Fixed: the game could fail to start when extra_sources.json listed a block whose light depends on its own state, such as
  redstone ore or Regions Unexplored's ashen dirt. The slab now takes the light and map colour of the block's default state.

0.6.2 (2026-12-30)
extra_sources.json now explains itself.
- New: the file starts with a comment on what it does, its syntax and an example. A file that is still an empty list gets
  the comment too; a file with entries is left alone.
- New: a full guide on GitHub (.github/extra-sources.md) with every key, how to find block ids, fixes for common problems
  and example entries for several mods. The README links to it.

0.6.1 (2026-12-30)
Blocks from any mod can now be added in extra_sources.json.
- Fixed: entries in extra_sources.json were skipped ("not registered (yet)" in the log) when their mod registered its
  blocks after TerraSlabs, as Oh The Biomes We've Gone and Immersive Weathering do. The order mods load in no longer
  matters. Only a block that does not exist is skipped now, still with a warning.
- README: the format of extra_sources.json, with an example.

0.6.0 (2026-12-16)
Cave slabs, plants on generated slabs, more blocks on slabs, and a much larger config (now in config/SolConfig/terraslabs/).
- New: cave floors in the Overworld and other open-sky dimensions get slabs (worldgen.caves.floors, on by default),
  between caves.minY and caves.maxY. Sections with no air are skipped after one palette check, so solid rock and
  flooded caves cost almost nothing.
- New: top slabs under one-block steps of cave ceilings (worldgen.caves.ceilings) and of ceilings in Nether-style
  dimensions (worldgen.ceilingDimensions.ceilings). Both off by default. Never sand, gravel or grass-like slabs.
- New: plants generate on terrain slabs like on the full block, also when a feature checks the block below (Farmer's
  Delight wild crops, berry bushes, many modded plants). Pumpkins, melons and other full blocks are never generated on
  a slab, where they would float. worldgen.vegetationOnSlabs turns this off.
- New: worldgen.disabledBiomes, for every dimension ("minecraft:desert", "#minecraft:is_ocean") or one dimension
  ("minecraft:overworld|minecraft:desert"). Also worldgen.slabChance and caves.chance (fewer slabs, decided by position
  so a seed always gives the same result), worldgen.snowySlabs, worldgen.surface.enabled and
  worldgen.ceilingDimensions.floors.
- New: the comment above worldgen.disabledDimensions lists the dimensions with built-in support.
- New: signs, banners, heads, bells, cakes, turtle and sniffer eggs, pointed dripstone and big dripleaf sit on bottom
  slabs; hanging signs, bells and pointed dripstone hang under top slabs (slabs.decorationsOnSlabs).
- New: Let's Do BeachParty seashells, sandcastles and messages in a bottle, Ecologics sandcastles, Undergarden depthrock
  pebbles, Supplementaries sconces, candle holders, globes and book piles, Twigs paper lanterns and Magnum Torches sit
  on slabs. The terraslabs:attached_by_facing tag now also reads "face" (floor/ceiling) and "hanging" properties.
- New server config section [blocks]: lowersOnSlabs, raisesUnderSlabs, stacksOnSlabs and neverOffset (block ids or
  #tags, merged with the terraslabs:* tags) and slabEquivalents ("slab=full") for other mods' slabs.
- Fixed: blocks that check their own survival when a neighbour changes (BeachParty's seashells) broke off a slab at the
  first block update next to them. They now stay while the slab under them does.
- Config: all files moved to config/SolConfig/terraslabs/ (server config: <world>/serverconfig/SolConfig/terraslabs/).
  config/terraslabs-common.toml, terraslabs-client.toml, config/terraslabs/extra_sources.json and each world's
  serverconfig/terraslabs-server.toml move or carry over on their own the first time 0.6.0 runs; RatSlabs files still
  migrate too.

0.5.0 (2026-12-14)
Fences follow slab steps: the line no longer breaks, or links up half a block out, where it steps onto a slab.
- New: a fence on the ground connects to the fence standing on the slab beside it, and the rails between them slant to
  meet (half the step from each side). Stacked fences pair up layer by layer, so every rail runs with the ground.
- Fence gates cannot slant, so a fence beside a gate at a step covers the whole half block itself.
- Works with Diagonal Fences, including its diagonal rails. The mod is not required.
- Fixed: single fences either side of a slab step never connected, leaving a gap a player could walk through.
- Fixed: with Xenon and other Embeddium-based renderers, stacks of three or more fences, walls, cane and similar on a
  slab were drawn half a block too high above a chunk section border.
- Fixed: the upper part of such a stack was not redrawn when the slab under it was placed, broken or replaced.
- No new block states or saved data. Fences already in a world keep their old connections, drawn slanted so they meet,
  until a fence, gate, wall or slab beside them changes.
- Not changed: the outline and collision of slanted rails stay level, and walls still meet at different heights.

0.4.0 (2026-12-10)
RatSlabs is now TerraSlabs: mod id terraslabs, package com.solarbiscuit.terraslabs, jar terraslabs-1.20.1-<version>.jar.
Existing worlds, items and settings carry over on their own; nothing needs converting by hand. Terrain slabs now
generate in every dimension by default, including modded ones.
- Rename: every block, item and block entity id moved from ratslabs:* to terraslabs:* (for example
  terraslabs:grass_slab). Old ratslabs:* ids still resolve: placed and worldgen slabs, mixed slabs (both halves) and
  slabs in inventories and chests load as their terraslabs versions, and /give or datapacks naming ratslabs:* still
  work. Lang keys are now block.terraslabs.*, the block tags terraslabs:*, the generated pack terraslabs_generated.
- Config: ratslabs-common.toml, ratslabs-client.toml, each world's serverconfig/ratslabs-server.toml and
  config/ratslabs/extra_sources.json are copied into their terraslabs files the first time 0.4.0 runs, and the old
  files are renamed to *.migrated.
- Changed: generation is decided per dimension instead of per biome tag. The overworld/nether/end/aether/undergarden
  toggles are replaced by worldgen.enabled (master switch) and worldgen.disabledDimensions (dimension ids to skip;
  empty by default). Old toggles that were off become entries in the list.
- Fixed: Biomes O' Plenty's End biomes (End Corruption, End Reef, End Wilds) got no slabs, because BoP does not add
  them to #minecraft:is_end; their algal, null and unmapped end stone slabs now generate.
- New dimensions (no per-dimension file needed any more): Deeper and Darker's Otherside, MythicBotany's Alfheim,
  Rats' Ratlantis, Voidscape's Void (its vanilla-block biomes), Ad Astra's planets, and any other modded dimension.
- New slabs: sculk; Deeper and Darker echo soil, sculk grime, gloomy sculk, blooming sculk stone; Atmospheric
  crustose; Ad Astra moon sand, mars sand, venus sand, venus sandstone, permafrost.
- Worldgen reuses the existing slabs of Deeper and Darker sculk stone and gloomslate, Atmospheric ivory, peach,
  persimmon and saffron travertine, Botania livingrock, and Ad Astra moon, mars, venus, mercury and glacio stone.
- Ad Astra support follows its 1.20.1 source code and has not been tested in game (it is not in RatPack 2.9).
- Unbreakable blocks never get a slab, even from extra_sources.json (Voidscape's thunderrock, thunder nylium and null
  black are unbreakable on purpose and are skipped).
- Worldgen output for vanilla terrain is unchanged apart from the namespace (golden hashes re-recorded from 0.2.5 with
  ids mapped ratslabs: -> terraslabs:).

0.3.0 (2026-12-09)
Performance, threading and determinism pass. World generation output is unchanged: new chunks get exactly the same
slabs as with 0.2.5 (checked by a game test against hashes recorded from 0.2.5).
- Fixed: editing ratslabs-server.toml while the game ran could reclassify blocks on the config watcher thread at the
  same time as a tag reload on the server or client thread; the two passes could interleave and leave some torches,
  plants or rails following the old setting and some the new one. Reclassifying is now done one pass at a time, and a
  config change on a running server is applied between ticks.
- Fixed: after such a change (or a datapack changing the ratslabs block tags), chunks already drawn kept the old
  offsets until something else rebuilt them. They are now redrawn at once.
- Fixed: cornerFill in ratslabs-common.toml was read for every chunk, so editing it mid-game changed generation
  half-way through a session. Like the other worldgen settings, it now applies from the next world start.
- Fixed: the first world generation thread to need the slab table could, in a narrow window, replace a freshly built
  table with an older one. The table is now built once, under a lock.
- Fixed: a mixed slab being changed could, for one frame, be drawn or tinted with the new bottom half and the old top
  half (the two halves are now updated together).
- Fixed: the generated ratslabs:decoration_surfaces tag listed its reused slabs in a different order on every launch
  (same contents, different file bytes). The generated pack is now byte-identical from launch to launch.
- Performance: blocks lowered onto slabs whose outline and collision shapes differ (fences, walls, gates, lecterns)
  rebuilt both moved shapes on almost every collision check; each state now keeps every moved shape it uses.
- Performance: "is this a bottom/top slab" (asked by every redstone, Alternate Current, rail and crosshair hook about
  neighbouring blocks) is now a single cached bit per block state instead of a class check plus property lookups,
  with no extra memory.
- Performance: Nether and Undergarden slab generation rejects buried and empty cells before any table lookup (about
  32,000 lookups per chunk before, now only for cells with open air above).
- Performance: the generated slab data/resource pack is built once instead of on every /reload, world join and F3+T
  (which also re-read the patched mods' jars each time).
- Performance: reclassifying blocks after a tag or config load looks tags up once per block instead of once per
  block state.
- Performance: fewer allocations when drawing mixed slabs (tinted quads are reused between chunk rebuilds), slab
  items in inventories, and terrain slab models (compact quad lists); drops and farmland trampling no longer look up
  registries each time.
- Known (unchanged from earlier versions): on a chunk seam, whether a slab is placed can depend on whether the
  neighbouring chunk was decorated first, as with vanilla features that read across chunk borders. Kept as is so
  generation stays identical to 0.2.5.
- Checked: RatSlabs uses no off-heap or native memory; its only file handles (extra_sources.json, patched feature
  files) are always closed. The jar targets Java 17; the game tests pass on Java 17, 21 and 25 with identical
  worldgen and generated-pack output.
- Dev: golden worldgen game test (open-sky and Nether-style terrain, corner fill on and off), plus game tests for the
  slab bits, the shape cache and the generated pack digest. -PrunJavaVersion=21|25 runs the dev runs on that JDK.

0.2.5 (2026-10-29)
- Fixed: world generation logged thousands of "Requested chunk : x z / Region bounds" errors on C2ME worker threads
  (7,277 in three minutes of flying into new land), each followed by Structure Essentials' "Feature: null errored
  during placement". When a plant feature checked whether a block could stand on a terrain slab, the slab check
  asked the world for the chunk through LevelReader.getChunk(x, z), whose default asks for a FULL chunk. During
  generation no chunk is FULL yet, so the region refused and the rest of that plant patch was skipped (missing
  grass/flowers near slabs). The slab check's level view now passes chunk requests straight to the generating
  region, which answers them the way vanilla does.

0.2.5 (2026-10-30)
- Fixed: grass, mycelium and podzol slab items (and modded grass slabs with a snowy variant) showed a white,
  snow-covered top in inventories, hands and creative tabs. The item used the first bottom-slab model it found, which
  was the snowy one; it now uses the plain slab. Placed slabs were not affected.
- Slab items whose source block is only tinted as a block (no item colour) now use the block's default colour
  instead of staying grey.
- Recipes follow vanilla's ratios: 3 blocks make 6 slabs, a stonecutter makes 2 slabs from 1 block (stone-like
  blocks only), and 2 slabs stacked in a column make the block back. In RatPack, Quark's Slabs To Blocks already adds
  that last recipe for every RatSlabs slab, so RatSlabs only adds its own when Quark is not installed.
- Farmland slabs can no longer be crafted from farmland (creative-only); they come from hoeing, like farmland.
- Dev: game test for slab recipe outputs.

0.2.4 (2026-10-28)
- Fixed (with Alternate Current): dust on a slab was also counted as a power source for dust beside the slab, on top
  of the normal dust-to-dust link. Dust beside a slab could show the wrong power, and two dusts could keep each other
  powered after the lever was switched off, leaving parts of a line lit or dark until something else updated it.
  Dust on a slab now only passes power through the normal link, losing one level as usual.
- Dev: game tests for a line that climbs a slab-on-block step and comes down the side round a corner, built in one
  go, piece by piece from either end, and with the lever switched off and on again.

0.2.3 (2026-10-28)
- Fixed: where a slab rail met an ordinary rail at the same height, one end could be drawn half a block above the
  other, so the track looked raised and clipped into the next piece (very visible with 3D rail packs such as Ray's
  3D Rails). Two cases: curves on slabs were always drawn half a block down, and so was the foot of a slope on a
  slab. Both now rise to meet an ordinary rail beside them, as straight slab rails already did. A curve rises
  gradually round the bend, so each end is level across the track.
- Fixed: a slab rail rose towards any ordinary rail beside its end, even one that does not join it (a crossing
  track, a perpendicular straight, a curve leading elsewhere). It now rises only to a rail that runs into it.
  Both rails at a joint now use the same rule, so their ends always meet. Minecarts are drawn at the corrected
  heights.
- Fixed (with Alternate Current, as in RatPack): power stopped at the first slab on a redstone line, and a lever or
  other component on a slab lit the dust beside it visually but sent no power. Alternate Current replaces vanilla's
  dust logic, so RatSlabs' vanilla hooks never ran. RatSlabs now also hooks Alternate Current: dust passes power both
  up and down slab steps, and takes power from components standing on a neighbouring slab. Slabs still don't carry
  power to anything else.
- Dev: redstone game tests (dust up and down slab steps, lever on a slab), run with and without Alternate Current.

0.2.2 (2026-10-27)
- Fixed: UtilitiX highspeed, directional highspeed, reinforced and reinforced piston controller rails would not run
  onto slab rails. They are built without sloped shapes, so a rail one block up never connected. Minecarts now step
  up from them onto a rail on a slab, and the flat rail is drawn rising half a block to meet it.
- Reverted: chests (vanilla and Sophisticated Storage) sit on top of slabs again, as before 0.2.1, so pipes and
  cables beside them line up.
- Redstone dust beside a slab connects to a component standing on the slab (repeater, comparator, lever, button,
  Supplementaries crank, redstone block...), drawn climbing the slab's side, and is powered by it. A repeater or
  comparator on a slab also takes input from dust below its back side. Dust updates when such a component is
  placed, removed or switched.
- Quark redstone randomizer and UtilitiX linked repeater sit on slabs.

0.2.1 (2026-10-27)
- Fixed: rails on slabs (vanilla, UtilitiX, Everything Is Copper) dropped as soon as a neighbouring block changed,
  e.g. when placing the next rail or a pressure plate beside them. Rails now accept a bottom slab as support, both
  underneath and beside the high end of a slope.
- Fixed: Jade showed the slab instead of a seashell, rail or other block drawn on top of it.
- Redstone dust climbs the side of a slab to dust on top of it (and from a slab up a full block), drawn at the real
  half-block or block-and-a-half height.
- Sit on slabs: chests and ender chests, Sophisticated Storage chests, lecterns, fences, walls, fence gates,
  Supplementaries cranks and wind vanes. Block-entity renderers (chest lids, lectern books, the vane) move with the
  block.
- Full-size machines (Mekanism, Mekanism Generators, Powah, AE2) intentionally keep vanilla behaviour on slabs.
- The changelog is now CHANGELOG.md.

0.2.0 (2026-10-27)
- Fixed: slab items showed as full blocks in inventories, hands and creative tabs (the item model handed rendering
  back to the source block's model).
- Fixed: a see-through hole for a frame or two when placing a slab into a different slab. The client now shows the
  mixed slab straight away instead of waiting for the server's block-entity data.
- Drops come from the source block's own loot table: snow slabs drop snowballs, gravel slabs can drop flint, clay
  slabs drop clay balls, ice slabs need Silk Touch, grass slabs drop dirt slabs, and other mods' loot modifiers
  apply. A single slab gets half the items when there are two or more. With Twigs, gravel slabs have a 10% chance
  to drop a pebble.
- Hoeing a grass or dirt slab makes a farmland slab (vanilla, Aether, Undergarden). It hydrates, holds crops (drawn
  on the slab), grows them at normal speed and turns back into a dirt slab when trampled or dry. Coarse and rooted
  dirt slabs till to dirt slabs; a double slab tills to the full block.
- Redstone on slabs: dust, repeaters, comparators, pressure plates and floor/ceiling buttons and levers sit on
  bottom slabs. Dust next to a slab connects to and is powered by dust on top of it.
- Rails on slabs, including modded rails (UtilitiX): rails on a bottom slab sit half a block lower, and the track
  joining them slopes over half a block (22.5 degrees) instead of a full block. Minecart physics are unchanged;
  carts and riders are drawn on the lowered track.
- Biomes O' Plenty dried salt slab.
- Let's Do Vinery: its grass, dirt and coarse dirt slab recipes now make RatSlabs' slabs; existing Vinery slabs
  convert 1:1 in a crafting grid, and plants accept Vinery's slabs as the full blocks.
- RealmRPG: Fallen Adventurers skeletons generate on worldgen slabs and sit on slabs when placed.

0.1.0 (2026-10-27)
First version, replacing Terrain Slabs / Slabs + DoubleSlabs + Torch Slabs Renewed + KleeSlabs with one mod.

- Terrain slabs for vanilla overworld, nether and end terrain, Biomes O' Plenty, Atmospheric, The Aether, Deep Aether,
  The Undergarden and Twigs (each only when that mod is installed). Models are cut from the source block's own model at
  load time, so modded textures, grass overlays and resource packs carry over. Grass-like slabs spread and decay like
  their full blocks; sand and gravel slabs fall. More blocks can be added in `config/ratslabs/extra_sources.json`.
- Worldgen: one feature per chunk places slabs at the foot of one-block terrain steps (Overworld, Nether, End, Aether,
  Undergarden; each can be switched off in `ratslabs-common.toml`). Reuses existing slabs for stones that have them.
- Torches, lanterns, candles, chains, rods, flower pots, carpets, plants, Twigs pebbles/twigs/seashells, Ecologics and
  Beach Party shells, Glow Sticks and Additional Lights sit on bottom slabs and hang under top slabs, including modded
  subclasses. No extra block states. Tags `ratslabs:lowers_on_slabs`, `raises_under_slabs`, `stacks_on_slabs`,
  `never_offset` adjust this.
- Mixed slabs: place any slab into the free half of a different single slab.
- Half-breaking of double, mixed and Quark vertical slabs, with a half outline (`halfBreakMode` server option).
