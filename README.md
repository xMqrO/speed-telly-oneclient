# Speed Telly — OneClient 1.8.9

Unofficial Fabric port of [Speed Telly](https://github.com/DanielAtiasYT/speed-telly) 1.7.13 for OneClient 1.8.9 (Fabric Loader 0.20.1, Calamus Gen2 intermediary). No Fabric API, no Yarn.

The mod runs the original sprint → jump → bridge timing, with the settings screen, offset editor, presets, camera lock and credits restored.

## Using the menu

Open the menu with the `ST` button on the vanilla Controls screen, the configured menu key (`Right Shift` by default), or the Up Arrow in game for credits.

- **Main** — place direction, automatic block switching, queued miss, and the extra turn on the last block. Hover any option for a one-line explanation.
- **Clutch save** — hold the `C` key while falling with a block below within reach to aim smoothly at its face and place blocks under your feet at human pace (~5 clicks/sec) until you land. Only active while C is held and you're falling.
- **Normal telly** — really slow speed telly. Entry sweep takes 15 ticks instead of 3, so the camera turns slowly and the clicks spread through the flight. Toggle with the `Normal telly` button on Main.
- **Super legit config** — turn `First jump: TELLY` on, `Speed pace: RELAXED` on, and `Normal telly` ON. Relaxed stretches the entry sweep to 6 ticks; Normal telly stretches it to 15 ticks. Both fall back per jump if the slow sweep can't reach the landing edge.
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
