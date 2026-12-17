# ESCHATON developer guide

Onboarding snapshot of `main` at `f1a418a3379fa4ca8d2eb881b2634108f02f4d41` (merge of PR #20, `feature/phase6-completion`). The public mod name is ESCHATON. The Gradle root, mod id, package, and entry class stay `yugen`. Engine background is `docs/mindustry-engine-guide.md`. Comment and package rules are `AGENTS.md`.

## Repository map

```text
mod.hjson                 id yugen, display name ESCHATON, main yugen.Yugen
build.gradle.kts          Java 17, Mindustry v160, desktop jar and Android dex
src/yugen/Yugen.java      loadContent and init
src/yugen/content         registries only
src/yugen/systems         mechanical, pressure, industrial coordinator
src/yugen/world/blocks    mechanical, fluid, industrial buildings
src/yugen/graphics        IndustrialVisuals and graphics/animation
assets                    bundles, placeholder sprites, empty animation/sound/shader dirs
tests                     JUnit plus animation fixtures
scripts                   phase 0 numerics, jar verify, v160.8 startup smoke
docs                      phase notes; this guide and the engine guide
.github/workflows         desktop CI, GitHub release, historical industrial publisher
```

`src/yugen/entities`, `ui`, and `util` are empty placeholders. `assets/animations` is empty except `.gitkeep`. Historical hatch and turret JSON is under `tests/fixtures/animations` and is excluded from the jar.

`Yugen.loadContent` calls `YugenContent.load`, which loads items, liquids, status effects, unit types, blocks, then the tech tree. Items, status effects, unit types, and the tech tree are empty methods. Liquids register `steam` (`gas = true`, color `d5dde5`). Blocks are created in `YugenBlocks`.

`Yugen.init` installs `IndustrialSimulation` and, on a client, checks industrial atlas regions after `ClientLoadEvent`.

## What is implemented

These behaviors are in the Java on this commit, with regression coverage listed under tests.

**Animation runtime.** `src/yugen/graphics/animation/` loads schema 1 and 2, evaluates hierarchical poses, easing, reversible playback, layers, transitions, events, procedural sources, parameter bindings, and controller persistence. `SpriteAnimationRenderer` draws client quads and restores Arc color, mix color, and z. No production block constructs a controller. Demonstration blocks are gone.

**Mechanical networks.** `MechanicalTopology` builds directed trees from exact ports. Cycles, a second source, and illegal direction invalidate that component. Junction axes are two channels. `MechanicalSolver` aggregates `A + B*n`, bisects at most 56 times, and propagates torque, work, and spatial stress. `MechanicalManager` tracks owners across sleep and world load, rebuilds when dirty, and commits plans or cancels them if a callback races the step. `MechanicalBlock` registers the 1x1 driveshaft, splitter, and junction, plus sandbox-only test source and consumer.

**Pressure.** `PressureLaw` is linear for gas and piecewise linear for liquid. `PressureChamber` stores one identity and a double quantity. `PressureNetwork` allows branches, merges, and cycles, deduplicates parallel contacts, and scales transfers so a chamber cannot overspend quantity or free space it does not have yet. `PressureManager` owns the ledger (inject, drain, discard, roundoff) and ruptures by `Building.kill` after recording the loss. Crude pipe is 1x1 with four bidirectional ports. Sandbox pressure source and sink remain registered with `BuildVisibility.sandboxOnly`.

**Industrial chain.** `IndustrialSimulation.step` advances pump leases, prepares pressure, runs the mechanical transaction, then runs pressure production and passive flow.

| Block | Class | Role on this commit |
|---|---|---|
| Crude Manual Pump | `CrudeManualPump` | 3x3, `floating` and `placeableLiquid`, water floors only, output port, rate times the sum of vanilla water `liquidMultiplier`, regulated to safe pressure. World pointer hold, not the config pane. |
| Crude Pipe | `PressureBlock` | Bidirectional pressure link. Open front tile can leak. |
| Crude Steam Generator | `CrudeSteamGenerator` | 2x2, native coal `ItemModule`, separate water and steam chambers, `SteamRecipe` fuel credit. |
| Crude Gearbox | `CrudeGearbox` | 2x2 steam chamber and one mechanical source. `SteamEnergyModel` spends steam for committed work. Integer gear config. |
| Driveshaft, splitter, junction | `MechanicalBlock` | Transmission only. |
| Crude Crank Drill | `CrudeCrankDrill` | 3x3 `Drill` subclass. Progress is committed from mechanical results. `updateTile` dumps items and does not mine. |
| Crude Conveyor | `CrudeConveyor` | `Conveyor` subclass, placeholder region painted over the native frames. |

Pump packets (`eschaton-pump-hold`, `eschaton-pump-challenge`) are handled in `PumpInteraction`. The host binds the lease to the connection's `Player` and the live building. `PumpLeases` expires holds. Offline play uses the same checks. Telemetry (`eschaton-industrial-read`, `eschaton-industrial-sample`) serves one visible own-team building under the config selection or the mouse, at a bounded rate. Clients that are waiting display a non-finite sample as missing. The client does not solve.

`IndustrialVisuals` draws the shared `yugen-placeholder-*` regions and port marks, and restores line stroke and color. `assets/bundles/bundle.properties` has short names and descriptions. `assets/sprites/blocks/` contains `placeholder-1x1.png`, `placeholder-2x2.png`, `placeholder-3x3.png`, and `placeholder-directional.png`.

## What is planned and not in this tree

`AGENTS.md` describes the direction. Absence here means there is no runtime for it on this commit.

- Custom electricity, torque-from-power, or a second power graph.
- Chemistry beyond the single coal, water, and steam recipe. No heat, condensation, or exhaust recovery.
- Custom items, units, status effects, tech tree, planets, or factions. The registry methods are empty.
- Hybrid 3D parts, shaders, mesh import, and a timeline editor. `assets/shaders` is empty.
- Map or mask effects as a framework.
- Production use of the animation runtime. Parameters are not driven by RPM.
- The Phase 0 telemetry design of a general 5 Hz subscription, fog-filtered deltas, and a late-join baseline. The current packet is one building sample for UI.
- Removal of sandbox test blocks. They are still registered.
- Final balance. Rates on the blocks are provisional fields (`CrudeManualPump.rate`, gearbox coefficients, drill ratings, pipe resistance).

## Architectural contracts that the code enforces

Mechanical and pressure details that future edits have to preserve are in `docs/mechanical-fluid-architecture.md`. The implementations that currently enforce them:

- One coordinator, `IndustrialSimulation`, on `Trigger.afterGameUpdate`, host only, skipped when paused, in the editor, generating, or a client. Outer steps use `Time.delta / 60`, split into at most 16 pieces of at most one tick.
- Mechanical failure cancels every channel on the destroyed building, including the other junction axis, and does not cancel a network that does not share that building. `MechanicalSolverTest.failureCancelsBothAxesButNotIndependentNetwork` covers the pure case. `NativeIndustrialTest` places real tiles and checks an independent drill.
- Steam work uses `SteamEnergyModel.expenditure`. Zero work debits zero steam. The gearbox commits that debit inside the mechanical plan, before this substep's pressure production. New steam can flow afterward and can be extracted on a later substep.
- Drill progress uses `DrillProgress` once per commit. Native `edelta` is not the mining clock.
- Pressure blocks do not accept native liquid. Leak quantity is removed from the chamber and recorded as `liquidLeak` or `gasVent`. Liquids that match a loaded `Liquid` can call `Puddles.deposit` on the outlet tile. Gas plays `vaporEffect` on clients. The puddle is a visual discharge of an already counted loss, not a second tank the solver reads back.
- `MechanicalManager.result` returns `pending` on clients. UI reads `IndustrialTelemetry` for remote numbers.

`MechanicalManager.update` repeats the substep loop and is not registered. Productive code calls `MechanicalManager.step` from `IndustrialSimulation` only. Wiring `update` as well would step twice.

## Important types

| Type | Responsibility |
|---|---|
| `Yugen` / `YugenContent` / `YugenBlocks` | Entry and registration |
| `IndustrialSimulation` | Host substeps |
| `MechanicalProvider` | Channel definitions, capability, demand, plans |
| `MechanicalTopology` | Ports, contact, cached components |
| `MechanicalSolver` | Operating point and failure set |
| `MechanicalManager` | World owners, rebuild, commit, kill |
| `PressureProvider` / `PressureChamber` / `PressureLaw` | Definitions and stored fluid |
| `PressureNetwork` / `PressureManager` | Flow, leak, rupture, ledger |
| `ChamberBlock` | Shared isolation, save by liquid name, bars |
| `SteamRecipe` / `SteamEnergyModel` | Coal credit and steam integral |
| `PumpInteraction` / `PumpLeases` | Hold validation |
| `IndustrialTelemetry` / `TelemetryFrame` | Read-only sample |
| `DrillProgress` | Bounded ore progress |
| `IndustrialVisuals` | Placeholder draw and atlas check |
| Animation types | See `docs/animation-phase2.md` |

## Build, test, package

Requirements: JDK 17, the Gradle wrapper, and network access to GitHub releases the first time the Mindustry jars download. Android `deploy` also needs `ANDROID_HOME` and `d8` on `PATH`. CI uses build-tools `34.0.0`.

```text
./gradlew test jar
python3 scripts/verify-production-jar.py build/libs/yugenDesktop.jar
node scripts/phase0-numerical-checks.js
./gradlew deploy
```

`jar` writes `build/libs/yugenDesktop.jar` (mod id plus `Desktop.jar`). `deploy` writes `build/libs/yugen.jar` and deletes the intermediate Android jar. The desktop jar is a fat jar of runtime classpath plus `mod.hjson`, `icon.png`, and `assets/`. Mindustry is `compileOnly`, so the game is not inside the mod jar.

Native tests construct a headless Mindustry application. They need the v160 `server-release` classifier. Packaging verification rejects JUnit, animation fixtures, and the removed test-hatch classes, and requires the animation runtime, industrial systems, and the four placeholder sprites.

CI (`.github/workflows/build.yml`) on push and pull request: phase 0 script, `test jar`, packaging verify, v160.8 dedicated-server startup, then a temporary animation file packed and removed. `.github/workflows/release.yml` runs on a published GitHub release, executes `test deploy`, and uploads `yugen.jar`. `.github/workflows/publish-industrial.yml` is bound to the historical branch `release/industrial-production-phase4-5` and the prerelease `v0.4.0-alpha.1-industrial`. It is not the current `main` publisher.

Desktop smoke command used by CI:

```text
python3 scripts/animation-startup-smoke.py server <v160.8 server-release.jar> build/libs/yugenDesktop.jar
python3 scripts/animation-startup-smoke.py client <v160.8 Mindustry.jar> build/libs/yugenDesktop.jar
```

The client path expects `xvfb-run` and the log line `ESCHATON INDUSTRIAL ATLAS PASSED`. The server path expects `Server loaded.` and `[Yugen] Registering mod content.`

### Baseline recorded with this guide

Host JDK `17.0.21.1`. Gradle `9.8.0`.

| Command | Result |
|---|---|
| `node scripts/phase0-numerical-checks.js` | Completed. JSON reports `checks: 727840`. The script also prints host benchmark milliseconds; those times are not a pass/fail contract. |
| `./gradlew --no-daemon test jar` | `BUILD SUCCESSFUL`. 64 tests, 0 failures. |
| `python3 scripts/verify-production-jar.py build/libs/yugenDesktop.jar` | `PRODUCTION PACKAGING PASSED` (47 required entries). |
| v160.8 server startup | Passed. Official `v160.8/server-release.jar` logged `[Yugen] Registering mod content.` and `Server loaded.` |
| `./gradlew deploy` | Not run. No Android SDK in the onboarding environment. |
| v160.8 desktop client smoke | Not run. |

`NativeIndustrialTest.nativeWorld` on this host logged `native industrial loop 3600 steps ms=162.534089 work=14771.21960843611 ore=90`. The ore count matches the historical note of 90 copper. The millisecond figure is this machine only.

## Release

Current `mod.hjson` version is `0.4.0-alpha.2`. Shipping a release is a GitHub release publish, which triggers `release.yml`. Do not start that from a documentation change. The old industrial workflow hard-codes a commit and the `0.4.0-alpha.1` prerelease; leave it unless the developer asks to retire it.

## Known limitations

- Sandbox test source, consumer, pressure source, and pressure sink still ship. Phase 0 said to remove them from production after Phase 6.
- Clients have no solver. Bars stay empty until a telemetry sample arrives. There is no automated socket test between two processes.
- Save coverage in `NativeIndustrialTest` is a building `write`/`read` round trip, not a full `.msav` reload through `SaveIO`.
- The native loop calls the coordinator directly for 3600 substeps. It does not boot `Logic.update` for those steps.
- Pump, gearbox, and generator balance numbers are placeholders.
- Placeholder art is shared. Missing-texture fallbacks are no longer what the client shows for these blocks, because `IndustrialVisuals` assigns the placeholder regions and the client verifier throws if they are absent.
- Animation fixtures and the phase 0 script are not gameplay tests.
- v160.8 versus v160 was checked for the update order, delta clamps, and Arc `Time` source, not for every method.

## Documentation index

| Document | Use it for | Freshness on this commit |
|---|---|---|
| `AGENTS.md` | Comments, packages, 3D goals, animation policy | Current policy. Its "no placeholder sprites or descriptions" line is the rule for new crude content unless a task asks for them. This commit already contains placeholders and short bundle descriptions. |
| `README.md` | Quick build commands | Describes the animation runtime and omits the industrial chain. |
| `docs/mindustry-engine-guide.md` | Engine versions, order, coordinates, saves | Written with this onboarding. |
| `docs/eschaton-developer-guide.md` | This map | Written with this onboarding. |
| `docs/mechanical-fluid-architecture.md` | Phase 0 contracts and numerics | Decisions still bind. The header says main was pre-simulation and pre-animation-cleanup. That is historical. |
| `docs/mechanical-fluid-engine-research.md` | v160 source links | Useful links. Baseline text says mod `0.3.0-alpha.2`, no mechanical runtime, and an open cleanup PR. Superseded by this commit (`0.4.0-alpha.2`). |
| `docs/mechanical-phase1.md` | Topology preview | Says `MechanicalManager` owns `afterGameUpdate`. `IndustrialSimulation` owns that hook now. |
| `docs/mechanical-phase2.md` | Solver and drill | Still describes the solver. "No custom diagnostic packets" is outdated; telemetry exists. |
| `docs/fluid-pressure-phase3.md` | Pressure foundation | Says there is no steam, pump, or gearbox. Those blocks exist now. |
| `docs/industrial-production-phase4-5.md` | Coupled chain and native fixture | Accurate about the chain and the server-release test jar. Says "No Phase 6 work" and describes a config-panel hold. Phase 6 is merged. The pump hold is a world `InputProcessor`, and `configurable` is false. |
| `docs/animation-phase1.md`, `docs/animation-phase2.md` | Animation schemas | Current for the runtime. They still say "Yugen" in the title. |
| `docs/phase0-numerical-results.json`, `scripts/phase0-numerical-checks.js` | Reference numbers | The script still runs. |

There is no `docs` file that records Phase 6 by itself. Phase 6 on this tree is the placeholder atlas, bundle descriptions, crude conveyor, pipe leakage with puddles or vapor, read-only telemetry, direct pump input, and the presentation and leak tests (`35b5e5d`, `74203c0`, `753c9ff`, merge `f1a418a`).

## Reference mods

Checked as public GitHub repositories on 2026-12-17. Study patterns only. Do not copy assets or substantial source. Their APIs are older than v160 unless noted.

| Repository | Language | License field | Engine note |
|---|---|---|---|
| https://github.com/sk7725/BetaMindy | Java | GPL-3.0 | Default branch `v8-beta`. README targets Mindustry v148 and JDK 8. |
| https://github.com/Yuria-Shikibe/NewHorizonMod | Java | GPL-3.0 | Described as a Mindustry v7 mod. |
| https://github.com/AureusStratus/ExoGenesis | Not primarily Java on `main` | SPDX `NOASSERTION`. `LICENSE` text is "Dont us my sprites without permission". README says a Java port is in progress. | Topic `mindustry-mod-v7`. |
| https://github.com/AvantTeam/ProjectUnity | Java | GPL-3.0 | Described as a Mindustry 7.0 mod. |
| https://github.com/Catana791/Fading-Revelations | JavaScript | SPDX `NOASSERTION`. README badge text says GPL-3. | Topic `mindustry-mod-v7`. README says development stopped. |
| https://github.com/Catana791/Asthosus | Content mod (JSON and assets; GitHub language unset) | `license` is null. No `LICENSE` file on `main` at the time of this check. | Release `v1.7.5` is labeled Mindustry v160+. Older `1.7.2` is v7 (`minGameVersion` 146). Its pressure is a different design from ESCHATON's solver. |

## Unresolved questions

- Whether sandbox test blocks should remain for developers or be removed as Phase 0 required.
- Whether v160.8 changed any generated method ESCHATON calls. Compile uses v160. Smoke uses v160.8. A full diff is still open.
- Full-map save and reload, two-process multiplayer, Android `d8`, and a played desktop or mobile session were not part of the JUnit run.
- Asthosus has no repository license file. Do not copy it until the developer identifies terms.
- Exogenesis assets are explicitly closed by that repository's `LICENSE` text.
- `publish-industrial.yml` still points at an old commit and prerelease. Whether to delete the workflow is a developer decision.
