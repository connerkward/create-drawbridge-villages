package io.github.connerkward.canaltowns.drawbridge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.connerkward.canaltowns.CanalTowns;
import io.github.connerkward.canaltowns.DrawbridgePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Run-time commissioning of a generated drawbridge ({@link DrawbridgePiece} places blocks only). Once per bridge, when every
 * chunk of the leaf, winch and landing is loaded and the watermill turns the gearshift:
 * <ol>
 *   <li>the sequenced gearshift gets its program (turn 90, wait for the next pulse, turn back), the turn direction chosen from the
 *       gearshift's real speed sign so the leaf RISES: the bearing turns right-handed about its facing by {@code speed}; the leaf
 *       (pointing {@code r} from the hinge) rises when that rotation vector equals {@code r x up};</li>
 *   <li>one super glue box over the leaf (a bearing moves only glued blocks);</li>
 *   <li>the bearing is told to assemble ({@code QueueAssembly}), as the windmill bearings are;</li>
 *   <li>the record goes into {@code <world>/data/caravanroads_drawbridges.json} and Caravan Roads' operator is reloaded, so a boat
 *       with a rider in the channel opens it.</li>
 * </ol>
 * Done bridges are persisted ({@code canaltowns_bridges}); a start chunk loads again later and is skipped.
 */
public final class DrawbridgeLink {
    private DrawbridgeLink() {}

    private static final net.minecraft.resources.ResourceKey<Structure> TOWN =
            net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE, CanalTowns.id("canal_town"));
    private static final Map<String, DrawbridgePiece> PENDING = new LinkedHashMap<>();
    private static final Map<String, Long> SINCE = new java.util.HashMap<>();
    private static final Map<String, Long> ASSEMBLING = new java.util.HashMap<>();
    private static int tick;
    /** Every drawbridge whose start chunk has loaded (for the villager-crossing watch). */
    private static final Map<String, DrawbridgePiece> ACTIVE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final boolean WATCH = Boolean.getBoolean("canaltowns.watch");
    private static final Map<java.util.UUID, Integer> BANK = new java.util.HashMap<>();
    private static final Map<String, int[]> CROSSINGS = new java.util.HashMap<>();   // id -> {crossings, deckSamples, samples}

    /** Test instrumentation (-Dcanaltowns.watch=true): villagers seen on each bank and on the deck, and bank changes (crossings). */
    @SubscribeEvent
    public static void onWatch(ServerTickEvent.Post e) {
        if (!WATCH || ACTIVE.isEmpty() || e.getServer().getTickCount() % 20 != 0) return;
        ServerLevel level = e.getServer().overworld();
        for (var en : ACTIVE.entrySet()) {
            DrawbridgePiece d = en.getValue();
            int[] st = CROSSINGS.computeIfAbsent(en.getKey(), k -> new int[4]);
            int w = d.w();
            BlockPos c = d.at(0, w + 1, (d.q + d.vfm) / 2);
            AABB area = new AABB(c).inflate(110, 30, 110);
            int near = 0, far = 0, deck = 0;
            for (var v : level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, area)) {
                int u = d.site.u(v.getBlockX(), v.getBlockZ()), vv = d.site.v(v.getBlockX(), v.getBlockZ());
                boolean onDeck = Math.abs(u) <= DrawbridgePiece.HALF && vv > d.vfm && vv < d.q && v.getY() >= w + 3 && v.getY() < w + 9;
                int bank = vv >= d.q ? 1 : vv <= d.vfm ? 2 : 0;
                if (onDeck) deck++;
                if (bank == 1) near++; else if (bank == 2) far++;
                if (bank != 0) {
                    Integer last = BANK.put(v.getUUID(), bank);
                    if (last != null && last != bank) {
                        st[0]++;
                        CanalTowns.LOG.info("[canaltowns] watch {}: villager {} crossed {} -> {} (crossing #{})", en.getKey(), v.getUUID().toString().substring(0, 8),
                                last == 1 ? "town bank" : "far bank", bank == 1 ? "town bank" : "far bank", st[0]);
                    }
                }
            }
            st[1] += deck; st[2]++; st[3] = Math.max(st[3], deck);
            if (st[2] % 60 == 1) CanalTowns.LOG.info("[canaltowns] watch {}: villagers town bank {}, far bank {}, on deck {}; crossings so far {} (day {}, deck samples {} of {})",
                    en.getKey(), near, far, deck, st[0], level.getDayTime() / 24000, st[1], st[2]);
        }
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        if (!(e.getChunk() instanceof LevelChunk chunk)) return;
        for (Map.Entry<Structure, StructureStart> en : chunk.getAllStarts().entrySet()) {
            StructureStart start = en.getValue();
            if (!start.isValid() || !start.getChunkPos().equals(chunk.getPos())) continue;
            var key = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getResourceKey(en.getKey());
            if (key.isEmpty() || !key.get().equals(TOWN)) continue;
            for (StructurePiece p : start.getPieces()) {
                if (!(p instanceof DrawbridgePiece d)) continue;
                String id = id(d);
                ACTIVE.put(id, d);
                if (d.leaves() == 0) continue;                         // fixed bridges: nothing to commission
                synchronized (PENDING) { if (!done(level).ids.contains(id)) PENDING.putIfAbsent(id, d); }
            }
        }
    }

    static String id(DrawbridgePiece d) { return "canaltown-" + d.bearing(0).getX() + "_" + d.bearing(0).getZ(); }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        if (++tick % 40 != 0) return;
        List<Map.Entry<String, DrawbridgePiece>> work;
        synchronized (PENDING) { if (PENDING.isEmpty()) return; work = new ArrayList<>(PENDING.entrySet()); }
        ServerLevel level = e.getServer().overworld();
        for (var en : work) {
            try {
                if (commission(level, en.getKey(), en.getValue())) {
                    synchronized (PENDING) { PENDING.remove(en.getKey()); }
                }
            } catch (RuntimeException | ReflectiveOperationException ex) {
                CanalTowns.LOG.warn("[canaltowns] drawbridge {}: commissioning failed: {}", en.getKey(), ex.toString());
                synchronized (PENDING) { PENDING.remove(en.getKey()); }
            }
        }
    }

    /** True when finished (or abandoned), false to try again on a later tick. */
    private static boolean commission(ServerLevel level, String id, DrawbridgePiece d) throws ReflectiveOperationException {
        int w = d.w(), D = d.deckY();
        var bb = d.getBoundingBox();
        for (int cx = bb.minX() >> 4; cx <= bb.maxX() >> 4; cx++) for (int cz = bb.minZ() >> 4; cz <= bb.maxZ() >> 4; cz++)
            if (!level.hasChunk(cx, cz)) return false;
        int n = d.leaves();
        BlockEntity[] gsBe = new BlockEntity[n], brBe = new BlockEntity[n];
        float[] speed = new float[n];
        for (int i = 0; i < n; i++) {
            gsBe[i] = level.getBlockEntity(d.gearshift(i)); brBe[i] = level.getBlockEntity(d.bearing(i));
            if (gsBe[i] == null || brBe[i] == null) return false;
            speed[i] = speed(gsBe[i]);
        }
        long now = level.getGameTime();
        SINCE.putIfAbsent(id, now);
        boolean still = false;
        for (float sp : speed) still |= Math.abs(sp) < 0.5f;
        if (still) {
            if ((now - SINCE.get(id)) % 2400 < 40) CanalTowns.LOG.info("[canaltowns] drawbridge {}: gearshift speeds {} (the watermill is not turning yet)", id, java.util.Arrays.toString(speed));
            return false;
        }
        Direction f = d.bearingFacing();
        for (int i = 0; i < n; i++) {
            // program: the modifier that turns this leaf up. The bearing turns right-handed about its facing at the shaft speed;
            // the leaf, pointing r from its hinge, rises when that rotation vector is r x up.
            // Create turns a bearing facing the NEGATIVE direction of its axis (north, west) the other way round
            // (MechanicalBearingBlockEntity#getAngularSpeed negates it), so the rotation is about the POSITIVE axis vector.
            Direction r = d.toLeafEnd(i);
            int sigma = (-r.getStepZ()) * Math.abs(f.getStepX()) + r.getStepX() * Math.abs(f.getStepZ());
            String up = (int) Math.signum(speed[i]) == sigma ? "FORWARD" : "BACK", down = up.equals("FORWARD") ? "BACK" : "FORWARD";
            merge(level, gsBe[i], "{Instructions:[{Type:\"TURN_ANGLE\",Modifier:\"" + up + "\",Value:90},{Type:\"AWAIT\",Modifier:\"FORWARD\",Value:0},"
                    + "{Type:\"TURN_ANGLE\",Modifier:\"" + down + "\",Value:90},{Type:\"END\",Modifier:\"FORWARD\",Value:0}],"
                    + "InstructionIndex:-1,InstructionDuration:-1}");
            // one glue box over the leaf (a bearing moves only glued blocks)
            double[] gb = ensureGlue(level, d, i);
            double sx = gb[0], sz = gb[1], cx = gb[2], cz = gb[3];
            merge(level, brBe[i], "{QueueAssembly:1b}");
            CanalTowns.LOG.info("[canaltowns] drawbridge {}: leaf {} commissioned: bearing {} facing {}, gearshift {} speed {} -> up = {}, {} rows, glue box {}x{} at {} {} {}",
                    id, i, d.bearing(i).toShortString(), f, d.gearshift(i).toShortString(), speed[i], up, d.leafRows(i), sx, sz, cx, (double) D, cz);
        }
        writeRecord(level, id, d);
        done(level).ids.add(id);
        done(level).setDirty();
        return true;
    }

    /** One super glue box over leaf i's deck row (a bearing moves only glued blocks), unless one is already there. {sx, sz, cx, cz}. */
    private static double[] ensureGlue(ServerLevel level, DrawbridgePiece d, int i) {
        int D = d.deckY();
        EntityType<?> glue = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("create:super_glue"));
        int ra = d.hinge(i), rb = d.farRow(i, d.leafRows(i) - 1);
        BlockPos c1 = d.at(-DrawbridgePiece.HALF, D, ra), c2 = d.at(DrawbridgePiece.HALF, D, rb);
        int x0 = Math.min(c1.getX(), c2.getX()), x1 = Math.max(c1.getX(), c2.getX()), z0 = Math.min(c1.getZ(), c2.getZ()), z1 = Math.max(c1.getZ(), c2.getZ());
        double sx = x1 - x0 + 1, sz = z1 - z0 + 1, cx = (x0 + x1 + 1) / 2.0, cz = (z0 + z1 + 1) / 2.0;
        AABB box = new AABB(x0, D, z0, x1 + 1, D + 1, z1 + 1);
        if (level.getEntities((Entity) null, box.deflate(0.2), en -> en.getType() == glue).isEmpty()) {
            CompoundTag tag = TagParserSafe.parse("{id:\"create:super_glue\",From:[" + (-sx / 2) + "d,0.0d," + (-sz / 2) + "d],To:["
                    + (sx / 2) + "d,1.0d," + (sz / 2) + "d]}");
            Entity ent = EntityType.create(tag, level).orElseThrow(() -> new IllegalStateException("super glue did not load"));
            ent.moveTo(cx, (double) D, cz);
            level.addFreshEntity(ent);
        }
        return new double[]{sx, sz, cx, cz};
    }

    // ---- recovery of a stranded leaf ----
    private static final Map<String, Long> STRANDED = new HashMap<>();       // "<id>#<leaf>" -> game time first seen neither closed nor open, bearing idle

    /**
     * A leaf the blocks show neither closed (deck block at its middle) nor open (block over the hinge row) while its bearing is not
     * running, or runs without a contraption entity, for 10 s: the swing was cut off (server stopped mid-swing, a chunk unloaded and
     * lost the entity) and nothing will finish it. Snap it to CLOSED: drop any orphan contraption, put the deck blocks back, reset the
     * gearshift program to its start (so the next pulse opens) and queue the bearing's assembly again. Caravan Roads then reads CLOSED.
     */
    @SubscribeEvent
    public static void onStrandedWatch(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % 20 != 7 || ACTIVE.isEmpty()) return;
        ServerLevel level = e.getServer().overworld();
        long now = level.getGameTime();
        for (var en : ACTIVE.entrySet()) {
            DrawbridgePiece d = en.getValue();
            if (d.leaves() == 0 || !done(level).ids.contains(en.getKey())) continue;
            try {
                for (int i = 0; i < d.leaves(); i++) watchLeaf(level, en.getKey(), d, i, now);
            } catch (RuntimeException | ReflectiveOperationException ex) {
                CanalTowns.LOG.warn("[canaltowns] drawbridge {}: stranded-leaf check failed: {}", en.getKey(), ex.toString());
            }
        }
    }

    private static void watchLeaf(ServerLevel level, String id, DrawbridgePiece d, int i, long now) throws ReflectiveOperationException {
        int D = d.deckY();
        BlockPos closed = d.at(0, D, d.farRow(i, d.leafRows(i) / 2)), open = d.at(0, D + 3, d.hinge(i));
        BlockPos br = d.bearing(i), gs = d.gearshift(i);
        for (BlockPos p : new BlockPos[]{closed, open, br, gs}) if (!level.isLoaded(p)) return;
        String key = id + "#" + i;
        if (!level.getBlockState(closed).isAir() || !level.getBlockState(open).isAir()) { STRANDED.remove(key); return; }
        BlockEntity bearing = level.getBlockEntity(br), shift = level.getBlockEntity(gs);
        if (bearing == null || shift == null) return;
        boolean running = bearing.saveWithFullMetadata(level.registryAccess()).getBoolean("Running");
        AABB zone = swingZone(d, i);
        EntityType<?> contraption = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("create:stationary_contraption"));
        var entities = level.getEntities((Entity) null, zone, en -> en.getType() == contraption);
        if (running && !entities.isEmpty()) { STRANDED.remove(key); return; }       // really swinging: it will finish
        if (Math.abs(speed(shift)) < 0.5f) { STRANDED.remove(key); return; }        // the wheel is still: nothing moves it, nothing is wrong yet
        long since = STRANDED.computeIfAbsent(key, k -> now);
        if (now - since < 200) return;
        STRANDED.remove(key);
        for (Entity en : entities) en.discard();
        d.restoreLeaf(level, i);
        merge(level, shift, "{InstructionIndex:-1,InstructionDuration:-1,Timer:0}");
        ensureGlue(level, d, i);
        merge(level, bearing, "{QueueAssembly:1b}");
        BlockState gb = level.getBlockState(gs);
        level.sendBlockUpdated(gs, gb, gb, 3);
        CanalTowns.LOG.info("[canaltowns] drawbridge {}: leaf {} was stranded (blocks neither closed nor open, bearing running {}, {} contraption entities): snapped to CLOSED, program reset",
                id, i, running, entities.size());
    }

    /** The space leaf i sweeps, from the deck row down a block and up its own length. */
    private static AABB swingZone(DrawbridgePiece d, int i) {
        int D = d.deckY();
        BlockPos a = d.at(-DrawbridgePiece.HALF - 1, D - 2, d.hinge(i)), b = d.at(DrawbridgePiece.HALF + 1, D + d.leafRows(i) + 2, d.farRow(i, d.leafRows(i) - 1));
        return new AABB(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()) + 1, b.getY(), Math.max(a.getZ(), b.getZ()) + 1);
    }

    private static final class TagParserSafe {
        static CompoundTag parse(String s) {
            try { return TagParser.parseTag(s); } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) { throw new IllegalArgumentException(e); }
        }
    }

    private static void merge(ServerLevel level, BlockEntity be, String snbt) {
        HolderLookup.Provider reg = level.registryAccess();
        CompoundTag tag = be.saveWithFullMetadata(reg);
        tag.merge(TagParserSafe.parse(snbt));
        be.loadWithComponents(tag, reg);
        be.setChanged();
        BlockState s = be.getBlockState();
        level.sendBlockUpdated(be.getBlockPos(), s, s, 3);
    }

    private static float speed(BlockEntity be) {
        try {
            Method m = be.getClass().getMethod("getSpeed");
            return ((Number) m.invoke(be)).floatValue();
        } catch (ReflectiveOperationException e) { return 0f; }
    }

    // ---- caravanroads_drawbridges.json ----
    private static void writeRecord(ServerLevel level, String id, DrawbridgePiece d) throws ReflectiveOperationException {
        int w = d.w(), D = d.deckY(), q = d.q, vfm = d.vfm, c0 = Integer.MIN_VALUE, c1 = Integer.MAX_VALUE;
        for (int i = 0; i < d.leaves(); i++) {          // the rows both leaves cover (v of the hinge .. v of the free end)
            c0 = Math.max(c0, Math.max(d.hinge(i), d.farRow(i, d.leafRows(i) - 1)));
            c1 = Math.min(c1, Math.min(d.hinge(i), d.farRow(i, d.leafRows(i) - 1)));
        }
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        JsonArray pulse = new JsonArray(), closed = new JsonArray(), open = new JsonArray();
        for (int i = 0; i < d.leaves(); i++) {
            pulse.add(pos(d.pulse(i)));
            closed.add(pos(d.at(0, D, d.farRow(i, d.leafRows(i) / 2))));                // a leaf block, solid when the leaf is down
            open.add(pos(d.at(0, D + 3, d.hinge(i))));                                    // standing at the hinge row when it is up
        }
        o.add("pulse", pulse);
        o.add("closedProbe", closed.get(0)); o.add("openProbe", open.get(0));
        o.add("closedProbes", closed); o.add("openProbes", open);
        o.add("approach", box(d, -24, vfm - 2, 24, q - 1, w - 4, w + 14));
        o.add("swing", box(d, -DrawbridgePiece.HALF - 1, c1, DrawbridgePiece.HALF + 1, c0, w + 1, D + d.maxLeafRows() + 2));
        o.add("deck", box(d, -DrawbridgePiece.HALF, c1, DrawbridgePiece.HALF, c0, D, D + 4));
        o.addProperty("closeDelay", 100);
        Path file = level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data").resolve("caravanroads_drawbridges.json");
        synchronized (DrawbridgeLink.class) {
            try {
                Files.createDirectories(file.getParent());
                JsonArray all = new JsonArray();
                if (Files.exists(file)) {
                    JsonElement cur = JsonParser.parseString(Files.readString(file));
                    if (cur.isJsonArray()) for (JsonElement el : cur.getAsJsonArray())
                        if (!(el.isJsonObject() && el.getAsJsonObject().has("id") && el.getAsJsonObject().get("id").getAsString().equals(id))) all.add(el);
                }
                all.add(o);
                Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(all) + "\n");
            } catch (IOException e) {
                CanalTowns.LOG.warn("[canaltowns] drawbridge {}: cannot write {}: {}", id, file, e.toString());
                return;
            }
        }
        try {
            Class<?> c = Class.forName("dev.connerward.caravanroads.bridges.Drawbridges");
            Object n = c.getMethod("reload", net.minecraft.server.MinecraftServer.class).invoke(null, level.getServer());
            CanalTowns.LOG.info("[canaltowns] drawbridge {}: record written, Caravan Roads reloaded ({} drawbridge(s))", id, n);
        } catch (ClassNotFoundException e) {
            CanalTowns.LOG.info("[canaltowns] drawbridge {}: record written (Caravan Roads not installed)", id);
        }
    }

    private static JsonArray pos(BlockPos p) { JsonArray a = new JsonArray(); a.add(p.getX()); a.add(p.getY()); a.add(p.getZ()); return a; }

    /** Box from frame (u, v, y) extents, as [x1,y1,z1,x2,y2,z2] block coordinates. */
    private static JsonArray box(DrawbridgePiece d, int u0, int v0, int u1, int v1, int y0, int y1) {
        BlockPos a = d.site.pos(u0, y0, v0), b = d.site.pos(u1, y1, v1);
        JsonArray j = new JsonArray();
        j.add(Math.min(a.getX(), b.getX())); j.add(y0); j.add(Math.min(a.getZ(), b.getZ()));
        j.add(Math.max(a.getX(), b.getX())); j.add(y1); j.add(Math.max(a.getZ(), b.getZ()));
        return j;
    }

    // ---- persistence ----
    static Done done(ServerLevel level) {
        return CanalTowns.savedData(level, new SavedData.Factory<>(Done::new, Done::load), "tradewind_watersidetowns_bridges", "canaltowns_bridges");
    }

    static final class Done extends SavedData {
        final Set<String> ids = new HashSet<>();
        static Done load(CompoundTag t, HolderLookup.Provider p) {
            Done d = new Done();
            for (var x : t.getList("ids", 8)) d.ids.add(x.getAsString());
            return d;
        }
        @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
            ListTag l = new ListTag();
            for (String s : ids) l.add(StringTag.valueOf(s));
            t.put("ids", l);
            return t;
        }
    }
}
