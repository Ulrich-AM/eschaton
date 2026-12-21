# Yugen animation framework, Phase 2

## Status and integration

This is a 2D runtime extension of Phase 1, not a renderer replacement. The compile target remains Mindustry v160, Java 17. The reusable runtime and schema 1 compatibility are retained. Both demonstration blocks and their sprites were removed from production after Phase 2; their JSON examples are preserved as test fixtures. Historical integration source is available at [the pre-cleanup commit](https://github.com/Ulrich-AM/yugen-initial/tree/e13c767f042442e2d14ea8a7c157df67213bbc4f). No engine patches, editor, shaders, mesh importers or 3D rendering are included.

The native integration was reviewed against [Mindustry v160](https://github.com/Anuken/Mindustry/tree/v160), its configured [Arc revision ae321d09e6](https://github.com/Anuken/Arc/tree/ae321d09e6), and the v160.8 runtime for startup tests. Relevant APIs: Block.load/init, Building.updateTile/write/read/writeSync/readSync, ItemTurretBuild, TurretBuild.progress/isShooting/curRecoil/rotation, DrawBlock, DrawPart, RegionPart, and Arc Draw/Fill textured quads. Mod JSON is read via LoadedMod.root; renderer resources are initialized during Block.load, after guarded shared definitions have loaded. Headless initialization does not access the atlas.

## Runtime components

| Type | Responsibility |
|---|---|
| AnimationAssembly / AnimationClip | Immutable definitions and compiled IDs; clips now include segment curves, angle modes, loop modes, events |
| AnimationProperty | Explicit scalar registry, range, default and additive semantics; freeze before assembly creation |
| AnimationCurve | Easing and cubic time inversion |
| AnimationPose | Mutable local channels and resolved affine matrices; inherited opacity/visibility |
| AnimationPlayer | Instance clock, pause/resume/reverse/restart/seek/stop, events, sampling |
| AnimationLayer | Sparse masked track contributions, weights, transition snapshots and procedural sources |
| AnimationController | Deterministic composition, parameter instance, optional state selection and framed persistence |
| AnimationParameters / ParameterMapping | Registered parameter IDs and scalar range mapping |
| ProceduralMotion | Per-instance binding, oscillator, repeat or accumulated rotation state |
| ControllerAssetLoader | Compile schema 2 controller JSON to immutable definitions |
| SpriteAnimationRenderer | Draw quads from evaluated pose; tint, visibility and optional two-texture blend |
| ReversibleAnimation | Existing exact-reversal hatch helper |

Definitions are shared. Each controller has its own clock, state, layer arrays and pose; only the final controller pose resolves its hierarchy during each update. Layer players are clock-only (their pose is null); use the controller pose to render. No allocations of tracks or pose buffers occur during steady-state evaluation.

## Assets and coordinates

Schema 1 assemblies and clips retain their original interpretation, documented in [Phase 1](animation-phase1.md). Production assemblies, clips and controllers belong in `assets/animations/`, packaged at the mod root. Historical examples and numerical fixtures live in [`tests/fixtures/animations/`](../tests/fixtures/animations/), outside the JAR. External authoring tools should export new production JSON using these documented schemas and stable IDs, with real atlas references. Existing schema 1 assets do not need conversion. Schema 2 adds the following fields. Unsupported schema versions and wrong asset types are rejected.

Coordinates are world units, +X right, +Y up, positive angles counterclockwise. A part's x/y is its pivot location in its parent's pivot space; pivotX/Y is relative to the sprite center. Transform order is local mirror/scale, rotation, translation, then parent affine multiplication. Draw order is independent of parent order. Nonuniform scale can produce shear. Sprite width/height are world units rather than atlas pixels.

### Assembly (schema 2)

All schema 1 fields remain valid. A part may add `properties` (object of extra registered scalar rest values) and `textureTarget` (second atlas region using the same geometry and UV layout).

```json
{
  "schemaVersion": 2,
  "type": "assembly",
  "id": "example",
  "parts": [
    {"id":"base","sprite":"yugen-example-base","width":24,"height":24},
    {"id":"arm","parent":"base","sprite":"yugen-example-arm","width":16,"height":6,
     "x":4,"pivotX":-6,"drawOrder":10,"properties":{"tintR":0.8,"visibility":1}}
  ]
}
```

Required part fields: id, sprite, width, height. Optional parent (none by default), kind (sprite only), x/y/pivotX/pivotY/rotation (0), scaleX/scaleY/opacity (1), mirrorX (false), drawOrder (0), properties, textureTarget. Part identifiers are unique, cycles/missing parents rejected. Additional channel defaults: visibility=1, tintR/G/B=1, textureBlend=0. Visibility is discrete 0 or 1; parent visibility/opacity affects descendants. Tint and texture blend are local to each part. The texture blend uses two ordinary alpha-composited quads: exact interpolation for opaque corresponding pixels, approximate for semitransparent overlap or differing alpha masks. Where one texture is transparent, the other quad may appear brighter or more opaque than a premultiplied interpolation; overlapping partial alpha can produce halos or changed coverage. Matching opaque masks or discrete switches are recommended. No shader is added. Use a stepped textureBlend of 0/1 to switch texture targets. Actual atlas sprite presence is verified on graphical clients.

Additional registered scalar channels may be declared in Java before the first assembly is loaded via `AnimationProperty.register(name,defaultValue,Domain,Additive)`. Supported domains are free, nonnegative, unit, discrete; additive semantics are offset, ratio, none. No arbitrary reflection or scripting. Registration freezes at assembly/pose initialization; custom consumers must read the resulting pose channels explicitly.

### Clip (schema 2)

```json
{
  "schemaVersion":2,"type":"clip","id":"deploy","assembly":"example",
  "fps":60,"durationFrames":60,"speed":1,"loopMode":"once",
  "tracks":[{
    "part":"arm","property":"rotation","interpolation":"linear",
    "rotationMode":"continuous",
    "keys":[[0,0],[20,45],[60,360]],
    "segments":["easeIn",{"mode":"bezier","points":[0.2,0,0.6,1]}]
  }],
  "events":[{"id":"click","frame":20,"reverse":false}]
}
```

Frames at declared fps, game elapsed ticks at 60 Hz. Frame increment = deltaTicks * fps / 60 * clip.speed * player.speed. Loop modes once, loop, pingPong; legacy loop boolean remains accepted. Runtime speed 0..10000; authored speed positive, fps 0.001..240, duration positive up to 10 million frames. At end, once clips hold pose. Seek and sampleAt do not advance clocks or emit events. Stop/pause hold current pose; resume continues; restart uses the current playback direction's initial endpoint. Reverse switches direction at the existing pose. Runtime ping-pong changes direction at each end. Huge deltas use modulo arithmetic after the bounded crossing pass.

Track interpolation defaults linear; segments is optional and contains exactly key count minus one curve entries (null inherits the track fallback). Keys are ordered [frame,value], values are absolute local channels. Segment modes step, linear, smooth (smoothstep), easeIn (quadratic), easeOut (quadratic), easeInOut (piecewise quadratic), bezier (cubic with four control coordinates in [0,1], ordered X). Bezier segments require explicit points; time X is inverted by bisection then Y evaluated. Curves are bounded without overshoot. Visibility is held until the next key. RotationMode direct and continuous preserve numerical turns; shortest unwraps successive keys by signed shortest arc (180-degree ties take the negative direction). A clip 0 to 720 in continuous mode turns twice. No normalization of authored angle values. Procedural angle and final rotation composition retain double precision, including fractional layer weights and subsequent overrides. Only final trigonometry reduces modulo 360. The legacy float get accessor may round large angles; use pose.rotation(part) for the unwrapped double. Authored tracks retain their original float representation.

### Controller (schema 2)

```json
{
  "schemaVersion":2,"type":"controller","id":"example-controller","assembly":"example",
  "clips":["deploy.clip.json"],
  "layers":[
    {"id":"deploy","priority":0,"blend":"override","clips":["deploy"],"initial":"deploy"},
    {"id":"spin","priority":10,"blend":"additive","sources":[
      {"part":"arm","property":"rotation","kind":"rotation","speed":540,
       "acceleration":720,"deceleration":270,"mapping":{"parameter":"shooting"}}
    ]}
  ],
  "states":[{"id":"active","layer":"deploy","clip":"deploy","transitionTicks":12,"easing":"smooth"}],
  "initialState":"active"
}
```

Controller clip files are restricted to simple filenames ending .clip.json; layer clip lists reference the IDs inside those files. Required controller id, assembly, layers. Optional clips, states, initialState. Layer required id; priority=0, blend=override, weight=1, enabled=true. Optional parts and properties masks select their intersection, omitted means all. Optional clips (list), initial (clip ID), progress (parameter mapping), sources. Weights 0..1, deterministic order override then additive, ascending priority and declaration order for ties. Empty layer tracks preserve lower values. Disabled layers freeze clocks and contributions; weight zero advances clock silently but does not contribute. A progress layer requires an initial clip and never advances its clock.

Composition: restore rest, apply override contributions only to targeted channels using lerp(old,value,weight*coverage), then additive. Offset channels add (authored absolute minus rest) times weight; procedural offsets are already differences. Ratio channels (e.g. scale) multiply by 1+weight*(value/rest-1); zero rest uses 1 as the reference. Procedural ratio contributions are fractional changes. Unit channels clamp; discrete channels select at weight >= .5 and have no additive contribution. The hierarchy resolves once after composition.

Transitions capture only the transitioning layer's current sparse contribution; the incoming clip starts at its first frame and advances while its weight increases. Outgoing clip is frozen, not independently evaluated. Crossfade blends coverage and weighted values; absent incoming properties reveal the current lower pose. Existing procedural contributions are not captured, avoiding double application. Interrupted transition snapshots the currently evaluated contribution; repeated requests from the same state are no-ops. Cancel snaps to the incoming sampled pose. Velocity continuity is not guaranteed. State definitions select one layer and clip and optionally transitionTicks/easing; request(state) is explicitly driven by gameplay. StateListener receives previous/current state IDs, allowing visual entry/exit handling. State requests are deliberately layer-scoped: switching to a state on another layer retains the previous layer, including its clock, contribution and any transition. The current state ID records the most recent request, not exclusive ownership of the pose. To stop or disable another layer, use its player or enabled flag explicitly. No arbitrary transition graph or gameplay action authority.

### Parameter mappings and procedural sources

Java provides `AnimationParameters.Definition` names/defaults. Controller loading compiles names to integer indices and rejects unknown parameters. Each instance sets values by index; source bindings never perform string lookup per tick. A mapping requires parameter; optional inMin=0/inMax=1, outMin=0/outMax=1, clamp=true, invert=false, multiplier=1, offset=0, easing=linear. Map t=(input-inMin)/(inMax-inMin), clamp if requested, invert if requested, ease, map output and apply multiplier and offset. Unclamped mappings require linear easing. Progress sampling clamps normalized output to [0,1].

Source requires part, property, kind. Optional mapping, amplitude=1, frequency=1 Hz, phase=0 cycles, offset=0, speed=0 degrees/second, acceleration/deceleration=0 degrees/second squared (instant when zero), smoothing=0 reciprocal seconds (instant), weight=1. Kinds:
- binding: mapped value plus offset; exponential smoothing using actual elapsed seconds
- rotation: speed * mapped input (default 1), integrate acceleration ramp and remaining constant-speed interval; accumulated angle persists through speed changes
- sine: offset + amplitude * sin(2*pi*phase) * input, frequency advances phase per second
- repeat: offset + amplitude * fractional phase * input, a repeating sawtooth translation or rotation

Axes are selected by property (x/y/rotation). Output domain is enforced by composition. Recoil is an additive binding to a native gameplay parameter. Idle oscillation can be weighted independently.

### Events

Events are {id,frame,reverse}, reverse defaults false. Sorted by frame, with source order for simultaneous forward events and reverse source order for simultaneous reverse events. Forward crosses (old,new], reverse crosses [new,old) for events explicitly reverse-enabled. Entered loop boundary emits zero/end marker respectively; ping-pong turn emits the boundary only on arrival. Initial play, seek, sample and paused/zero-delta updates do not emit events. Layer transitionEvents defaults to deliver: incoming events fire at their crossings during fades. Set it to suppress to intentionally discard crossings up to and including the exact fade endpoint; the remainder of an update delivers normally. Interruptions discard the outgoing clock and never replay past events. Outgoing clips do not advance. Event delivery is subdivision invariant below the existing per-advance safety caps; oversized loop updates may intentionally discard events. Zero-weight, disabled and progress-driven layers are silent. At most 256 delivered events and 256 traversed boundaries per advance; the remaining clock phase is calculated without event delivery. A receiver must not mutate the controller reentrantly. Events are cosmetic callbacks only.

## Integration example

```java
//load once in block init or load before constructing renderer
AnimationAssembly rig = AnimationAssetLoader.loadAssembly("example.assembly.json");
AnimationParameters.Definition parameters = new AnimationParameters.Definition(
    new String[]{"shooting"}, new float[]{0});
AnimationController.Definition definition =
    ControllerAssetLoader.load("example.controller.json", rig, parameters);

//per building or unit instance
AnimationController controller = new AnimationController(definition);
int shooting = parameters.index("shooting");

//in simulation update after gameplay
controller.parameters.set(shooting, isFiring ? 1f : 0f);
controller.advance(Time.delta);

//in graphical draw only
renderer.draw(controller.pose, x, y);
```

The renderer is shared on the graphical client. For factory animation use native crafting progress as a mapped parameter, and for units expose their existing movement/weapon parameters. No gameplay decision should depend on the sampled pose or event. Do not instantiate new controllers or parse JSON in draw/update.

## Persistence and multiplayer

Controller.write/read uses a length-framed version 1 payload with controller/assembly IDs and layout hash. Saves active clips by ID, normalized position, direction, speed, active flags, layer weights/enabled flags, transition clock and sparse source snapshot, procedural phase/angle/velocity/smoothing state, and current state. Parameters are reconstructed from gameplay. Missing or incompatible layouts fall back to defaults and log a diagnostic. Same-layout modified clips resume at normalized time, not necessarily the old visual pose. Immutable definitions are not serialized.

Historically, TestTurretBlock revision 3 extended vanilla ItemTurret revision 2. World saves include deployment request and cosmetic controller. Periodic native sync sends only deployment request along with vanilla turret state, not the pose buffers. Visual phases are local and may differ after join or packet delay. Real multiplayer and save-world integration must still be manually verified. The historical hatch used revision 1. The reusable controller persistence format remains unchanged; old demonstration-containing saves are not supported as a production migration target.

## Historical demonstrations and regression testing

- Historical Effect tab: Yugen Test Hatch (open, close, reverse, replay), removed from production.
- Historical Turret tab: Yugen Test Turret (4x4), removed from production. Supply copper ammunition, aim manually or use enemy units. Click Deploy/Retract at any time. Aiming, recoil, reload indicator, rotor acceleration/deceleration and vibration compose with panel deployment; steam is a cosmetic event. Deployment does not gate native aiming or firing.

The JUnit suite retains ten Phase 1 tests and adds tests for schema validation, segment easing, angle modes, playback, events, sparse composition, masks, transitions, parameter mapping, procedural state, 256-instance workload, and restoration. Numerical fixtures: `tests/fixtures/animations/reference-fixtures.json`. Test environment: GitHub-hosted Ubuntu runner with Temurin Java 17. Controller workload excludes actual GPU rendering, engine world and network overhead; it is not an FPS guarantee.

Historical demo or future equivalent integration checklist (not executable with the cleaned JAR alone): check menu sprites, animated blocks in a Sandbox world, reverse repeatedly mid-transition, supply ammo, target enemy units or use manual turret control, check simultaneous deploy/recoil/aim/reload/rotor, save and reload mid-motion, pause and vary FPS, move offscreen, compare vanilla blocks, test multiplayer join and server startup, place many instances and measure real frame time. CI startup smoke tests are separate from interactive gameplay checks.

Limits: 128 parts/assembly, 64 registered properties, 1024 tracks/clip, 512 keys/track and events/clip, 128 parameters, 64 layers, 128 states/sources per layer, 256 event crossings per update. Asset loader reports filenames and context; malformed numeric inputs are rejected where validated. No full JSON Schema file or standalone editor, no arbitrary sprite sheet indexing, no exact shader-based texture blending, no nested state graphs, no 3D. Future renderers can consume registered channels and immutable assembly IDs without altering gameplay ownership.


For schema 3 mixed sprite/prism assemblies, spatial properties and the controller payload version 2 compatibility policy, see [animation-parts3d-integration.md](animation-parts3d-integration.md). Legacy asset schemas remain supported.
