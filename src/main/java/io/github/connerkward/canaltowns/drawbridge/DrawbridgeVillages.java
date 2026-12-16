package io.github.connerkward.canaltowns.drawbridge;

import io.github.connerkward.tradewindlib.TownAddons;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Create: Drawbridge Villages, split out of canal-towns. Switches the Create drawbridge on for generated river towns (the bridge
 * geometry stays in canal-towns' DrawbridgePiece, shared with the stone, covered, Ponte and timber bridges, which all use it;
 * {@code tradewind_canal_villages:drawbridge} keeps its id) and owns the run-time commissioning of each bridge's Create bearings
 * ({@link DrawbridgeLink}). Needs Create and the watermill of Create: WaterWheel Villages. Config key moved here with its name: drawbridge.
 */
@Mod(DrawbridgeVillages.MODID)
public final class DrawbridgeVillages {
    public static final String MODID = "tradewind_drawbridge_villages";

    static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue DRAWBRIDGE_ON = B
            .comment("Let generated river towns build a Create drawbridge (plain or fortified) across the river at the centre street, powered",
                     "by a large-water-wheel watermill on the bank (needs Create). false = their bridge is a fixed stone one instead.")
            .define("drawbridge", true);
    public static final ModConfigSpec.BooleanValue RAZED = B
            .comment("Razed towns (Tradewind Lib): false = a razed river town keeps its working drawbridge intact.",
                     "true = in a razed town the drawbridge is built as a ruin of itself (charred, collapsed, no leaf, no Create parts).")
            .define("razedDrawbridge", true);
    static final ModConfigSpec SPEC = B.build();

    public DrawbridgeVillages(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, SPEC);
        TownAddons.registerDrawbridges(DRAWBRIDGE_ON::get);
        TownAddons.registerDrawbridgeRazed(RAZED::get);
        NeoForge.EVENT_BUS.register(DrawbridgeLink.class);
    }
}
