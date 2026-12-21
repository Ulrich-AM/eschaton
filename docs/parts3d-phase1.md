# ESCHATON procedural parts3d phase 1

Baseline: e6c44da26b14a6e2800b88f82a6bec40a6880aad. Compile Mindustry v160 / Java 17; runtime v160.8. Arc compile ae321d09e6, runtime 7445105cd2. No dependency upgrades.

## Engine references

- [Arc Fill](https://github.com/Anuken/Arc/blob/ae321d09e6/arc-core/src/arc/graphics/g2d/Fill.java): textured quad with per-vertex packed color and UV
- [SpriteBatch](https://github.com/Anuken/Arc/blob/ae321d09e6/arc-core/src/arc/graphics/g2d/SpriteBatch.java): copies submitted vertices into native sorted batches; indices 0,1,2 and 2,3,0
- [Mods](https://github.com/Anuken/Mindustry/blob/v160/core/src/mindustry/mod/Mods.java): temporary atlas replaced by final atlas
- [MultiPacker](https://github.com/Anuken/Mindustry/blob/v160/core/src/mindustry/graphics/MultiPacker.java): native padding and duplicate border
- [Layer](https://github.com/Anuken/Mindustry/blob/v160/core/src/mindustry/graphics/Layer.java): native block draw ordering

## Asset schema and coordinates

See the complete example in demo/parts3d/parts3d/diagnostic-prism.json. Version 1 accepts rectangularPrism only; all listed fields required; face texture optionally overrides the root texture. Outline color is RGB or RGBA hex. Length X, width Y, height Z. X east, Y north, Z toward camera. Authoring pixels divided by pixelsPerWorldUnit; UV is independent source-image pixel boundaries, upper-left origin. Positive right-handed degrees. Vertex indices: 0 ---; 1 +--; 2 ++-; 3 -+-; 4 --+; 5 +-+; 6 +++; 7 -++. Each sign denotes the corresponding half dimension along XYZ.

| Face | Vertex order | Normal |
|---|---|---|
| positiveX | 1 2 6 5 | +X |
| negativeX | 0 4 7 3 | -X |
| positiveY | 3 7 6 2 | +Y |
| negativeY | 0 1 5 4 | -Y |
| positiveZ | 4 5 6 7 | +Z |
| negativeZ | 0 3 2 1 | -Z |

Four UV pairs correspond to those vertices in that exact order. Native quad submission reverses winding while preserving pairs. Arbitrary non-affine UVs may show a diagonal interpolation discontinuity. Atlas conversion interpolates region u/u2 and v/v2 by source width/height; rejects trimmed, rotated and flipped atlas regions. No UV inset or global filter change. Pad islands where needed.

## Runtime

Part3DDefinition stores immutable geometry, face mapping and defaults. Part3DAssetLoader.parse(String) or load(Fi) performs structural validation headlessly. Part3DInstance exposes validated independent position, pivot, scale, rotation, layer offset, visibility, opacity, outline, shading and parent inheritance setters. Part3DMath transforms eight vertices using position + pivot + Rz Ry Rx S (v-pivot), then optional parent rotation and world XY translation. Projection is XY; Z translation has no screen displacement or layer effect. Positive scales only. Visible normals have camera dot > 1e-7; at most three textured faces.

Create one Part3DRenderer per shared definition; call prepare() after final atlas installation (e.g. ClientLoadEvent). Explicitly prepare again if atlas identity changes; stale renderers skip drawing rather than repeatedly logging errors. draw(instance,worldX,worldY,parentDegrees,baseLayer) submits faces at baseLayer + layerOffset; outline uses a monotone-chain convex hull with duplicate removal, outward edge strips and bounded bevel joins. Thickness is authoring pixels. Camera-facing brightness is 1 - strength * (1-clamp(dot,0,1))^falloff, disabled by default in example. RGB multiplied, alpha retained. Packed color, mix color and layer restored; blending and scale untouched. Serial non-reentrant scratch buffers are reused.

Part3DRotor advances RPM * ticks / 10 degrees; bounded double phase, signed speed, pause, stop and restart. Call from update, not draw. No mechanical telemetry or timeline changes. Runtime setters currently allocate immutable vectors when changed; renderer itself does not allocate per face. Native building culling applies, callers must enlarge clipSize for overhanging parts.

## Demonstration

Run ./gradlew test parts3dDemoJar. Install build/libs/eschaton-parts3d-demo.jar instead of normal ESCHATON (same internal mod name). Place Procedural Prism Diagnostic in sandbox, rotate cardinally. Two independent prisms share the same definition; the first rotates longitudinally with outline, second uses offset pivot, XYZ rotation and shading. Existing sprites are reused as diagnostics, not final art. Production JAR excludes demo entry point and definition. Existing industrial and animation source untouched.

For actual driveshaft integration supply an untrimmed UV image under assets/sprites/parts, JSON under assets/parts3d, six face UV pairs, dimensions, pixelsPerWorldUnit, pivot, position, layer and stationary/foreground sprites. Keep corners unchanged until separate geometry is authored. Cosmetic RPM is not authoritative; network phase synchronization is deferred. High RPM can alias, especially square cross-sections.

## Limitations and validation

Geometric hull does not trace alpha holes. Backfaces culled; no transparent sorting, inter-part depth buffer or automatic intersecting-part occlusion. No perspective, mesh import, custom shader, editor or timeline integration. Test workflow checks compilation, full regression suite, isolated packaging, dedicated server startup and client atlas startup. Startup alone does not establish in-world graphical correctness. Manual visual route and performance benchmarks remain unverified; no FPS or GPU draw-call figures claimed.
