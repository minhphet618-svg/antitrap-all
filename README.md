# TimBaseAntoan

A Fabric addon for Meteor Client, targeting **Minecraft 1.21.11**.

## Current module

### Base Scout

- Outlines the chunk you are currently standing in.
- Reports the chunk coordinates and the number of block entities when you enter a different chunk.
- Displays a simple LOW / MEDIUM / HIGH heuristic based only on that count.

**Important:** This is an early scouting aid, not a guarantee that a location is hidden from Chunk Finder, ChunkV2, ESP, server plugins, or other detection tools. A low block-entity count does not prove a chunk is safe. Server-side tools may inspect data that this client cannot see.

## Requirements

- Minecraft 1.21.11
- Fabric Loader
- Meteor Client for Minecraft 1.21.11
- Java 21

## Build

Run:

```bash
./gradlew build
```

The addon JAR is created in `build/libs/`.

## Install

Place the built `timbaseantoan-*.jar` in the same Minecraft instance's `mods` folder as Fabric and the matching Meteor Client build.
