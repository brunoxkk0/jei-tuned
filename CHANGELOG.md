# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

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
