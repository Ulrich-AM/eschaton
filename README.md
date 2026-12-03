# Yugen

Yugen is a Java-based Mindustry mod intended for large-scale content, distinctive factions, and interconnected industrial systems.

This repository currently contains the **project foundation only**. It intentionally registers no new items, blocks, or units.

## Build

Requires **JDK 17**. The Gradle wrapper is included.

Windows:
```bat
gradlew.bat jar
```

Linux/macOS:
```sh
./gradlew jar
```

Import `build/libs/yugenDesktop.jar` through the Mindustry Mods menu for **desktop-only** testing.

For a desktop + Android jar, use `gradlew deploy`. That also requires an installed Android SDK, an Android platform with `android.jar`, and `d8` in the PATH. The repository has GitHub Actions workflows to build and publish the combined `build/libs/yugen.jar`.

Based on the [official Mindustry Java mod template](https://github.com/Anuken/MindustryJavaModTemplate), with the v160 API and Java 17. Mindustry and Arc dependencies must stay `compileOnly`.

## Layout

```text
src/yugen/
  Yugen.java                  Main Mod entry point
  content/                    Items, liquids, statuses, units, blocks, tech tree
  world/blocks/               Custom building implementations
  entities/                   Custom entity/unit behavior
  systems/                    Shared gameplay simulations
  graphics/                   Custom effects/rendering
  ui/                         Custom interfaces
  util/                       Helpers

assets/
  sprites/blocks/             Block sprites
  sprites/items/              Item icons
  sprites/liquids/            Liquid icons
  sprites/units/              Unit sprites, weapons, parts
  sprites/effects/            Effect textures
  sprites/ui/                 Interface sprites
  sounds/                     Sound effects
  music/                      Music
  shaders/                    Shader sources
  bundles/                    Localization

.github/workflows/           Automated builds and releases
build.gradle.kts              Desktop and Android build configuration
mod.hjson                     Mod metadata
```

A `.gitkeep` file keeps an otherwise empty directory visible on GitHub. Delete that placeholder after adding your own files.

## Adding content and sprites

Define items in `YugenItems`, liquids in `YugenLiquids`, blocks in `YugenBlocks`, and units in `YugenUnitTypes`. Keep complicated behaviors in their own classes instead of putting them in the content registries. The tech tree loads last to permit referencing registered content.

Put sprite PNGs under `assets/sprites/` in the relevant category. Mindustry's atlas prefixes sprite regions with the internal mod name `yugen`. Verify region names and loading behavior in-game, especially when using nested asset folders.

No prototype mechanics or third-party artwork is included. Build the mod before adding new mechanics and use the in-game mod loader and logs for verification.
