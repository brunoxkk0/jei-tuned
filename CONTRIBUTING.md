# Contributing

Thanks for helping. A few rules keep JEI Tuned trustworthy:

1. **Same results as JEI.** An optimization must not change what JEI shows. Every change needs a test
   that compares the new path with JEI's original behaviour.
2. **Measure first.** Open an issue with a profile (JFR or spark) showing the cost before optimizing.
3. **Fail safe.** Mixins use `require = 0`, and every optimization has a config switch.
4. **Clean room.** Only use JEI's own (MIT) source and the Minecraft/NeoForge sources as reference.
   Do not contribute code derived from closed-source mods.
5. **No native code, GPU, networking or telemetry.**

## Development

```
./gradlew build        # compile, test, jar
./gradlew runClient    # dev client with JEI
```

Requires JDK 25. Update `CHANGELOG.md` under `[Unreleased]` in your pull request.

## Releasing (maintainers)

1. Move the `[Unreleased]` entries to a new version section in `CHANGELOG.md`.
2. Set `mod_version` in `gradle.properties` to the same version.
3. Commit, then tag `vX.Y.Z` and push the tag. The release workflow builds, tests and publishes the jar.
