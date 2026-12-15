# Yugen

Java 17 Mindustry v8 mod. The Phase 2 feature branch extends the reusable 2D timeline runtime while preserving the Phase 1 hatch.

- **Yugen Test Hatch** (Sandbox Effect tab): open, close and replay.
- **Yugen Test Turret** (Sandbox Turret tab): feed copper, deploy/retract while aiming and shooting. Observe recoil, reload indicator, rotor acceleration and cosmetic events.

[Phase 1](docs/animation-phase1.md) documents the original schema and coordinate system. [Phase 2](docs/animation-phase2.md) documents layered controllers, state transitions, gameplay bindings, events, appearance channels, persistence and the manual test plan. Numerical fixtures are in `assets/animations/reference-fixtures.json`.

Build with JDK 17: `./gradlew test jar` (Windows: `gradlew.bat test jar`). Desktop JAR: `build/libs/yugenDesktop.jar`. For combined Android and desktop, `./gradlew deploy` needs the Android SDK and d8. Startup smoke tests and JUnit tests do not replace in-game visual and multiplayer verification.

Source: `src/yugen/graphics/animation/`; demos: `src/yugen/world/blocks/animation/`; JSON and sprites: `assets/`. Follow [AGENTS.md](AGENTS.md). Other experimental systems remain on their own branches.
