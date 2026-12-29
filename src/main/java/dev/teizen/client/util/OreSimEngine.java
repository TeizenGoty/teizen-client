package dev.teizen.client.util;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.util.Ids;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * OreSim: rechnet aus dem Seed nach, wo Minecraft die Erze hingelegt hat – mit Minecrafts eigenen Weltgen-Daten
 * (Verteilung, Höhen, Biome, Reihenfolge) und dem gleichen Zufall wie beim Erzeugen der Welt. Dadurch sieht man Erze
 * auch auf Servern mit Anti-XRay (dort zeigt der Server statt Erz nur Stein).
 *
 * Ablauf wie in ChunkGenerator.applyBiomeDecoration: Deko-Seed je Chunk, Biome im 3x3-Umkreis, für jeden Schritt die
 * Features in fester Reihenfolge mit eigenem Feature-Seed; davon werden nur die Erz-Features nachgespielt.
 */
public final class OreSimEngine {
    private OreSimEngine() {}

    private static final Minecraft mc = Minecraft.getInstance();

    /** Vorhergesagte Erze: Position -> Block. */
    private static final Map<BlockPos, Block> PREDICTED = new HashMap<>();
    /** Chunks, die schon gerechnet sind. */
    private static final Set<Long> DONE = new HashSet<>();
    private static String worldKey = "";
    public static String status = "aus";
    public static int chunksDone, oresFound;

    // ------------------------------------------------------------ Welt-Daten (einmal je Welt/Dimension)

    private static net.minecraft.core.HolderLookup.Provider regs;
    private static ChunkGenerator generator;
    private static List<?> steps;
    private static Set<Holder<Biome>> possible;
    private static long seed;
    private static int minY, height;

    public static Block at(BlockPos p) { synchronized (PREDICTED) { return PREDICTED.get(p); } }

    public static List<Map.Entry<BlockPos, Block>> all() { synchronized (PREDICTED) { return new ArrayList<>(PREDICTED.entrySet()); } }

    public static void clear() {
        synchronized (PREDICTED) { PREDICTED.clear(); }
        DONE.clear();
        chunksDone = 0;
        oresFound = 0;
    }

    /** Seed der Welt: im Einzelspieler direkt vom Server, sonst aus Teizens Seed-Speicher (///seed). */
    public static Long seedNow() {
        try {
            var srv = mc.getSingleplayerServer();
            if (srv != null) return srv.overworld().getSeed();
        } catch (Throwable ignored) {}
        return dev.teizen.client.core.Seed.known();
    }

    /** Weltgen-Daten laden (Einzelspieler: vom Server; Server: Minecrafts eigene Daten aus dem Spiel). */
    private static boolean setup() {
        if (mc.level == null) return false;
        Long s = seedNow();
        boolean useServer = mc.getSingleplayerServer() != null && !forceVanilla;
        String key = mc.level.dimension().identifier() + "|" + s + "|" + useServer;
        if (key.equals(worldKey) && generator != null) return true;
        clear();
        worldKey = key;
        generator = null;
        if (s == null) { status = "kein Seed (///seed <zahl> eingeben)"; return false; }
        seed = s;
        boolean nether = mc.level.dimension() == Level.NETHER;
        if (mc.level.dimension() != Level.OVERWORLD && !nether) { status = "keine Erze in dieser Dimension"; return false; }
        try {
            regs = useServer ? mc.getSingleplayerServer().registryAccess() : VanillaRegistries.load();
            if (regs == null) { status = "Weltgen-Daten nicht ladbar"; return false; }
            Holder<net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList> params;
            var found = regs.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                    .get(nether ? MultiNoiseBiomeSourceParameterLists.NETHER : MultiNoiseBiomeSourceParameterLists.OVERWORLD);
            if (found.isPresent()) params = found.get();
            else {
                // nicht als Datei dabei: aus Minecrafts fest eingebauter Vorlage bauen
                var presetC = net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList.Preset.class;
                Object preset = presetC.getField(nether ? "NETHER" : "OVERWORLD").get(null);
                params = Holder.direct(new net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList(
                        (net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList.Preset) preset, regs.lookupOrThrow(Registries.BIOME)));
            }
            MultiNoiseBiomeSource src = MultiNoiseBiomeSource.createFromPreset(params);
            Holder<NoiseGeneratorSettings> noise = regs.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(nether ? NoiseGeneratorSettings.NETHER : NoiseGeneratorSettings.OVERWORLD);
            generator = new NoiseBasedChunkGenerator(src, noise);
            possible = new HashSet<>(src.possibleBiomes());
            steps = featuresPerStep(generator);
            minY = mc.level.getMinY();
            height = mc.level.getHeight();
            status = "bereit";
            return true;
        } catch (Throwable t) {
            TeizenClient.LOG.warn("OreSim: Weltgen-Daten", t);
            status = "Fehler: " + t.getClass().getSimpleName();
            generator = null;
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<?> featuresPerStep(ChunkGenerator gen) throws Exception {
        for (Class<?> c = gen.getClass(); c != null; c = c.getSuperclass())
            for (Field f : c.getDeclaredFields())
                if (Supplier.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object v = ((Supplier<Object>) f.get(gen)).get();
                    if (v instanceof List<?> l && !l.isEmpty() && hasMethod(l.get(0), "features")) return l;
                }
        throw new IllegalStateException("featuresPerStep nicht gefunden");
    }

    private static boolean hasMethod(Object o, String name) {
        for (Method m : o.getClass().getMethods()) if (m.getName().equals(name) && m.getParameterCount() == 0) return true;
        return false;
    }

    private static Object call(Object o, String name) throws Exception {
        Method m = o.getClass().getMethod(name);
        m.setAccessible(true);
        return m.invoke(o);
    }

    // ------------------------------------------------------------ Biome

    private static Holder<Biome> mapBiome(Holder<Biome> client) {
        try {
            var k = client.unwrapKey();
            if (k.isPresent()) {
                var h = regs.lookupOrThrow(Registries.BIOME).get(k.get());
                if (h.isPresent()) return h.get();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    // ------------------------------------------------------------ Rechnen

    /** Ein paar Chunks um den Spieler rechnen (Budget je Aufruf). */
    public static void tick(int radiusChunks, int perTick) {
        if (!setup()) return;
        int mcx = mc.player.getBlockX() >> 4, mcz = mc.player.getBlockZ() >> 4;
        int n = 0;
        for (int r = 0; r <= radiusChunks && n < perTick; r++)
            for (int dx = -r; dx <= r && n < perTick; dx++)
                for (int dz = -r; dz <= r && n < perTick; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int cx = mcx + dx, cz = mcz + dz;
                    long key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
                    if (DONE.contains(key) || !neighborsLoaded(cx, cz)) continue;
                    DONE.add(key);
                    try { simulateChunk(cx, cz); } catch (Throwable t) { TeizenClient.LOG.warn("OreSim Chunk " + cx + "," + cz, t); }
                    n++;
                }
        status = "bereit · " + chunksDone + " Chunks · " + oresFound + " Erze";
    }

    private static boolean neighborsLoaded(int cx, int cz) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (!mc.level.hasChunk(cx + x, cz + z)) return false;
        return true;
    }

    /** Wie ChunkGenerator.applyBiomeDecoration – aber nur die Erze, und ins Vorhersage-Feld statt in die Welt. */
    public static void simulateChunk(int cx, int cz) throws Exception {
        BlockPos origin = new BlockPos(cx << 4, minY, cz << 4);
        // Biome im 3x3-Umkreis (genau wie das Spiel)
        Set<Holder<Biome>> biomes = new java.util.LinkedHashSet<>();
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++) {
                LevelChunk ch = mc.level.getChunk(cx + x, cz + z);
                for (var sec : ch.getSections()) sec.getBiomes().getAll(h -> { Holder<Biome> m = mapBiome(h); if (m != null) biomes.add(m); });
            }
        biomes.retainAll(possible);
        if (debugChunk) DEBUG.add("biome " + biomes.stream().map(b -> b.unwrapKey().map(k -> k.identifier().getPath()).orElse("?")).toList());
        WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(seed));
        long deco = random.setDecorationSeed(seed, origin.getX(), origin.getZ());
        WorldGenLevel level = fakeLevel();
        Map<BlockPos, BlockState> overlay = new HashMap<>();
        OVERLAY = overlay;
        CUR_X = cx;
        CUR_Z = cz;
        for (int step = 0; step < steps.size(); step++) {
            Object data = steps.get(step);
            @SuppressWarnings("unchecked") List<PlacedFeature> feats = (List<PlacedFeature>) call(data, "features");
            Object mapping = call(data, "indexMapping");
            java.util.TreeSet<Integer> idx = new java.util.TreeSet<>();
            for (Holder<Biome> b : biomes) {
                List<HolderSet<PlacedFeature>> per = generator.getBiomeGenerationSettings(b).features();
                if (step >= per.size()) continue;
                for (Holder<PlacedFeature> h : per.get(step)) idx.add(applyInt(mapping, h.value()));
            }
            for (int i : idx) {
                PlacedFeature pf = feats.get(i);
                Ore ore = Ore.of(pf);
                if (debugChunk && DEBUG.size() < 3000) DEBUG.add("s" + step + " i" + i + " " + name(pf) + (ore == null ? "" : " ORE size=" + ore.size + " t=" + ore.targets.size() + " d=" + ore.discard + " " + ore.cfgInfo));
                if (ore == null) continue;
                random.setFeatureSeed(deco, i, step);
                int before = overlay.size();
                POS_COUNT = 0; CALLS = 0; PASS = 0; VEIN = 0; FAILS.clear(); HIST.clear();
                place(pf, ore, level, random, origin);
                if (debugChunk) DEBUG.add("   -> pos=" + POS_COUNT + " adern=" + VEIN + " pruef=" + CALLS + " ok=" + PASS + " gesetzt=" + (overlay.size() - before) + " ziel=" + java.util.Arrays.toString(ore.targets.stream().map(x -> x[0].getClass().getSimpleName() + ":" + x[1]).toArray()) + " fail=" + FAILS + (ore.cfgInfo.contains("copper") || ore.cfgInfo.contains("gold") ? " verteilung=" + HIST : ""));
            }
        }
        synchronized (PREDICTED) {
            for (var e : overlay.entrySet()) {
                if (!Ids.isOre(e.getValue())) continue; // Granit/Kies usw. nur zum Rechnen, nicht merken
                Block b = e.getValue().getBlock();
                if (PREDICTED.put(e.getKey(), b) == null) oresFound++;
            }
        }
        OVERLAY = null;
        chunksDone++;
    }

    private static int applyInt(Object mapping, Object pf) {
        if (mapping instanceof java.util.function.ToIntFunction<?> f) {
            @SuppressWarnings("unchecked") java.util.function.ToIntFunction<Object> g = (java.util.function.ToIntFunction<Object>) f;
            return g.applyAsInt(pf);
        }
        throw new IllegalStateException("indexMapping?");
    }

    /** Wie PlacedFeature/FeaturePlacer: Platzierungs-Regeln nacheinander (lazy), dann das Erz an jede Position. */
    private static void place(PlacedFeature pf, Ore ore, WorldGenLevel level, RandomSource random, BlockPos origin) {
        PlacementContext ctx = new PlacementContext(level, generator, java.util.Optional.of(pf));
        apply(pf.placement(), 0, ctx, random, origin, ore);
    }

    /** Regel i auf die Position anwenden, jede Ergebnis-Position sofort weiter (wie im Spiel: erst eine Position ganz durch). */
    private static void apply(List<PlacementModifier> mods, int i, PlacementContext ctx, RandomSource random, BlockPos p, Ore ore) {
        if (i >= mods.size()) POS_COUNT++;
        if (i >= mods.size()) { if (ore.scattered) ore.placeScattered(random, p); else ore.placeVein(random, p); return; }
        PlacementModifier m = mods.get(i);
        try {
            Method mm = modMethod(m.getClass());
            if (mm.getParameterCount() == 4) { // 26.3: modify(ctx, random, pos, consumer)
                java.util.function.Consumer<BlockPos> next = q -> apply(mods, i + 1, ctx, random, q, ore);
                mm.invoke(m, ctx, random, p, next);
            } else { // 26.2: getPositions(ctx, random, pos) -> Stream
                ((Stream<?>) mm.invoke(m, ctx, random, p)).forEach(q -> apply(mods, i + 1, ctx, random, (BlockPos) q, ore));
            }
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static final Map<Class<?>, Method> MOD_M = new HashMap<>(), TEST_M = new HashMap<>();

    private static Method modMethod(Class<?> c) {
        return MOD_M.computeIfAbsent(c, k -> {
            for (Method m : k.getMethods()) {
                if (m.getName().equals("modify") && m.getParameterCount() == 4) return m;
                if (m.getName().equals("getPositions") && m.getParameterCount() == 3) return m;
            }
            throw new IllegalStateException("Platzierung " + k);
        });
    }

    /** Nur Diagnose: Objekt mit seinen Feldern (rekursiv, begrenzt) als Text. */
    static String describe(Object o, int depth) {
        if (o == null) return "null";
        if (depth <= 0 || o instanceof Number || o instanceof Boolean || o instanceof CharSequence || o instanceof Enum) return String.valueOf(o);
        if (o instanceof List<?> l) { StringBuilder b = new StringBuilder("["); for (Object x : l) b.append(describe(x, depth - 1)).append(','); return b.append(']').toString(); }
        if (o instanceof BlockState || o instanceof Block) return String.valueOf(o);
        StringBuilder b = new StringBuilder(o.getClass().getSimpleName()).append('(');
        try {
            for (Field f : o.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                b.append(f.getName()).append('=').append(describe(f.get(o), depth - 1)).append(' ');
            }
        } catch (Throwable t) { b.append("?"); }
        return b.append(')').toString();
    }

    /** RuleTest.test – 26.2: (Zustand, Zufall), 26.3: (Zustand, Position, Zufall). */
    static boolean ruleTest(RuleTest r, BlockState st, BlockPos pos, RandomSource random) {
        Method m = TEST_M.computeIfAbsent(r.getClass(), k -> {
            for (Method x : k.getMethods()) if (x.getName().equals("test") && (x.getParameterCount() == 2 || x.getParameterCount() == 3) && x.getParameterTypes()[0] == BlockState.class) return x;
            throw new IllegalStateException("RuleTest " + k);
        });
        try {
            return (boolean) (m.getParameterCount() == 3 ? m.invoke(r, st, pos.immutable(), random) : m.invoke(r, st, random));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // ------------------------------------------------------------ Welt-Zugriff fürs Nachspielen

    /** Erze, die beim Nachspielen dieses Chunks gesetzt wurden (spätere Erze sehen sie, wie im Spiel). */
    private static Map<BlockPos, BlockState> OVERLAY;
    /** Gerade gerechneter Chunk: das Spiel darf beim Erzeugen nur in die 3x3 Chunks drumherum schreiben. */
    private static int CUR_X, CUR_Z;

    static boolean canWrite(int x, int z) { return Math.abs((x >> 4) - CUR_X) <= 1 && Math.abs((z >> 4) - CUR_Z) <= 1; }

    static BlockState state(BlockPos p) {
        if (OVERLAY != null) { BlockState o = OVERLAY.get(p); if (o != null) return o; }
        return mc.level.getBlockState(p);
    }

    /** Eine "Welt" für die Platzierungs-Regeln (Höhe, Biom, Seed) – Rest kommt aus der echten Client-Welt. */
    private static WorldGenLevel fakeLevel() {
        return (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[]{WorldGenLevel.class}, (proxy, m, a) -> {
            String n = m.getName();
            int pc = m.getParameterCount();
            switch (n) {
                case "getMinY", "getMinBuildHeight" -> { if (pc == 0) return minY; }
                case "getHeight" -> {
                    if (pc == 0) return height;
                    if (pc == 3) {
                        // Das Spiel fragt beim Erzeugen OCEAN_FLOOR_WG (Gelände ohne Wasser, Bäume, Eis); die Client-Höhenkarten kennen das nicht
                        if (String.valueOf(a[0]).contains("OCEAN_FLOOR") || String.valueOf(a[0]).contains("_WG")) return terrainHeight((int) a[1], (int) a[2]);
                        return mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, (int) a[1], (int) a[2]);
                    }
                }
                case "getMaxY" -> { if (pc == 0) return minY + height - 1; }
                case "getSeed" -> { return seed; }
                case "registryAccess" -> { return regs; }
                case "getBiome" -> { Holder<Biome> h = mapBiome(mc.level.getBiome((BlockPos) a[0])); return h != null ? h : mc.level.getBiome((BlockPos) a[0]); }
                case "getBlockState" -> { return state((BlockPos) a[0]); }
                case "isOutsideBuildHeight" -> { int y = a[0] instanceof BlockPos bp ? bp.getY() : (int) a[0]; return y < minY || y >= minY + height; }
                case "ensureCanWrite" -> { BlockPos bp = (BlockPos) a[0]; return canWrite(bp.getX(), bp.getZ()); }
                case "hashCode" -> { return System.identityHashCode(proxy); }
                case "equals" -> { return proxy == a[0]; }
                case "toString" -> { return "OreSimLevel"; }
                default -> { }
            }
            Class<?> r = m.getReturnType();
            if (r == boolean.class) return false;
            if (r == int.class) return 0;
            if (r == long.class) return 0L;
            if (r == float.class) return 0f;
            if (r == double.class) return 0d;
            return null;
        });
    }

    /**
     * Gelände-Höhe wie OCEAN_FLOOR_WG beim Erzeugen: erst nach dem Boden suchen, nicht nach Wasser, Blättern, Baumstämmen oder Eis
     * (die gab es beim Erzeugen der Erze noch nicht). Vorher: WORLD_SURFACE -> Adern wurden an Flüssen/Wäldern anders gesetzt als im Spiel
     * und der Zufall verrutschte danach (Tag 15, 26.4: Kupfer/Gold/Diamant daneben).
     */
    static int terrainHeight(int x, int z) {
        int y = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z) - 1; // OCEAN_FLOOR kennt der Client nicht (nur Server) -> von oben herunter suchen
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        while (y > minY) {
            BlockState st = state(m.set(x, y, z));
            boolean notTerrain = st.isAir() || !st.getFluidState().isEmpty()
                    || st.is(net.minecraft.tags.BlockTags.LEAVES) || st.is(net.minecraft.tags.BlockTags.LOGS)
                    || st.is(net.minecraft.world.level.block.Blocks.ICE) || st.is(net.minecraft.world.level.block.Blocks.PACKED_ICE)
                    || st.is(net.minecraft.world.level.block.Blocks.BLUE_ICE)
                    || st.getCollisionShape(mc.level, m).isEmpty();
            if (!notTerrain) break;
            y--;
        }
        return y + 1;
    }

    // ------------------------------------------------------------ Erz-Feature (aus den echten Spieldaten gelesen)

    static final class Ore {
        final List<Object[]> targets = new ArrayList<>(); // {RuleTest, BlockState}
        int size;
        float discard;
        String cfgInfo = "";
        boolean scattered;

        /** Ist dieses PlacedFeature ein Erz? Dann seine Werte auslesen (26.2: ConfiguredFeature+OreConfiguration, 26.3: OreFeature direkt). */
        /** Nur Diagnose: Regeln der Ziele (auch unbekannte Eintragsklassen) lesbar machen. */
        List<Object[]> targetsPreview(Object config) {
            List<Object[]> out = new ArrayList<>();
            try {
                for (Class<?> cc = config.getClass(); cc != null && cc != Object.class; cc = cc.getSuperclass()) for (Field fd : cc.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(fd.getModifiers()) || !List.class.isAssignableFrom(fd.getType())) continue;
                    fd.setAccessible(true);
                    for (Object t : (List<?>) fd.get(config)) {
                        Object rt = null, bs = null;
                        for (Field tf : t.getClass().getDeclaredFields()) { tf.setAccessible(true); Object v = tf.get(t); if (v instanceof RuleTest) rt = v; else if (v instanceof BlockState) bs = v; }
                        out.add(new Object[]{rt, bs});
                    }
                }
            } catch (Throwable ignored) { }
            return out;
        }

        static Ore of(PlacedFeature pf) {
            Object f = pf.feature().value();
            Object feature = f, config = f;
            try {
                if (hasMethod(f, "config") && hasMethod(f, "feature")) { feature = call(f, "feature"); config = call(f, "config"); }
            } catch (Exception e) { return null; }
            String cn = feature.getClass().getSimpleName();
            boolean scattered = cn.contains("ScatteredOre");
            if (!scattered && !cn.equals("OreFeature")) return null;
            Ore o = new Ore();
            o.scattered = scattered;
            try {
                StringBuilder cs = new StringBuilder(feature.getClass().getName() + " cfg=" + config.getClass().getName() + " {");
                for (Class<?> c = config.getClass(); c != null && c != Object.class; c = c.getSuperclass())
                    for (Field fd : c.getDeclaredFields()) {
                        if (java.lang.reflect.Modifier.isStatic(fd.getModifiers())) continue;
                        fd.setAccessible(true);
                        Object fv = fd.get(config);
                        cs.append(fd.getName()).append(':').append(fd.getType().getSimpleName()).append('=');
                        if (fv instanceof List<?> fl) { cs.append('[').append(fl.size()).append(" of ").append(fl.isEmpty() ? "-" : fl.get(0).getClass().getName()).append(']'); }
                        else cs.append(String.valueOf(fv).length() > 40 ? String.valueOf(fv).substring(0, 40) : String.valueOf(fv));
                        cs.append("; ");
                    }
                cs.append("} regeln:");
                for (Object[] tg : o.targetsPreview(config)) cs.append(" | ").append(describe(tg[0], 3)).append(" -> ").append(tg[1]);
                o.cfgInfo = cs.toString();
            } catch (Throwable ignored) { }
            try {
                for (Class<?> c = config.getClass(); c != null && c != Object.class; c = c.getSuperclass())
                    for (Field fd : c.getDeclaredFields()) {
                        if (java.lang.reflect.Modifier.isStatic(fd.getModifiers())) continue;
                        fd.setAccessible(true);
                        if (List.class.isAssignableFrom(fd.getType())) {
                            for (Object t : (List<?>) fd.get(config)) {
                                RuleTest rt = null;
                                BlockState bs = null;
                                for (Field tf : t.getClass().getDeclaredFields()) {
                                    tf.setAccessible(true);
                                    Object v = tf.get(t);
                                    if (v instanceof RuleTest r) rt = r;
                                    else if (v instanceof BlockState b) bs = b;
                                }
                                if (rt != null && bs != null) o.targets.add(new Object[]{rt, bs});
                            }
                        } else if (fd.getType() == int.class) o.size = fd.getInt(config);
                        else if (fd.getType() == float.class) o.discard = fd.getFloat(config);
                    }
            } catch (Exception e) {
                return null;
            }
            return o.targets.isEmpty() ? null : o;
        }

        private boolean canPlace(BlockState st, RandomSource random, Object[] t, BlockPos.MutableBlockPos pos) {
            CALLS++;
            // Liegt hier schon genau dieses Erz (Welt ohne Anti-XRay)? Dann war hier vorher Stein/Tiefenschiefer -> zählt als passend
            boolean already = st.getBlock() == ((BlockState) t[1]).getBlock();
            boolean otherTarget = false;
            if (!already) for (Object[] o : targets) if (o != t && st.getBlock() == ((BlockState) o[1]).getBlock()) otherTarget = true;
            if (otherTarget || !already && !ruleTest((RuleTest) t[0], st, pos, random)) { if (debugChunk && FAILS.size() < 6) FAILS.add(st.getBlock() + "@" + pos.getY()); return false; }
            PASS++;
            if (debugChunk) HIST.merge("t" + targets.indexOf(t) + (already ? "(schon)" : "") + ":" + st.getBlock() + "@" + (pos.getY() >> 3 << 3), 1, Integer::sum);
            // shouldSkipAirCheck
            if (discard <= 0f) return true;
            if (discard < 1f && random.nextFloat() >= discard) return true;
            BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
            for (Direction d : Direction.values()) if (state(q.setWithOffset(pos, d)).isAir()) return false;
            return true;
        }

        /** OreFeature.place + doPlace (Erz-Ader). */
        void placeVein(RandomSource random, BlockPos origin) {
            if (debugChunk && DEBUG.size() < 3000) DEBUG.add("   vein " + origin.toShortString() + " size=" + size);
            float f = random.nextFloat() * (float) Math.PI;
            float g = size / 8.0f;
            int i = Mth.ceil((size / 16.0f * 2.0f + 1.0f) / 2.0f);
            double d = origin.getX() + Math.sin(f) * g;
            double e = origin.getX() - Math.sin(f) * g;
            double h = origin.getZ() + Math.cos(f) * g;
            double j = origin.getZ() - Math.cos(f) * g;
            double l = origin.getY() + random.nextInt(3) - 2;
            double m = origin.getY() + random.nextInt(3) - 2;
            int n = origin.getX() - Mth.ceil(g) - i;
            int o = origin.getY() - 2 - i;
            int p = origin.getZ() - Mth.ceil(g) - i;
            int q = 2 * (Mth.ceil(g) + i);
            int r = 2 * (2 + i);
            for (int s = n; s <= n + q; s++)
                for (int t = p; t <= p + q; t++)
                    if (o <= terrainHeight(s, t)) {
                        VEIN++;
                        doPlace(random, d, e, h, j, l, m, n, o, p, q, r);
                        return;
                    }
        }

        private void doPlace(RandomSource random, double d, double e, double f, double g, double h, double i, int j, int k, int l, int m, int n) {
            BitSet bits = new BitSet(m * n * m);
            BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();
            int p = size;
            double[] ds = new double[p * 4];
            for (int q = 0; q < p; q++) {
                float r = (float) q / p;
                double s = Mth.lerp(r, d, e);
                double t = Mth.lerp(r, h, i);
                double u = Mth.lerp(r, f, g);
                double v = random.nextDouble() * p / 16.0;
                double w = ((Mth.sin((float) Math.PI * r) + 1.0f) * v + 1.0) / 2.0;
                ds[q * 4] = s; ds[q * 4 + 1] = t; ds[q * 4 + 2] = u; ds[q * 4 + 3] = w;
            }
            for (int q = 0; q < p - 1; q++) {
                if (ds[q * 4 + 3] <= 0.0) continue;
                for (int x = q + 1; x < p; x++) {
                    if (ds[x * 4 + 3] <= 0.0) continue;
                    double s = ds[q * 4] - ds[x * 4], t = ds[q * 4 + 1] - ds[x * 4 + 1], u = ds[q * 4 + 2] - ds[x * 4 + 2], v = ds[q * 4 + 3] - ds[x * 4 + 3];
                    if (v * v > s * s + t * t + u * u) { if (v > 0.0) ds[x * 4 + 3] = -1.0; else ds[q * 4 + 3] = -1.0; }
                }
            }
            for (int xx = 0; xx < p; xx++) {
                double s = ds[xx * 4 + 3];
                if (s < 0.0) continue;
                double t = ds[xx * 4], u = ds[xx * 4 + 1], v = ds[xx * 4 + 2];
                int y = Math.max(Mth.floor(t - s), j), z = Math.max(Mth.floor(u - s), k), aa = Math.max(Mth.floor(v - s), l);
                int ab = Math.max(Mth.floor(t + s), y), ac = Math.max(Mth.floor(u + s), z), ad = Math.max(Mth.floor(v + s), aa);
                for (int ae = y; ae <= ab; ae++) {
                    double af = (ae + 0.5 - t) / s;
                    if (af * af >= 1.0) continue;
                    for (int ag = z; ag <= ac; ag++) {
                        double ah = (ag + 0.5 - u) / s;
                        if (af * af + ah * ah >= 1.0) continue;
                        for (int ai = aa; ai <= ad; ai++) {
                            double aj = (ai + 0.5 - v) / s;
                            if (af * af + ah * ah + aj * aj >= 1.0 || ag < minY || ag >= minY + height) continue;
                            int ak = ae - j + (ag - k) * m + (ai - l) * m * n;
                            if (bits.get(ak)) continue;
                            bits.set(ak);
                            mut.set(ae, ag, ai);
                            if (!canWrite(ae, ai) || !mc.level.hasChunk(ae >> 4, ai >> 4)) continue; // wie ensureCanWrite: kein Zufall verbraucht
                            BlockState st = state(mut);
                            for (Object[] tg : targets)
                                if (canPlace(st, random, tg, mut)) { OVERLAY.put(mut.immutable(), (BlockState) tg[1]); break; }
                        }
                    }
                }
            }
        }

        /** ScatteredOreFeature.place (Antiker Schutt). */
        void placeScattered(RandomSource random, BlockPos origin) {
            int n = random.nextInt(size + 1);
            BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();
            for (int j = 0; j < n; j++) {
                int max = Math.min(j, 7);
                int x = Math.round((random.nextFloat() - random.nextFloat()) * max);
                int y = Math.round((random.nextFloat() - random.nextFloat()) * max);
                int z = Math.round((random.nextFloat() - random.nextFloat()) * max);
                mut.setWithOffset(origin, x, y, z);
                BlockState st = state(mut);
                for (Object[] tg : targets)
                    if (canPlace(st, random, tg, mut)) { OVERLAY.put(mut.immutable(), (BlockState) tg[1]); break; }
            }
        }
    }

    // ------------------------------------------------------------ Minecrafts eigene Weltgen-Daten laden (für Server)

    static final class VanillaRegistries {
        private static net.minecraft.core.HolderLookup.Provider cached;

        private static long failedAt;

        static net.minecraft.core.HolderLookup.Provider load() {
            if (cached != null) return cached;
            if (System.currentTimeMillis() - failedAt < 60_000) return null; // nicht jeden Tick neu versuchen
            // 1) Minecrafts eingebaute Weltgen-Vorlagen (dieselben, aus denen die Datenpakete gemacht werden)
            try {
                Class<?> vr = Class.forName("net.minecraft.data.registries.VanillaRegistries");
                Object p = null;
                for (String name : new String[]{"createWorldLookup", "createLookup"}) {
                    try { p = vr.getMethod(name).invoke(null); break; } catch (NoSuchMethodException ignored) {}
                }
                if (p instanceof net.minecraft.core.HolderLookup.Provider hp && hp.lookupOrThrow(Registries.BIOME).listElements().findAny().isPresent()) {
                    cached = hp;
                    TeizenClient.LOG.info("OreSim: Weltgen-Vorlagen von Minecraft geladen");
                    return cached;
                }
            } catch (Throwable t) {
                TeizenClient.LOG.warn("OreSim: eingebaute Vorlagen", t);
            }
            // 2) Datenpaket im Spiel
            try {
                Object vanilla = Class.forName("net.minecraft.server.packs.repository.ServerPacksSource").getMethod("createVanillaPackSource").invoke(null);
                Object rm = vanilla.getClass().getMethod("asResourceManager").invoke(vanilla);
                Class<?> layerC = Class.forName("net.minecraft.server.RegistryLayer");
                Object layers = layerC.getMethod("createRegistryAccess").invoke(null);
                Object worldLayer = layerC.getField("WORLD").get(null);
                Object staticLayer = layerC.getField("STATIC").get(null);
                Object forLoading = layers.getClass().getMethod("getAccessForLoading", Object.class).invoke(layers, worldLayer);
                List<?> lookups;
                try {
                    Class<?> tl = Class.forName("net.minecraft.tags.TagLoader");
                    Object staticAcc = layers.getClass().getMethod("getLayer", Object.class).invoke(layers, staticLayer);
                    Method lt = null, bu = null;
                    for (Method m : tl.getMethods()) {
                        if (m.getName().equals("loadTagsForExistingRegistries") && m.getParameterCount() == 2) lt = m;
                        if (m.getName().equals("buildUpdatedLookups") && m.getParameterCount() == 2) bu = m;
                    }
                    Object pending = lt.invoke(null, rm, staticAcc);
                    lookups = (List<?>) bu.invoke(null, forLoading, pending);
                } catch (Throwable t) {
                    lookups = ((Stream<?>) forLoading.getClass().getMethod("listRegistries").invoke(forLoading)).toList();
                }
                Class<?> rdl = Class.forName("net.minecraft.resources.RegistryDataLoader");
                // nur die Weltgen-Register (andere wie Katzen-Geräusche brauchen wir nicht und fehlen evtl.)
                List<Object> worldRegs = new ArrayList<>();
                for (Object rd : (List<?>) rdl.getField("WORLD_REGISTRIES").get(null)) {
                    String k = String.valueOf(rd.getClass().getMethod("key").invoke(rd));
                    if (k.contains("worldgen/") || k.contains("dimension_type")) worldRegs.add(rd);
                }
                Object res = null;
                for (Method m : rdl.getMethods()) {
                    if (!m.getName().equals("load")) continue;
                    Class<?>[] pt = m.getParameterTypes();
                    if (pt.length == 4 && pt[0].isInstance(rm) && pt[3] == java.util.concurrent.Executor.class) {
                        res = m.invoke(null, rm, lookups, worldRegs, (java.util.concurrent.Executor) Runnable::run);
                        break;
                    }
                    if (pt.length == 3 && pt[0].isInstance(rm)) { res = m.invoke(null, rm, lookups, worldRegs); break; }
                }
                if (res instanceof java.util.concurrent.CompletableFuture<?> cf) res = cf.join();
                cached = (net.minecraft.core.HolderLookup.Provider) res;
                TeizenClient.LOG.info("OreSim: Minecraft-Weltgen-Daten geladen");
                return cached;
            } catch (Throwable t) {
                TeizenClient.LOG.warn("OreSim: Weltgen-Daten laden", t);
                failedAt = System.currentTimeMillis();
                return null;
            }
        }
    }

    /** Selbsttest: Server-Daten ignorieren und Minecrafts eigene Daten benutzen (wie auf einem Server). */
    public static boolean forceVanilla;

    /** Selbsttest: Protokoll für einen Chunk. */
    public static boolean debugChunk;
    public static final List<String> DEBUG = new ArrayList<>();
    private static int POS_COUNT, CALLS, PASS, VEIN;
    private static final List<String> FAILS = new ArrayList<>();
    private static final Map<String, Integer> HIST = new java.util.TreeMap<>();
    private static Map<PlacedFeature, String> NAMES;

    private static String name(PlacedFeature pf) {
        if (NAMES == null) {
            NAMES = new java.util.IdentityHashMap<>();
            try { regs.lookupOrThrow(Registries.PLACED_FEATURE).listElements().forEach(h -> NAMES.put(h.value(), h.key().identifier().getPath())); } catch (Throwable ignored) {}
        }
        return NAMES.getOrDefault(pf, "?");
    }

    /** Selbsttest: alles neu. */
    public static void reset() { worldKey = ""; generator = null; NAMES = null; clear(); }

    public static ResourceKey<Level> dim() { return mc.level == null ? null : mc.level.dimension(); }
}
