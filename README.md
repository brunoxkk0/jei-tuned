# JEI Tuned

Open source (MIT) speedups for [Just Enough Items](https://github.com/mezz/JustEnoughItems) on NeoForge.
Pure Java: no GPU, no native code, no networking, no telemetry.

Every optimization returns the same results as JEI's own code, is covered by an equivalence test,
and can be switched off in the config.

## What it does

| Area | JEI behaviour | JEI Tuned |
|---|---|---|
| Startup | JEI loads on the client thread while you join, holding the join for ~10 s | JEI loads on a background thread. Mod plugin callbacks still run on the client thread, one at a time in short per-frame slices; only JEI's own recipe registration runs off it. The join is held ~2 ms; JEI appears a few seconds after you are in the world |
| Prefixed search indexes (`@`, `#`, `%`, `^`) | Built while JEI starts | Built over the frames after it starts, like the tooltip index |
| Ingredient search | Lucene wildcard query (`*token*`), which scans every indexed term | n-gram index registered through JEI's own `IAdvancedSearchRegistration` API; only keys sharing the token's rarest trigram are checked |
| Enchanting (anvil) recipes | Each slot change on JEI's fake anvil copies every slot for a client sync that never happens | The fake anvil skips that sync while it has no listener and no synchronizer |
| Potion recipes | Each candidate recipe is compared against all known ones (quadratic) | Hash lookup |
| Recipe slot displays | Every recipe resolves its tags (`#planks`…) from scratch, for every ingredient type | Repeated vanilla tag and composite displays are resolved once while recipes register |
| Tooltip search index (`$`) | Every ingredient's tooltip is generated while joining the world | Built a few milliseconds per frame after joining; a search before it is done finishes it on the spot |

Measured in a ~300 mod pack (NeoForge 26.1.2, JEI 29.54.0.123), joining a world:

| | JEI alone | With JEI Tuned |
|---|---|---|
| `Registering recipes: jei:minecraft` | 9.7–10.5 s | 4.5–4.6 s |
| `Building ingredient filter` | 7.4–8.4 s | 0.5 s |
| `Starting JEI` total | 22.8–24.7 s | 9.7–10.1 s |
| Search benchmark (60k keys, 471 queries × 5) | 12.5 s | 34 ms |

With `startup.backgroundLoad` (default) none of that `Starting JEI` time holds the join any more. In the
pack above, the client thread is held 2 ms when JEI is asked to start; afterwards it spends ~3.4 s on
mod plugin callbacks spread over frames (the longest single call, JEI's creative-tab item list, ~1–1.3 s)
and ~1.5 s building the runtime and GUI. JEI is ready 11–18 s after joining, depending on how busy the
client is loading the world.

How it stays safe:
- Mod plugins are written for the client thread, so every plugin callback is handed back to it, one plugin
  per call. Only JEI's own recipe registration, JEI's item list and the plugins listed in
  `startup.loaderThreadPlugins` run off it. Each creative tab JEI's item list needs is still built on the
  client thread, one per call.
- JEI's ingredient list and name search index are built on the loader thread, and the runtime is registered
  and sent to plugins from there, so publishing JEI no longer holds one long frame.
- Baking a font glyph, which uploads to a texture, is done on the client thread when the loader needs one.
- Leaving the world or reloading datapacks while JEI loads stops the load at its next step and discards it.
- If the background load fails, JEI Tuned logs it and falls back to JEI's normal start.

The tooltip index then finishes in the background (about 15 s in the pack above). Slices pause while Shift,
Ctrl or Alt is held, because many mods add extra tooltip lines then.

## Compatibility

| Minecraft | Loader | JEI |
|---|---|---|
| 26.1.2 | NeoForge 26.1.2.130+ | 29.54.x |

Client-side only. Safe to leave out of a dedicated server.

## Configuration

`config/jeituned-client.toml` (restart the game after changing it):

| Key | Default | Effect |
|---|---|---|
| `startup.backgroundLoad` | `true` | Load JEI's ingredients and recipes on a background thread instead of holding the join |
| `startup.loadingBanner` | `true` | Show "Loading JEI..." and the current step on inventory screens while JEI loads |
| `startup.shareCreativeTabs` | `true` | Build the creative tabs once for JEI and the creative inventory, so its first opening does not freeze |
| `startup.loaderThreadPlugins` | Create, Iron's Spellbooks… | JEI plugins (by id) whose recipe, catalyst and advanced registration runs off the client thread; remove one if its recipes go missing |
| `search.deferPrefixIndexes` | `true` | Build the `@`, `#`, `%`, `^`… search indexes after JEI starts, a slice per frame |
| `search.gramIndex` | `true` | Use the n-gram search index instead of JEI's Lucene storage |
| `brewing.index` | `true` | Hash lookup for duplicate potion recipes |
| `anvil.skipFakeMenuSync` | `true` | Skip slot syncing on JEI's fake anvil |
| `tooltips.deferIndex` | `true` | Build the `$` tooltip search index after joining, a slice per frame |
| `recipes.slotDisplayCache` | `true` | Resolve each repeated vanilla tag/composite slot display once while recipes register |
| `debug.verifySlotDisplayCache` | `false` | Re-resolve every cache hit and log differences (slow; for bug reports) |
| `debug.openInventoryAfterReadySeconds` | `0` | Open the inventory this many seconds after JEI is ready and log the frame times (testing) |
| `debug.restartDuringLoad` | `false` | Restart JEI once while it loads in the background, as a datapack reload would (testing) |

## Building

Requires JDK 25.

```
./gradlew build
```

The jar is written to `build/libs/`. The test suite compares the search index against JEI's real
`LuceneSearchStorage`, runs every enchantable item × enchantment × level through a real anvil with and
without the sync, and checks under FML that every mixin is applied.

Design notes and guarantees: [docs/SPEC.md](docs/SPEC.md) (Portuguese).

## License

MIT. Not affiliated with or endorsed by the Just Enough Items authors.
