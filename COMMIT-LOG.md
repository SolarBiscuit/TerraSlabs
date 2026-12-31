# Commit log

One commit message per built version, newest first, ready to paste. Nothing here is committed automatically.

## Docs only: 2026-12-31, banner (no new jar)
```
README banner says LGPL-3.0 instead of MIT
```

## Docs only: 2026-12-31 (no new jar)
```
Move the docs to the wiki and add a docs badge

- The custom slab sources guide is now a wiki page. The old file links
  to it, so links in released versions still work.
- The README links to the wiki's configuration page, which explains every
  option, and has a badge for the custom slab sources guide.
```

## 0.6.5: 2026-12-31
```
TerraSlabs 0.6.5: extra_sources.json is strictly valid JSON

- The explanation is in "_comment" and "_example" keys instead of //
  comments; entries go in a "sources" list. Keys that start with _ are
  ignored.
- Files from 0.6.4 and older still load. An unedited one is replaced by
  the new version, an edited one is left alone.
- New game test for the old and new file formats.
```

## 0.6.4: 2026-12-30
```
TerraSlabs 0.6.4: world generation no longer hangs on dripstone

- Fixed: creating a world or exploring could hang forever when a new
  chunk held pointed dripstone. The light engine asked for a block's
  offset on a worker thread, and the lookup waited for the server thread,
  which was waiting for that light. The lookup never waits for a chunk now.
- New game test that fails when an offset lookup waits for the server.
```

## 0.6.3: 2026-12-30 (with 0.6.1 and 0.6.2, which were never committed on their own)
```
TerraSlabs 0.6.3: extra_sources.json works for any mod and explains itself

- Fixed: entries were skipped when their mod registered its blocks after
  TerraSlabs, as Oh The Biomes We've Gone and Immersive Weathering do.
- Fixed: the game could fail to start with a listed block whose light
  depends on its own state, such as redstone ore.
- extra_sources.json starts with a comment on its syntax, with an example.
- New guide in .github/extra-sources.md with every key, common problems
  and example entries for several mods; linked from the README.
```

## 0.6.0: 2026-12-22
```
TerraSlabs 0.6.0: cave slabs, plants and more on slabs

- Cave floors in open-sky dimensions get slabs (on by default); cave and
  roofed-dimension ceilings optionally.
- Plants generate on terrain slabs like on the full block.
- Signs, banners, heads, bells, cakes, eggs, dripstone, dripleaf and
  more modded decorations sit on or hang from slabs.
- New options: disabled biomes, slab chance, block lists in the server
  config.
- Fixed: blocks that check their own survival broke off a slab.
- All config files move to config/SolConfig/terraslabs/ and carry over.
```

## 0.5.0: 2026-12-22
```
TerraSlabs 0.5.0: fences follow slab steps

A fence line no longer breaks, or links up half a block out, where it
steps onto a slab.

- A fence on the ground connects to the fence on the slab beside it and
  the rails slant to meet. Diagonal Fences rails slant too.
- Fixed: single fences either side of a step never connected.
- Fixed: with Embeddium-based renderers, stacks of three or more blocks
  on a slab drew half a block high above a chunk section border.
- Fixed: the upper part of such a stack was not redrawn when the slab
  under it changed.
```

## History (from git log when this file was started)

- 2026-12-14 `ca089ee` README.md added.
- 2026-12-09 `7b5416e` RatSlabs 0.3.0: performance, threading and determinism pass
