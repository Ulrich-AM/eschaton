# Yugen timeline animation framework, Phase 1

Phase 2 extends this contract without requiring changes to the original schema 1 files. See [Phase 2 runtime and schema documentation](animation-phase2.md).

## Scope

Phase 1 originally implemented 2D sprite animation. It deliberately does **not** render 3D geometry, import meshes, support a visual editor, introduce blend layers or replace Mindustry's existing part system.

Implemented under `src/yugen/graphics/animation/`:

| Class | Responsibility |
|---|---|
| `AnimationAssembly` | immutable part definitions, stable IDs, hierarchy validation and independent draw order |
| `AnimationClip` | immutable tracks, keyframes, interpolation, timing and playback settings |
| `AnimationAssetLoader` | read JSON from a packaged mod and validate contents without graphics |
| `AnimationPose` | independent renderer-neutral 2D affine transforms and cumulative opacity |
| `AnimationPlayer` | mutable per-instance timeline playback, reverse, seek, loop, stop, replay |
| `ReversibleAnimation` | forwards/backwards pair with validation of interruption continuity |
| `SpriteAnimationRenderer` | client-only textured 2D quad renderer that restores Arc drawing state |

**Historical demonstration:** Yugen Test Hatch was removed from production after Phase 2. Its original integration is available at [the pre-cleanup commit](https://github.com/Ulrich-AM/yugen-initial/tree/e13c767f042442e2d14ea8a7c157df67213bbc4f). The reusable runtime remains unchanged.

## Engine integration

Inspected against the project's v160 API and Java 17:

- [DrawPart and its PartParams](https://github.com/Anuken/Mindustry/blob/v160/core/src/mindustry/entities/part/DrawPart.java)
- [RegionPart hierarchy and rendering](https://github.com/Anuken/Mindustry/blob/v160/core/src/mindustry/entities/part/RegionPart.java)
- [DrawBlock](https://github.com/Anuken/Mindustry/blob/v160/core/src/mindustry/world/draw/DrawBlock.java)
- [DrawTurret](https://github.com/Anuken/Mindustry/blob/v160/core/src/mindustry/world/draw/DrawTurret.java)
- [GenericCrafter](https://github.com/Anuken/Mindustry/blob/v160/core/src/mindustry/world/blocks/production/GenericCrafter.java)
- [BuildingComp update and serialization](https://github.com/Anuken/Mindustry/blob/v160/core/src/mindustry/entities/comp/BuildingComp.java)
- [Mods sprite loading](https://github.com/Anuken/Mindustry/blob/v160/core/src/mindustry/mod/Mods.java)
- [Arc Fill textured quad](https://github.com/Anuken/Arc/blob/master/arc-core/src/arc/graphics/g2d/Fill.java)

Vanilla `DrawPart` accepts preselected gameplay progress properties and draws pieces in the turret/unit pipeline. Yugen instead evaluates animation clips into a shared pose interface so it can also support ordinary buildings and future renderer adapters. The historical test integrated with `Block.init`, `Block.load`, `Building.updateTile`, `Building.draw`, native `config(Integer.class)`, and versioned building `write/read`.

Mod JSON and textures are bundled from `assets/` at the root of the JAR. `Vars.mods.getMod("yugen").root.child("animations").child(filename)` resolves JSON in desktop archives, Android archives, and unpacked mod folders. **Do not read animation data with `Core.files.internal`**, which points at game assets, not the installed mod. Asset parsing and player updates use no graphics, making them safe on a headless server; texture regions are resolved only when the client atlas is available.

## Asset schema version 1

Production assemblies and clips belong under `assets/animations/`. The historical examples below now live in [`tests/fixtures/animations/`](../tests/fixtures/animations/) and are not packaged:

- `test-hatch.assembly.json`
- `test-hatch-open.clip.json`
- `test-hatch-close.clip.json`

Assets have mandatory `schemaVersion: 1` and `type: "assembly"` or `type: "clip"`.

An assembly includes `id` and `parts`. Every sprite part has a unique `id`, `sprite` atlas region, `width` and `height` in **Mindustry world units**. Optional fields are `parent` (stable part ID), `x`, `y`, `pivotX`, `pivotY`, `rotation`, `scaleX`, `scaleY`, `opacity`, `mirrorX`, `drawOrder`, and `kind: "sprite"`.

### Coordinate system and pivot

All 2D coordinates use the Mindustry world plane: +X to the right, +Y upward, positive rotation counterclockwise in degrees. A root part's `(x,y)` is the world offset of its pivot from the building center. Child `(x,y)` is its pivot position **in the parent's pivot space**.

A sprite's untransformed rectangle is centered on `(0,0)` with dimensions `width` and `height`. `pivotX`, `pivotY` is the pivot's location relative to the sprite's center. It is subtracted from vertex positions before the hierarchical transformation. Consequently the pivot stays stationary when the sprite rotates.

Mirroring is a local negative X scale **about the part pivot**. It changes the handedness of the part and also mirrors its children through the parent's affine matrix. Explicit nonnegative `scaleX/scaleY` may be animated. Parent scale and rotation can produce shear, which the quad renderer supports.

Children are evaluated after parents regardless of their JSON declaration order. `drawOrder` controls back-to-front drawing independently, with original file order on ties. The renderer does not automatically provide occlusion against unrelated vanilla world sprites.

### Clip properties and interpolation

Clip fields: `id`, `assembly`, `fps`, `durationFrames`, optional `speed` and `loop`, and `tracks`. Each track targets a stable `part` and a property, with `interpolation` `step`, `linear`, or `smooth`, and `keys` containing `[frame,value]` pairs.

Properties: `x`, `y`, `rotation` (degrees), `scaleX`, `scaleY`, `opacity`. Values are absolute local property values that override the part's corresponding rest property, not additions.

All authoring positions are in **frames at the declared fps**. During runtime, one Mindustry tick is 1/60 second, so an update with `Time.delta` increments clip frames by `delta * fps / 60 * speed`. Drawing never advances the clock. `AnimationPlayer.seek` samples a normalized position without moving time forward. Clips can stop, reverse without resetting their pose, replay, hold their last frame, or loop.

### Validations and bounds

Unsupported schema versions, invalid JSON, wrong asset types, duplicate part IDs, missing part references, cycles, malformed or duplicate tracks, nonfinite values, invalid opacity and scale, out-of-order timestamps, keys past clip duration, mismatched assembly IDs, and unsupported interpolation are rejected with an asset filename in the exception. Per assembly 128 parts maximum; per clip 1024 tracks; per track 512 keys. Missing *actual atlas regions* are caught during the client's sprite renderer initialization, not by a headless parser.

Assets are loaded once per block definition. Clips and assembly definitions are not mutated by instances.

## Interruption and save/load

The historical test hatch fixtures have two separate authoring clips that are exact timeline reversals. The `ReversibleAnimation` controller checks 65 sample points for matching positions and scales. Switching from opening to closing at progress `p` starts the close clip at `1-p`, maintaining the same pose. Invalid reverse pairs are rejected rather than showing a jump.

In the historical block, opening and closing were native Mindustry configuration commands, with a Replay action. The desired open/closed state is gameplay-owned. Only that target, normalized openness, and active flag are serialized through the building's version 1 `write/read` methods. Animation progress resumes after save/load. The clip clock is cosmetic; no block functionality depends on rendering.

Multiplayer: native configuration broadcasts the target. Client timelines may have minor cosmetic phase differences because animation clocks are not synchronized on every tick. Dedicated servers can load and update poses without textures. Deterministic visual phase synchronization is outside this phase.

## Build and test

With JDK 17 installed:

```sh
./gradlew test jar
```

Desktop test JAR: `build/libs/yugenDesktop.jar`. The `test` task includes automated JSON validation, interpolation, parenting, pivot, mirroring, looping, instance independence, interruption and restore checks. An Android combined JAR uses `./gradlew deploy` with Android SDK and d8 installed.

Historical manual validation checklist (for the old demo release or an equivalent future production integration, not the cleaned JAR):

1. Import the JAR and confirm Yugen Test Hatch appears with a menu icon
2. Place two test hatches and toggle one independently
3. Open, close, reverse halfway, repeat rapid commands, replay
4. Verify pivot remains fixed and closed/open end poses are stable
5. Save and reload while opening and while closing, confirming resumed motion
6. Pause the game, change FPS, observe equivalent elapsed simulation time
7. Zoom and pan, check draw order, sprites and outlines
8. Place 100+ blocks, check renderer performance and no increasing garbage collection
9. Join a multiplayer session and compare displayed states
10. Check dedicated-server startup without a graphics context
11. Compare vanilla crafter, turret and unit rendering while test blocks animate

Passing Java tests and JAR packaging **does not** establish that these in-game scenarios have been executed.

## Adding another animation

1. Put one or more PNGs under `assets/sprites/blocks/`. Mindustry prefixes their atlas names with `yugen-`, unless a special prefix is already present.
2. Copy the example assembly JSON from `tests/fixtures/animations/` into `assets/animations/`, replace historical sprite references, assign a unique stable assembly ID and distinct part IDs, and choose world-unit sprite dimensions and pivots.
3. Copy the clip JSON and target its assembly and part IDs. Define fps, duration and ordered keyframes.
4. For a simple block, load the assembly and clips once using a guarded loader called from both `Block.init` and `Block.load`, create a player per `Building`, call `advance(Time.delta)` in `updateTile`, and draw the stored pose with a shared sprite renderer.
5. Do not put keyframes in Java and do not trigger gameplay actions based on animation frames. Use normal Mindustry building IO to serialize gameplay state.


For schema 3 mixed sprite/prism assemblies, spatial properties and the controller payload version 2 compatibility policy, see [animation-parts3d-integration.md](animation-parts3d-integration.md). Legacy asset schemas remain supported.
