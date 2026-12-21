# ESCHATON unified animation and parts3d

Reviewed main: 6dcff24ef2b3b59f1c2099f2698ee767ecbce71f. Mindustry v160 compile / v160.8 runtime, Java 17, unchanged Arc dependencies. Feature branch feature/unified-animation-parts3d. The prior automatic UV dimension refinement is included; the reviewed driveshaft retains explicit 28 px dimensions, UVs and four pixels/world unit.

## Architecture and assets

AnimationController owns all clocks, layers, event dispatch and procedural sources. AnimationAssembly.Part identifies a sprite or references an immutable Part3DDefinition; AnimationPose owns the scalar channels and resolved row-major 3x4 affine matrices. SpriteAnimationRenderer is the shared dispatcher; its prism backend is the original Part3DRenderer with drawAffine, sharing atlas UV preparation, culling, outlines, shading and native Fill.quad. No additional controller or rotor is used by the migrated demo.

Schemas 1 and 2 remain sprite formats. Schema 3 assemblies use schemaVersion: 3, type: assembly, id and parts. Part kind defaults to sprite; kind: prism requires definition equal to the Part3DDefinition id. Sprite fields remain width, height, sprite, optional textureTarget, mirrorX, x/y, pivotX/pivotY, rotation, scaleX/scaleY, opacity, drawOrder. Schema 3 additionally supports top-level z, rotationX, rotationY, scaleZ, layerOffset, pivotZ (prism), or extra channels in properties. rotationZ aliases rotation and cannot coexist with rotation at rest or as duplicate clip tracks. Definition references are cached per assembly. loadAssembly resolves parts3d/<id>.json in the mod root; parseAssembly accepts an explicit resolver, used by the demo to map driveshaft-prism to parts3d/driveshaft.json. Missing, mismatched or cyclic definitions are rejected. The complete assembly and controller examples are in demo/driveshaft-visual/animations. The controller loader accepts schema 2 or 3; spatial clips use schema 3.

## Units, pivots and hierarchy

Assembly positions, pivots and sprite dimensions are world units, not pixels. Prism definition defaults for position and pivot are divided by pixelsPerWorldUnit once at load; the geometry is converted once in the renderer. XYZ rotations and scale defaults are imported directly. Assembly fields override defaults, not add a second transform. Prism definition opacity and layerOffset become rest channels, not extra multipliers. Prism local matrix uses T(position + pivot) Rz Ry Rx S T(-pivot). Children inherit that matrix. For a prism with pivot 4 authoring px, position zero, 4 px/world unit and Z rotation 180, its origin moves to x=2 world units. Sprite pivots retain the legacy behavior: geometry corners offset by the pivot, but children attach to the unshifted part transform. A 2-world-unit sprite pivot therefore does not move the attachment origin.

Local transforms are composed parent-first by multiplication, not Euler addition. Legacy 2D accessors a,b,c,d,x,y and transformPoint still expose the XY projection; matrix(part,row,col), z and 3D transformPoint expose the spatial pose. The caller's cardinal root rotation is applied after hierarchy resolution; a root prism may opt out through its definition inheritBuildingRotation, and descendants follow their root. Sprite roots inherit rotation. Sprite planes are two-sided, projected onto XY. Inherited reflection is allowed, and a degenerate prism transform is skipped. Cofactor columns with determinant sign provide normalized inverse-transpose face normals; reflected winding reverses while UVs stay attached. No depth sorting across parts, and geometric Z never sets native layers.

## Animation properties and composition

Original property ordinals 0-10 are unchanged. Appended z, rotationX, rotationY, scaleZ, layerOffset. rotation is canonical Z. All three rotation channels retain double precision in pose and layer interpolation, transition snapshots, and procedural composition; schema 3 rotational keys are parsed as doubles. Float get is retained as a compatibility view; use pose.rotation(part,property) for precise angles. Rotation order Rz Ry Rx; Euler authoring has normal representation limitations near gimbal lock. Override and additive layer semantics remain the same, including unwrapped rotation and ratio scale. Prism textureBlend and textureTarget are rejected; animated pivots, outline/shading settings remain deferred.

## RPM and external phase

The existing procedural rotation speed remains degrees per second. A mapping with parameter rpm, clamp false, speed 6 gives RPM * ticks / 10. The demo registers the rpm parameter with default 30. No procedural integrators may target the same angular channel twice. The ordinary rotation source participates in its layer's configured blend and weight; at full override weight, the angle is absolute. Additive sources remain offsets. A controller caller may use:

    animator.parameters.set("rpm", 30);
    animator.advance(deltaTicks);
    animator.setExternalPhase("spin", 0, 123456789.25);
    animator.resumeIntegrated("spin", 0);

External mode sets the source phase (including its configured offset); internal RPM is not accumulated while external mode is active. Invalid nonfinite external phase is ignored, retaining the previous value. Resume integrates from the last phase, with velocity reset on entering external mode; configured acceleration may ramp from zero. For absolute mechanical phase, use full-weight override, not additive blending. The caller controls pause by skipping advance; draw and compose do not advance time. No dependency on mechanical telemetry or network synchronization.

## Rendering

Create one shared SpriteAnimationRenderer after the final atlas is installed. Recreate if ready() becomes false due to atlas replacement. draw(pose,x,y,rootDegrees,baseLayer) renders sprite and prism backends from the same pose; the old three-argument draw remains. Base layer plus the resolved layerOffset determines native z; drawOrder and file order break equal-layer ties on submission. The prism default offset is imported once. Existing sprite tint is local-only, and prism tint uses the same semantics with brightness multiplying RGB, not alpha. Parent opacity and visibility propagate; geometry outlines follow resolved opacity. Draw color, mix and z restore in finally; blending/scale are untouched. Shared renderer scratch is serial and non-reentrant; no per-frame Part3DInstance construction in the mixed path. Native clipSize remains a building responsibility; demo uses 12 world units. The demo continues updating offscreen and skips graphical preparation on headless servers.

## Persistence

Controller payload version 2 stores double transition snapshots and a procedural external-mode flag. Framing is unchanged. Version 1 is deliberately rejected with safe cosmetic defaults rather than reinterpreting older stride or arrays. This can reset a saved visual pose, but subsequent save fields remain intact. Version 2 persists current phases and mode; parameter values are caller-owned inputs as in version 1 and should be supplied again on load. Standalone Part3DRotor and standalone renderer APIs remain.

## Demo and validation

Run ./gradlew test driveshaftVisualDemoJar. The isolated demo retains its 1x1 block, copper requirement, preview, native foreground scale, artwork, 30 RPM, outline off, shading 0.5 / 1, prism layer 0.01 and foreground 0.02. The prism and foreground are siblings. Definition explicitly uses 28 x 28 x 28 pixels as reviewed; automatic inference would yield 16 x 16 x 16. No production content registration, artwork or simulation changes. CI checks existing tests, new mathematical and controller tests, packaging, dedicated-server and client atlas startup. CPU workload tests print measured controller/geometry timings, not FPS or GPU draw calls. The opt-in graphical CI smoke creates four native shaft buildings at rotations 0-3, validates repeated draw calls do not mutate render state or phase, checks phase advancement and captures an actual framebuffer screenshot. This is not a substitute for manually inspecting UVs or motion over a full revolution. Native batch submission timing and allocation profiling remain unmeasured. CPU benchmarks compare the affine geometry path and standalone geometry at the same sampled phase across independently phased instances.
