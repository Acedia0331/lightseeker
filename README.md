# lightseeker

**English** | [日本語](README.ja.md)

A practice-only Fabric mod for Minecraft Java Edition 1.16.1 speedrunning (MCSR).
It shows game internals you normally can't see, so you can check your timing, aim and routing while you practice.

> [!WARNING]
> **For practice only. Never use this mod in runs you submit.**
> Install it only in a dedicated practice instance, and don't share its `mods` folder with the instance you use for runs.

## Requirements

- Minecraft Java Edition 1.16.1
- Fabric Loader 0.14.0 or later
- Fabric API is **not** required

Works alongside the usual MCSR mods (SeedQueue, Atum, WorldPreview, Sodium, Lithium, Starlight, SpeedRunIGT and others).
Many features read the integrated server, so they only work in singleplayer.

## Installation

1. Download `lightseeker-<version>.jar` from [Releases](../../releases).
2. Put it in the `mods` folder of your practice instance.

## Settings

Open **Options → lightseeker** (the button at the top right), or bind a key to **Open settings**.
Keys for each feature are set in the mod's settings under **Controls → Key bindings**.
The mod's text can be shown in English or Japanese (**Controls → Language**).
No keys are bound by default.

## Features

### Arcsight — trajectories
- Predicted trajectories before you throw or shoot: ender pearls, bows and crossbows by default; potions, snowballs, eggs, tridents, fishing rods and XP bottles can be turned on
- Landing area including random spread, the entity you will hit, and horizontal distance
- Where an ender pearl will teleport you
- The actual path of a projectile after it is thrown
- Pearl hang status, and how far to raise render distance to release it

### Mob Aura
- Mob invulnerability after being hit
- Piglin bartering: anger and its cause, and time until each barter drops

### Spawner ESP
- Spawner state (active, full, too far) and seconds until the next spawn
- Preemptive navigation aids: spawners and chests in view, shown alongside the F3 pie chart
- Baseline calibration: measures the pie chart values for your own PC and settings in a dedicated world

### OmniHUD
- Hidden saturation, exhaustion and fire duration
- Invulnerability after being hit
- Attack charge, critical/sprint/sweep and distance to the target
- Ticks left to break a block

### Boat Ninja — stronghold finding
- Normal or boat measuring, with matching Ninjabrain Bot settings
- Sync status, boat angle check, stronghold certainty and correction count
- Adjustable time until a thrown eye of ender drops or breaks
- Precise facing angle

### SaveQueue
- Quick save and quick load of the current state (blocks, entities, optionally other dimensions and the IGT timer)

### Tweakego
- Ghost items and ghost blocks
- One Cycle bed explosion timing
- Fire height, water and lava transparency
- Game speed (slow motion)
- Volume per sound effect

### SeedPicker
- Finds a seed that matches your conditions, creates the world and lets you play it
- Overworld: village, buried treasure, shipwreck, desert pyramid, ruined portal (iron, food, ravines, lava lakes and more)
- Nether: bastion type and ramparts, guaranteed barter results, fortress distance, biomes
- End: dragon direction, zero cycle tower height, spawn terrain
- **Vanilla** mode searches vanilla seeds. **Custom** mode uses a separate seed per dimension and adjusts loot and terrain to match your conditions
- "Play next seed" key to move straight to the next matching seed

### Pacemaker
- Practice goals: choose a segment (start → goal), success rate or average time targets, and failure conditions, with progress on screen
- Route display: the path you took, shown as a line
- Practice log: split times for each run, replaying the same seed, and practicing from a split point (position, inventory and nearby blocks are restored; the last 20 full runs are kept)

## Where data is stored

| What | Path |
|---|---|
| Settings | `.minecraft/config/mcsrpractice.properties` |
| SeedPicker conditions and seeds | `.minecraft/config/mcsrpractice/seedpicker/` |
| Practice goals | `.minecraft/mcsrpractice/missions.properties` |
| Practice log | `.minecraft/mcsrpractice/runs/` |

## Building from source

JDK 17 or later is needed to run Gradle. The mod itself targets Java 8.

```sh
./gradlew build
```

The jar is written to `build/libs/`.

## License

[MIT](LICENSE) © あせでぃあ

The Gradle Wrapper files (`gradlew`, `gradlew.bat`, `gradle/wrapper/`) are part of Gradle and distributed under the Apache License 2.0.
