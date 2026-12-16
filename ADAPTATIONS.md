# Wurst Adaptations

Personalised adaptations of the [Wurst](https://www.wurstclient.net/) hack client
for **Minecraft 1.21.11** (Fabric).

## License & attribution

This repository is a derivative work of
[Wurst Client v7](https://github.com/Wurst-Imperium/Wurst7) by Alexander01998
(Wurst-Imperium) and contributors, licensed under the **GNU General Public
License v3 or later** (see `LICENSE.txt`). Per GPL §5, all modifications are
documented in the changelog below, and every GitHub Release ships the built
client jar as an asset.

- Base: Wurst **7.58** for MC 1.21.11, upstream commit
  `6d534ec36c8db2dab2036b8d90cc939c8f58ee93` (branch `1.21.11`)
- The upstream repository is kept as the git remote `upstream` so future Wurst
  bugfixes can be merged in.

## Changelog

### v0.1.0 — 2026-12-14

**AttributeSwap: Density swapping** (`hacks/AttributeSwapHack.java`)

- New **"Density swapping"** option (default on, Smart mode): while falling at
  least *Minimum fall* blocks, attacking swaps to a mace with **Density**
  (+0.5 smash damage per block fallen per level).
- New **"Minimum fall"** slider (default 3 m, range 1.5–20 m) controlling how
  far you must be falling before the swap happens. Elytra flight doesn't count.
- **Breach keeps priority**: vs armored targets a Breach mace is always
  preferred; Density is used when no Breach mace is in the hotbar (the exact
  fallback case) or when the target isn't armored but you're falling far
  enough for a smash attack.
- Updated the hack description and search tags ("density swap", …).
- New gametest `AttributeSwapDensityTest` verifying: density fallback vs an
  armored target without a Breach mace, Breach-over-Density priority while
  falling, and the minimum-fall threshold.

## Building

Requires **JDK 25** (the game itself targets Java 21 bytecode):

```bash
./gradlew build -x test        # produces build/libs/Wurst-Client-v*.jar
./gradlew runClient            # launch a dev client with the mod loaded
./gradlew runClientGameTest    # run the automated gametest suite
./gradlew spotlessApply        # enforce Wurst code style (tabs, CRLF, headers)
```

The gametest screenshot templates are bundled in
`src/gametest/resources/gametest-templates/` because imgur geo-blocks some
regions and serves a placeholder image there. If upstream ever replaces the
template images, run the "Fetch screenshot templates" workflow (or refresh
them manually) to update the local copies.

To publish a new release (build + commit + push + GitHub Release with jar):

```bash
./scripts/publish.sh 0.2.0 "optional release title"   # add --test to run the gametests first
```
