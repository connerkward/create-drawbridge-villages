# Create: Drawbridge Villages

The Create drawbridge (plain or fortified) across a river town's river, split out of canal-towns 0.5.0. Needs canal-towns, Create and Create: WaterWheel Villages. Mod id `tradewind_drawbridge_villages`.

The bridge geometry stays in canal-towns (`DrawbridgePiece`, shared with the stone, covered, Ponte and timber bridges; piece id `tradewind_canal_villages:drawbridge`). This mod switches the Create kinds on (`TownAddons.registerDrawbridges`) and runs the run-time commissioning of the bearings and gearshifts (`DrawbridgeLink`). Config `drawbridge` (true). Without it every river town gets a stone bridge.

## Building

JDK 21. Put the jars of the two host mods in `libs/` (not tracked): `canal-towns-neoforge-1.21.1-0.6.0.jar` (River and Canal Villages) and `tradewind-lib-neoforge-1.21.1-0.3.0.jar` (Tradewind Lib), both from Modrinth. Then `./gw build` (or `./gradlew build`); the jar lands in `build/libs/`.

MIT licence. Source: https://github.com/connerkward/create-drawbridge-villages
