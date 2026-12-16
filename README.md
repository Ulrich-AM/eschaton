# Yugen

Java 17 Mindustry v8 mod. The reusable Phase 1 and Phase 2 2D animation framework is retained in production; the temporary Test Hatch and Test Turret were removed after Phase 2. No animation demonstration blocks are registered.

[Phase 1](docs/animation-phase1.md) documents the original schema and coordinate system. [Phase 2](docs/animation-phase2.md) documents controllers, transitions, gameplay bindings, events, appearance channels and persistence. Historical JSON examples and numerical reference fixtures are in [tests/fixtures/animations/](tests/fixtures/animations/), excluded from the mod JAR.

Build with JDK 17: `./gradlew test jar` (Windows: `gradlew.bat test jar`). Desktop JAR: `build/libs/yugenDesktop.jar`. For combined Android and desktop, `./gradlew deploy` needs the Android SDK and d8. Verify packaging with `python3 scripts/verify-production-jar.py build/libs/yugenDesktop.jar`.

Runtime source: `src/yugen/graphics/animation/`. New production JSON belongs under `assets/animations/`; corresponding textures belong under `assets/sprites/`. Follow [AGENTS.md](AGENTS.md). Historical demonstration builds remain available on their original branches and releases. Startup and runtime tests do not replace future content-specific gameplay, visual and multiplayer validation.
