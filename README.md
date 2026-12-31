# lightseeker

**English** | [日本語](README.ja.md)

![lightseeker](images/banner.png)

Lightseeker is a practice Mod for MCSR. It supports Java Edition 1.16.1.\
It is for practice only: don't install it in the instance you use for runs, and never use it in runs you submit.

## Requirements

- Minecraft Java Edition 1.16.1
- Fabric Loader 0.14.0 or later
- Fabric API is not required

Works alongside the usual MCSR Mods (SeedQueue, Atum, WorldPreview, Sodium, Lithium, Starlight, SpeedRunIGT and others).\
Features that read values from the integrated server only work in singleplayer.

## Installation

1. Download `lightseeker-<version>.jar` from [Releases](../../releases).
2. Put it in the `mods` folder of your practice instance.

## Settings

Open **Options → lightseeker** (the button at the top right).\
Keys for each feature are set in the Mod's settings under **Controls → Key bindings**.\
The Mod's text can be shown in English or Japanese (**Controls → Language**).

## Features

### Arcsight
- Predicted trajectories before you throw or shoot. Supports ender pearls, bows, crossbows, potions and more.
- Landing area including random spread, the entity you will hit, and horizontal distance
- Where an ender pearl will teleport you
- The actual path of a projectile after it is thrown
- Pearl hang: the render distance needed to stop a pearl, and to release it

### Mob Aura
- Mob health and invulnerability after being hit
- Piglin bartering: anger and its cause, gold left, and time until bartering ends

### Spawner ESP
- Spawn efficiency and seconds until the next spawn
- Preemptive navigation aids: spawners and chests in view, shown alongside the F3 pie chart
- Baseline calibration: measures the pie chart values for your own PC and settings in a dedicated world

### OmniHUD
- Hidden saturation, exhaustion and fire duration
- Invulnerability after being hit
- Attack charge, critical/sprint/sweep and distance to the target
- Ticks left to break a block

### Boat Ninja
- Switch between normal and boat measuring
- Sync status, boat angle check, stronghold certainty and correction count
- Adjustable time until a thrown eye of ender drops (breaks)
- Precise facing angle display

### SaveQueue
- Real-time save and load inside the world

### Tweakego
- Ghost items and ghost blocks
- One Cycle bed explosion timing
- Fire height, water and lava transparency
- Game speed (slow motion)
- Volume per sound effect

### SeedPicker
- Finds a seed that matches your conditions, creates the world and lets you play it
- Overworld: village, buried treasure, shipwreck, desert pyramid, ruined portal (iron, food, ravines, lava lakes and more)
- Nether: bastion type and variants, guaranteed barter results, fortress distance, biomes
- End: dragon direction, zero cycle tower height, spawn terrain
- **Vanilla** mode searches vanilla seeds. **Custom** mode uses a separate seed per dimension and adjusts loot and terrain to match your conditions
- "Play next seed" key to move to the next matching seed

### Pacemaker
- Practice goals: choose a segment (start → goal), success rate or average time targets, and failure conditions, with progress on screen
- Route display: the path you took, shown as a line
- Practice log: split times for each run, replaying the same seed, and practicing from a split point (rewinds your position and the world; works for your last 20 full runs)

## Where data is stored

| What | Path |
|---|---|
| Settings | `.minecraft/config/mcsrpractice.properties` |
| SeedPicker conditions and seeds | `.minecraft/config/mcsrpractice/seedpicker/` |
| Practice goals | `.minecraft/mcsrpractice/missions.properties` |
| Practice log | `.minecraft/mcsrpractice/runs/` |

## Building from source

JDK 17 or later is needed to run Gradle. The Mod itself targets Java 8.

```sh
./gradlew build
```

The jar is written to `build/libs/`.

## License

[MIT](LICENSE) © Acedia0331

The Gradle Wrapper files (`gradlew`, `gradlew.bat`, `gradle/wrapper/`) are part of Gradle and distributed under the Apache License 2.0.
