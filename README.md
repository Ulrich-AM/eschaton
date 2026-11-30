# Yugen

Yugen is a Java Mindustry mod for interconnected industrial systems and distinct factions.

## Electrical system: Phase 1

This branch adds three **sandbox-only** testing blocks:

- **Yugen Power Source**: configure 0 to 100,000 power/s and 0 to 1,000 Impelles. Default: 1,000 power/s at 12 Imp.
- **Yugen Power Node**: manually connects Yugen nodes, sources, and smelters. Maximum 10 links per node, 6-tile base range. Click a placed node and then a Yugen endpoint to connect or disconnect. Links use a separate system from vanilla power.
- **Yugen Silicon Smelter**: consumes 1 coal and 2 sand, produces 1 silicon every 40 ticks, and requires 30 power/s at 5–20 Imp.

Use **Sandbox** mode to test these blocks. Place a source and smelter within range of a Yugen node, select the node, and click the source and smelter to create links. Select the source and edit both values, then press **Apply**. The node's information bars show voltage, supply, and demand; the smelter shows why it is stopped.

The electrical system runs independently of Mindustry's vanilla `PowerGraph`. Two active networks with incompatible Impelles cannot be linked. If a source is reconfigured while already connected to an energized network with a different potential, the network keeps its existing potential while that source supplies no power. When no source supports the previous potential, the lowest-position active source determines the new potential. No partial crafting speed or energy storage is implemented.

Networks are discovered from saved node links, recalculated when connections change, and solved before building updates. A consumer either receives full required power or stops. Idle smelters without ingredients or with full outputs do not reserve power.

For the intended scenarios, tests and constraints, see [Phase 1 test plan](docs/electricity-phase1.md).

## Building

Requires JDK **17**, with Gradle wrapper included. Mindustry compilation is pinned to **v160.8**.

Windows:

```bat
gradlew.bat jar
```

Linux/macOS:

```sh
./gradlew jar
```

Import `build/libs/yugenDesktop.jar` in the desktop Mindustry Mods menu. A desktop+Android build uses `gradlew deploy` and requires Android SDK platform files and `d8` on your PATH.

The GitHub Actions workflow runs a combined build; its artifact-upload step is non-blocking because the repository previously reached GitHub's artifact storage quota. **A successful Gradle build does not imply that the JAR was uploaded.** This repository follows the [official Java mod template](https://github.com/Anuken/MindustryJavaModTemplate) and keeps Mindustry dependencies `compileOnly`.

## Source layout

```text
src/yugen/
  Yugen.java                  Mod entry point and game event listeners
  content/                    Content registration
  systems/electricity/        Network discovery, power calculation, statuses
  world/blocks/electricity/   Custom electrical blocks and their building state
  entities/                   Future entity features
  graphics/                   Future rendering features
  ui/                         Future UI features
  util/                       Shared helpers

assets/sprites/               New sprite placeholders by category
assets/bundles/               Localized strings
```

Phase 1 deliberately reuses vanilla atlas regions. No additional sprites or vanilla engine modifications are required.
