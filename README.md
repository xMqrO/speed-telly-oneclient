# Speed Telly — OneClient 1.8.9

Unofficial Fabric port of [Speed Telly](https://github.com/DanielAtiasYT/speed-telly) 1.7.13 for OneClient 1.8.9 (Fabric Loader 0.20.1, Calamus Gen2 intermediary). No Fabric API, no Yarn.

The mod runs the original sprint → jump → bridge timing, with the settings screen, offset editor, presets, camera lock and credits restored.

## Using the menu

Open the menu with the `ST` button on the vanilla Controls screen, the configured menu key (`Right Shift` by default), or the Up Arrow in game for credits.

- **Main** — place direction, automatic block switching, queued miss, and the extra turn on the last block. Hover any option for a one-line explanation.
- **Normal telly bridge** — simpler placement without speed telly timing. Hold the main bridge key and walk forward looking at the edge; blocks place continuously at human pace (~4 clicks/sec). Toggle with the `Normal bridge` button on Main.
- **Clutch save** — hold the `C` key while falling with no block below within three blocks to look straight down and place blocks under your feet at human pace (~5 clicks/sec) until you land. Toggle-aware: only active while C is held and you're falling.
- **Super legit config** — turn `First jump: TELLY` on, `Speed pace: RELAXED` on, and `Normal bridge` ON. Relaxed stretches the entry sweep from three ticks to six, so the mouse turns half as fast and the clicks spread through the flight instead of bursting at the start. It falls back to the normal sweep on any jump where the slow sweep can't reach the landing edge.
- **Presets** — quick slots saved together in `config/speed-telly-presets.json`.
- **Configs** — named config files stored in the instance's `config/speed-telly/` folder. Save, load, and delete (with confirmation) in game.
- **Help** — keybinds and the basic sequence.
- **Credits** — authors and license.

Both presets and config files store the full setup, including the offset profile. Configs use the relative path `config/speed-telly`, so each instance keeps its own files.

## Layout

| Path | Contents |
| --- | --- |
| `src/main/java` | Original Forge source, MCP stable_20 names |
| `src/mixin/java` | Mixins written directly in intermediary names (no refmap) |
| `mappings/mcp-calamus.tiny` | Generated MCP stable_20 → Calamus Gen2 map |
| `tools/build.ps1` | Full build: compile, remap, package, verify |
| `tools/build_mappings.py` | Regenerates the tiny map from joined.srg + Calamus mappings |
| `tools/VerifyTool.java` | Checks every reference and mixin target against `client-intermediary.jar` |

## Requirements

- OneClient 1.8.9 instance (Fabric Loader 0.20.1, Calamus Gen2)
- JDK 8
- Forge `1.8.9-11.15.1.2318-1.8.9` `forgeBin` jar in the Gradle cache
- [tiny-remapper](https://github.com/FabricMC/tiny-remapper) 0.15.0 fat jar at `tools/lib/tiny-remapper-0.15.0-fat.jar` (run `tools/fetch-tiny-remapper.ps1`)
- Prism Launcher libraries: LWJGL 2.9.4+legacyfabric.15, Gson 2.10.1, Guava 17.0, Netty 4.0.23.Final, fabric-loader 0.20.1, log4j-api 2.19.0, JNA 5.17.0, sponge-mixin 0.17.5

## Build

```powershell
powershell -ExecutionPolicy Bypass -File tools\build.ps1
```

Output: `dist/SpeedTelly-<version>.jar` plus `dist/SHA256.txt`.

Optional parameters:

```powershell
tools\build.ps1 -Version "1.7.13+oneclient.2" `
  -InstanceDir "C:\path\to\instance" `
  -LibrariesDir "C:\path\to\libraries" `
  -ForgeBinKey "1.8.9-11.15.1.2318-1.8.9" `
  -RemapperJar "C:\path\to\tiny-remapper-0.15.0-fat.jar"
```

`JAVA8_HOME` overrides the default JDK path.

A successful run ends with:

```
LINK OK (<n> classes, <n> method refs, <n> field refs, 5 mixin targets)
```

## Install

Drop the built jar into `mods/`. Client-side only.

## How the port works

The original Forge source is compiled against MCP-named `forgeBin`, then remapped to intermediary with `tiny-remapper` and the generated map. Mixins live in a separate source set and are compiled directly against `client-intermediary.jar`, so annotation method names need no refmap.

Rebuild steps: `javac` (MCP) → `tiny-remapper` → `javac` mixins (intermediary) → package → verify.

## License

GPL-3.0-only. Original mod by DanielAtias; playtester GriGlow; security guardian aliaggah. See `LICENSE` and `NOTICE`.

This repository contains no Mojang code. `forgeBin` and `client-intermediary.jar` are build inputs from your own installation and are not redistributed here.
