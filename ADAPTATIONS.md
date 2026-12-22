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

### v0.6.1 — 2026-12-22

**StunSlam: the delayed mace finisher now actually lands**

- The mace stage used to only *hold* the damage-optimal mace after the
  delay — no swing ever happened, so the slam dealt nothing beyond the axe
  hit. Stage 2 now triggers a real attack on the slam target
  (`MC.gameMode.attack`), guarded by an `attackingWithMace` flag so the
  re-fired attack event doesn't re-run the stage-1 axe swap.
- Root-caused the zero-damage mace hit to vanilla invulnerability frames:
  `LivingEntity` keeps a target invulnerable to new hits for 10 ticks after
  it was hurt (`invulnerableTime`), and a hit dealing no more damage than
  the previous one inside that window lands with zero damage. The mace stage
  now never fires sooner than 12 ticks after the axe hit
  (`MIN_SLAM_DELAY`), so the finisher always lands with full damage. The
  "Slam delay" slider still adds wait time on top; delays below 12 ticks are
  raised to the floor.
- Verified the held-item swap reaches the server: `MultiPlayerGameMode.attack`
  sends `ServerboundSetCarriedItemPacket` before the attack packet, so the
  server computes the finisher with the selected mace.

**Tests**

- `StunSlamTest` Phase B now proves the mace lands: the zombie gets a 200 HP
  pool and is made vulnerable, Phase A records the damage of a single axe hit
  as a baseline, and Phase B asserts the whole slam dealt more than that
  baseline. Measured in the gametest run: slam 19.79 vs 7.87 for the axe
  alone — the mace finisher added ~11.9 damage on top of the shield breaker.

### v0.6.0 — 2026-12-21

**StunSlam: configurable axe→mace delay**

- New **"Slam delay"** slider (default 2 ticks, range 0–20, `instant` at 0):
  the shield-breaker swap to the axe now happens immediately on the attack,
  and the mace swap to the damage-optimal mace follows only after the delay
  has elapsed — an `UpdateListener` countdown mirroring AttributeSwap's
  swap-back pattern. The mace stage re-checks the target is still alive when
  the delay expires.

**Tests**

- `StunSlamTest` updated for the two-stage flow: Phase B waits past the
  default delay before asserting the mace selection; new Phase B2 sets a
  custom 8-tick delay via `.setslider`, asserts the intermediate axe state
  right after the attack and the mace only once the delay has passed.

### v0.5.0 — 2026-12-20

**New hack: StunSlam**

- Falling shield-slammer in the Combat category. While falling at least the
  configurable **"Minimum fall"** distance (default 3m, elytra flight
  excluded) and attacking a **blocking** target with an **axe** and a **mace**
  in the hotbar, StunSlam performs a shield-breaker swap to the axe, then
  immediately a mace swap to whichever mace deals the most estimated damage
  (shared damage model with AttributeSwap via the new `MaceDamage` utility:
  Breach −15% armour effectiveness per level, Density +0.5/block/level).

**Refactor**

- Extracted the mace damage estimation (smash bonus, Breach delta, enchant
  lookup) from `AttributeSwapHack` into `net.wurstclient.util.MaceDamage` so
  StunSlam and AttributeSwap share one model.

**Tests**

- New `StunSlamTest`: Phase A (no swap without both axe and mace), Phase B
  (shield-breaker + mace slam vs a blocking target while falling), Phase C
  (minimum fall respected), Phase D (no slam when the target isn't blocking).

### v0.4.0 — 2026-12-19

**AttributeSwap: simplified triggers**

- Removed the **"Minimum fall"** slider: the Breach/Density mace swap no
  longer depends on fall distance. It now triggers whenever the player
  targets an entity (the legacy path also dropped its armour-only condition).
- **Lunge swapping** now triggers only when NO entity is targeted: attacking
  with a non-weapon in the main hand while looking at a block (or nothing)
  swaps to the first spear with Lunge in the hotbar. Attacking an entity
  leaves the lunge swap alone.

**Tests**

- `AttributeSwapDensityTest` rewritten accordingly: Phase C now asserts the
  swap happens at any fall distance, Phase D tests the lunge swap with no
  entity targeted, Phase D2 tests the toggle with no entity targeted.

### v0.3.0 — 2026-12-19

**AttributeSwap: lunge swapping**

- New **"Lunge swapping"** option (default on, Smart mode): when attacking with
  a non-weapon item in the main hand, swaps to the first spear with Lunge in
  the hotbar. A "weapon" is anything carrying vanilla's `WEAPON` data
  component (swords, tools, maces, tridents, spears); a spear is identified by
  vanilla's `KINETIC_WEAPON` component, matching how vanilla detects spears.
- The Lunge enchantment (max level 3, vanilla) adds a forward impulse per
  attack level via its `POST_PIERCING_ATTACK` effect.

**Tests**

- `AttributeSwapDensityTest` extended: Phase D verifies the swap to a Lunge
  spear when attacking with a non-weapon, Phase D2 verifies no swap happens
  when the option is off.

### v0.2.0 — 2026-12-18

**Branding**

- Mod name "Wurst Adaptations" with a personalised description; in-game chat
  prefix changed from `[Wurst]` to `[Adaptations]`.

**AttributeSwap: damage-optimal mace swapping**

- New **"Damage-optimal mace"** option (default on, Smart mode): compares the
  estimated damage of the Breach and Density maces against the target and
  swaps to the one that deals more. Breach's contribution mirrors vanilla
  `CombatRules#getDamageAfterAbsorb` (armour effectiveness −15% per level);
  Density's is the exact smash bonus (0.5 damage per block fallen per level).
- With the option off, the legacy fixed priority applies: Breach over Density.

**Tests**

- `AttributeSwapDensityTest` extended: Phase B now verifies the damage-optimal
  choice, new Phase B2 verifies the legacy Breach priority when the option is
  off.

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
