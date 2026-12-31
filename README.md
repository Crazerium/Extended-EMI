# Extended EMI

[![Build](https://github.com/Crazerium/Extended-EMI/actions/workflows/build.yml/badge.svg?branch=crazerium-1.20.1)](https://github.com/Crazerium/Extended-EMI/actions/workflows/build.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

Extended EMI is Crazerium’s independent fork of [EMI](https://github.com/emilyploszaj/emi) for **GregTech Odyssey 0.5.6** on **Minecraft 1.20.1 Forge**. It builds on the [GTO fork](https://github.com/GregTech-Odyssey/emi) and supports both Normal and Expert with the same JAR.

For the current GregTech Odyssey modpack, see [EMI-gto](https://github.com/GregTech-Odyssey/EMI-gto).

## Install

Download the Forge mod from [Releases](https://github.com/Crazerium/Extended-EMI/releases) or [build it locally](#build-and-run). Replace the previous EMI JAR in `mods/`. Install only one EMI build per instance. The `-api.jar` and `-sources.jar` files are for developers.

## Workbench autocrafting

Open a crafting table and click **?** next to your bookmarks. The interactive guide walks you through crafting two ULV motors and using a saved motor recipe to make a conveyor. Both lessons use materials from your inventory.

| Action | Control |
| --- | --- |
| Remember a component recipe for future recipe trees | Click the heart on the recipe |
| Save the recipe tree as a bookmark group | Ctrl + left-click the recipe’s **+** |
| Enable the crafting chain | Right-click the four dots on the group |
| Review materials and shortages | Hover over the group handle |
| Craft the full order | Hover over the group and press **Shift + C** |
| Craft only what is missing | Hover over the group and press **Ctrl + Shift + C** |

## Planning and AE2

Use the production planner to break down a recipe into materials and intermediate steps. When a GregTech ingredient has several alternatives, your choice in the recipe tree carries over to AE2 pattern encoding.

For GTO recipes with reusable catalysts such as lenses, click **+** to leave catalysts out of the pattern. **Shift + click** includes them as items. **Ctrl + click** uses a virtual item provider for the catalysts.

## Reporting issues

[Open an issue](https://github.com/Crazerium/Extended-EMI/issues/new/choose) with your EMI version, GTO edition (Normal or Expert), steps to reproduce, and whether you were playing in singleplayer or on a server. For recipe issues, include the recipe ID and the item you selected.

## Build and run

This branch is a Forge-only mod for Minecraft 1.20.1. It uses Java 21, ForgeGradle 6, and Mojang official mappings. The bytecode target remains Java 17 for the Mixin version bundled with Forge 1.20.1.

All Java sources and resources are in `src/main/java` and `src/main/resources`.

```sh
./gradlew build
./gradlew runClient
./gradlew runServer
```

On Windows, use `.\gradlew.bat` in place of `./gradlew`. Set `JAVA_HOME` to a Java 21 JDK.
Build output is in `build/libs/`: the reobfuscated Forge mod, its API jar, and its sources jar.
JEI is optional at runtime; install the matching Forge JEI jar in `run/mods` to test JEI integration.

## Developers

Run `./gradlew publishToMavenLocal` from this checkout to use the fork in another ForgeGradle project. In that project, add the local repository and these dependencies.

```gradle
repositories {
    mavenLocal()
}

dependencies {
    compileOnly fg.deobf("dev.emi:emi-forge:${emi_version}:api")
    runtimeOnly fg.deobf("dev.emi:emi-forge:${emi_version}")
}
```

`emi_version` is the Maven version, for example `1.1.24-crazer.15+1.20.1` for a release or `1.1.24-crazer.15-SNAPSHOT+1.20.1` for a development build. The development version is the default. Set `RELEASE=true` in your environment for a release build.

Enable Mixin refmap remapping in your ForgeGradle client run:

```gradle
minecraft {
    runs {
        client {
            property 'mixin.env.remapRefMap', 'true'
            property 'mixin.env.refMapRemappingFile', "${projectDir}/build/createSrgToMcp/output.srg"
        }
    }
}
```
