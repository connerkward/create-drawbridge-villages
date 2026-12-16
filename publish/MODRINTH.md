# Modrinth listing: Create: Drawbridge Villages

Field values for the project and version forms (the upload script reads `publish.json`).

## Project
- Title: Create: Drawbridge Villages
- Slug: `create-drawbridge-villages`
- Summary: A working Create drawbridge, plain or fortified, across the river of a river town, powered by the watermill on the bank. Add-on to River and Canal Villages and Create: WaterWheel Villages.
- Project type: mod; categories: worldgen; environment: client optional, server required
- License: MIT. Source: https://github.com/connerkward/create-drawbridge-villages

## Description

A river town with a drawbridge that really lifts.

**Create: Drawbridge Villages** lets river towns from River and Canal Villages build a Create drawbridge across their river at the centre street. The bridge is powered by the large water wheel of the watermill on the bank, and the mod wires up its Create bearings and gearshifts when the town is built.

## Features
- **Plain or fortified.** Both kinds of drawbridge.
- **Powered by the river.** The wheel from [Create: WaterWheel Villages](https://modrinth.com/mod/create-waterwheel-villages) turns the drawbridge; no redstone clock needed.
- **Falls back to stone.** With this mod off, or the config switched off, a river town gets a fixed stone bridge instead.
- **Old worlds load.** The bridge piece keeps its id `tradewind_canal_villages:drawbridge`.

## Requirements
- Minecraft 1.21.1, NeoForge.
- [Create](https://modrinth.com/mod/create) 6.0 or newer.
- [Lithostitched](https://modrinth.com/mod/lithostitched) 1.8 or newer.
- [Tradewind Lib](https://modrinth.com/mod/tradewind-lib) 0.3.0 or newer.
- [River and Canal Villages](https://modrinth.com/mod/river-and-canal-villages) 0.6.0 or newer.
- [Create: WaterWheel Villages](https://modrinth.com/mod/create-waterwheel-villages) 1.0.0 or newer.
- Install on the server (and on a client that joins a singleplayer world). New chunks only.

## Config
`config/tradewind_drawbridge_villages-common.toml`
- `drawbridge` (default `true`): let generated river towns build a Create drawbridge; `false` gives them a fixed stone bridge.

## Good to know
- The bridge geometry stays in River and Canal Villages (shared with its stone, covered and timber bridges); this mod switches the Create kinds on and runs the Create commissioning.
- Split out of River and Canal Villages 0.4.0; the `drawbridge` key moved here with its name.
