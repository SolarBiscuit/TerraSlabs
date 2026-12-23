# Commit log

One commit message per built version, newest first, ready to paste. Nothing here is committed automatically.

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
