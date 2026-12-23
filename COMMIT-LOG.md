# Commit log

One commit message per built version, newest first, ready to paste. Nothing here is committed automatically.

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
