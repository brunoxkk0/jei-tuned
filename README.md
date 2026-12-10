# JEI Tuned

Open source (MIT) speedups for [Just Enough Items](https://github.com/mezz/JustEnoughItems) on NeoForge.
Pure Java: no GPU, no native code, no networking, no telemetry.

Every optimization returns the same results as JEI's own code, is covered by an equivalence test,
and can be switched off in the config.

## What it does

| Area | JEI behaviour | JEI Tuned |
|---|---|---|
| Ingredient search | Lucene wildcard query (`*token*`), which scans every indexed term | n-gram index registered through JEI's own `IAdvancedSearchRegistration` API; only keys sharing the token's rarest trigram are checked |
| Enchanting (anvil) recipes | Each slot change on JEI's fake anvil copies every slot for a client sync that never happens | The fake anvil skips that sync while it has no listener and no synchronizer |
| Potion recipes | Each candidate recipe is compared against all known ones (quadratic) | Hash lookup |

Measured in a ~300 mod pack (NeoForge 26.1.2, JEI 29.54.0.123), joining a world:

| | JEI alone | With JEI Tuned |
|---|---|---|
| `Registering recipes: jei:minecraft` | 9.7–10.5 s | 5.9 s |
| `Starting JEI` total | 22.8–24.7 s | 17.1 s |
| Search benchmark (60k keys, 471 queries × 5) | 12.5 s | 34 ms |

Most of what remains is JEI building tooltips for `$` tooltip search. If you do not use it, setting
`tooltipSearchMode = DISABLED` in JEI's own config saves several more seconds.

## Compatibility

| Minecraft | Loader | JEI |
|---|---|---|
| 26.1.2 | NeoForge 26.1.2.130+ | 29.54.x |

Client-side only. Safe to leave out of a dedicated server.

## Configuration

`config/jeituned-client.toml` (restart the game after changing it):

| Key | Default | Effect |
|---|---|---|
| `search.gramIndex` | `true` | Use the n-gram search index instead of JEI's Lucene storage |
| `brewing.index` | `true` | Hash lookup for duplicate potion recipes |
| `anvil.skipFakeMenuSync` | `true` | Skip slot syncing on JEI's fake anvil |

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
