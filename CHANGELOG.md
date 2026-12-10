# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.3.0] - 2026-12-10

### Added
- Background startup: JEI's ingredient and recipe registration runs on a background thread, so joining a
  world or server is no longer held while JEI loads. Only the runtime and GUI are built on the client thread
  (~1.8 s in a ~300 mod pack, against ~10 s before). Config `startup.backgroundLoad`.
- Recipe category constructors and font glyph baking run on the client thread when called from the loader.
- JEI's main-thread check allows the loader thread, for plugins that call runtime methods such as
  `removeIngredientsAtRuntime` while registering recipes.
- A failed background load falls back to JEI's synchronous start.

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
