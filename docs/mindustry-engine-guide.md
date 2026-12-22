# Mindustry engine guide for ESCHATON

Verified 2026-12-17 against ESCHATON `main` `f1a418a3379fa4ca8d2eb881b2634108f02f4d41`, Mindustry tag `v160` (`0ac15152d881f77dd4566a13c8d5f1225aee1068`), Mindustry tag `v160.8` (`19a0f40d44514f4802a8b79770456e7e32e34da0`), and the v160 dependency jar downloaded by Gradle. Arc revisions come from each Mindustry tag's `gradle.properties`, and `arc.util.Time` was read at both revisions. This is an orientation map, not a copy of the engine.

## Versions

| Pin | Value | Where verified |
|---|---|---|
| Compile Mindustry | `v160` | `build.gradle.kts` `mindustryVersion`; Ivy artifact `Anuken:Mindustry:v160` |
| Dependency jar identity | official build 160, `modifier=release`, `type=official`, date `September 11, 2026 01:20 AM` UTC | `version.properties` inside the Gradle `Mindustry-v160.jar` |
| Runtime smoke Mindustry | `v160.8` | `.github/workflows/build.yml` downloads `server-release.jar` and `Mindustry.jar` from that tag |
| Mod minimum | `160.3` | `mod.hjson` `minGameVersion` |
| Java | 17 source and target | `build.gradle.kts`; CI `java-version: '17'` |
| Arc at v160 | `ae321d09e6` | `mindustry-v160/gradle.properties` `archash` |
| Arc at v160.8 | `7445105cd2` | `mindustry-v160.8/gradle.properties` `archash` |
| Gradle wrapper | 9.8.0 | `gradle/wrapper/gradle-wrapper.properties` |
| Tests | JUnit Jupiter 5.11.4 | `build.gradle.kts` |

The v160 dependency jar and the v160 `server-release` jar both report build 160. Only `server-release` contains `maps/default/*.msav`. ESCHATON tests put that jar on `testRuntimeOnly` so `Vars.init` can read `maps/default/maze.msav`. The mod jar does not embed Mindustry or Arc.

`Time.java` at both Arc revisions uses the same default delta provider: `min(frameSeconds * 60, 3)`. Mindustry replaces it. `Vars.maxDeltaClient` and `maxDeltaServer` are `4` in both tags. `ClientLauncher` clamps non-finite deltas to `1` and otherwise to `[0.0001, maxDeltaClient]`. The dedicated server clamps with `min(frameSeconds * 60, maxDeltaServer)`.

A line-by-line API diff of every v160.8 class against v160 was not done. `Logic.update` / `updateEntities` order matches. `Time` clamping matches. Signatures ESCHATON calls were checked on the v160 jar, which is what the compiler sees.

## Original sources

Keep these trees outside the ESCHATON checkout.

- Mindustry: https://github.com/Anuken/Mindustry tag `v160` for API behavior, tag `v160.8` for the runtime smoke target.
- Arc: https://github.com/Anuken/Arc at `ae321d09e6` (compile) and `7445105cd2` (v160.8).
- Java template: https://github.com/Anuken/MindustryJavaModTemplate
- Modding wiki: https://mindustrygame.github.io/wiki/modding/1-modding/

The earlier audit with permalinks is `docs/mechanical-fluid-engine-research.md`. Treat it as a v160 note from before the industrial systems existed. Re-read the cited file when a line number matters; v160.8 `Logic.java` is shifted by about one line relative to v160.

## Generated types

`mindustry.gen.Building` and `mindustry.gen.Call` are not checked-in source files. Confirmed: a full v160 checkout has no `Building.java`. `annotations/.../EntityProcess.java` reads `@EntityDef`, `@GroupDef`, `@EntityInterface`, and `@BaseComponent`, then emits Java. `GroupDefs` declares the `build` group as `Buildingc` with `update = true`, plus `powerGraph`, `unit`, `bullet`, and the others.

Component behavior for buildings lives in `core/src/mindustry/entities/comp/BuildingComp.java`. The generated class implements that component and the entity interfaces. `javap` on the v160 dependency jar shows the methods ESCHATON actually uses, including `delta()`, `edelta()`, `update()`, `updateTile()`, `acceptItem`, `acceptLiquid`, `handleLiquid`, `dumpLiquid`, `moveLiquid`, `moveLiquidForward`, `config()`, `configure(Object)`, `write`/`read`, `writeSync`/`readSync`, `kill()`, `isValid()`, and `produced(Item)` / `produced(Item, int)`.

`Call` on that jar includes `serverPacketReliable(String, String)`, `clientPacketReliable(NetConnection, String, String)`, `tileConfig(Player, Building, Object)`, and `buildDestroyed(Building)`. Custom industrial packets use `NetServer.addPacketHandler` plus those `Call` senders. They are not new `@Remote` methods inside the mod.

If a component method is ambiguous, `javap -public -classpath <Mindustry-v160.jar> mindustry.gen.Building` is the signature the compiler binds. Do not assume a method exists because a wiki page or another mod calls it.

## Content

`ContentLoader` (`core/src/mindustry/core/ContentLoader.java`) builds the runtime tables. Base `createBaseContent` loads items, status effects, liquids, bullets, units, blocks, planets, sector presets, and the vanilla tech trees, in that order. `Mods.loadContent` then calls each Java mod's `Mod.loadContent` while `content.currentMod` is set, which prefixes content names with the mod's internal name.

ESCHATON's internal name is `yugen` (`mod.hjson`). `new Liquid("steam")` becomes content name `yugen-steam`. Bundle keys follow `liquid.yugen-steam.name` and `block.yugen-crude-pipe.name`.

Hierarchy that matters:

- `Content` is the common content object. Numeric ids are assigned for the running session and are not stable across saves by themselves.
- `UnlockableContent` adds research, visibility, and icons. Blocks, items, liquids, status effects, and unit types extend it.
- `Block` is the type. `Building` is the placed entity.
- `Item`, `Liquid`, `UnitType`, `StatusEffect`, `Planet`, and `Sector` / `SectorPreset` are separate content kinds. ESCHATON currently registers one liquid, `steam`, and no custom items, units, status effects, planets, or sectors.

`Mod.loadContent` runs before `content.init()` / `content.load()`. Block `init()` is where size, consumers, and filters settle. `Block.load()` resolves atlas regions and must tolerate a headless atlas. `Mod.init()` runs later and is where ESCHATON installs simulation listeners.

## World and buildings

`World` owns the tile grid. `Tile` stores floor, overlay, block, and the `build` reference. Multiblock edge tiles point at the same `Building`. The anchor is `building.tile`.

Footprint, from `Block.init` (`sizeOffset = -((size - 1) / 2)`) and `Edges.getFacingEdge`:

| Size | Anchor-relative tile offsets | Draw offset |
|---|---|---|
| 1 | `0,0` | `0` |
| 2 | `0..1` on x and y | `tilesize / 2` (`4`) |
| 3 | `-1..1` | `0` |

`tilesize` is `8` (`Vars`). `Tile.worldx()` is `x * 8`. `Tile.drawx()` is `worldx + block.offset`. `Building.init` calls `set(tile.drawx(), tile.drawy())`, so `building.x/y` are the draw center in world units. Odd sizes are centered on the anchor. Even sizes are centered on the corner between the anchor and the `+1` tile.

`Edges.getEdges(size)` lists outside-neighbor offsets and deduplicates by building. It does not identify a port. ESCHATON port contact uses the local cell, rotates about the footprint center in doubled coordinates (`MechanicalTopology.contact`), and steps one tile along `Geometry.d4`.

Cardinal index, shared by Arc `Geometry.d4` and ESCHATON: `0` east `+X`, `1` north `+Y`, `2` west, `3` south. World face is `(localFace + rotation) % 4`.

Lifecycle that simulation must respect:

- `Tile.setBlock` removes the old building (`onRemoved`, proximity) before the replacement exists. A same-position replacement is a new entity.
- `Building.init` assigns tile, team, rotation, and position, optionally `add()`, then `created()`. Proximity is not reliable inside `created()`.
- `updateProximity` uses `Edges` and wakes neighbors. Team changes emit `BuildTeamChangeEvent`. `InputHandler.rotateBlock` rotates by one quadrant and emits `BuildRotateEvent`.
- `isValid()` is `tile.build == self && !dead()`.
- `kill()` goes through `Call.buildDestroyed` on the network path, then removal. Call it after iterating collections, not while walking them.
- `sleep()` drops the entity out of `Groups.build` and leaves the tile occupied. A registry that only scans `Groups.build` loses sleeping machines.

## Simulation order

v160 `Logic.update` (`core/src/mindustry/core/Logic.java`):

1. `Trigger.update` fires before the game/pause guard (line 508).
2. If `state.isGame()` and not paused (line 523): `Trigger.beforeGameUpdate` (524), then `state.tick` from raw frame time, team stats, fog, campaign, `Time.update()` (543), logic variables, server weather and AI, objectives, wave timer.
3. `updateEntities()` (607): pooling, bullet and unit physics, players, effects, `Groups.all`, units, then `Groups.powerGraph` (486), `Groups.build` (490), then bullets and collisions. The editor skips power, buildings, and most units.
4. `Trigger.afterGameUpdate` (609).

v160.8 uses the same sequence at lines 509, 525, 544, 464/608, and 610.

`ClientLauncher` registers listeners as `Logic`, `Control`, `Renderer`, `UI`, `NetServer`, `NetClient` (v160 lines 177–182). `ServerLauncher` registers `Logic` then `NetServer` (v160 and v160.8). Arc runs listeners in registration order, so a synchronous `afterGameUpdate` handler finishes before `NetServer.sync` in that frame.

`Building.update` is `@Final`. It decrements `timeScaleDuration` by `Time.delta`, resets `timeScale` to 1 when the duration expires, calls `updateConsumption()`, then `updateTile()` when `enabled` or `noUpdateDisabled` is false.

`updateConsumption` asks `shouldConsume()` and `productionValid()`, takes the minimum consumer efficiency, applies `efficiencyScale()`, then `Consume.update`. Those queries must not grant resources. `cheating()` forces efficiency to 1 when the block has no consumers.

`Time.delta` is ticks, not seconds. ESCHATON converts with `Time.delta / 60`. `Building.delta()` is `Time.delta * timeScale`. `Building.edelta()` is `efficiency * delta()`. Overdrive and status effects change `timeScale`. ESCHATON industrial blocks set `canOverdrive = false` and size their own substeps from `Time.delta`, so a native `edelta()` mining path would double-count efficiency. Do not mix them.

Paused games skip `beforeGameUpdate`, `Time.update`, entity updates, and `afterGameUpdate`. `Trigger.update` still runs. Headless servers use the same `Logic` class without a renderer. Editor mode skips building updates.

## Items, liquids, power, production

Items: `ItemModule` on buildings with `hasItems`. `acceptItem` / `handleItem` / `dump` / `offload` / `getTileTarget` move whole items. `Conveyor` is rotation-locked, caches neighbors, and sleeps. `Duct` is the Erekir counterpart with its own acceptance rules. `Router` round-robins items. `Junction` keeps per-direction buffers. None of that is a torque split. ESCHATON's crude conveyor subclasses `Conveyor` and leaves item motion native.

Liquids: `LiquidModule` stores amounts by content id plus a current liquid. `Block.liquidPressure` is a movement scalar, not stored pressure. `acceptLiquid` requires `hasLiquids` or a liquid consumer. `handleLiquid` adds directly. `dumpLiquid`, `moveLiquid`, and `moveLiquidForward` compare fill fractions and can spill `Puddles`. `Conduit` auto-moves. `LiquidRouter` and `LiquidJunction` recompute a destination. `LiquidSource`, `LiquidVoid`, pumps, and crafters write the module themselves. A second inventory that mirrors this module will desync. ESCHATON pressure blocks set `hasLiquids` and `outputsLiquid` false and override the accept/handle/move entry points so they do nothing.

Power: `PowerModule` points at a `PowerGraph`. The graph is undirected, supports multiple generators and batteries, and rebuilds on link edits. `Groups.powerGraph.update()` runs before buildings. That model merges networks. ESCHATON mechanical trees forbid merges. Do not store torque in `PowerGraph`.

Production: `GenericCrafter.updateTile` advances progress and emits outputs on its own. `Drill.updateTile` dumps, then adds `delta * dominantItems * speed * warmup`. `Pump.updateTile` extracts with `edelta` from `floor.liquidDrop`. `ConsumeGenerator` burns fuel into power. Subclassing any of them without replacing `updateTile` creates a second production path. The crank drill subclasses `Drill` for ore queries, item capacity, and dump, and does not call the native mining increment. The steam generator does not extend `GenericCrafter`.

## Rendering and atlas

`Draw` / `Drawf` are immediate Arc batch calls. `Layer` constants (`core/src/mindustry/graphics/Layer.java`) order the batch: floor `0`, block under `29.5`, block `30`, cracks just above, block over `35`, plans `85`, effects `110`, overlay UI `120`. Changing `Draw.z` without restoring it leaks into the next drawer.

Sprites are centered on the draw position. `Draw.rect(region, x, y, rotation * 90)` turns counterclockwise because Arc's Y axis points up. Rotation `0` leaves the region unrotated; block art faces east.

`Block.load` sets `region` from `Core.atlas.find(name)`, which is the prefixed content name (`yugen-crude-pipe`), not the Java constructor string. `icons()` supplies the UI and planner regions. `createIcons` runs in the atlas packer. `drawPlanRegion` draws the ghost. `Building.draw`, `drawSelect`, and `drawConfigure` are the placed-entity passes. Construction uses `Block.drawDefaultPlan` / `BuildPlan` and `blockBuilding` layer shaders. `DrawBlock`, `DrawMulti`, `DrawTurret`, `DrawPart`, and `RegionPart` are the vanilla part stack. ESCHATON animation does not subclass `DrawPart`; it evaluates a pose and draws quads.

Mod sprites: `Mods.packSprites` prefixes the file name with `yugen-` unless a hyphen in the file name is already followed by `yugen-`. Folders such as `sprites/blocks/` select the atlas page; the region name is the file name. `placeholder-1x1.png` becomes `yugen-placeholder-1x1`. `Core.atlas.find` on a missing name returns a region whose `found()` is false. Headless has no real atlas. Do not throw from `Block.load` because a region is missing, and do not draw from simulation code.

`Draw.color`, `Draw.mixcol`, stroke, and z are global. Restore them before returning. The game does not call `draw()` on a headless server; a listener that draws anyway can crash.

## UI and input

Scene2D `Table` is the configuration and dialog layout. `Bar` is the block bar. `Stats` / `Stat` / `StatUnit` fill the database. `ItemSelection` is the standard liquid or item picker. Prefer these over a custom widget set.

`Building.buildConfiguration(Table)` fills the config pane. `Block.config(Class, handler)` registers a typed handler. `Building.config()` is the value used for rebuilds and schematics when `saveConfig` is set. `Building.configure(value)` sends `Call.tileConfig`. The server handler receives the real `Player` from the connection. A payload that names some other player is not that player.

`InputHandler` is the shared placement and config path. `DesktopInput` and `MobileInput` differ for tap, drag, and pan. A hold that only listens for mouse-up will miss mobile cancellation. Placement validity is `Build.validPlace`, including floor and liquid-place flags. Schematic rebuild uses `config()` plus `saveConfig`. Door-style interaction in vanilla is a narrow special case; ESCHATON's pump uses a world pointer hold and a cursor change rather than the config pane (`configurable` is false on the pump).

## Multiplayer and saves

`NetServer` accepts connections and, inside `sync()`, writes entity snapshots on `snapshotInterval` (default 200 ms in `Administration.Config`) and block snapshots when the `blocksync` setting is true. `blockSyncTime` is a 6 second `Timekeeper` (`NetServer` constructor). `NetClient` applies snapshots with `readSync` after checking the block type.

Authority split used by ESCHATON:

| Kind | Examples | Who decides |
|---|---|---|
| Persistent host state | items, chamber quantity, fuel credit, gear index, drill progress | host `write`/`read`, clients receive snapshots |
| Derived simulation | topology, RPM, torque, stress, pressure | host recomputes; clients do not solve |
| Presentation | smoothed animation pose, vapor particles | local, discarded on reload |
| Requests | pump hold, telemetry read | client asks; host checks the real player, team, range, and building identity |
| Diagnostics | bars, telemetry samples | read-only; never applied as production |

`SaveVersion.writeMap` / `readMap` store each building's revision and `writeAll` / `readAll`. The default sync path uses the same building codec unless both sync methods are overridden together. Custom chunks are unnecessary for the current blocks. Content written as a raw runtime id breaks when mods load in a different order; ESCHATON chamber saves store the liquid's stable name. `WorldLoadBeginEvent` and `ResetEvent` clear managers. `WorldLoadEvent` runs after proximity and is the one-shot anchor scan. Tile events are suppressed while the world is generating.

Clients must not run the industrial solver. A client-supplied quantity, RPM, or building id is a request to check, not a result to apply.

## Common mistakes

- Calling `Groups.build` the registry. Sleep, payload, and mid-callback removal all break that.
- Solving inside `onProximityUpdate` or `created`. Queue a dirty flag.
- Using `edelta()` or `warmup` as the mechanical progress multiplier on top of a custom efficiency.
- Leaving `GenericCrafter` or `Drill.updateTile` live next to a custom commit.
- Setting `hasLiquids` so vanilla conduits can see a shadow tank.
- Treating `Block.liquidPressure` or `PowerGraph` as the pressure or torque model.
- Reading `Time.delta` from `Trigger.update` while paused and still producing.
- Persisting graph nodes, incarnations, or leases.
- Trusting a player id inside a custom packet body. Use the `Player` argument `NetServer` passes in.
- Drawing, or requiring `region.found()`, on the headless server.
- Forgetting to restore `Draw` color and z.
- Copying an API from a v7 mod. BetaMindy's active branch, New Horizons, Project Unity, Fading Revelations, and the older Exogenesis tree are not v160 sources. See the developer guide.

## Where to read next

| Question | First file |
|---|---|
| Frame order | `core/src/mindustry/core/Logic.java` in the tag you mean |
| Building update, liquids, sync | `core/src/mindustry/entities/comp/BuildingComp.java` |
| Entity generation | `annotations/src/main/java/mindustry/annotations/entity/EntityProcess.java`, `core/src/mindustry/entities/GroupDefs.java` |
| Tiles and replacement | `core/src/mindustry/world/Tile.java` |
| Footprint edges | `core/src/mindustry/world/Edges.java`, Arc `Geometry.java` |
| Delta clamp | Arc `arc/util/Time.java`, `ClientLauncher`, `Vars.maxDeltaClient` |
| Crafter, drill, pump | `core/src/mindustry/world/blocks/production/` |
| Items | `distribution/Conveyor.java`, `Router.java`, `Junction.java` |
| Liquids | `liquid/Conduit.java`, `LiquidBlock.java`, `world/modules/LiquidModule.java` |
| Power | `power/PowerGraph.java` |
| Packets and snapshots | `core/NetServer.java`, `core/NetClient.java` |
| Saves | `io/SaveVersion.java` |
| Atlas prefix | `mod/Mods.java` `packSprites` |
| Draw order | `graphics/Layer.java` |
| Parts | `entities/part/DrawPart.java`, `world/draw/DrawBlock.java` |
| Config UI | `input/InputHandler.java`, `ui/fragments/BlockConfigFragment.java` |

The v160 dependency jar is the compile classpath. The v160 `server-release` jar is the native test runtime. The v160.8 jars are the CI smoke runtime only.
