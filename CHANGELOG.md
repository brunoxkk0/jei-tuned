# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.4.4-mc1.21.1] - 2026-12-12

### Added
- `startup.loaderThreadPlugins`: JEI plugins whose recipe, catalyst and advanced registration runs on the
  loader thread instead of the client thread. The default lists heavy plugins known to work there (Create,
  Iron's Spellbooks, Farmer's Delight, Tinkers' Construct and others).

### Changed
- The loading notice always shows "Loading JEI... Ns" and the current step, also with vanillapass,
  which now leaves the notice to JEI Tuned.
- JEI's ingredient list and name search index are built on the loader thread, and the runtime is
  registered and sent to plugins from there, one plugin call per frame slice. Publishing JEI no longer
  holds one long frame.

### Fixed
- A search typed before a deferred index (`$`, `#`, `@`…) was done finished that whole index on the
  client thread, freezing slower machines for half a minute right after JEI appeared. Searches now answer
  from what is indexed so far, and JEI's list searches again when each index is done.

## [1.4.3-mc1.21.1] - 2026-12-10

### Fixed
- A background load could take twice as long as JEI on its own (up to ~140 s on a ~290 mod pack).
  Every plugin call handed to the client thread waited for a frame, only 4 ms of them ran per frame,
  and frames are slow while the player joins. The client thread now runs up to 40 ms of them per
  frame and waits up to 2 ms for the next call. JEI ready: 108-133 s to 54-56 s; worst frame
  3.0 s to 1.5 s.
- Font glyphs already baked are read from the cache on the loader thread instead of each one waiting
  for a frame on the client thread.

## [1.4.2-mc1.21.1] - 2026-12-10

### Changed
- JEI's item list is made on the loader thread, and each creative tab it needs is built on the client
  thread on its own, in vanilla's order, instead of every tab in one frame. Worst frame while JEI loads,
  joining a server with a ~290 mod pack: 4.2 s to 1.7 s. Same ingredient list (45028).

## [1.4.1-mc1.21.1] - 2026-12-10

Backport of 1.4.1 to Minecraft 1.21.1, NeoForge 21.1.265+ and JEI 19.76.x (branch `mc/1.21.1`).

### Changed
- No recipe slot display cache: Minecraft 1.21.1 has no recipe slot displays.
- Font glyphs the loader thread needs are baked through `FontSet.getGlyph` on the client thread.

### Added
- A warning when JEIOptimizer's `filter.mode` is not OFF: that mode builds every JEI search index while JEI
  starts, on the client thread, so JEI Tuned's deferred indexes are not used.

Measured joining a server with a ~290 mod pack (JEI 19.76.1.484, JEIOptimizer 1.2.3): the join is held
2–3 ms instead of 31–45 s. With JEIOptimizer's `filter.mode = "OFF"`, building JEI's runtime holds the
client thread 2.6 s instead of 10.4 s, and the search indexes are built over frames.

## [1.4.1] - 2026-12-10

### Fixed
- Shared creative tabs now also cover an operator with the operator items tab off: the tabs are built
  with the creative inventory's parameters, and only the tabs that read the permission flag (2 in a ~300
  mod pack) are built again with JEI's, then put back. First creative inventory 2.5 s to 0.56 s; JEI
  keeps the operator items.

## [1.4.0] - 2026-12-10

### Added
- Loading notice: while JEI loads in the background, inventory screens show "Loading JEI... Ns" and the
  current step (item variants, ingredients, recipes...), in English and Portuguese. With vanillapass,
  which draws its own notice, only the step line is added. Config `startup.loadingBanner`.
- Shared creative tabs: JEI builds the creative tabs through vanilla's cache when its parameters match
  the creative inventory's, so the first creative inventory no longer builds every tab again
  (1.6 s to 11 ms in a ~300 mod pack). Config `startup.shareCreativeTabs`.
- `debug.openInventoryAfterReadySeconds` opens the inventory after JEI is ready and logs the frame times.

### Fixed
- Deferred search indexes no longer read tooltips while no world is loaded (mods threw "config not
  loaded" errors after leaving a world), and are dropped when JEI stops.

## [1.3.0] - 2026-12-10

### Added
- Background startup: JEI loads on a background thread, so joining a world or server is no longer held
  while JEI loads (2 ms instead of ~10 s in a ~300 mod pack). Config `startup.backgroundLoad`.
  - Mod plugin callbacks run on the client thread, one plugin per call, in ~4 ms slices per frame.
    Only recipe registration by JEI's own vanilla and internal plugins runs on the background thread.
  - Font glyphs the loader needs are baked on the client thread.
  - JEI's main-thread check allows the loader thread, which only touches the runtime it is building.
  - Stopping JEI while it loads (leaving the world, datapack reload) ends the load at its next step and
    discards it. A failed background load falls back to JEI's synchronous start.
- Deferred prefixed search indexes: `@` mod, `#` tag, `%` creative tab, `^` colour and other prefixed
  indexes are built over the frames after JEI starts. Config `search.deferPrefixIndexes`.
- `debug.restartDuringLoad` restarts JEI once during a background load, to test that path.

## [1.2.0] - 2026-12-10

### Added
- Slot display cache: while JEI registers recipes, each repeated vanilla tag or composite slot display is
  resolved once instead of once per recipe. Config `recipes.slotDisplayCache`.
- `debug.verifySlotDisplayCache` re-resolves every cache hit and logs any difference, for bug reports.

## [1.1.0] - 2026-12-10

### Added
- Deferred tooltip search index: JEI's `$` index is built a few milliseconds per frame after joining a world
  instead of while joining. Any search before it is done finishes it on the spot, so results are unchanged.
  Config `tooltips.deferIndex`.

## [1.0.0] - 2026-12-10

### Added
- n-gram ingredient search storage, registered through JEI's `IAdvancedSearchRegistration` API.
- Offscreen fake anvil: JEI's enchanting recipe builder no longer syncs slots nobody observes.
- Hash index for duplicate potion recipe lookup while JEI builds brewing recipes.
- Client config `jeituned-client.toml` to switch each optimization off.

[Unreleased]: https://github.com/brunoxkk0/jei-tuned/compare/v1.3.0...HEAD
[1.3.0]: https://github.com/brunoxkk0/jei-tuned/compare/v1.2.0...v1.3.0
[1.2.0]: https://github.com/brunoxkk0/jei-tuned/compare/v1.1.0...v1.2.0
[1.1.0]: https://github.com/brunoxkk0/jei-tuned/compare/v1.0.0...v1.1.0
[1.0.0]: https://github.com/brunoxkk0/jei-tuned/releases/tag/v1.0.0
