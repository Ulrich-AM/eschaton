# Yugen

Java 17 Mindustry v8 mod. The `main` branch is the clean project foundation; this feature branch implements **Phase 1 of the reusable 2D timeline animation system**.

## Phase 1 preview

Sandbox Effect tab: **Yugen Test Hatch**.

- A stationary 2D base and hinged 2D hatch from original placeholder sprites
- Separate external opening/closing JSON clips
- Native configuration buttons for Open, Close and Replay
- Parent-child transformations, pivots, rotation, scale, opacity, mirroring and draw ordering
- Per-building animation state and persisted interruption progress
- No 3D geometry or engine patches

See [Phase 1 architecture and asset format](docs/animation-phase1.md) for JSON schema, examples, adding animations and the test checklist.

## Build

Use JDK 17:

```sh
./gradlew test jar
```

Windows:

```bat
gradlew.bat test jar
```

Desktop JAR: `build/libs/yugenDesktop.jar`. Import through Mindustry's Mods menu.

For Android + desktop, `./gradlew deploy` needs an Android SDK with d8. Java compilation and unit tests are separate from actual in-game validation.

## Layout

```text
src/yugen/graphics/animation/  reusable timeline, parser, poses and sprite renderer
src/yugen/world/blocks/animation/TestHatchBlock.java
assets/animations/              json assembly and clip definitions
assets/sprites/blocks/           example sprites
tests/                           JUnit runtime and asset-validation tests
docs/animation-phase1.md         asset format and manual tests
```

Comment conventions, including `//--- STUFF ---` overviews for substantial files, are documented in [AGENTS.md](AGENTS.md). Other experimental mechanics, including electricity, stay on separate branches.
