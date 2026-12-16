# Changelog

Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Jar name: `create-drawbridge-villages-neoforge-1.21.1-<version>.jar`.

## [1.0.3]

### Added
- `razedDrawbridge` (default true): in a razed river town the drawbridge is built as a ruin of itself: charred, collapsed to stumps by the water, no leaf, no working parts. With it off the town keeps its intact, working drawbridge even when razed. Needs Tradewind Lib 0.5.0 and River and Canal Villages 0.7.2.

## [1.0.2]

### Changed
- Needs Tradewind Lib 0.4.0 (its mod id is now `tradewind_lib`) and River and Canal Villages 0.7.1. Built and tested against both.

## [1.0.1]

First public release. Split out of River and Canal Villages (then Tradewind: Canal Towns) 0.4.0 into its own mod; mod id `tradewind_drawbridge_villages`.

### Added
- Create drawbridge (plain or fortified) across a river town's river, enabled through River and Canal Villages' drawbridge hook; run-time commissioning of the bridge's Create bearings and gearshifts.
- The bridge piece `tradewind_canal_villages:drawbridge` keeps its id so worlds saved before the split load.
- Config `config/tradewind_drawbridge_villages-common.toml`: `drawbridge` (true).

### Notes
- Requires Create, Lithostitched, Tradewind Lib, River and Canal Villages and Create: WaterWheel Villages.
- The build no longer tracks build output in the source repository.
