# PvP Addon

A Minecraft 1.21.11 Meteor Client addon project.

## Current status

- Registers a custom **PvP** category in Meteor.
- Adds a **PvP Base** module that can be toggled from the Meteor GUI.
- Uses Java 21 and Fabric Loom.
- The starter module intentionally does not automate combat yet. PvP features will be added only after the relevant Meteor API and Minecraft intermediary mappings are verified.

## Build

Run in PowerShell:

```powershell
.\gradlew.bat clean build
```

The remapped addon JAR is produced in `build\libs\`.

## Install

Put the remapped JAR in the Minecraft 1.21.11 Fabric `mods` folder alongside the matching Meteor Client JAR.

## Technical rule

Minecraft classes, fields and methods must use verified 1.21.11 intermediary names in this project. Do not guess mapping IDs.
