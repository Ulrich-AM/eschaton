# Yugen animation framework: phased plan

## API integration and reviewed risks

Target the official Mindustry Java API and Arc runtime from v160, and keep gameplay independent of rendering.

Sources:
- https://github.com/Anuken/Mindustry/blob/v160.8/core/src/mindustry/entities/part/DrawPart.java
- https://github.com/Anuken/Mindustry/blob/v160.8/core/src/mindustry/entities/part/RegionPart.java
- https://github.com/Anuken/Mindustry/blob/v160.8/core/src/mindustry/world/Block.java
- https://github.com/Anuken/Arc/blob/master/arc-core/src/arc/graphics/g2d/Fill.java
- https://libgdx.com/wiki/graphics/3d/3d-animations-and-skinning

Mindustry provides visual progress-driven parts for weapons and turrets. Arc provides geometry and drawing APIs, but its 3D APIs are **not** interchangeable with libGDX's ModelInstance or AnimationController. A separate renderer adapter is required.

### Risks

1. 3D geometry, 2D sprite ordering and occlusion need controlled rendering layers and depth design. Phase 1 uses projected shaded quads with a fixed oblique orthographic camera. It does not claim GPU depth buffering or a production-grade 3D renderer.
2. Gameplay must own firing, locks, and real block behavior. The timeline does not authorize game actions.
3. Clip data must be immutable and validated when loaded; each building owns an independent player and pose.
4. Animations should use simulation ticks or explicit gameplay progress, not frame counters.
5. Imported FBX/glTF must be converted offline to a small validated runtime mesh format in a future phase.
6. Source geometry is currently procedural and temporarily shares the Mindustry drawing layer; performance, camera occlusion, and Android must be evaluated before Phase 2.
7. Network configuration and save/load need revisioned building state in later gameplay use; the hatch demonstration is cosmetic and is not intended as a gameplay lock.

## Phase 1

Implement and validate:
- JSON format version 1, stable part IDs, ordered parents and rest pivots
- one clip per asset, fps and duration in frames, scalar tracks and step/linear/smooth sampling
- independent player with play, reverse, loop, seek, gameplay-progress sampling
- fixed orthographic 3D extrusion preview drawn on an ordinary 2D block
- sandbox test block, no gameplay effects tied to animation

Not yet implemented: events, complex clip blending, multiple clip layers, state machines, custom mesh files or an editor. The first 3D panel renderer only covers the prototype.

## Phase 2

Add:
- renderer backends for sprites, sprite planes, procedural primitives and offline-imported runtime meshes
- visual materials, outlines, camera projection options, depth/occlusion integration
- animation layers, additive blends, transitions and interruption policies
- broader generic component bindings and optional event channels
- clipping, offscreen performance and multiplayer visual fallback tests

## Phase 3

Add:
- multi-part turret demonstration with separately controlled aim, recoil, rotation, deployment and other gameplay-driven inputs
- visual animation state machines and deterministic event sampling
- offline editor export contract, validation command, editor preview and scrubbing APIs
- profiling, regression tests, packaging checks and optional richer editor

## JSON version 1

Example located at `assets/animations/test-hatch.json` packaged as `animations/test-hatch.json` in the mod JAR.

All track keys are `[frame,value]`; frames must increase strictly and remain within `durationFrames`. The declared fps converts authoring frames to 60-Hz game ticks. Part parents must appear before children. Local transforms apply scale, then X/Y/Z rotations, then translations.

This Phase 1 file schema is a starting contract and may be extended only through explicit file version changes.

## Test checklist

1. Build the mod and import it in Mindustry v160
2. Open Sandbox, place multiple Yugen Animated Hatch blocks
3. Click one hatch and open it, observing the others remain independent
4. Close during opening; it should reverse smoothly from current position
5. Open during closing; it should resume smoothly from current position
6. Pause the game and verify all timeline motion pauses
7. Change window resolution, zoom, camera position and compare projection
8. Inspect outline quality, top and side faces, and layering with nearby structures
9. Run an Android build and inspect device output before asserting compatibility
10. Confirm that deleting a block cannot affect the clips shared by other blocks
