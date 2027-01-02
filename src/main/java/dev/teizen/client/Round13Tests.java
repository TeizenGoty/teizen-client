package dev.teizen.client;

import dev.teizen.client.core.Commands;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.modules.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

/** Selbsttest Runde 13: Sus-Chunk (Ambosse, Kisten-Häufung, Bauwerke ignorieren), NoClip fliegen, Bereichs-Miner. */
final class Round13Tests {
    private static BlockPos tunnelP;
    private static boolean tunnelStarted;
    private static int tunnelT0;
    private static final Minecraft mc = Minecraft.getInstance();
    private static BlockPos b;
    private static net.minecraft.world.phys.Vec3 p0;
    private static int n0, n1;
    private static float hp0;
    private static BlockPos h;
    private static java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> house;
    private static double walked;
    private static int nz0;
    private static double nzX, nzZ;
    private static net.minecraft.client.CameraType nzType;
    private static float nzYaw;
    private static boolean nzBlink;

    /** Testhaus 7x5x7: Boden, Wände mit Stamm-Ecken, Tür, Fenster, Fackel, Balken, Dach aus Treppen und oberen Stufen. */
    private static java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> buildHouse(BlockPos o) {
        var P = net.minecraft.world.level.block.state.properties.BlockStateProperties.class;
        java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> m = new java.util.HashMap<>();
        var air = Blocks.AIR.defaultBlockState();
        var planks = Blocks.OAK_PLANKS.defaultBlockState();
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) for (int y = 0; y <= 4; y++) {
            BlockPos p = o.offset(x, y, z);
            boolean edgeX = x == 0 || x == 6, edgeZ = z == 0 || z == 6, edge = edgeX || edgeZ, corner = edgeX && edgeZ;
            net.minecraft.world.level.block.state.BlockState st;
            if (y == 0) st = planks;
            else if (y <= 3) {
                if (!edge) st = air;
                else if (corner) st = Blocks.OAK_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, net.minecraft.core.Direction.Axis.Y);
                else if (z == 0 && x == 3 && y <= 2) st = Blocks.OAK_DOOR.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, net.minecraft.core.Direction.NORTH)
                        .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF,
                                y == 1 ? net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER : net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
                else if (z == 0 && y == 3 && x >= 2 && x <= 4) st = Blocks.OAK_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, net.minecraft.core.Direction.Axis.X);
                else if (y == 2 && (x == 1 || x == 5) && (z == 0 || z == 6)) st = Blocks.GLASS.defaultBlockState();
                else st = planks;
            } else {
                if (corner) st = planks;
                else if (edge) {
                    net.minecraft.core.Direction f = z == 0 ? net.minecraft.core.Direction.SOUTH : z == 6 ? net.minecraft.core.Direction.NORTH
                            : x == 0 ? net.minecraft.core.Direction.EAST : net.minecraft.core.Direction.WEST;
                    st = Blocks.OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, f);
                } else st = Blocks.OAK_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE,
                        net.minecraft.world.level.block.state.properties.SlabType.TOP);
            }
            m.put(p, st);
        }
        // Fackel innen an der Nordwand
        m.put(o.offset(1, 2, 1), Blocks.WALL_TORCH.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, net.minecraft.core.Direction.SOUTH));
        // Trichter (zeigt nach Osten), Beobachter (nach oben), stehendes Schild (Drehung 4) innen
        m.put(o.offset(2, 1, 4), Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING_HOPPER, net.minecraft.core.Direction.EAST));
        m.put(o.offset(4, 1, 4), Blocks.OBSERVER.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, net.minecraft.core.Direction.UP));
        m.put(o.offset(4, 1, 2), Blocks.OAK_SIGN.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ROTATION_16, 4));
        return m;
    }

    /** Schwerer Testbau: 2 Stockwerke, Innentreppe, Fenster, Schild an der Wand, Trichter, Stufen-Dach. */
    private static java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> buildTower(BlockPos o) {
        java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> m = new java.util.HashMap<>();
        var air = Blocks.AIR.defaultBlockState();
        var planks = Blocks.SPRUCE_PLANKS.defaultBlockState();
        var bricks = Blocks.STONE_BRICKS.defaultBlockState();
        var log = Blocks.SPRUCE_LOG.defaultBlockState();
        var glass = Blocks.GLASS.defaultBlockState();
        var N = net.minecraft.core.Direction.NORTH;
        var S = net.minecraft.core.Direction.SOUTH;
        var E = net.minecraft.core.Direction.EAST;
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) for (int y = 0; y <= 7; y++) {
            boolean ex = x == 0 || x == 8, ez = z == 0 || z == 8, edge = ex || ez, corner = ex && ez;
            net.minecraft.world.level.block.state.BlockState st = air;
            if (y == 0) st = planks;
            else if (y <= 3 || (y >= 5 && y <= 6)) {
                if (corner) st = log;
                else if (edge) {
                    boolean win = (y == 2 || y == 5) && ((ez && (x == 2 || x == 6)) || (ex && (z == 2 || z == 6)));
                    st = win ? glass : bricks;
                }
            } else if (y == 4) {
                // Zwischendecke mit Loch über der Treppe (x=7, z=2..4)
                boolean hole = x == 7 && z >= 2 && z <= 4;
                st = edge ? bricks : hole ? air : planks;
            } else { // y == 7: Dach aus unteren Stufen
                st = Blocks.SPRUCE_SLAB.defaultBlockState();
            }
            m.put(o.offset(x, y, z), st);
        }
        // Tür vorne (Nord)
        m.put(o.offset(4, 1, 0), Blocks.SPRUCE_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, N)
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
        m.put(o.offset(4, 2, 0), Blocks.SPRUCE_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, N)
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        // Innentreppe hoch zur Zwischendecke (läuft nach Süden)
        var stair = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, S);
        m.put(o.offset(7, 1, 2), stair);
        m.put(o.offset(7, 1, 3), planks); m.put(o.offset(7, 2, 3), stair);
        m.put(o.offset(7, 1, 4), planks); m.put(o.offset(7, 2, 4), planks); m.put(o.offset(7, 3, 4), stair);
        // Schild an der Westwand innen, Trichter, Laterne-Ersatz (Fackel)
        m.put(o.offset(1, 2, 4), Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, E));
        m.put(o.offset(2, 1, 6), Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING_HOPPER, E));
        m.put(o.offset(5, 1, 6), Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, net.minecraft.core.Direction.UP));
        return m;
    }

    /** Gleicher Block und gleiche Ausrichtung (Scharnier/Treppenform/Verbindungen zählen nicht). */
    private static boolean same(net.minecraft.world.level.block.state.BlockState have, net.minecraft.world.level.block.state.BlockState want) {
        if (have.getBlock() != want.getBlock()) return false;
        for (var prop : new net.minecraft.world.level.block.state.properties.Property<?>[]{
                net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.HALF,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING_HOPPER,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.ROTATION_16}) {
            if (want.hasProperty(prop) && !java.util.Objects.equals(have.getValue(prop), want.getValue(prop))) return false;
        }
        return true;
    }

    /** [richtig, falsch, gesamt] – nur Stellen, wo ein Block hin soll. */
    private static int[] houseCheck() {
        int good = 0, bad = 0, total = 0;
        for (var e : house.entrySet()) {
            if (e.getValue().isAir()) continue;
            total++;
            var have = mc.level.getBlockState(e.getKey());
            if (have.isAir() || have.canBeReplaced()) continue;
            if (same(have, e.getValue())) good++; else bad++;
        }
        return new int[]{good, bad, total};
    }

    private static String invSummary() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 36; i++) { var st = mc.player.getInventory().getItem(i); if (!st.isEmpty()) sb.append(st.getCount()).append('x').append(st.getItem()).append(' '); }
        return sb.toString();
    }

    private static void logWrong() {
        int n = 0;
        for (var e : house.entrySet()) {
            if (e.getValue().isAir()) continue;
            var have = mc.level.getBlockState(e.getKey());
            if (same(have, e.getValue())) continue;
            if (n++ < 25) log("AutoBuild Haus falsch/fehlt bei " + e.getKey().subtract(h).toShortString() + ": soll " + e.getValue() + " ist " + have);
        }
        log("AutoBuild Haus: " + n + " Stellen falsch/fehlen");
    }
    private static boolean f1, f2;
    private static float maxY;
    private static double d1;
    private static String f(float v) { return String.format(java.util.Locale.ROOT, "%.2f", v); }

    private Round13Tests() {}

    private static BlockPos brushPos, wrongTop, apBase;
    private static boolean ncWasSpec;
    private static int flyRound, treeLogs0;
    private static String atlasId;
    private static void cmd(String c) { SelfTest.cmd2(c); }
    private static boolean after(int t) { return SelfTest.after2(t); }
    private static int local() { return SelfTest.local(); }
    private static int vlFirst; private static boolean vlStarted, abHad, tdNoRain, tdUsing, kkButton, elCrashOff; private static BlockPos kkChest, elBase, groundBase; private static int elRun, elCrash; private static float elHp0, elDmgOff; private static double xfMs; private static BlockPos xrBack; private static int xrNether; private static float gpHp0; private static boolean acOff, acBlocked, acDetected; private static boolean xfStoneHidden, xfOreShown, xpOn, gpAutoCareful, gpCareful, gpCritsOff; private static double gpReach0, gpReachSafe, gpKaSafe; private static String xpName = "-"; private static double tdY0;
    private static void next() { SelfTest.next2(); }

    /** ElytraSchutz-Test: Schutz an/aus, volle Leben, in die Luft vor die Wand. */
    private static void elStart() {
        if (elRun == 0) off(get(ElytraSchutz.class)); else on(get(ElytraSchutz.class));
        off(get(NoFall.class));
        cmd("effect give @s minecraft:instant_health 1 10 true");
        cmd(String.format(java.util.Locale.ROOT, "tp @s %.1f %d %.1f -90 35", elBase.getX() + 0.5, elBase.getY() + 66, elBase.getZ() + 0.5));
    }
    private static void result(String r) { SelfTest.result(r); }
    private static void log(String s) { SelfTest.log2(s); }
    private static boolean flagBuy, flag1, flag2, flag3;
    private static int feldDone;
    private static BlockPos simHome;
    private static boolean simDebugDone;

    private static boolean inVein(net.minecraft.world.level.Level l, BlockPos p, net.minecraft.world.level.block.state.BlockState st) {
        boolean iron = st.is(Blocks.DEEPSLATE_IRON_ORE) && p.getY() >= -60 && p.getY() <= -8;
        boolean copper = st.is(Blocks.COPPER_ORE) && p.getY() >= 0 && p.getY() <= 50;
        if (!iron && !copper) return false;
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, -2, -2), p.offset(2, 2, 2))) {
            var s2 = l.getBlockState(q);
            if (iron && (s2.is(Blocks.TUFF) || s2.is(Blocks.RAW_IRON_BLOCK))) return true;
            if (copper && (s2.is(Blocks.GRANITE) || s2.is(Blocks.RAW_COPPER_BLOCK))) return true;
        }
        return false;
    }

    /** OreSim-Vorhersage gegen die echten Blöcke der 3x3 Chunks um dich. */
    private static void simCompare(String what) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        int cx = mc.player.getBlockX() >> 4, cz = mc.player.getBlockZ() >> 4;
        int pred = 0, hit = 0, actual = 0, found = 0, veins = 0, coalP = 0, coalH = 0;
        java.util.List<String> diagWrong = new java.util.ArrayList<>(), diagMissed = new java.util.ArrayList<>();
        java.util.Map<String, int[]> per = new java.util.TreeMap<>();
        for (var e : dev.teizen.client.util.OreSimEngine.all()) {
            BlockPos p = e.getKey();
            if ((p.getX() >> 4) != cx || (p.getZ() >> 4) != cz) continue; // nur der mittlere Chunk (alle Nachbarn gerechnet)
            // Kohle liegt an der Oberfläche, wo der Selbsttest vorher viel umgebaut hat (Luft/Stein) -> extra zählen
            if (e.getValue() == net.minecraft.world.level.block.Blocks.COAL_ORE) { coalP++; if (mc.level.getBlockState(p).is(e.getValue())) coalH++; continue; }
            pred++;
            boolean ok = mc.level.getBlockState(p).is(e.getValue());
            if (!ok && e.getValue() == Blocks.COPPER_ORE && diagWrong.size() < 8) diagWrong.add(p.toShortString() + "=" + dev.teizen.client.util.Ids.path(mc.level.getBlockState(p).getBlock()));
            if (ok) hit++;
            per.computeIfAbsent(dev.teizen.client.util.Ids.path(e.getValue()), k -> new int[3])[ok ? 0 : 1]++;
        }
        for (int x = cx * 16; x < cx * 16 + 16; x++) for (int z = cz * 16; z < cz * 16 + 16; z++) for (int y = mc.level.getMinY(); y < 200; y++) {
            BlockPos p = new BlockPos(x, y, z);
            var st = mc.level.getBlockState(p);
            if (!dev.teizen.client.util.Ids.isOre(st)) continue;
            // große Erzadern aus dem Rauschen (Eisen+Tuff unten, Kupfer+Granit) macht OreSim nicht – nicht mitzählen
            if (dev.teizen.client.util.OreSimEngine.at(p) == null && inVein(mc.level, p, st)) { veins++; continue; }
            if (st.is(net.minecraft.world.level.block.Blocks.COAL_ORE)) continue;
            actual++;
            if (dev.teizen.client.util.OreSimEngine.at(p) == st.getBlock()) found++;
            else {
                per.computeIfAbsent(dev.teizen.client.util.Ids.path(st.getBlock()), k -> new int[3])[2]++;
                if (st.is(Blocks.COPPER_ORE) && diagMissed.size() < 8) diagMissed.add(p.toShortString());
            }
        }
        double prec = pred == 0 ? 0 : hit * 100.0 / pred, rec = actual == 0 ? 0 : found * 100.0 / actual;
        result("OreSim (" + what + "): " + pred + " berechnet, davon richtig " + Math.round(prec) + " %; echte Erze gefunden " + found + "/" + actual + " = " + Math.round(rec) + " % (+" + veins + " in Rausch-Adern; Kohle extra: " + coalH + "/" + coalP + " richtig, Testgelände umgebaut) "
                + ok(pred > 10 && prec >= 85 && rec >= 85));
        SelfTest.log2("OreSim-Diagnose Kupfer " + what + ": falsch vorhergesagt (Ort=echter Block) " + diagWrong + ", echt aber nicht vorhergesagt " + diagMissed);
        SelfTest.log2("OreSim " + what + ": status=" + dev.teizen.client.util.OreSimEngine.status + " pro Erz [richtig,falsch,verpasst]=" + per.entrySet().stream().map(x -> x.getKey() + java.util.Arrays.toString(x.getValue())).toList());
    }
    private static BlockPos botBase, ghost, ausBox;
    private static dev.teizen.client.gui.Design d() { return dev.teizen.client.gui.Design.get(); }
    private static void t(String c) { Commands.handle(c); }
    private static String ok(boolean v) { return v ? "OK" : "FEHLER"; }
    private static String yes(boolean v) { return v ? "ja" : "nein"; }
    private static String blk(BlockPos p) { return p.getX() + " " + p.getY() + " " + p.getZ(); }
    private static <T extends Module> T get(Class<T> c) { return TeizenClient.modules().get(c); }
    private static void on(Module m) { if (!m.isEnabled()) m.setEnabled(true); }
    private static void off(Module m) { if (m.isEnabled()) m.setEnabled(false); }
    private static void tp(double x, double y, double z) { cmd(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f 0 0", x, y, z)); }
    private static void releaseKeys() {
        var o = mc.options;
        o.keyUp.setDown(false); o.keyJump.setDown(false); o.keyShift.setDown(false); o.keySprint.setDown(false);
    }

    /** @return true wenn der Schritt hier behandelt wurde */
    static boolean step(int step, BlockPos o) {
        if (b == null && step > 700 && step < 1000) {
            // Kurztest mitten drin gestartet: Fläche wie in Schritt 700 festlegen
            b = new BlockPos(((o.getX() + 160) & ~15) + 4, o.getY() + 40, ((o.getZ() + 160) & ~15) + 4);
            cmd("forceload add " + (b.getX() - 40) + " " + (b.getZ() - 40) + " " + (b.getX() + 120) + " " + (b.getZ() + 40));
        }
        switch (step) {
            // ------------------------------------------------ Vorbereitung: frische Fläche (Chunk-genau)
            case 700 -> {
                releaseKeys();
                // Ecke eines Chunks + 4, damit alles in EINEM Chunk liegt
                b = new BlockPos(((o.getX() + 160) & ~15) + 4, o.getY() + 40, ((o.getZ() + 160) & ~15) + 4);
                cmd("forceload add " + (b.getX() - 40) + " " + (b.getZ() - 40) + " " + (b.getX() + 120) + " " + (b.getZ() + 40));
                tp(b.getX() + 0.5, b.getY() + 1, b.getZ() + 0.5);
                next();
            }
            case 701 -> {
                if (!after(60)) return true;
                cmd("fill " + blk(b.offset(-4, -1, -4)) + " " + blk(b.offset(100, -1, 11)) + " minecraft:stone");
                cmd("fill " + blk(b.offset(-4, 0, -4)) + " " + blk(b.offset(100, 8, 11)) + " minecraft:air");
                cmd("effect give @s minecraft:instant_health 1 10 true");
                cmd("effect give @s minecraft:resistance 600 4 true");
                cmd("effect give @s minecraft:saturation 600 1 true");
                // Basis: Amboss, Zaubertisch, 4 Fässer dicht beisammen
                cmd("setblock " + blk(b.offset(1, 0, 1)) + " minecraft:anvil");
                cmd("setblock " + blk(b.offset(3, 0, 1)) + " minecraft:enchanting_table");
                cmd("setblock " + blk(b.offset(1, 0, 4)) + " minecraft:barrel");
                cmd("setblock " + blk(b.offset(2, 0, 4)) + " minecraft:barrel");
                cmd("setblock " + blk(b.offset(3, 0, 4)) + " minecraft:barrel");
                cmd("setblock " + blk(b.offset(4, 0, 4)) + " minecraft:barrel");
                // "Trial Chamber" 4 Chunks weiter: Spawner + Kisten + Crafter -> soll NICHT gemeldet werden
                BlockPos tc = b.offset(64, 0, 0);
                cmd("setblock " + blk(tc) + " minecraft:trial_spawner");
                cmd("setblock " + blk(tc.offset(2, 0, 0)) + " minecraft:chest");
                cmd("setblock " + blk(tc.offset(4, 0, 0)) + " minecraft:chest");
                cmd("setblock " + blk(tc.offset(4, 0, 3)) + " minecraft:chest");
                cmd("setblock " + blk(tc.offset(6, 0, 3)) + " minecraft:crafter");
                cmd("setblock " + blk(tc.offset(7, 0, 3)) + " minecraft:hopper");
                cmd("setblock " + blk(tc.offset(7, 0, 5)) + " minecraft:dispenser");
                tp(b.getX() + 30.5, b.getY(), b.getZ() + 0.5);
                next();
            }
            case 702 -> {
                if (!after(20)) return true;
                off(get(ChunkFinder.class));
                on(get(ChunkFinder.class));
                next();
            }
            case 703 -> {
                if (!after(90)) return true;
                ChunkFinder cf = get(ChunkFinder.class);
                int cx = b.getX() >> 4, cz = b.getZ() >> 4;
                int tx = (b.getX() + 64) >> 4;
                var base = cf.found.values().stream().filter(f -> f.cx() == cx && f.cz() == cz).findFirst();
                var trial = cf.found.values().stream().filter(f -> f.cx() == tx && f.cz() == cz).findFirst();
                boolean anvil = base.isPresent() && base.get().what().contains("Amboss");
                boolean cluster = base.isPresent() && base.get().what().contains("dicht");
                SelfTest.shot2("90-suschunk");
                result("Sus-Chunk: Basis mit Amboss/Zaubertisch/4 Fässern gefunden=" + yes(base.isPresent())
                        + base.map(f -> " (" + Math.round(f.score()) + " Punkte: " + f.what() + ")").orElse("")
                        + ", Amboss erkannt=" + yes(anvil) + ", Fässer-Häufung erkannt=" + yes(cluster)
                        + ", Trial Chamber gemeldet=" + yes(trial.isPresent()) + trial.map(f -> " (" + f.what() + ")").orElse("") + " (soll nein) "
                        + ok(base.isPresent() && anvil && cluster && trial.isEmpty()));
                off(cf);
                cmd("fill " + blk(b.offset(-4, 0, -4)) + " " + blk(b.offset(100, 8, 11)) + " minecraft:air");
                next();
            }
            // ------------------------------------------------ NoClip fliegen: durch eine Wand, nichts wird abgebaut
            case 704 -> {
                if (!after(10)) return true;
                cmd("fill " + blk(b.offset(-1, 0, 3)) + " " + blk(b.offset(1, 2, 5)) + " minecraft:stone");
                tp(b.getX() + 0.5, b.getY(), b.getZ() + 0.5);
                t("///set noclip modus kamera");
                t("///set noclip tempo 0.4");
                next();
            }
            case 705 -> {
                if (!after(20)) return true;
                if (local() == 20) {
                    p0 = mc.player.position();
                    mc.player.setYRot(0); mc.player.setXRot(0);
                    on(get(NoClip.class));
                    return true;
                }
                if (local() == 25) { mc.options.keyUp.setDown(true); return true; }
                if (!after(70)) return true;
                mc.options.keyUp.setDown(false);
                Freecam fc = get(Freecam.class);
                double camZ = fc.cam == null ? 0 : fc.cam.getZ();
                boolean through = camZ > b.getZ() + 6;
                int stone = 0;
                for (BlockPos q : BlockPos.betweenClosed(b.offset(-1, 0, 3), b.offset(1, 2, 5))) if (mc.level.getBlockState(q).is(Blocks.STONE)) stone++;
                double moved = p0.distanceTo(mc.player.position());
                boolean flying = get(NoClip.class).flying();
                SelfTest.shot2("91-noclip-fliegen");
                off(get(NoClip.class));
                boolean back = mc.getCameraEntity() == mc.player && !get(Freecam.class).isEnabled();
                result(String.format(Locale.ROOT, "NoClip fliegen: Kamera durch die Wand=%s (z %.1f), Wand heil %d/27, Spieler bewegt %.2f (soll 0), fliegt=%s, danach Kamera zurück=%s %s",
                        yes(through), camZ - b.getZ(), stone, moved, yes(flying), yes(back), ok(through && stone == 27 && moved < 0.3 && flying && back)));
                cmd("fill " + blk(b.offset(-1, 0, 3)) + " " + blk(b.offset(1, 2, 5)) + " minecraft:air");
                next();
            }
            // ------------------------------------------------ Bereichs-Miner: ///miner x1 y1 z1 x2 y2 z2
            case 706 -> {
                if (!after(10)) return true;
                cmd("fill " + blk(b.offset(2, 0, 2)) + " " + blk(b.offset(4, 1, 4)) + " minecraft:stone");
                tp(b.getX() + 0.5, b.getY(), b.getZ() + 0.5);
                cmd("clear @s");
                cmd("item replace entity @s hotbar.0 with minecraft:diamond_pickaxe");
                cmd("effect give @s minecraft:instant_health 1 10 true");
                next();
            }
            case 707 -> {
                if (!after(20)) return true;
                BlockPos p1 = b.offset(2, 1, 2), p2 = b.offset(4, 0, 4);
                n0 = 0;
                t("///miner " + blk(p1) + " " + blk(p2));
                next();
            }
            case 708 -> {
                int left = 0;
                for (BlockPos q : BlockPos.betweenClosed(b.offset(2, 0, 2), b.offset(4, 1, 4))) if (!mc.level.getBlockState(q).isAir()) left++;
                if (local() % 100 == 0) log("Bereichs-Miner " + local() + ": " + get(AutoMine.class).debugState());
                if (left > 0 && !after(1500)) return true;
                AutoMine am = get(AutoMine.class);
                int floor = 0;
                for (BlockPos q : BlockPos.betweenClosed(b.offset(2, -1, 2), b.offset(4, -1, 4))) if (!mc.level.getBlockState(q).isAir()) floor++;
                SelfTest.shot2("92-bereichs-miner");
                boolean stopped = !am.isEnabled() || left == 0;
                result("Bereichs-Miner: 18 Blöcke im Bereich, noch übrig " + left + ", Boden darunter heil " + floor + "/9, festgehangen " + am.unstuckCount + "x "
                        + ok(left == 0 && floor == 9 && stopped));
                off(am);
                SelfTest.jump(720);
            }
            // ------------------------------------------------ AutoMine-Schnellschalter: Helfer gehen mit an und wieder aus
            case 720 -> {
                if (!after(10)) return true;
                for (Class<? extends Module> c : List.of(XRay.class, Fullbright.class, NoFall.class, FastBreak.class, AutoTotem.class)) off(get(c));
                t("///set automine mitxray an");
                t("///set automine mithell an");
                t("///mine diamond");
                next();
            }
            case 721 -> {
                if (!after(20)) return true;
                boolean xr = get(XRay.class).isEnabled(), fb = get(Fullbright.class).isEnabled(), nf = get(NoFall.class).isEnabled();
                t("///set automine mitnofall an"); // während er läuft umschalten
                next();
                f1 = xr && fb && !nf;
            }
            case 722 -> {
                if (!after(20)) return true;
                boolean nf = get(NoFall.class).isEnabled();
                int helpers = get(AutoMine.class).helpersActive();
                t("///mine stop");
                next();
                f2 = nf && helpers == 3;
            }
            case 723 -> {
                if (!after(10)) return true;
                boolean allOff = !get(XRay.class).isEnabled() && !get(Fullbright.class).isEnabled() && !get(NoFall.class).isEnabled();
                result("AutoMine-Schalter: X-Ray + Fullbright gehen mit an=" + yes(f1) + ", NoFall im Laufen dazugeschaltet=" + yes(f2)
                        + ", beim Stoppen wieder aus=" + yes(allOff) + " " + ok(f1 && f2 && allOff));
                t("///set automine mitxray aus");
                t("///set automine mithell aus");
                t("///set automine mitnofall aus");
                next();
            }
            // ------------------------------------------------ GodPvP: beste Waffe + Mace beim Fliegen
            case 724 -> {
                if (!after(10)) return true;
                for (String m : new String[]{"killaura", "reach", "aimassist", "triggerbot", "criticals", "maceswap", "shieldbreaker", "fly", "godpvp"}) {
                    Module mm = TeizenClient.modules().byName(m);
                    if (mm != null && mm.isEnabled()) mm.setEnabled(false);
                }
                cmd("clear @s");
                cmd("item replace entity @s hotbar.0 with minecraft:wooden_sword");
                cmd("item replace entity @s hotbar.1 with minecraft:mace");
                cmd("item replace entity @s hotbar.2 with minecraft:diamond_sword");
                cmd("fill " + blk(b.offset(-4, 0, -4)) + " " + blk(b.offset(11, 8, 11)) + " minecraft:air");
                tp(b.getX() + 0.5, b.getY() + 2, b.getZ() + 0.5);
                cmd(String.format(Locale.ROOT, "summon minecraft:zombie %d %d %d {NoAI:1b,PersistenceRequired:1b,attributes:[{id:\"minecraft:max_health\",base:300}],Health:300f}",
                        b.getX() + 2, b.getY(), b.getZ()));
                dev.teizen.client.util.Inv.select(0);
                t("///set fly doppelsprung aus");
                next();
            }
            case 725 -> {
                if (!after(20)) return true;
                if (local() == 20) {
                    n0 = get(MaceSwap.class).fakeFalls;
                    n1 = get(GodPvP.class).weaponPicks;
                    on(get(Fly.class));
                    t("///godpvp");
                    return true;
                }
                if (!after(120)) return true;
                var zs = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, new net.minecraft.world.phys.AABB(b).inflate(8), e -> e.isAlive());
                float hp = zs.isEmpty() ? 0 : zs.get(0).getHealth();
                boolean mace = get(MaceSwap.class).isEnabled(), sb = get(ShieldBreaker.class).isEnabled();
                int ff = get(MaceSwap.class).fakeFalls - n0;
                int picks = get(GodPvP.class).weaponPicks - n1;
                boolean best = mc.player.getMainHandItem().is(net.minecraft.world.item.Items.DIAMOND_SWORD) || picks > 0;
                SelfTest.shot2("93-godpvp-fliegen");
                t("///godpvp");
                off(get(Fly.class));
                result(String.format(Locale.ROOT, "GodPvP: Mace+Schildbrecher an=%s, beste Waffe genommen=%s (%dx), beim Fliegen Mace-Sturz gezeigt=%dx, Zombie 300 -> %.0f Leben %s",
                        yes(mace && sb), yes(best), picks, ff, hp, ok(mace && sb && best && ff > 0 && hp < 300 - 30)));
                cmd("kill @e[type=minecraft:zombie,distance=..20]");
                SelfTest.jump(726);
            }
            // ------------------------------------------------ Neues Glas-Menü: Ansicht "Alle" + Klick-Geräusch
            case 726 -> {
                if (!after(10)) return true;
                dev.teizen.client.gui.ClickGui.showAll();
                mc.gui.setScreen(new dev.teizen.client.gui.ClickGui());
                next();
            }
            case 727 -> {
                if (!after(20)) return true;
                SelfTest.shot2("94a-menue-alle");
                SelfTest.log2("Wegpunkte: " + dev.teizen.client.util.Waypoints.all().size() + " – " + dev.teizen.client.util.Waypoints.source);
                boolean open = mc.gui.screen() instanceof dev.teizen.client.gui.ClickGui;
                int before = dev.teizen.client.gui.Clicks.played;
                dev.teizen.client.gui.Clicks.cycle(1);
                dev.teizen.client.gui.Clicks.cycle(-1);
                // Tippen ohne Klick ins Suchfeld darf NICHT suchen
                int shown = open ? ((dev.teizen.client.gui.ClickGui) mc.gui.screen()).shownModules().size() : 0;
                if (open) ((dev.teizen.client.gui.ClickGui) mc.gui.screen()).charTyped(new net.minecraft.client.input.CharacterEvent('x'));
                int after = open ? ((dev.teizen.client.gui.ClickGui) mc.gui.screen()).shownModules().size() : -1;
                result("Glas-Menü: offen=" + yes(open) + ", Klick-Geräusch gespielt=" + (dev.teizen.client.gui.Clicks.played - before) + "x (" + dev.teizen.client.gui.Clicks.name()
                        + "), Tippen startet keine Suche=" + yes(shown == after) + " " + ok(open && dev.teizen.client.gui.Clicks.played - before == 2 && shown == after && shown > 50));
                mc.gui.setScreen(null);
                next();
            }
            // ------------------------------------------------ Autopilot (Art fly): 40 Blöcke weit fliegen und landen
            case 728 -> {
                if (!after(10)) return true;
                Autopilot ap = get(Autopilot.class);
                ap.setting("art").setText("fly");
                ap.setting("hoehe").setNumber(mc.player.getY() + 8);
                ap.target(mc.player.getX() + 40, mc.player.getZ(), "Test");
                d1 = mc.player.getX() + 40;
                on(ap);
                next();
            }
            case 729 -> {
                Autopilot ap = get(Autopilot.class);
                if (ap.isEnabled() && !after(400)) return true;
                double off = Math.abs(mc.player.getX() - d1);
                result(String.format(Locale.ROOT, "Autopilot (fly): angekommen=%s, Abstand zum Ziel %.1f, gelandet und aus=%s %s",
                        yes(ap.arrived), off, yes(!ap.isEnabled() && mc.player.onGround()), ok(ap.arrived && off < 6 && !ap.isEnabled())));
                SelfTest.log2("Autopilot-Test: angekommen=" + ap.arrived + " abstand=" + off);
                off(ap);
                off(get(Fly.class));
                ap.setting("art").setText("elytra");
                SelfTest.jump(710);
            }
            // ------------------------------------------------ AutoBrush: hinter einer Erdwand liegt Suspicious Sand
            case 710 -> {
                if (!after(20)) return true;
                BlockPos b = mc.player.blockPosition();
                int x = b.getX(), y = b.getY(), z = b.getZ();
                cmd("fill " + (x - 1) + " " + (y - 1) + " " + (z - 1) + " " + (x + 8) + " " + (y - 1) + " " + (z + 1) + " stone");
                cmd("fill " + (x - 1) + " " + y + " " + (z - 2) + " " + (x + 8) + " " + (y + 3) + " " + (z + 2) + " air");
                cmd("fill " + (x - 1) + " " + y + " " + (z - 2) + " " + (x + 8) + " " + (y + 2) + " " + (z - 2) + " stone");
                cmd("fill " + (x - 1) + " " + y + " " + (z + 2) + " " + (x + 8) + " " + (y + 2) + " " + (z + 2) + " stone");
                cmd("fill " + (x + 3) + " " + y + " " + (z - 1) + " " + (x + 3) + " " + (y + 2) + " " + (z + 1) + " dirt");
                cmd("setblock " + (x + 7) + " " + y + " " + z + " minecraft:suspicious_sand");
                cmd("item replace entity @s hotbar.4 with minecraft:brush");
                brushPos = new BlockPos(x + 7, y, z);
                next();
            }
            case 711 -> {
                if (!after(20)) return true;
                AutoBrush ab = get(AutoBrush.class);
                ab.setting("beute").setText("diamond");
                ab.setting("beutemenge").setNumber(2);
                on(ab);
                next();
            }
            case 712 -> {
                AutoBrush ab = get(AutoBrush.class);
                var st = mc.level.getBlockState(brushPos);
                boolean still = st.is(net.minecraft.world.level.block.Blocks.SUSPICIOUS_SAND);
                if (still && !after(700)) return true;
                int dia = 0;
                for (var e : mc.level.entitiesForRendering())
                    if (e instanceof net.minecraft.world.entity.item.ItemEntity ie && ie.getItem().is(net.minecraft.world.item.Items.DIAMOND)) dia += ie.getItem().getCount();
                for (int i = 0; i < 36; i++) { var it = mc.player.getInventory().getItem(i); if (it.is(net.minecraft.world.item.Items.DIAMOND)) dia += it.getCount(); }
                boolean sand = st.is(net.minecraft.world.level.block.Blocks.SAND);
                result("AutoBrush: Block danach=" + st.getBlock().getName().getString() + " (heil geblieben=" + yes(sand) + "), Diamanten als Beute=" + dia
                        + ", Abstand " + String.format(Locale.ROOT, "%.1f", Math.sqrt(mc.player.blockPosition().distSqr(brushPos))) + ", Status " + ab.info()
                        + (mc.getSingleplayerServer() == null ? " (Test-Server ist kein Einzelspieler: Beute-Einstellung wirkt nur in eigener Welt -> hier nur Pinseln geprüft, Beute NICHT getestet) " + ok(sand)
                        : " " + ok(sand && dia >= 2)));
                SelfTest.log2("AutoBrush-Test: sand=" + sand + " dia=" + dia + " status=" + ab.info());
                off(ab);
                ab.setting("beute").setText("");
                next();
            }
            // ------------------------------------------------ XRay: Litematica-Fehler (falsch = lila, fehlt = rot)
            case 713 -> {
                if (!after(10)) return true;
                BlockPos b = mc.player.blockPosition().above(3);
                cmd("setblock " + b.getX() + " " + b.getY() + " " + b.getZ() + " stone");
                cmd("setblock " + (b.getX() + 2) + " " + b.getY() + " " + b.getZ() + " air");
                cmd("setblock " + (b.getX() + 4) + " " + b.getY() + " " + b.getZ() + " stone");
                var ov = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
                ov.put(b, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());                 // falsch
                ov.put(b.east(2), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());        // fehlt
                ov.put(b.east(4), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());        // passt
                // großer, fast leerer Bau darüber (über 20.000 fehlende Blöcke) mit einem falschen Block ganz oben:
                // der falsche muss trotzdem gefunden werden (vorher war die Liste schon mit "fehlt" voll)
                BlockPos me0 = mc.player.blockPosition();
                for (int dy = 4; dy <= 20; dy++)
                    for (int dx = -20; dx <= 20; dx++)
                        for (int dz = -20; dz <= 20; dz++)
                            ov.put(me0.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                wrongTop = me0.offset(5, 18, 5);
                cmd("setblock " + wrongTop.getX() + " " + wrongTop.getY() + " " + wrongTop.getZ() + " dirt");
                dev.teizen.client.compat.LitematicaCompat.testOverride = ov;
                brushPos = b;
                XRay x = get(XRay.class);
                x.schem.setBool(true);
                x.schemWhat.setText("falsch,fehlt");
                on(x);
                next();
            }
            case 714 -> {
                if (!after(120)) return true;
                XRay x = get(XRay.class);
                var r = x.schemCheck.results();
                var k1 = r.get(brushPos); var k2 = r.get(brushPos.east(2)); var k3 = r.get(brushPos.east(4));
                SelfTest.shot2("95-xray-schematic");
                result("XRay Schematic: falsch=" + k1 + " fehlt=" + k2 + " passt=" + k3 + " gezeichnet=" + x.schemDrawn + " "
                        + ok(k1 == dev.teizen.client.util.SchematicCheck.Kind.FALSCH && k2 == dev.teizen.client.util.SchematicCheck.Kind.FEHLT && k3 == null));
                SelfTest.log2("XRay-Schematic-Test: " + k1 + " " + k2 + " " + k3 + " drawn=" + x.schemDrawn);
                SelfTest.log2("XRay-Schematic-Gross: falschOben=" + r.get(wrongTop) + " fehler=" + r.size());
                // Block-Liste: "stone" (fehlt) einzeln ausschalten -> nur noch 1 gezeichnet, "dirt" bleibt an
                var bl = x.schemBlocks.choiceList();
                int before = x.schemDrawn;
                x.schemBlocks.toggleOption("stone");
                d1 = before;
                SelfTest.log2("XRay-Schematic-Bloecke: liste=" + bl + " stoneAn=" + x.schemBlocks.isOn("stone") + " dirtAn=" + x.schemBlocks.isOn("dirt"));
                // richtig setzen -> Fehler muss sofort verschwinden
                cmd("setblock " + brushPos.getX() + " " + brushPos.getY() + " " + brushPos.getZ() + " dirt");
                next();
            }
            case 715 -> {
                if (!after(10)) return true;
                XRay x = get(XRay.class);
                int drawnFiltered = x.schemDrawn;
                SelfTest.log2("XRay-Schematic-Filter: vorher=" + (int) d1 + " nachher=" + drawnFiltered);
                x.schemBlocks.setText("");
                boolean gone = x.schemCheck.results().get(brushPos) == null;
                result("XRay Schematic: richtig gesetzter Block verschwindet=" + yes(gone) + " " + ok(gone));
                SelfTest.log2("XRay-Schematic-Fix: gone=" + gone);
                cmd("setblock " + wrongTop.getX() + " " + wrongTop.getY() + " " + wrongTop.getZ() + " air");
                dev.teizen.client.compat.LitematicaCompat.testOverride = null;
                x.schem.setBool(false);
                off(x);
                next();
            }
            // ------------------------------------------------ XRay mit ECHTER Litematica-Schematic (teizentest)
            case 716 -> {
                if (!after(10)) return true;
                if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("litematica")) { result("XRay echte Schematic: Litematica fehlt"); SelfTest.jump(730); return true; }
                dev.teizen.client.compat.LitematicaCompat.removePlacement("teizentest", null);
                BlockPos so = mc.player.blockPosition().offset(3, 0, 3);
                cmd("fill " + so.getX() + " " + so.getY() + " " + so.getZ() + " " + (so.getX() + 8) + " " + (so.getY() + 6) + " " + (so.getZ() + 8) + " air");
                String err = dev.teizen.client.compat.LitematicaCompat.loadAndPlace("teizentest", so);
                SelfTest.log2("XRay-Echt: laden=" + (err == null ? "ok" : err) + " platzierungen=" + dev.teizen.client.compat.LitematicaCompat.placementCount()
                        + " boxen=" + dev.teizen.client.compat.LitematicaCompat.regionBoxes().size());
                brushPos = so;
                XRay x = get(XRay.class);
                x.schem.setBool(true);
                x.schemWhat.setText("falsch,fehlt");
                x.schemBlocks.setText("");
                on(x);
                next();
            }
            case 717 -> {
                if (!after(80)) return true;
                XRay x = get(XRay.class);
                int fehlt = 0, falsch = 0;
                for (var k : x.schemCheck.results().values()) { if (k == dev.teizen.client.util.SchematicCheck.Kind.FEHLT) fehlt++; else if (k == dev.teizen.client.util.SchematicCheck.Kind.FALSCH) falsch++; }
                int sample = 0, nonAir = 0;
                for (BlockPos p : BlockPos.betweenClosed(brushPos, brushPos.offset(8, 6, 8))) {
                    var st = dev.teizen.client.compat.LitematicaCompat.schematicState(p);
                    sample++;
                    if (st != null && !st.isAir()) nonAir++;
                }
                mc.player.setXRot(30);
                mc.player.setYRot(-45);
                SelfTest.shot2("95c-xray-echte-schematic");
                SelfTest.log2("XRay-Echt: fehlt=" + fehlt + " falsch=" + falsch + " gezeichnet=" + x.schemDrawn + " hologramm=" + nonAir + "/" + sample
                        + " boxen=" + dev.teizen.client.compat.LitematicaCompat.regionBoxes().stream().map(java.util.Arrays::toString).toList() + " ich=" + mc.player.blockPosition().toShortString());
                result("XRay echte Schematic: fehlt=" + fehlt + ", gezeichnet=" + x.schemDrawn + " " + ok(fehlt > 0 && x.schemDrawn > 0));
                next();
            }
            case 718 -> {
                if (!after(5)) return true;
                dev.teizen.client.compat.LitematicaCompat.removePlacement("teizentest", null);
                XRay x = get(XRay.class);
                x.schem.setBool(false);
                off(x);
                SelfTest.jump(773);
            }
            // ------------------------------------------------ Autopilot: Mauer unter einer Decke -> Umweg, nichts abbauen
            case 773 -> {
                if (!after(10)) return true;
                BlockPos b = mc.player.blockPosition();
                int x = b.getX(), y = b.getY() + 20, z = b.getZ();
                cmd("fill " + (x - 2) + " " + (y - 1) + " " + (z - 6) + " " + (x + 24) + " " + (y + 2) + " " + (z + 6) + " stone");
                cmd("fill " + (x - 1) + " " + y + " " + (z - 5) + " " + (x + 23) + " " + (y + 1) + " " + (z + 5) + " air");
                cmd("fill " + (x + 8) + " " + y + " " + (z - 3) + " " + (x + 8) + " " + (y + 1) + " " + (z + 3) + " stone");
                cmd("item replace entity @s hotbar.0 with minecraft:diamond_pickaxe");
                tp(x + 0.5, y, z + 0.5);
                apBase = new BlockPos(x, y, z);
                next();
            }
            case 774 -> {
                if (!after(20)) return true;
                Autopilot ap = get(Autopilot.class);
                ap.setting("art").setText("fly");
                ap.setting("hoehe").setNumber(apBase.getY());
                ap.setting("tempo").setNumber(0.6);
                ap.setting("abbauen").setBool(true);
                ap.target(apBase.getX() + 20.5, apBase.getZ() + 0.5, "Umweg-Test");
                on(ap);
                next();
            }
            case 775 -> {
                Autopilot ap = get(Autopilot.class);
                if (ap.isEnabled() && !after(500)) return true;
                double off = Math.hypot(mc.player.getX() - (apBase.getX() + 20.5), mc.player.getZ() - (apBase.getZ() + 0.5));
                boolean wall = mc.level.getBlockState(apBase.offset(8, 0, 0)).is(net.minecraft.world.level.block.Blocks.STONE);
                result("Autopilot Umweg: angekommen=" + yes(ap.arrived) + ", Umwege=" + ap.detours + ", abgebaut=" + ap.mined + ", Mauer heil=" + yes(wall) + " "
                        + ok(ap.arrived && off < 6 && ap.mined == 0 && wall));
                SelfTest.log2("Autopilot-Umweg: angekommen=" + ap.arrived + " abstand=" + off + " umwege=" + ap.detours + " abgebaut=" + ap.mined + " mauer=" + wall);
                off(ap);
                next();
            }
            // ------------------------------------------------ Autopilot: geschlossener Tunnel -> erst dann abbauen
            case 776 -> {
                if (!after(10)) return true;
                int x = apBase.getX(), y = apBase.getY() + 6, z = apBase.getZ();
                cmd("fill " + (x - 3) + " " + (y - 1) + " " + (z - 2) + " " + (x + 24) + " " + (y + 2) + " " + (z + 2) + " stone");
                cmd("fill " + (x - 3) + " " + (y - 1) + " " + (z - 2) + " " + (x + 24) + " " + (y + 3) + " " + (z + 2) + " stone");
                // 3 hoch, damit er zwischen zwei Blockhöhen fliegt (berührt dann 3 Schichten)
                cmd("fill " + (x - 2) + " " + y + " " + z + " " + (x + 7) + " " + (y + 2) + " " + z + " air");
                cmd("fill " + (x + 12) + " " + y + " " + z + " " + (x + 23) + " " + (y + 2) + " " + z + " air");
                tp(x + 0.5, y, z + 0.5);
                apBase = new BlockPos(x, y, z);
                next();
            }
            case 777 -> {
                if (!after(20)) return true;
                Autopilot ap = get(Autopilot.class);
                ap.setting("hoehe").setNumber(apBase.getY() + 0.6);
                ap.target(apBase.getX() + 20.5, apBase.getZ() + 0.5, "Tunnel-Test");
                on(ap);
                next();
            }
            case 778 -> {
                Autopilot ap = get(Autopilot.class);
                if (SelfTest.local() % 20 == 0 && mc.player != null)
                    SelfTest.log2(String.format(java.util.Locale.ROOT, "Tunnel-Diagnose t=%d pos=%.2f/%.3f/%.2f vy=%.3f boden=%s fliegt=%s mined=%d %s", SelfTest.local(),
                            mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getDeltaMovement().y, mc.player.onGround(), mc.player.getAbilities().flying, ap.mined, ap.debugState()));
                if (ap.isEnabled() && !after(900)) return true;
                double off = Math.hypot(mc.player.getX() - (apBase.getX() + 20.5), mc.player.getZ() - (apBase.getZ() + 0.5));
                result("Autopilot Tunnel: angekommen=" + yes(ap.arrived) + ", abgebaut=" + ap.mined + " " + ok(ap.arrived && off < 6 && ap.mined > 0));
                SelfTest.log2("Autopilot-Tunnel: angekommen=" + ap.arrived + " abstand=" + off + " abgebaut=" + ap.mined + " umwege=" + ap.detours);
                off(ap);
                next();
            }
            // ------------------------------------------------ Autopilot: geschlossener Raum (wie beim Spawner) -> raus
            case 779 -> {
                if (!after(10)) return true;
                int x = apBase.getX(), y = apBase.getY() + 8, z = apBase.getZ();
                cmd("fill " + (x - 4) + " " + (y - 1) + " " + (z - 4) + " " + (x + 4) + " " + (y + 9) + " " + (z + 4) + " stone");
                cmd("fill " + (x - 3) + " " + y + " " + (z - 3) + " " + (x + 3) + " " + (y + 3) + " " + (z + 3) + " air");
                cmd("fill " + (x + 5) + " " + (y + 10) + " " + (z - 3) + " " + (x + 24) + " " + (y + 14) + " " + (z + 3) + " air");
                tp(x + 0.5, y, z + 0.5);
                apBase = new BlockPos(x, y, z);
                next();
            }
            case 780 -> {
                if (!after(20)) return true;
                Autopilot ap = get(Autopilot.class);
                ap.setting("hoehe").setNumber(apBase.getY() + 11);
                ap.target(apBase.getX() + 20.5, apBase.getZ() + 0.5, "Raum-Test");
                on(ap);
                next();
            }
            case 781 -> {
                Autopilot ap = get(Autopilot.class);
                if (ap.isEnabled() && !after(1400)) return true;
                double off = Math.hypot(mc.player.getX() - (apBase.getX() + 20.5), mc.player.getZ() - (apBase.getZ() + 0.5));
                result("Autopilot Raum: raus und angekommen=" + yes(ap.arrived) + ", abgebaut=" + ap.mined + " " + ok(ap.arrived && off < 6));
                SelfTest.log2("Autopilot-Raum: angekommen=" + ap.arrived + " abstand=" + off + " abgebaut=" + ap.mined + " umwege=" + ap.detours + " y=" + mc.player.getY());
                off(ap);
                off(get(Fly.class));
                ap.setting("art").setText("elytra");
                ap.setting("tempo").setNumber(1.5);
                next();
            }
            // ------------------------------------------------ NoClip: nach "Neustart" wieder raus, sicher aus der Wand
            case 782 -> {
                if (!after(10)) return true;
                cmd("gamemode survival");
                NoClip nc = get(NoClip.class);
                nc.setting("modus").setText("auto");
                next();
            }
            case 783 -> {
                if (!after(20)) return true;
                on(get(NoClip.class));
                next();
            }
            case 784 -> {
                if (!after(30)) return true;
                NoClip nc = get(NoClip.class);
                boolean spec = mc.gameMode.getPlayerMode() == net.minecraft.world.level.GameType.SPECTATOR;
                nc.simulateRestart(); // gemerkter Modus kommt aus der Datei, nicht aus dem Speicher
                BlockPos b = mc.player.blockPosition();
                cmd("fill " + (b.getX() - 1) + " " + b.getY() + " " + (b.getZ() - 1) + " " + (b.getX() + 1) + " " + (b.getY() + 3) + " " + (b.getZ() + 1) + " stone");
                ncWasSpec = spec;
                next();
            }
            case 785 -> {
                if (!after(20)) return true;
                off(get(NoClip.class));
                next();
            }
            case 786 -> {
                if (!after(30)) return true;
                var gm = mc.gameMode.getPlayerMode();
                boolean free = mc.level.noCollision(mc.player, mc.player.getBoundingBox());
                result("NoClip raus: war Zuschauer=" + yes(ncWasSpec) + ", jetzt " + gm.getName() + ", nicht in der Wand=" + yes(free) + " "
                        + ok(ncWasSpec && gm == net.minecraft.world.level.GameType.SURVIVAL && free));
                SelfTest.log2("NoClip-Raus: warZuschauer=" + ncWasSpec + " jetzt=" + gm.getName() + " frei=" + free + " gespeichert=" + NoClip.savedPrev);
                next();
            }
            // ------------------------------------------------ Tasten bleiben gespeichert (auch Ä/Ö/Ü auf 26.3)
            case 787 -> {
                if (!after(5)) return true;
                NoClip nc = get(NoClip.class);
                int old = nc.key;
                // eine Taste, die es im alten Format nicht gibt: 26.3 = "ä" (SDL 228), 26.2 = GLFW_KEY_WORLD_1 (161)
                int test = dev.teizen.client.compat.K.SYSTEM.equals("sdl") ? 228 : 161;
                nc.key = test;
                dev.teizen.client.core.Config.save();
                nc.key = -1;
                dev.teizen.client.core.Config.load();
                int back = nc.key;
                result("Taste gespeichert (" + dev.teizen.client.compat.K.SYSTEM + "): gesetzt=" + test + ", nach Laden=" + back + " " + ok(back == test));
                SelfTest.log2("Taste-Speichern: system=" + dev.teizen.client.compat.K.SYSTEM + " gesetzt=" + test + " geladen=" + back);
                // kaputter alter Wert in einer Funktion davor darf die Tasten danach nicht löschen
                nc.key = test;
                var cfgFile = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("teizenclient.json");
                boolean broken = false; int back2 = -2; int errs = 0; boolean backup = false;
                try {
                    var root = dev.teizen.client.core.Config.toJson();
                    var fn = root.getAsJsonObject("funktionen");
                    for (var en : fn.entrySet()) {
                        var fo = en.getValue().getAsJsonObject();
                        if (en.getKey().equals("NoClip") || !fo.has("einstellungen")) continue;
                        var st = fo.getAsJsonObject("einstellungen");
                        for (var se : st.entrySet()) if (se.getValue().isJsonPrimitive() && se.getValue().getAsJsonPrimitive().isNumber()) { st.addProperty(se.getKey(), "kaputt"); broken = true; break; }
                        if (broken) break;
                    }
                    root.add("hudPositionen", new com.google.gson.JsonPrimitive("kaputt"));
                    java.nio.file.Files.writeString(cfgFile, root.toString());
                    java.nio.file.Files.deleteIfExists(cfgFile.resolveSibling("teizenclient-ladefehler.json"));
                    nc.key = -1;
                    dev.teizen.client.core.Config.load();
                    back2 = nc.key;
                    errs = dev.teizen.client.core.Config.loadErrors;
                    backup = java.nio.file.Files.exists(cfgFile.resolveSibling("teizenclient-ladefehler.json"));
                } catch (Exception ex) { SelfTest.log2("Kaputt-Test: " + ex); }
                result("Tasten trotz kaputtem Wert geladen: kaputt gemacht=" + yes(broken) + ", Fehler übersprungen=" + errs + ", Taste=" + back2 + ", Sicherung=" + yes(backup)
                        + " " + ok(broken && errs >= 2 && back2 == test && backup));
                nc.key = old;
                dev.teizen.client.core.Config.save();
                next();
            }
            // ------------------------------------------------ AntiLevitation: Levitation 5 -> bleibt unten
            case 788 -> {
                if (!after(5)) return true;
                BlockPos b = mc.player.blockPosition();
                cmd("fill " + (b.getX() - 2) + " " + (b.getY() - 1) + " " + (b.getZ() - 2) + " " + (b.getX() + 2) + " " + (b.getY() - 1) + " " + (b.getZ() + 2) + " stone");
                cmd("fill " + (b.getX() - 2) + " " + b.getY() + " " + (b.getZ() - 2) + " " + (b.getX() + 2) + " " + (b.getY() + 12) + " " + (b.getZ() + 2) + " air");
                on(get(AntiLevitation.class));
                next();
            }
            case 789 -> {
                if (!after(20)) return true;
                d1 = mc.player.getY();
                cmd("effect give @s minecraft:levitation 10 5");
                next();
            }
            case 790 -> {
                if (!after(40)) return true;
                AntiLevitation al = get(AntiLevitation.class);
                double rise = mc.player.getY() - d1;
                boolean has = mc.player.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION);
                result("AntiLevitation: gestiegen " + String.format(Locale.ROOT, "%.2f", rise) + " Blöcke, entfernt=" + al.removed + " " + ok(rise < 0.5 && al.removed > 0 && !has));
                SelfTest.log2("AntiLevitation-Test: rise=" + rise + " removed=" + al.removed + " hatEffekt=" + has);
                off(al);
                cmd("effect clear @s");
                next();
            }
            // ------------------------------------------------ Fly: Shift loslassen -> stoppt (gedrückt halten + Umschalten)
            case 791 -> {
                if (!after(5)) return true;
                BlockPos b = mc.player.blockPosition();
                apBase = b;
                cmd("fill " + (b.getX() - 2) + " " + (b.getY() + 1) + " " + (b.getZ() - 2) + " " + (b.getX() + 2) + " " + (b.getY() + 80) + " " + (b.getZ() + 2) + " air");
                Fly fly = get(Fly.class);
                fly.setting("modus").setText("kreativ");
                fly.setting("tempo").setNumber(4);
                on(fly);
                on(get(NoFall.class));
                flyRound = 0;
                next();
            }
            case 792 -> {
                if (!after(10)) return true;
                tp(apBase.getX() + 0.5, apBase.getY() + 70, apBase.getZ() + 0.5);
                next();
            }
            case 793 -> {
                // Runde 0: Shift gedrückt halten; Runde 1: Umschalt-Schleichen (Taste einmal tippen = an, nochmal = aus)
                if (!after(20)) return true;
                mc.player.getAbilities().flying = true; // wie 2x Leertaste
                boolean toggle = flyRound == 1;
                mc.options.toggleCrouch().set(toggle);
                mc.options.keyShift.setDown(true);
                if (toggle) mc.options.keyShift.setDown(false);
                d1 = mc.player.getY();
                next();
            }
            case 794 -> {
                if (!after(10)) return true;
                boolean toggle = flyRound == 1;
                double sank = d1 - mc.player.getY();
                if (toggle) { mc.options.keyShift.setDown(true); mc.options.keyShift.setDown(false); }
                else mc.options.keyShift.setDown(false);
                Fly.logPackets = 8;
                SelfTest.log2("Fly-Shift " + (toggle ? "umschalten" : "halten") + ": gesunken=" + String.format(Locale.ROOT, "%.2f", sank)
                        + " flying=" + mc.player.getAbilities().flying + " shiftNochUnten=" + mc.options.keyShift.isDown());
                next();
            }
            case 795 -> {
                if (!after(10)) return true;
                d1 = mc.player.getY();
                next();
            }
            case 796 -> {
                if (!after(20)) return true;
                boolean toggle = flyRound == 1;
                double after = d1 - mc.player.getY();
                result("Fly Shift " + (toggle ? "umschalten" : "halten") + ": nach dem Loslassen noch gesunken " + String.format(Locale.ROOT, "%.2f", after) + " " + ok(after < 0.5));
                SelfTest.log2("Fly-Shift-Stop " + (toggle ? "umschalten" : "halten") + ": nachher=" + String.format(Locale.ROOT, "%.2f", after)
                        + " shift=" + mc.options.keyShift.isDown() + " flying=" + mc.player.getAbilities().flying + " wiederAn=" + get(Fly.class).flyRestored
                        + " vy=" + String.format(Locale.ROOT, "%.3f", mc.player.getDeltaMovement().y));
                if (flyRound++ == 0) { SelfTest.jump(792); return true; }
                mc.options.toggleCrouch().set(false);
                mc.options.keyShift.setDown(false);
                off(get(Fly.class));
                off(get(NoFall.class));
                next();
            }
            // ------------------------------------------------ TreeBot: 3 Bäume fällen, Holzhaus bleibt stehen
            case 797 -> {
                if (!after(10)) return true;
                BlockPos b = mc.player.blockPosition();
                int x = b.getX(), y = b.getY(), z = b.getZ();
                apBase = b;
                cmd("fill " + (x - 14) + " " + (y - 1) + " " + (z - 14) + " " + (x + 14) + " " + (y - 1) + " " + (z + 14) + " grass_block");
                cmd("fill " + (x - 14) + " " + y + " " + (z - 14) + " " + (x + 14) + " " + (y + 30) + " " + (z + 14) + " air");
                cmd("place feature minecraft:oak " + (x + 5) + " " + y + " " + z);
                cmd("place feature minecraft:birch " + (x - 5) + " " + y + " " + (z + 4));
                cmd("place feature minecraft:spruce " + x + " " + y + " " + (z - 7));
                // "Holzhaus": Holzsäule mit Brettern, ohne Blätter -> muss stehen bleiben
                cmd("fill " + (x + 8) + " " + y + " " + (z + 8) + " " + (x + 8) + " " + (y + 3) + " " + (z + 8) + " oak_log");
                cmd("fill " + (x + 9) + " " + y + " " + (z + 8) + " " + (x + 10) + " " + (y + 3) + " " + (z + 8) + " oak_planks");
                cmd("clear @s");
                cmd("item replace entity @s hotbar.0 with minecraft:diamond_axe");
                cmd("item replace entity @s hotbar.1 with minecraft:dirt 64");
                cmd("item replace entity @s hotbar.2 with minecraft:oak_sapling 4");
                next();
            }
            case 798 -> {
                if (!after(30)) return true;
                // Befehle laufen in der CI nacheinander mit Pause: erst weitermachen, wenn Haus und Setzlinge wirklich da sind (max 600 Ticks)
                boolean ready = mc.level.getBlockState(apBase.offset(10, 3, 8)).is(net.minecraft.world.level.block.Blocks.OAK_PLANKS)
                        && mc.player.getInventory().getItem(2).is(net.minecraft.world.item.Items.OAK_SAPLING);
                if (!ready && !after(600)) return true;
                if (!ready) log("TreeBot-Aufbau nicht fertig nach 600 Ticks");
                int logs = 0;
                for (BlockPos p : BlockPos.betweenClosed(apBase.offset(-13, 0, -13), apBase.offset(13, 25, 13)))
                    if (mc.level.getBlockState(p).is(net.minecraft.tags.BlockTags.LOGS)) logs++;
                treeLogs0 = logs - 4;
                on(get(TreeBot.class));
                next();
            }
            case 799 -> {
                TreeBot tb = get(TreeBot.class);
                int left = 0;
                for (BlockPos p : BlockPos.betweenClosed(apBase.offset(-13, 0, -13), apBase.offset(13, 25, 13)))
                    if (mc.level.getBlockState(p).is(net.minecraft.tags.BlockTags.LOGS)) left++;
                left -= 4; // Haus
                if (local() % 200 == 0 && left > 0) log("TreeBot-Test " + local() + ": übrig=" + left + " | " + tb.info() + " | " + get(AutoMine.class).debugState());
                if (left > 0 && tb.isEnabled() && !after(2400)) return true;
                int house = 0;
                for (int dy = 0; dy <= 3; dy++) if (mc.level.getBlockState(apBase.offset(8, dy, 8)).is(net.minecraft.world.level.block.Blocks.OAK_LOG)) house++;
                int got = 0;
                for (int i = 0; i < 36; i++) { var it = mc.player.getInventory().getItem(i); if (it.is(net.minecraft.tags.ItemTags.LOGS)) got += it.getCount(); }
                result("TreeBot: Bäume vorher " + treeLogs0 + " Stämme, übrig " + Math.max(0, left) + ", eingesammelt " + got + ", Haus heil " + house + "/4, gepflanzt " + tb.planted
                        + " " + ok(left <= 0 && house == 4 && got >= treeLogs0 - 2));
                SelfTest.log2("TreeBot-Test: vorher=" + treeLogs0 + " uebrig=" + left + " eingesammelt=" + got + " haus=" + house + " gepflanzt=" + tb.planted + " status=" + tb.info());
                off(tb);
                next();
            }
            // ------------------------------------------------ Seed Atlas: deine Einstellung bleibt nach Neu-Betreten
            case 800 -> {
                if (!after(40)) return true;
                if (!dev.teizen.client.compat.SeedMapCompat.seedAtlas()) { result("Seed Atlas merken: Seed Atlas fehlt"); SelfTest.jump(730); return true; }
                SelfTest.log2("SeedAtlas-API: " + dev.teizen.client.compat.SeedMapCompat.atlasConfigMethods());
                String id = dev.teizen.client.compat.SeedMapCompat.atlasFirstMarker();
                atlasId = id;
                // wie wenn du im Menü von Seed Atlas eine Markierung ausschaltest
                dev.teizen.client.compat.SeedMapCompat.atlasSetMarker(id, false);
                boolean read = Boolean.FALSE.equals(dev.teizen.client.compat.SeedMapCompat.atlasMarkerOn(id));
                dev.teizen.client.compat.SeedMapCompat.atlasSnapshot();
                Boolean saved = dev.teizen.client.compat.SeedMapCompat.savedMarkers.get(id);
                // wie ein Zurücksetzen beim Neu-Betreten
                dev.teizen.client.compat.SeedMapCompat.atlasShowAll();
                boolean resetOn = Boolean.TRUE.equals(dev.teizen.client.compat.SeedMapCompat.atlasMarkerOn(id));
                int n = dev.teizen.client.compat.SeedMapCompat.atlasRestore();
                Boolean after = dev.teizen.client.compat.SeedMapCompat.atlasMarkerOn(id);
                result("Seed Atlas merken: " + id + " aus gelesen=" + yes(read) + ", gemerkt=" + saved + ", nach Reset an=" + yes(resetOn) + ", nach Wiederherstellen=" + after
                        + " (" + n + " Markierungen, " + dev.teizen.client.compat.SeedMapCompat.stateApi + ") " + ok(read && Boolean.FALSE.equals(saved) && Boolean.FALSE.equals(after)));
                SelfTest.log2("SeedAtlas-Merken: id=" + id + " gelesen=" + read + " gemerkt=" + saved + " resetAn=" + resetOn + " danach=" + after + " n=" + n + " api=" + dev.teizen.client.compat.SeedMapCompat.stateApi);
                // Ebene aus + Deckkraft ändern -> Seed-Übergabe darf die Ebene nicht wieder anschalten, Deckkraft kommt nach Reset zurück
                Object op0 = dev.teizen.client.compat.SeedMapCompat.atlasGet("opacity");
                int opWant = (op0 instanceof Integer i && i == 40) ? 60 : 40;
                dev.teizen.client.compat.SeedMapCompat.atlasSet("layerEnabled", false);
                dev.teizen.client.compat.SeedMapCompat.atlasSet("opacity", opWant);
                dev.teizen.client.compat.SeedMapCompat.atlasSnapshot();
                dev.teizen.client.compat.SeedMapCompat.giveSeed(12345L, true, java.util.List.of("village", "stronghold"));
                boolean layerStays = Boolean.FALSE.equals(dev.teizen.client.compat.SeedMapCompat.atlasGet("layerEnabled"));
                dev.teizen.client.compat.SeedMapCompat.atlasSet("opacity", opWant == 40 ? 90 : 30);
                dev.teizen.client.compat.SeedMapCompat.atlasRestore();
                Object opAfter = dev.teizen.client.compat.SeedMapCompat.atlasGet("opacity");
                result("Seed Atlas bleibt so: Ebene aus bleibt aus=" + yes(layerStays) + ", Deckkraft " + opWant + " zurück=" + opAfter + " (gemerkt " + dev.teizen.client.compat.SeedMapCompat.savedOther.size() + " weitere) "
                        + ok(layerStays && Integer.valueOf(opWant).equals(opAfter)));
                dev.teizen.client.compat.SeedMapCompat.atlasSet("layerEnabled", true);
                if (op0 != null) dev.teizen.client.compat.SeedMapCompat.atlasSet("opacity", op0);
                Long realSeed = dev.teizen.client.core.Seed.known();
                if (realSeed != null) dev.teizen.client.compat.SeedMapCompat.giveSeed(realSeed, true, java.util.List.of());
                dev.teizen.client.compat.SeedMapCompat.atlasSetMarker(id, true);
                dev.teizen.client.compat.SeedMapCompat.atlasSnapshot();
                next();
            }
            // ------------------------------------------------ TreeBot: zu hoher Baum ohne Erde -> nicht stehen bleiben, nächsten Baum fällen
            case 801 -> {
                if (!after(10)) return true;
                if (apBase == null) apBase = mc.player.blockPosition();
                int x = apBase.getX(), y = apBase.getY(), z = apBase.getZ();
                cmd("fill " + (x - 14) + " " + (y - 1) + " " + (z - 14) + " " + (x + 14) + " " + (y - 1) + " " + (z + 14) + " grass_block");
                cmd("fill " + (x - 14) + " " + y + " " + (z - 14) + " " + (x + 14) + " " + (y + 30) + " " + (z + 14) + " air");
                // hoher Stamm direkt neben dir (14 hoch, Blätter oben) – ohne Erde nicht ganz erreichbar
                cmd("fill " + (x + 2) + " " + y + " " + z + " " + (x + 2) + " " + (y + 13) + " " + z + " oak_log");
                cmd("fill " + (x + 1) + " " + (y + 12) + " " + (z - 1) + " " + (x + 3) + " " + (y + 14) + " " + (z + 1) + " oak_leaves replace air");
                cmd("place feature minecraft:oak " + (x - 6) + " " + y + " " + (z + 3));
                tp(x + 0.5, y, z + 0.5);
                cmd("clear @s");
                cmd("item replace entity @s hotbar.0 with minecraft:diamond_axe");
                next();
            }
            case 802 -> {
                if (!after(30)) return true;
                treeLogs0 = 0;
                for (BlockPos p : BlockPos.betweenClosed(apBase.offset(-10, 0, -1), apBase.offset(-2, 20, 7)))
                    if (mc.level.getBlockState(p).is(net.minecraft.tags.BlockTags.LOGS)) treeLogs0++;
                on(get(TreeBot.class));
                next();
            }
            case 803 -> {
                TreeBot tb = get(TreeBot.class);
                int oak = 0;
                for (BlockPos p : BlockPos.betweenClosed(apBase.offset(-10, 0, -1), apBase.offset(-2, 20, 7)))
                    if (mc.level.getBlockState(p).is(net.minecraft.tags.BlockTags.LOGS)) oak++;
                if (local() % 100 == 0) log("TreeBot-hoch " + local() + ": " + tb.info() + " | " + get(AutoMine.class).debugState());
                if (oak > 0 && tb.isEnabled() && !after(2400)) return true;
                int tall = 0;
                for (int dy = 0; dy <= 13; dy++) if (mc.level.getBlockState(apBase.offset(2, dy, 0)).is(net.minecraft.tags.BlockTags.LOGS)) tall++;
                result("TreeBot hoher Baum ohne Erde: zweiter Baum " + treeLogs0 + " Stämme -> übrig " + oak + ", hoher Stamm noch " + tall + "/14, losgelassen " + tb.stuckTrees
                        + "x, Hänger " + get(AutoMine.class).unstuckCount + " " + ok(treeLogs0 > 0 && oak == 0 && tall < 14));
                SelfTest.log2("TreeBot-hoch: zweiter=" + treeLogs0 + " uebrig=" + oak + " hoch=" + tall + " losgelassen=" + tb.stuckTrees + " haenger=" + get(AutoMine.class).unstuckCount + " status=" + tb.info());
                off(tb);
                next();
            }
            // ------------------------------------------------ Einstellungen: Aussehen, Schrift, Unschärfe
            case 804 -> {
                if (!after(10)) return true;
                var d = dev.teizen.client.gui.Design.get();
                d.akzent.setText("gruen");
                d.durchsichtig.setNumber(80);
                d.ecken.setNumber(0);
                d.groesse.setNumber(120);
                d.schrift.setText("arial");
                d.hintergrund.setText("verschwommen");
                dev.teizen.client.gui.ClickGui gui = new dev.teizen.client.gui.ClickGui();
                mc.gui.setScreen(gui);
                gui.expand(d);
                next();
            }
            case 805 -> {
                if (!after(25)) return true;
                SelfTest.shot2("95-einstellungen-gruen");
                int acc = dev.teizen.client.gui.ClickGui.accentNow();
                boolean green = acc == 0xFF22C55E;
                boolean blur = dev.teizen.client.gui.ClickGui.blurred > 0;
                boolean hidden = !dev.teizen.client.core.ModuleManager.shown(dev.teizen.client.gui.Design.get())
                        && TeizenClient.modules().byName("SkinChanger") == null && TeizenClient.modules().byName("TimeChanger") == null
                        && TeizenClient.modules().byName("WeatherChanger") == null && !dev.teizen.client.core.ModuleManager.shown(get(FakePlayer.class));
                String font = dev.teizen.client.gui.Design.fontKey(false);
                boolean winFont = dev.teizen.client.util.WinFonts.has("arial.ttf");
                result("Einstellungen: Akzent grün=" + yes(green) + ", verschwommen=" + yes(blur) + " (" + dev.teizen.client.gui.ClickGui.blurred + "x), Schrift=" + font + " Datei da=" + yes(winFont)
                        + ", 4 Module raus/versteckt=" + yes(hidden) + " " + ok(green && hidden && "f_arial_normal".equals(font)));
                SelfTest.log2("Design-Test: akzent=" + Integer.toHexString(acc) + " blur=" + dev.teizen.client.gui.ClickGui.blurred + " font=" + font + " win=" + winFont + " hidden=" + hidden);
                // Klick-Geräusch über die Einstellung
                d().klick.setText("Glocke");
                boolean glocke = dev.teizen.client.gui.Clicks.name().equals("Glocke");
                int before = dev.teizen.client.gui.Clicks.played;
                dev.teizen.client.gui.Clicks.play(1f);
                boolean played = dev.teizen.client.gui.Clicks.played > before;
                d().lautstaerke.setNumber(0);
                int b2 = dev.teizen.client.gui.Clicks.played;
                dev.teizen.client.gui.Clicks.play(1f);
                boolean muted = dev.teizen.client.gui.Clicks.played == b2;
                d().lautstaerke.setNumber(70);
                result("Klick: 20 Klänge=" + yes(dev.teizen.client.gui.Clicks.NAMES.length == 21) + ", Glocke gewählt=" + yes(glocke) + ", spielt=" + yes(played) + ", Lautstärke 0 = still=" + yes(muted)
                        + " " + ok(glocke && played && muted && dev.teizen.client.gui.Clicks.NAMES.length == 21));
                mc.gui.setScreen(null);
                next();
            }
            // ------------------------------------------------ Popups + Teizen-Nachrichten
            case 806 -> {
                if (!after(10)) return true;
                d().chat.setText("popup");
                d().popupGroesse.setNumber(150);
                dev.teizen.client.util.Chat.ok("Test-Popup von Teizen");
                next();
            }
            case 807 -> {
                if (!after(10)) return true;
                SelfTest.shot2("96-popup");
                boolean pop = "Test-Popup von Teizen".equals(dev.teizen.client.gui.Popup.last);
                d().chat.setText("chat");
                d().popupGroesse.setNumber(100);
                result("Popup: Teizen-Nachricht als Popup=" + yes(pop) + " " + ok(pop));
                next();
            }
            // ------------------------------------------------ Panik: bleibt an, Anzeigen weg, nochmal = wieder an
            case 808 -> {
                if (!after(5)) return true;
                on(get(Fullbright.class));
                on(get(AutoSprint.class));
                get(PanicButton.class).setting("bleibenan").setText("fullbright");
                int n = PanicButton.panic();
                boolean fbOn = get(Fullbright.class).isEnabled(), asOff = !get(AutoSprint.class).isEnabled();
                boolean hud = PanicButton.hideHud();
                int m = PanicButton.panic();
                boolean back = get(AutoSprint.class).isEnabled() && !PanicButton.active();
                result("Panik: aus=" + n + ", Fullbright blieb an=" + yes(fbOn) + ", AutoSprint aus=" + yes(asOff) + ", Anzeigen weg=" + yes(hud) + ", nochmal -> wieder an=" + yes(back) + " (" + m + ") "
                        + ok(fbOn && asOff && hud && back && n > 0 && m < 0));
                get(PanicButton.class).setting("bleibenan").setText("");
                off(get(Fullbright.class));
                off(get(AutoSprint.class));
                // Panik aktiv, dann selbst etwas einschalten -> Panik vorbei, Anzeigen wieder da
                PanicButton.panic();
                boolean hidden = PanicButton.hideHud();
                on(get(ItemESP.class));
                boolean shown = !PanicButton.hideHud() && !PanicButton.active();
                off(get(ItemESP.class));
                t("///seed aus");
                boolean seedOff = !dev.teizen.client.core.Seed.showProgress;
                t("///seed hud an");
                boolean seedOn = dev.teizen.client.core.Seed.showProgress;
                t("///seed hud aus");
                boolean seedOff2 = !dev.teizen.client.core.Seed.showProgress;
                t("///seed an");
                result("Seed-Anzeige: ///seed aus=" + yes(seedOff) + ", ///seed hud an=" + yes(seedOn) + ", ///seed hud aus=" + yes(seedOff2) + " " + ok(seedOff && seedOn && seedOff2 && dev.teizen.client.core.Seed.showProgress));
                result("Panik: aktiv -> Anzeigen weg=" + yes(hidden) + ", ItemESP selbst an -> Panik vorbei + Anzeigen da=" + yes(shown) + " " + ok(hidden && shown));
                next();
            }
            // ------------------------------------------------ Anzeigen auf dem Bildschirm: Liste oben rechts aus / größer
            case 809 -> {
                if (!after(5)) return true;
                on(get(AutoSprint.class));
                d().setting("groesse_liste").setNumber(220);
                next();
            }
            case 810 -> {
                if (!after(10)) return true;
                SelfTest.shot2("97-liste-gross");
                float big = dev.teizen.client.gui.Design.hudScale("liste");
                d().setting("anzeige_liste").setBool(false);
                float offS = dev.teizen.client.gui.Design.hudScale("liste");
                d().setting("anzeige_liste").setBool(true);
                d().setting("groesse_liste").setNumber(100);
                off(get(AutoSprint.class));
                result("Anzeigen: Liste größer=" + big + ", aus=" + offS + " " + ok(Math.abs(big - 2.2f) < 0.01f && offS == 0f));
                next();
            }
            // ------------------------------------------------ Profile, Zurücksetzen mit Sicherheitsfrage, Zurückholen
            case 811 -> {
                if (!after(5)) return true;
                d().durchsichtig.setNumber(80);
                boolean saved = dev.teizen.client.gui.SettingsFiles.saveProfile("Test");
                d().durchsichtig.setNumber(5);
                boolean loaded = dev.teizen.client.gui.SettingsFiles.loadProfile("Test");
                double afterLoad = d().durchsichtig.num();
                dev.teizen.client.gui.SettingsFiles.resetAsk(); // fragt nur
                double afterAsk = d().durchsichtig.num();
                dev.teizen.client.gui.SettingsFiles.resetAsk(); // jetzt wirklich
                double afterReset = d().durchsichtig.num();
                String accReset = d().akzent.str();
                boolean back = dev.teizen.client.gui.SettingsFiles.restoreBackup();
                double afterBack = d().durchsichtig.num();
                boolean exp = dev.teizen.client.gui.SettingsFiles.export();
                boolean inList = dev.teizen.client.gui.SettingsFiles.profiles().contains("Test");
                result("Sichern/Laden: Profil gesichert=" + yes(saved && inList) + ", geladen 80=" + yes(loaded && afterLoad == 80) + ", erste Frage ändert nichts=" + yes(afterAsk == 80)
                        + ", zurückgesetzt 30/" + accReset + "=" + yes(afterReset == 30 && accReset.equals("lila")) + ", zurückgeholt 80=" + yes(back && afterBack == 80) + ", Export=" + yes(exp)
                        + " " + ok(saved && inList && afterLoad == 80 && afterAsk == 80 && afterReset == 30 && back && afterBack == 80 && exp));
                SelfTest.log2("Profil-Test: load=" + afterLoad + " ask=" + afterAsk + " reset=" + afterReset + "/" + accReset + " back=" + afterBack);
                // wieder Standard-Aussehen für die nächsten Menü-Bilder
                d().akzent.setText("lila"); d().durchsichtig.setNumber(30); d().ecken.setNumber(9); d().groesse.setNumber(100);
                d().schrift.setText("teizen"); d().hintergrund.setText("verschwommen");
                next();
            }
            // ------------------------------------------------ Autokorrektur (Tippfehler, Verzauberung erst ohne Stufe), "Alle anzeigen"
            case 812 -> {
                if (!after(5)) return true;
                dev.teizen.client.gui.ClickGui gui = new dev.teizen.client.gui.ClickGui();
                mc.gui.setScreen(gui);
                gui.typeIn(get(BlockESP.class), get(BlockESP.class).setting("bloecke"), "spawner, diamnd_o");
                next();
            }
            case 813 -> {
                if (!after(15)) return true;
                SelfTest.shot2("98-autokorrektur");
                var shownS = new java.util.ArrayList<>(dev.teizen.client.gui.SettingRows.lastSuggestions);
                boolean typo = !shownS.isEmpty() && shownS.get(0).equals("diamond_ore");
                var gui = (dev.teizen.client.gui.ClickGui) mc.gui.screen();
                gui.rows().keyPressed(dev.teizen.client.compat.Ui.key(dev.teizen.client.compat.K.TAB, 0, 0));
                String buf = gui.rows().buffer();
                boolean taken = buf.equals("spawner, diamond_ore");
                var en = dev.teizen.client.gui.Suggest.all(dev.teizen.client.gui.Suggest.Source.ENCHANTS, null);
                var sh = dev.teizen.client.gui.Suggest.match(en, "sh");
                boolean sharp = !sh.isEmpty() && sh.get(0).id().equals("sharpness") && !sh.get(0).id().contains(" ");
                var lv = dev.teizen.client.gui.Suggest.match(en, "sharpness ");
                var md = dev.teizen.client.gui.Suggest.match(en, "mending ");
                boolean levels = lv.size() == 5 && lv.get(4).id().equals("sharpness 5") && md.size() == 1;
                int items = dev.teizen.client.gui.Suggest.all(dev.teizen.client.gui.Suggest.Source.ITEMS, null).size();
                result("Autokorrektur: Tippfehler \"diamnd_o\" -> " + (shownS.isEmpty() ? "-" : shownS.get(0)) + " " + yes(typo) + ", Tab übernimmt=" + yes(taken)
                        + ", \"sh\" -> Schärfe ohne Stufe=" + yes(sharp) + ", Stufen nur bis max (Schärfe 5, Reparatur 1)=" + yes(levels) + ", Items=" + items
                        + " " + ok(typo && taken && sharp && levels && items > 1000));
                SelfTest.log2("Autokorrektur: vorschlaege=" + shownS + " buffer=" + buf + " sh=" + (sh.isEmpty() ? "-" : sh.get(0).id()) + " lv=" + lv.size() + " md=" + md.size());
                gui.rows().finish(false);
                // "Alle anzeigen" im Vollbild
                var all = dev.teizen.client.gui.Suggest.all(dev.teizen.client.gui.Suggest.Source.BLOCKS, null);
                var ss = new dev.teizen.client.gui.SuggestScreen(gui, "bloecke", all, e -> {});
                mc.gui.setScreen(ss);
                ss.setQuery("ore"); // Testrechner ist auf Englisch (bei dir: "erz")
                next();
            }
            case 814 -> {
                if (!after(10)) return true;
                SelfTest.shot2("99-alle-anzeigen");
                var ss = (dev.teizen.client.gui.SuggestScreen) mc.gui.screen();
                result("Alle anzeigen: Vollbild-Liste mit Suche \"ore\" zeigt " + ss.shownCount() + " " + ok(ss.shownCount() >= 8));
                mc.gui.setScreen(null);
                // Villager mit Büchern (eines teuer, eines billig)
                BlockPos b = mc.player.blockPosition();
                cmd("summon minecraft:villager " + (b.getX() + 2) + " " + b.getY() + " " + b.getZ() + " {NoAI:1b,PersistenceRequired:1b,VillagerData:{profession:\"minecraft:librarian\",level:2,type:\"minecraft:plains\"},"
                        + "Offers:{Recipes:[{buy:{id:\"minecraft:emerald\",count:9},buyB:{id:\"minecraft:book\",count:1},sell:{id:\"minecraft:enchanted_book\",count:1,components:{\"minecraft:stored_enchantments\":{\"minecraft:mending\":1}}},maxUses:12},"
                        + "{buy:{id:\"minecraft:emerald\",count:60},buyB:{id:\"minecraft:book\",count:1},sell:{id:\"minecraft:enchanted_book\",count:1,components:{\"minecraft:stored_enchantments\":{\"minecraft:sharpness\":3}}},maxUses:12}]}}");
                cmd("give @s emerald 64");
                cmd("give @s book 5");
                next();
            }
            case 815 -> {
                if (!after(20)) return true;
                net.minecraft.world.entity.npc.villager.Villager v = null;
                for (var e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, mc.player.getBoundingBox().inflate(5))) v = e;
                if (v == null) { result("Villager-Handel: kein Villager gespawnt " + ok(false)); mc.gui.setScreen(null); SelfTest.jump(730); return true; }
                d().vollbild.setText("villagerhandel");
                mc.gameMode.interact(mc.player, v, new net.minecraft.world.phys.EntityHitResult(v), net.minecraft.world.InteractionHand.MAIN_HAND);
                next();
            }
            case 816 -> {
                if (!after(30)) return true;
                // erst das normale Handels-Fenster, "Bücher & Preise" per Knopf
                boolean normalFirst = mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.MerchantScreen;
                if (normalFirst) mc.gui.setScreen(new dev.teizen.client.gui.TradeScreen((net.minecraft.client.gui.screens.inventory.MerchantScreen) mc.gui.screen()));
                boolean big = normalFirst && mc.gui.screen() instanceof dev.teizen.client.gui.TradeScreen;
                // nur gültige Einträge bei VillagerRoller
                var srcV = dev.teizen.client.gui.Suggest.Source.VILLAGER;
                var vrS = get(VillagerRoller.class).setting("suche");
                boolean valid = dev.teizen.client.gui.Suggest.invalid(srcV, vrS, "mending, unbreaking 3", true) == null
                        && dev.teizen.client.gui.Suggest.invalid(srcV, vrS, "diamond_pickaxe", true) != null
                        && dev.teizen.client.gui.Suggest.invalid(srcV, vrS, "efficiency 9", true) != null
                        && dev.teizen.client.gui.Suggest.invalid(srcV, vrS, "soul_speed", true) != null; // nicht beim Villager
                result("Villager: erst normales Menü=" + yes(normalFirst) + ", nur echte Villager-Sachen eintragbar (Spitzhacke/Effizienz 9/Seelenläufer abgelehnt)=" + yes(valid) + " " + ok(normalFirst && valid));
                SelfTest.shot2("100-villager-handel");
                int[] r = dev.teizen.client.gui.TradeScreen.priceRange(mc.level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                        .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.MENDING), 1);
                int rGood = dev.teizen.client.gui.TradeScreen.rating(9, r);
                int[] r3 = dev.teizen.client.gui.TradeScreen.priceRange(mc.level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                        .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS), 3);
                int rBad = dev.teizen.client.gui.TradeScreen.rating(60, r3);
                if (big) ((dev.teizen.client.gui.TradeScreen) mc.gui.screen()).setTab(1);
                result("Villager-Handel: groß aufgegangen=" + yes(big) + ", Reparatur für 9 = " + rGood + " (gut=0, Spanne " + r[0] + "-" + r[1] + "), Schärfe III für 60 = " + rBad + " (schlecht=2) "
                        + ok(big && rGood == 0 && rBad == 2));
                next();
            }
            case 817 -> {
                if (!after(10)) return true;
                SelfTest.shot2("101-villager-helm");
                boolean bought = false;
                if (mc.gui.screen() instanceof dev.teizen.client.gui.TradeScreen ts) {
                    // wie Wurst: Preis-Stufe wählen, Buch zum Suchen anklicken
                    VillagerRoller vr = get(VillagerRoller.class);
                    String oldW = vr.wanted.str(), oldQ = vr.quality.str();
                    var menu = mc.player.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu mm ? mm : null;
                    boolean qOk = false;
                    if (menu != null && menu.getOffers().size() >= 2) {
                        vr.quality.setText("gut");
                        boolean a = vr.priceOk(menu.getOffers().get(0)), b = !vr.priceOk(menu.getOffers().get(1));
                        vr.quality.setText("schlecht");
                        boolean c = vr.priceOk(menu.getOffers().get(1));
                        vr.quality.setText("genau"); vr.maxPrice.setNumber(8);
                        boolean d = !vr.priceOk(menu.getOffers().get(0));
                        qOk = a && b && c && d;
                    }
                    vr.wanted.setText("");
                    boolean added = vr.toggleWanted("unbreaking", 3) && vr.wanted.str().equals("unbreaking 3");
                    boolean removed = !vr.toggleWanted("unbreaking", 3) && vr.wanted.str().isEmpty();
                    result("Villager wie Wurst: Preis gut/mittel/schlecht/genau richtig=" + yes(qOk) + ", Buch suchen an/aus=" + yes(added && removed) + " " + ok(qOk && added && removed));
                    vr.wanted.setText(oldW); vr.quality.setText(oldQ);
                    ts.setTab(-2);
                    ts.setQuery("mend");
                    SelfTest.shot2("101b-villager-wurst");
                    ts.setQuery("");
                    ts.setTab(-1);
                    bought = ts.buy(0, true);
                }
                next();
                flagBuy = bought;
            }
            case 818 -> {
                if (!after(20)) return true;
                int books = 0;
                for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).is(net.minecraft.world.item.Items.ENCHANTED_BOOK)) books++;
                result("Villager-Handel: Kaufen-Knopf -> Buch im Inventar=" + yes(books > 0) + " " + ok(flagBuy && books > 0));
                mc.player.closeContainer();
                mc.gui.setScreen(null);
                d().vollbild.setText("villagerhandel,verlustliste,ambossplaner,botstatistik");
                // Villager-Liste: zweiten Villager dazu (Rüstungsschmied), dann scannen
                BlockPos b2 = mc.player.blockPosition();
                // freier Gang zum zweiten Villager (Testwelt ist hügelig)
                cmd("fill " + (b2.getX() - 8) + " " + b2.getY() + " " + (b2.getZ() - 1) + " " + (b2.getX() - 1) + " " + (b2.getY() + 2) + " " + (b2.getZ() + 1) + " air");
                cmd("fill " + (b2.getX() - 8) + " " + (b2.getY() - 1) + " " + (b2.getZ() - 1) + " " + (b2.getX() - 1) + " " + (b2.getY() - 1) + " " + (b2.getZ() + 1) + " stone");
                cmd("summon minecraft:villager " + (b2.getX() - 7) + " " + b2.getY() + " " + b2.getZ() + " {NoAI:1b,PersistenceRequired:1b,VillagerData:{profession:\"minecraft:armorer\",level:3,type:\"minecraft:plains\"},"
                        + "Offers:{Recipes:[{buy:{id:\"minecraft:emerald\",count:5},sell:{id:\"minecraft:iron_helmet\",count:1},maxUses:12},"
                        + "{buy:{id:\"minecraft:coal\",count:15},sell:{id:\"minecraft:emerald\",count:1},maxUses:16}]}}");
                SelfTest.jump(852);
            }
            case 852 -> {
                if (!after(30)) return true;
                int withOffers = 0;
                for (var v : VillagerListe.ALL.values()) if (v.offers != null && v.offers.size() >= 2) withOffers++;
                vlFirst = withOffers;
                VillagerListe.startScan();
                vlStarted = VillagerListe.scanning();
                next();
            }
            case 853 -> {
                if (VillagerListe.scanning() && local() < 700) return true;
                boolean finished = !VillagerListe.scanning();
                if (!finished) VillagerListe.stopScan();
                int withOffers = 0; boolean armorer = false;
                for (var v : VillagerListe.ALL.values()) {
                    if (v.offers != null && v.offers.size() >= 2) withOffers++;
                    if (v.prof.equals("armorer") && v.offers != null && v.offers.size() == 2) armorer = true;
                }
                result("Villager-Liste: beim Anklicken gemerkt=" + vlFirst + ", Scan gestartet=" + yes(vlStarted) + " fertig=" + yes(finished) + ", Villager mit Trades=" + withOffers
                        + ", Rüstungsschmied gescannt=" + yes(armorer) + " " + ok(vlFirst >= 1 && finished && withOffers >= 2 && armorer));
                var ls = new dev.teizen.client.gui.VillagerListScreen(null);
                mc.gui.setScreen(ls);
                ls.setQuery("mend");
                next();
            }
            case 854 -> {
                if (!after(10)) return true;
                SelfTest.shot2("102-villager-liste-suche");
                boolean one = false, sel = false;
                if (mc.gui.screen() instanceof dev.teizen.client.gui.VillagerListScreen ls) {
                    one = ls.shown.size() == 1 && VillagerListe.ALL.get(ls.shown.get(0)).prof.equals("librarian");
                    if (!ls.shown.isEmpty()) ls.act("sel:" + ls.shown.get(0));
                    sel = VillagerListe.selected != null && VillagerListe.selectedEntity() != null;
                    ls.setQuery("");
                }
                result("Villager-Liste: Suche \"mend\" zeigt nur den Bibliothekar=" + yes(one) + ", auswählen=" + yes(sel) + " " + ok(one && sel));
                next();
            }
            case 855 -> {
                if (!after(10)) return true;
                SelfTest.shot2("102b-villager-liste-alle");
                int n = mc.gui.screen() instanceof dev.teizen.client.gui.VillagerListScreen ls ? ls.shown.size() : 0;
                result("Villager-Liste: alle Villager einzeln angezeigt=" + n + " " + ok(n >= 2));
                mc.gui.setScreen(null);
                next();
            }
            case 856 -> {
                if (!after(10)) return true;
                SelfTest.shot2("102c-villager-markiert");
                VillagerListe.select(null);
                cmd("kill @e[type=minecraft:villager,distance=..16]");
                SelfTest.jump(857);
            }
            // ------------------------------------------------ AntiBlind: Blindheit + Dunkelheit -> weg
            case 857 -> {
                if (groundBase == null || local() == 0) groundBase = mc.player.blockPosition();
                if (!after(10)) return true;
                cmd("effect give @s minecraft:blindness 60 0");
                cmd("effect give @s minecraft:darkness 60 0");
                cmd("effect give @s minecraft:nausea 60 0");
                next();
            }
            case 858 -> {
                if (!after(20)) return true;
                boolean had = mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) && mc.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS);
                on(get(AntiBlind.class));
                abHad = had;
                next();
            }
            case 859 -> {
                if (!after(10)) return true;
                boolean gone = !mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) && !mc.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS)
                        && !mc.player.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA);
                SelfTest.shot2("112-antiblind");
                result("AntiBlind: Blindheit/Dunkelheit vorher da=" + yes(abHad) + ", mit AntiBlind weg=" + yes(gone) + " (entfernt " + get(AntiBlind.class).removed + "x) " + ok(abHad && gone));
                off(get(AntiBlind.class));
                cmd("effect clear @s");
                next();
            }
            // ------------------------------------------------ TridentImmer: Sog-Trident ohne Regen/Wasser
            case 860 -> {
                if (!after(10)) return true;
                cmd("weather clear");
                BlockPos b = mc.player.blockPosition();
                cmd("fill " + (b.getX() - 3) + " " + (b.getY() - 1) + " " + (b.getZ() - 3) + " " + (b.getX() + 3) + " " + (b.getY() - 1) + " " + (b.getZ() + 3) + " stone");
                cmd("fill " + (b.getX() - 3) + " " + b.getY() + " " + (b.getZ() - 3) + " " + (b.getX() + 3) + " " + (b.getY() + 30) + " " + (b.getZ() + 3) + " air");
                cmd("item replace entity @s weapon.mainhand with minecraft:trident[minecraft:enchantments={\"minecraft:riptide\":3}]");
                cmd("tp @s " + (b.getX() + 0.5) + " " + b.getY() + " " + (b.getZ() + 0.5) + " 0 -90");
                next();
            }
            case 861 -> {
                if (!after(20)) return true;
                tdY0 = mc.player.getY();
                tdNoRain = !mc.level.isRaining() && !mc.player.isInWater();
                on(get(TridentImmer.class));
                mc.player.setXRot(-90f);
                mc.options.keyUse.setDown(true); // gedrückt halten, sonst lässt Minecraft sofort los
                mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND);
                next();
            }
            case 862 -> {
                if (!after(15)) return true; // Trident lang genug laden
                tdUsing = mc.player.isUsingItem();
                mc.options.keyUse.setDown(false); // loslassen -> Minecraft wirft/schleudert
                next();
            }
            case 863 -> {
                if (!after(6)) return true;
                double up = mc.player.getY() - tdY0;
                SelfTest.shot2("113-trident-immer");
                result("TridentImmer: kein Regen/Wasser=" + yes(tdNoRain) + ", Sog hochgeschleudert " + String.format(java.util.Locale.ROOT, "%.1f", up) + " Blöcke  (Regen vorgetäuscht "
                        + get(TridentImmer.class).faked + "x, geladen=" + yes(tdUsing) + ") " + ok(tdNoRain && up > 3));
                off(get(TridentImmer.class));
                cmd("item replace entity @s weapon.mainhand with minecraft:air");
                cmd(String.format(java.util.Locale.ROOT, "tp @s %.1f %d %.1f 0 0", groundBase.getX() + 0.5, groundBase.getY(), groundBase.getZ() + 0.5));
                next();
            }
            // ------------------------------------------------ KistenKnöpfe: "Alles nehmen" direkt an der Kiste
            case 864 -> {
                if (groundBase == null) groundBase = mc.player.blockPosition();
                if (!after(30)) return true;
                BlockPos b = groundBase;
                kkChest = b.offset(2, 0, 0);
                // Im Voll-Lauf war das Modul durch einen früheren Test (z. B. PanicButton) aus -> Knöpfe fehlten (Testfehler)
                on(get(KistenKnoepfe.class));
                cmd("clear @s");
                cmd("setblock " + kkChest.getX() + " " + kkChest.getY() + " " + kkChest.getZ() + " minecraft:chest{Items:[{Slot:0b,id:\"minecraft:diamond\",count:5},{Slot:5b,id:\"minecraft:iron_ingot\",count:20},{Slot:13b,id:\"minecraft:gold_ingot\",count:7}]}");
                next();
            }
            case 865 -> {
                if (!after(10)) return true;
                // Testfehler vorher: Klick, bevor die Kiste beim Client da war (Befehle brauchen in der CI mehrere Sekunden)
                if (!(mc.level.getBlockState(kkChest).getBlock() instanceof net.minecraft.world.level.block.ChestBlock) && local() < 400) return true;
                mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                        new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(kkChest), net.minecraft.core.Direction.UP, kkChest, false));
                next();
            }
            case 866 -> {
                if (!after(15)) return true;
                // Kiste geklickt, aber noch kein Fenster: bis zu 5 s warten, einmal erneut klicken
                if (mc.gui.screen() == null && local() < 100) {
                    if (local() == 60) mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                            new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(kkChest), net.minecraft.core.Direction.UP, kkChest, false));
                    return true;
                }
                net.minecraft.client.gui.components.Button take = null;
                if (mc.gui.screen() != null) for (var c : mc.gui.screen().children())
                    if (c instanceof net.minecraft.client.gui.components.Button bt && bt.getMessage().getString().contains("Alles nehmen")) take = bt;
                kkButton = take != null;
                {
                    var sc = mc.gui.screen();
                    StringBuilder bs = new StringBuilder();
                    if (sc != null) for (var c : sc.children()) if (c instanceof net.minecraft.client.gui.components.Button bt) bs.append('[').append(bt.getMessage().getString()).append(']');
                    SelfTest.log2("KistenKnöpfe-Diagnose: Modul an=" + get(KistenKnoepfe.class).isEnabled() + " Bildschirm=" + (sc == null ? "keiner" : sc.getClass().getSimpleName()) + " Knöpfe=" + bs + " Kiste=" + mc.level.getBlockState(kkChest).getBlock()
                            + " Abstand=" + String.format(java.util.Locale.ROOT, "%.1f", Math.sqrt(mc.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(kkChest)))));
                }
                SelfTest.shot2("114-kisten-knoepfe");
                if (take != null) mc.gui.screen().mouseClicked(new net.minecraft.client.input.MouseButtonEvent(take.getX() + take.getWidth() / 2.0, take.getY() + take.getHeight() / 2.0,
                        new net.minecraft.client.input.MouseButtonInfo(dev.teizen.client.compat.V.rawMouse(0), 0)), false);
                next();
            }
            case 867 -> {
                if (!after(10)) return true;
                int d = mc.player.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND), ir = mc.player.getInventory().countItem(net.minecraft.world.item.Items.IRON_INGOT),
                        go = mc.player.getInventory().countItem(net.minecraft.world.item.Items.GOLD_INGOT);
                result("KistenKnöpfe: Knopf an der Kiste=" + yes(kkButton) + ", alles genommen: Diamant " + d + "/5, Eisen " + ir + "/20, Gold " + go + "/7 "
                        + ok(kkButton && d == 5 && ir == 20 && go == 7));
                if (mc.player != null) mc.player.closeContainer();
                mc.gui.setScreen(null);
                cmd("setblock " + kkChest.getX() + " " + kkChest.getY() + " " + kkChest.getZ() + " minecraft:air");
                cmd("clear @s");
                next();
            }
            // ------------------------------------------------ ElytraSchutz: gegen die Wand fliegen, erst ohne, dann mit
            case 868 -> {
                if (!after(10)) return true;
                if (groundBase == null) groundBase = mc.player.blockPosition();
                BlockPos b = groundBase;
                elBase = b;
                // echter Gleitflug: oben starten, schräg runter, gegen eine große Wand
                int y = b.getY() + 20;
                cmd("fill " + (b.getX() - 3) + " " + y + " " + (b.getZ() - 6) + " " + (b.getX() + 31) + " " + (y + 50) + " " + (b.getZ() + 6) + " air");
                cmd("fill " + (b.getX() + 32) + " " + y + " " + (b.getZ() - 6) + " " + (b.getX() + 32) + " " + (y + 50) + " " + (b.getZ() + 6) + " stone");
                cmd("item replace entity @s armor.chest with minecraft:elytra");
                cmd("effect clear @s");
                elRun = 0;
                elStart();
                next();
            }
            case 869 -> { // Start eines Flugs (elRun 0 = ohne Schutz, 1 = mit)
                if (!after(10)) return true; // nach dem Teleport, noch in der Luft (kein Boden darunter)
                elHp0 = mc.player.getHealth();
                mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(mc.player, net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
                mc.player.startFallFlying();
                elCrash = -1;
                next();
            }
            case 870 -> {
                if (local() % 5 == 1) SelfTest.log2("Elytra-Diag t=" + local() + " pos=" + String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", mc.player.getX(), mc.player.getY(), mc.player.getZ())
                        + " fliegt=" + mc.player.isFallFlying() + " tempo=" + String.format(java.util.Locale.ROOT, "%.2f", mc.player.getDeltaMovement().horizontalDistance()) + " leben=" + mc.player.getHealth() + " boden=" + mc.player.onGround() + " brust=" + mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST) + " wand@" + (elBase.getX() + 32));
                if (elCrash < 0) {
                    mc.player.setXRot(35f); // schräg nach unten gleiten -> wird schnell
                    mc.player.setYRot(-90f);
                    if (local() > 2 && (mc.player.horizontalCollision || mc.player.getX() > elBase.getX() + 31.4)) elCrash = local();
                    if (local() < 120) return true;
                }
                if (elCrash >= 0 && local() - elCrash < 6) return true;
                float dmg = elHp0 - mc.player.getHealth();
                if (elRun == 0) {
                    elDmgOff = dmg; elCrashOff = elCrash >= 0; elRun = 1;
                    // erst landen, damit der Server den ersten Flug beendet
                    cmd(String.format(java.util.Locale.ROOT, "tp @s %.1f %d %.1f", elBase.getX() + 0.5, elBase.getY(), elBase.getZ() + 0.5));
                    SelfTest.jump(871);
                    return true;
                }
                result("ElytraSchutz: gegen die Wand ohne Schutz Schaden=" + String.format(java.util.Locale.ROOT, "%.1f", elDmgOff) + " (Wand getroffen=" + yes(elCrashOff) + "), mit Schutz Schaden="
                        + String.format(java.util.Locale.ROOT, "%.1f", dmg) + " (Wand getroffen=" + yes(elCrash >= 0) + ", Elytra zugeklappt " + get(ElytraSchutz.class).braked + "x, verschwiegen " + get(ElytraSchutz.class).hidden + "x) "
                        + ok(elCrashOff && elDmgOff > 1 && elCrash >= 0 && dmg < 0.5f));
                off(get(ElytraSchutz.class));
                cmd("item replace entity @s armor.chest with minecraft:air");
                cmd("effect give @s minecraft:instant_health 1 10 true");
                cmd(String.format(java.util.Locale.ROOT, "tp @s %.1f %d %.1f", elBase.getX() + 0.5, elBase.getY(), elBase.getZ() + 0.5));
                SelfTest.jump(872);
                return true;
            }
            // ------------------------------------------------ UltimateXRayPack: Texturpaket an/aus (lädt es, wenn es fehlt)
            case 872 -> {
                if (!after(10)) return true;
                get(UltimateXRayPack.class).setting("modus").setText("texturpaket");
                on(get(UltimateXRayPack.class));
                next();
            }
            case 873 -> {
                String id = dev.teizen.client.util.TexturePacks.find("xray");
                boolean onNow = id != null && dev.teizen.client.util.TexturePacks.on(id);
                if (!onNow && local() < 900) return true; // Download + Neuladen
                if (!after(100)) return true; // Neuladen fertig
                xpOn = onNow;
                xpName = id == null ? "-" : dev.teizen.client.util.TexturePacks.title(id);
                SelfTest.shot2("115-xray-pack-an");
                off(get(UltimateXRayPack.class));
                next();
            }
            case 874 -> {
                if (!after(200)) return true;
                String id = dev.teizen.client.util.TexturePacks.find("xray");
                boolean offNow = id != null && !dev.teizen.client.util.TexturePacks.on(id);
                if (id == null) result("UltimateXRayPack: NICHT GETESTET (kein Paket gefunden; die CI hat keinen Download, Umgebung, kein Modul-Fehler)");
                else result("UltimateXRayPack: Paket \"" + xpName + "\" an=" + yes(xpOn) + ", wieder aus=" + yes(offNow) + " " + ok(xpOn && offNow));
                get(UltimateXRayPack.class).setting("modus").setText("schnell");
                SelfTest.jump(879);
            }
            // ------------------------------------------------ UltimateXRayPack schnell: sofort, ohne Texturen neu zu laden
            case 879 -> {
                if (!after(10)) return true;
                UltimateXRayPack u = get(UltimateXRayPack.class);
                u.setting("modus").setText("schnell");
                cmd("tp @s ~ ~-12 ~"); // in den Stein, damit man Erze sieht
                next();
            }
            case 880 -> {
                if (!after(20)) return true;
                UltimateXRayPack u = get(UltimateXRayPack.class);
                long t0 = System.nanoTime();
                on(u);
                xfMs = (System.nanoTime() - t0) / 1_000_000.0;
                var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
                var ore = net.minecraft.world.level.block.Blocks.DIAMOND_ORE.defaultBlockState();
                xfStoneHidden = stone.getRenderShape() == net.minecraft.world.level.block.RenderShape.INVISIBLE;
                xfOreShown = ore.getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL;
                next();
            }
            case 881 -> {
                if (!after(40)) return true;
                SelfTest.shot2("116-xray-schnell");
                UltimateXRayPack u = get(UltimateXRayPack.class);
                off(u);
                boolean stoneBack = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState().getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL;
                result("UltimateXRayPack schnell: Stein unsichtbar=" + yes(xfStoneHidden) + ", Diamant-Erz sichtbar=" + yes(xfOreShown) + ", Umschalten "
                        + String.format(java.util.Locale.ROOT, "%.0f", xfMs) + " ms (ohne Texturen-Neuladen), aus = Stein wieder da=" + yes(stoneBack) + " "
                        + ok(xfStoneHidden && xfOreShown && stoneBack && xfMs < 500));
                cmd("tp @s ~ ~12 ~");
                next();
            }
            // ------------------------------------------------ AntiCheatSchutz: riskante Funktionen aus + gesperrt, danach zurück
            case 882 -> {
                if (!after(20)) return true;
                AntiCheatSchutz a = get(AntiCheatSchutz.class);
                on(a);
                on(get(Fly.class));
                on(get(Speed.class));
                a.setting("erkennung").setText("immer");
                a.checkNow();
                next();
            }
            case 883 -> {
                if (!after(10)) return true;
                acOff = get(Fly.class).isEnabled() && get(Speed.class).isEnabled(); // bleiben an
                get(Fly.class).setEnabled(true); // darf NICHT gesperrt sein – du entscheidest
                acBlocked = get(Fly.class).isEnabled();
                acDetected = AntiCheatSchutz.detected;
                AntiCheatSchutz a = get(AntiCheatSchutz.class);
                a.setting("erkennung").setText("aus");
                a.checkNow();
                next();
            }
            case 884 -> {
                if (!after(10)) return true;
                boolean back = get(Fly.class).isEnabled() && get(Speed.class).isEnabled();
                result("AntiCheatSchutz: erkannt=" + yes(acDetected) + ", Fly+Speed bleiben an=" + yes(acOff) + ", Fly selbst wieder anschaltbar=" + yes(acBlocked)
                        + ", danach wieder an=" + yes(back) + " " + ok(acDetected && acOff && acBlocked && back));
                off(get(Fly.class));
                off(get(Speed.class));
                get(AntiCheatSchutz.class).setting("erkennung").setText("auto");
                SelfTest.jump(887);
                return true;
            }
            // ------------------------------------------------ XRay: Nether-Funde (Ancient Debris) dürfen nicht in der Overworld auftauchen
            case 887 -> {
                if (!after(5)) return true;
                xrBack = mc.player.blockPosition();
                cmd("execute in minecraft:the_nether run forceload add 992 992 1008 1008");
                cmd("execute in minecraft:the_nether run fill 996 60 996 1004 66 1004 air");
                cmd("execute in minecraft:the_nether run fill 996 59 996 1004 59 1004 netherrack");
                cmd("execute in minecraft:the_nether run setblock 1002 60 1002 minecraft:ancient_debris");
                cmd("execute in minecraft:the_nether run tp @s 999.5 60 999.5");
                XRay x = get(XRay.class);
                x.setting("erze").setText("ancient_debris,diamond");
                on(x);
                next();
            }
            case 888 -> {
                if (!after(80)) return true;
                xrNether = get(XRay.class).foundCount();
                cmd(String.format(java.util.Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %d %.1f", xrBack.getX() + 0.5, xrBack.getY(), xrBack.getZ() + 0.5));
                next();
            }
            case 889 -> {
                if (!after(80)) return true;
                int stale = 0;
                // Funde, die zu Nether-Koordinaten gehören (kein Chunk dort geladen) = alte Nether-Funde
                if (mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD) for (var p : get(XRay.class).results())
                    if (Math.abs(p.getX() - 1002) < 20 && Math.abs(p.getZ() - 1002) < 20) stale++;
                result("XRay Dimensionswechsel: im Nether gefunden=" + xrNether + ", in der Overworld alte Nether-Funde=" + stale + " "
                        + ok(xrNether > 0 && stale == 0 && mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD));
                off(get(XRay.class));
                cmd("execute in minecraft:the_nether run forceload remove 992 992 1008 1008");
                SelfTest.jump(875);
                return true;
            }
            // ------------------------------------------------ GodPvP Anti-Cheat-Schutz: auto (Vanilla-Server) normal, "immer" vorsichtig, zurück = alte Werte
            case 875 -> {
                if (!after(5)) return true;
                GodPvP gp = get(GodPvP.class);
                gp.setting("anticheat").setText("auto");
                on(gp);
                gp.checkNow();
                next();
            }
            case 876 -> {
                if (!after(10)) return true;
                GodPvP gp = get(GodPvP.class);
                gpAutoCareful = gp.careful;
                gpReach0 = get(Reach.class).setting("kampf").num();
                gp.setting("anticheat").setText("immer");
                gp.checkNow();
                next();
            }
            case 877 -> {
                if (!after(10)) return true;
                GodPvP gp = get(GodPvP.class);
                gpCareful = gp.careful;
                gpReachSafe = get(Reach.class).setting("kampf").num();
                gpKaSafe = get(KillAura.class).setting("reichweite").num();
                gpCritsOff = !get(Criticals.class).isEnabled();
                gp.setting("anticheat").setText("aus");
                gp.checkNow();
                next();
            }
            case 878 -> {
                if (!after(10)) return true;
                GodPvP gp = get(GodPvP.class);
                double back = get(Reach.class).setting("kampf").num();
                result("GodPvP Anti-Cheat-Schutz: Vanilla-Server (" + GodPvP.brand() + ") vorsichtig=" + yes(gpAutoCareful) + ", \"immer\" vorsichtig=" + yes(gpCareful)
                        + " (Reach " + gpReach0 + " -> " + gpReachSafe + ", KillAura " + gpKaSafe + ", Crits aus=" + yes(gpCritsOff) + "), danach Reach zurück=" + back + " "
                        + ok(!gpAutoCareful && gpCareful && gpReachSafe <= 3.0 && gpKaSafe <= 3.0 && gpCritsOff && !gp.careful && back == gpReach0));
                gp.setting("anticheat").setText("auto");
                off(gp);
                SelfTest.jump(885);
                return true;
            }
            // ------------------------------------------------ GodPvP vorsichtig: trifft trotzdem (Drehung vor dem Schlag beim Server)
            case 885 -> {
                if (!after(10)) return true;
                BlockPos b = mc.player.blockPosition();
                cmd("give @s minecraft:diamond_sword");
                cmd("summon minecraft:zombie " + (b.getX() + 0.5) + " " + b.getY() + " " + (b.getZ() + 2.7) + " {NoAI:1b,PersistenceRequired:1b,Health:500f,attributes:[{id:\"minecraft:max_health\",base:500}],Tags:[\"gpt\"]}");
                GodPvP gp = get(GodPvP.class);
                gp.setting("anticheat").setText("immer");
                on(gp);
                gp.checkNow();
                next();
            }
            case 886 -> {
                if (local() == 1) gpHp0 = -1;
                var zs = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, mc.player.getBoundingBox().inflate(6));
                if (!zs.isEmpty() && gpHp0 < 0 && local() > 15) gpHp0 = zs.get(0).getHealth();
                if (!after(140)) return true;
                float hp = zs.isEmpty() ? -1 : zs.get(0).getHealth();
                GodPvP gp = get(GodPvP.class);
                result("GodPvP vorsichtig trifft: vorsichtig=" + yes(gp.careful) + ", Zombie-Leben " + gpHp0 + " -> " + hp + " " + ok(gp.careful && gpHp0 > 0 && hp >= 0 && hp < gpHp0 - 10));
                gp.setting("anticheat").setText("auto");
                off(gp);
                cmd("kill @e[tag=gpt]");
                SelfTest.jump(819);
            }
            case 871 -> {
                if (!after(30)) return true;
                elStart();
                SelfTest.jump(869);
            }
            // ------------------------------------------------ Tastenkombi, Schnellmenü, Alle Bots stoppen, Zuletzt benutzt
            case 819 -> {
                if (!after(5)) return true;
                get(AutoSprint.class).key = dev.teizen.client.compat.K.letter('K');
                get(AutoSprint.class).mods = 1;
                String kn = get(AutoSprint.class).keyName();
                get(AutoSprint.class).key = -1; get(AutoSprint.class).mods = 0;
                on(get(TreeBot.class));
                on(get(AutoSprint.class));
                int n = dev.teizen.client.core.Bots.stopAll();
                boolean stopped = !get(TreeBot.class).isEnabled() && !get(AutoMine.class).isEnabled() && get(AutoSprint.class).isEnabled();
                off(get(AutoSprint.class));
                get(Fullbright.class).favorite = true;
                dev.teizen.client.gui.ClickGui.noteUsed(get(Fullbright.class));
                QuickMenu qm = get(QuickMenu.class);
                qm.toggle();
                boolean wheel = mc.gui.screen() instanceof QuickMenu.Wheel;
                if (wheel) { ((QuickMenu.Wheel) mc.gui.screen()).hover(qm.entries().indexOf(get(Fullbright.class))); }
                result("Tastenkombi=" + kn + " " + yes(kn.equals("Strg+K")) + ", Bots stoppen (" + n + ") nur Bots aus=" + yes(stopped) + ", Schnellmenü offen=" + yes(wheel)
                        + ", zuletzt benutzt=" + yes(dev.teizen.client.gui.ClickGui.recent().contains(get(Fullbright.class))) + " " + ok(kn.equals("Strg+K") && stopped && wheel && n >= 1));
                next();
            }
            case 820 -> {
                if (!after(10)) return true;
                SelfTest.shot2("102-schnellmenue");
                boolean fb = false;
                if (mc.gui.screen() instanceof QuickMenu.Wheel w) { w.finish(); fb = get(Fullbright.class).isEnabled(); }
                result("Schnellmenü: loslassen schaltet Fullbright an=" + yes(fb) + " " + ok(fb));
                off(get(Fullbright.class));
                get(Fullbright.class).favorite = false;
                mc.gui.setScreen(null);
                next();
            }
            // ------------------------------------------------ Bots: gemeinsamer Testplatz (flach, leer)
            case 821 -> {
                if (!after(10)) return true;
                for (Module mm : TeizenClient.modules().all()) if (mm.isEnabled() && !(mm instanceof WerkzeugSchutz)) mm.setEnabled(false);
                BlockPos b = mc.player.blockPosition();
                botBase = b;
                int x = b.getX(), y = b.getY(), z = b.getZ();
                cmd("fill " + (x - 20) + " " + (y - 2) + " " + (z - 12) + " " + (x + 40) + " " + (y - 1) + " " + (z + 12) + " stone");
                cmd("fill " + (x - 20) + " " + y + " " + (z - 12) + " " + (x + 40) + " " + (y + 8) + " " + (z + 12) + " air");
                cmd("clear @s");
                cmd("item replace entity @s hotbar.0 with minecraft:diamond_pickaxe[damage=1555]");
                cmd("setblock " + (x + 2) + " " + y + " " + z + " stone");
                tp(x + 0.5, y, z + 0.5);
                next();
            }
            // ------------------------------------------------ WerkzeugSchutz: Popup + Piep, Bots nehmen kaputtes Werkzeug nicht
            case 822 -> {
                if (!after(10)) return true;
                WerkzeugSchutz ws = get(WerkzeugSchutz.class);
                if (!ws.isEnabled()) on(ws);
                dev.teizen.client.util.Inv.select(0);
                int w0 = WerkzeugSchutz.warnings;
                ws.checkNow();
                flag1 = WerkzeugSchutz.warnings > w0;
                flag2 = WerkzeugSchutz.unsafe(mc.player.getMainHandItem());
                boolean broke = false;
                BlockPos st = botBase.offset(2, 0, 0);
                for (int i = 0; i < 3; i++) broke |= dev.teizen.client.util.Breaker.tick(st, true, true);
                flag3 = !broke;
                next();
            }
            case 823 -> {
                if (!after(15)) return true;
                SelfTest.shot2("103-werkzeugschutz");
                boolean stoneThere = !mc.level.getBlockState(botBase.offset(2, 0, 0)).isAir();
                result("WerkzeugSchutz: Warnung bei fast kaputter Spitzhacke=" + yes(flag1) + " (" + WerkzeugSchutz.lastWarning + "), gilt als unsicher=" + yes(flag2)
                        + ", Bot baut damit nicht ab=" + yes(flag3 && stoneThere) + " " + ok(flag1 && flag2 && flag3 && stoneThere));
                dev.teizen.client.util.Breaker.stop();
                // FeldBot: reifes Weizenfeld
                int x = botBase.getX(), y = botBase.getY(), z = botBase.getZ();
                cmd("clear @s");
                cmd("fill " + (x + 4) + " " + (y - 1) + " " + (z - 2) + " " + (x + 8) + " " + (y - 1) + " " + (z + 2) + " farmland[moisture=7]");
                cmd("setblock " + (x + 6) + " " + (y - 1) + " " + z + " water");
                cmd("fill " + (x + 4) + " " + y + " " + (z - 2) + " " + (x + 8) + " " + y + " " + (z + 2) + " wheat[age=7]");
                cmd("setblock " + (x + 6) + " " + y + " " + z + " air");
                cmd("item replace entity @s hotbar.1 with minecraft:wheat_seeds 4");
                next();
            }
            case 824 -> {
                if (!after(20)) return true;
                on(get(FeldBot.class));
                next();
            }
            case 825 -> {
                int ripe = 0;
                for (BlockPos p : BlockPos.betweenClosed(botBase.offset(4, 0, -2), botBase.offset(8, 0, 2)))
                    if (mc.level.getBlockState(p).is(Blocks.WHEAT) && get(FeldBot.class).ripe(p)) ripe++;
                if (ripe > 0 && get(FeldBot.class).isEnabled() && !after(1600)) { feldDone = local(); return true; }
                if (local() - feldDone < 600 && !after(2300)) return true; // noch einsammeln lassen
                int wheat = 0, young = 0;
                for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).is(net.minecraft.world.item.Items.WHEAT)) wheat += mc.player.getInventory().getItem(i).getCount();
                for (BlockPos p : BlockPos.betweenClosed(botBase.offset(4, 0, -2), botBase.offset(8, 0, 2)))
                    if (mc.level.getBlockState(p).is(Blocks.WHEAT) && !get(FeldBot.class).ripe(p)) young++;
                SelfTest.shot2("104-feldbot");
                result("FeldBot: reif übrig=" + ripe + ", Weizen eingesammelt=" + wheat + ", neu gepflanzt=" + young + " " + ok(ripe == 0 && wheat >= 20 && young >= 15));
                off(get(FeldBot.class));
                off(get(AutoReplant.class));
                // MuellWeg: 3x Cobblestone (einer gesperrt), Erde
                cmd("clear @s");
                cmd("kill @e[type=minecraft:item]"); // sonst hebt man evtl. fremde Erde auf (Tag 15: Erde 33 statt 32)
                cmd("item replace entity @s inventory.1 with minecraft:cobblestone 64");
                cmd("item replace entity @s inventory.2 with minecraft:cobblestone 64");
                cmd("item replace entity @s inventory.3 with minecraft:cobblestone 64");
                cmd("item replace entity @s inventory.4 with minecraft:dirt 32");
                cmd("item replace entity @s inventory.5 with minecraft:diamond 5");
                next();
            }
            case 826 -> {
                if (!after(10)) return true;
                MuellWeg mw = get(MuellWeg.class);
                mw.setting("sicher").setText("");
                mw.toggleLock(12); // inventory.3 = Inventar-Platz 12
                mw.dropped = 0;
                on(mw);
                next();
            }
            case 827 -> {
                if (!after(60)) return true;
                MuellWeg mw = get(MuellWeg.class);
                int cobble = 0, dirt = 0, dia = 0;
                for (int i = 0; i < 36; i++) {
                    var it = mc.player.getInventory().getItem(i);
                    if (it.is(net.minecraft.world.item.Items.COBBLESTONE)) cobble += it.getCount();
                    if (it.is(net.minecraft.world.item.Items.DIRT)) dirt += it.getCount();
                    if (it.is(net.minecraft.world.item.Items.DIAMOND)) dia += it.getCount();
                }
                boolean lockedKept = mc.player.getInventory().getItem(12).is(net.minecraft.world.item.Items.COBBLESTONE);
                result("MuellWeg: weggeworfen=" + mw.dropped + ", Cobblestone übrig=" + cobble + " (gesperrter Platz behalten=" + yes(lockedKept) + "), Erde " + dirt + " (unter Vorrat 64 -> bleibt), Diamanten " + dia
                        + " " + ok(mw.dropped == 128 && lockedKept && dirt >= 32 && dirt <= 34 && dia == 5)); // (weggeworfenes kann man beim Stehen wieder aufheben)
                off(mw);
                mw.setting("sicher").setText("");
                cmd("kill @e[type=minecraft:item,distance=..10]");
                // AntiGhost: Block bei dir weg (nur im Client), beim Server noch da
                ghost = botBase.offset(-2, 0, 0);
                cmd("setblock " + ghost.getX() + " " + ghost.getY() + " " + ghost.getZ() + " stone");
                tp(botBase.getX() + 0.5, botBase.getY(), botBase.getZ() + 0.5);
                cmd("item replace entity @s weapon.offhand with air");
                next();
            }
            case 828 -> {
                if (!after(10)) return true;
                mc.level.setBlock(ghost, Blocks.AIR.defaultBlockState(), 3); // Geisterblock (nur bei uns weg)
                flag1 = mc.level.getBlockState(ghost).isAir();
                flag2 = get(AntiGhost.class).ask(ghost);
                next();
            }
            case 829 -> {
                if (!after(15)) return true;
                boolean back = mc.level.getBlockState(ghost).is(Blocks.STONE);
                result("AntiGhost: Geisterblock gemacht=" + yes(flag1) + ", nachgefragt=" + yes(flag2) + ", Stein wieder da=" + yes(back) + " " + ok(flag1 && flag2 && back));
                // LagerSortierer: 2 Kisten (Eisen / Holz), du hast Eisen, Holz, Erde
                int x = botBase.getX(), y = botBase.getY(), z = botBase.getZ();
                cmd("setblock " + (x - 4) + " " + y + " " + (z + 5) + " chest{Items:[{Slot:0b,id:\"minecraft:iron_ingot\",count:1}]}");
                cmd("setblock " + (x + 3) + " " + y + " " + (z + 6) + " chest{Items:[{Slot:0b,id:\"minecraft:oak_log\",count:1}]}");
                cmd("clear @s");
                cmd("item replace entity @s inventory.1 with minecraft:iron_ingot 20");
                cmd("item replace entity @s inventory.2 with minecraft:oak_log 10");
                cmd("item replace entity @s inventory.3 with minecraft:dirt 5");
                dev.teizen.client.util.Chests.MEMORY.clear();
                next();
            }
            case 830 -> {
                if (!after(15)) return true;
                on(get(LagerSortierer.class));
                next();
            }
            case 831 -> {
                if (local() % 100 == 0) log("LagerSortierer " + local() + ": " + get(LagerSortierer.class).debug());
                if (get(LagerSortierer.class).isEnabled() && !after(1400)) return true;
                int iron = dev.teizen.client.util.Chests.count(net.minecraft.world.item.Items.IRON_INGOT), logs = dev.teizen.client.util.Chests.count(net.minecraft.world.item.Items.OAK_LOG),
                        dirt = dev.teizen.client.util.Chests.count(net.minecraft.world.item.Items.DIRT);
                result("LagerSortierer: Eisen übrig=" + iron + ", Holz übrig=" + logs + ", Erde (keine Kiste dafür)=" + dirt + ", Kisten angeschaut=" + get(LagerSortierer.class).looked
                        + " " + ok(iron == 0 && logs == 0 && dirt == 5));
                off(get(LagerSortierer.class));
                // MaterialSucher: Schematic braucht 3 Bretter + 2 Glas, Kiste hat sie
                int x = botBase.getX(), y = botBase.getY(), z = botBase.getZ();
                java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> sch = new java.util.HashMap<>();
                for (int i = 0; i < 3; i++) sch.put(new BlockPos(x + 10 + i, y, z - 6), Blocks.OAK_PLANKS.defaultBlockState());
                for (int i = 0; i < 2; i++) sch.put(new BlockPos(x + 10 + i, y + 1, z - 6), Blocks.GLASS.defaultBlockState());
                dev.teizen.client.compat.LitematicaCompat.testOverride = sch;
                cmd("setblock " + (x + 14) + " " + y + " " + (z + 4) + " chest{Items:[{Slot:0b,id:\"minecraft:oak_planks\",count:16},{Slot:1b,id:\"minecraft:glass\",count:8},{Slot:2b,id:\"minecraft:diamond\",count:3}]}");
                cmd("clear @s");
                next();
            }
            case 832 -> {
                if (!after(15)) return true;
                on(get(MaterialSucher.class));
                next();
            }
            case 833 -> {
                if (local() % 100 == 0) log("MaterialSucher " + local() + ": " + get(MaterialSucher.class).debug());
                if (get(MaterialSucher.class).isEnabled() && !after(1400)) return true;
                int planks = dev.teizen.client.util.Chests.count(net.minecraft.world.item.Items.OAK_PLANKS), glass = dev.teizen.client.util.Chests.count(net.minecraft.world.item.Items.GLASS),
                        dia = dev.teizen.client.util.Chests.count(net.minecraft.world.item.Items.DIAMOND);
                result("MaterialSucher: brauchte 3 Bretter + 2 Glas -> geholt Bretter=" + planks + ", Glas=" + glass + ", Diamanten (nicht gebraucht)=" + dia + " " + ok(planks >= 3 && glass >= 2 && dia == 0));
                off(get(MaterialSucher.class));
                dev.teizen.client.compat.LitematicaCompat.testOverride = null;
                // Ausbauer: Raum 5x4x5 in der Erde (Wände = Bretter laut Schematic, innen Luft), jetzt alles Erde
                int x = botBase.getX() + 22, y = botBase.getY() - 6, z = botBase.getZ();
                ausBox = new BlockPos(x, y, z);
                cmd("fill " + (x - 2) + " " + (y - 1) + " " + (z - 2) + " " + (x + 6) + " " + (y + 6) + " " + (z + 6) + " dirt");
                java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> sch = new java.util.HashMap<>();
                for (int dx = 0; dx < 5; dx++) for (int dy = 0; dy < 4; dy++) for (int dz = 0; dz < 5; dz++) {
                    boolean wall = dx == 0 || dx == 4 || dy == 0 || dy == 3 || dz == 0 || dz == 4;
                    sch.put(new BlockPos(x + dx, y + dy, z + dz), wall ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
                dev.teizen.client.compat.LitematicaCompat.testOverride = sch;
                tp(x + 2.5, botBase.getY(), z + 2.5);
                cmd("item replace entity @s hotbar.0 with minecraft:diamond_shovel");
                cmd("item replace entity @s hotbar.1 with minecraft:diamond_pickaxe");
                next();
            }
            case 834 -> {
                if (!after(15)) return true;
                get(Ausbauer.class).setting("was").setText("innen");
                on(get(Ausbauer.class));
                next();
            }
            case 835 -> {
                int x = ausBox.getX(), y = ausBox.getY(), z = ausBox.getZ();
                int innerAir = 0;
                for (int dx = 1; dx < 4; dx++) for (int dy = 1; dy < 3; dy++) for (int dz = 1; dz < 4; dz++) if (mc.level.getBlockState(new BlockPos(x + dx, y + dy, z + dz)).isAir()) innerAir++;
                if (innerAir < 18 && get(Ausbauer.class).isEnabled() && !after(2400)) return true;
                int floor = 0;
                for (int dx = 0; dx < 5; dx++) for (int dz = 0; dz < 5; dz++) if (!mc.level.getBlockState(new BlockPos(x + dx, y, z + dz)).isAir()) floor++;
                SelfTest.shot2("105-ausbauer");
                result("Ausbauer (innen): Innenraum ausgegraben " + innerAir + "/18, Boden bleibt " + floor + "/25 " + ok(innerAir == 18 && floor == 25));
                off(get(Ausbauer.class));
                off(get(AutoMine.class));
                dev.teizen.client.compat.LitematicaCompat.testOverride = null;
                tp(botBase.getX() + 0.5, botBase.getY(), botBase.getZ() + 0.5);
                next();
            }
            // ------------------------------------------------ Autopilot zu Fuß
            case 836 -> {
                if (!after(20)) return true;
                int x = botBase.getX(), y = botBase.getY(), z = botBase.getZ();
                // eigene Bahn (nicht übers Weizenfeld), mit kleiner Mauer im Weg
                tp(x + 0.5, y, z - 9 + 0.5);
                cmd("fill " + (x + 12) + " " + y + " " + (z - 12) + " " + (x + 12) + " " + (y + 1) + " " + (z - 6) + " stone");
                get(Autopilot.class).go(x + 32.5, z - 9 + 0.5, "Test zu Fuß", "laufen", true);
                next();
            }
            case 837 -> {
                if (local() % 100 == 0) log("Autopilot-laufen " + local() + ": " + get(AutoMine.class).debugState());
                if (get(Autopilot.class).isEnabled() && !after(1400)) return true;
                double d = Math.hypot(mc.player.getX() - (botBase.getX() + 32.5), mc.player.getZ() - (botBase.getZ() - 9 + 0.5));
                result("Autopilot zu Fuß: 32 Blöcke (mit Mauer) -> noch " + Math.round(d) + " Blöcke entfernt, angekommen=" + yes(get(Autopilot.class).arrived) + " " + ok(d < 4));
                off(get(Autopilot.class));
                off(get(AutoMine.class));
                get(Autopilot.class).setting("art").setText("elytra");
                // AutoOfen: 2 Öfen, 8 Roheisen + Kohle
                int x = botBase.getX() + 30, y = botBase.getY(), z = botBase.getZ();
                tp(x + 0.5, y, z + 0.5);
                cmd("setblock " + (x + 3) + " " + y + " " + (z + 2) + " furnace");
                cmd("setblock " + (x + 3) + " " + y + " " + (z - 2) + " blast_furnace");
                cmd("clear @s");
                cmd("item replace entity @s inventory.1 with minecraft:raw_iron 8");
                cmd("item replace entity @s inventory.2 with minecraft:coal 8");
                next();
            }
            case 838 -> {
                if (!after(15)) return true;
                on(get(AutoOfen.class));
                next();
            }
            case 839 -> {
                if (local() % 100 == 0) log("AutoOfen " + local() + ": " + get(AutoOfen.class).debug());
                if (get(AutoOfen.class).isEnabled() && !after(2600)) return true;
                int ingots = dev.teizen.client.util.Chests.count(net.minecraft.world.item.Items.IRON_INGOT), raw = dev.teizen.client.util.Chests.count(net.minecraft.world.item.Items.RAW_IRON);
                result("AutoOfen: 8 Roheisen auf 2 Öfen -> Eisenbarren=" + ingots + ", Roheisen übrig=" + raw + ", Brennstoff benutzt=" + get(AutoOfen.class).fuelUsed + " " + ok(ingots == 8 && raw == 0));
                off(get(AutoOfen.class));
                off(get(AutoMine.class));
                next();
            }
            // ------------------------------------------------ Chat-Filter + Markierung, Logout-Spot, Verlust-Liste
            case 840 -> {
                if (!after(5)) return true;
                { var dd = dev.teizen.client.compat.Ui.commands(mc.getConnection()); SelfTest.log2("Befehlsliste: " + (dd == null ? "nicht gefunden" : dd.getRoot().getChildren().size() + " Befehle, seed=" + (dd.getRoot().getChild("seed") != null))); }
                ChatTools ct = get(ChatTools.class);
                ct.setting("filter").setText("discord.gg");
                ct.setting("markieren").setText("diamant");
                on(ct);
                int b0 = ChatTools.blocked, m0 = ChatTools.marked;
                boolean allowAd = ChatTools.allow(net.minecraft.network.chat.Component.literal("Join discord.gg/werbung jetzt!"));
                boolean allowOk = ChatTools.allow(net.minecraft.network.chat.Component.literal("Hallo wie gehts"));
                var hl = ChatTools.highlight(net.minecraft.network.chat.Component.literal("<Max> ich hab einen Diamant gefunden"));
                mc.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal("<Max> ich hab einen Diamant gefunden"));
                result("ChatTools: Werbung ausgeblendet=" + yes(!allowAd) + ", normale Nachricht bleibt=" + yes(allowOk) + ", \"Diamant\" markiert=" + yes(ChatTools.marked > m0 && hl.getString().contains("▌"))
                        + " " + ok(!allowAd && allowOk && ChatTools.marked > m0 && hl.getString().contains("▌") && ChatTools.blocked > b0));
                off(ct);
                // Logout-Spot (wie wenn jemand bei 10 Blöcken rausgeht)
                LogoutSpots ls = get(LogoutSpots.class);
                on(ls);
                ls.addForTest(java.util.UUID.randomUUID(), "Testspieler", mc.player.getX() + 6, mc.player.getY(), mc.player.getZ() + 3);
                // Verlust-Liste: Tod mit Inventar
                cmd("clear @s");
                cmd("item replace entity @s hotbar.0 with minecraft:diamond_sword[enchantments={\"minecraft:sharpness\":5}]");
                cmd("item replace entity @s inventory.0 with minecraft:golden_apple 3");
                next();
            }
            case 841 -> {
                if (!after(10)) return true;
                SelfTest.shot2("106-logoutspot");
                int before = VerlustListe.deaths();
                VerlustListe.record();
                var lines = VerlustListe.lines();
                boolean hasSword = false;
                for (var l : lines) if (l.text().contains("Sharpness") || l.text().contains("Schärfe")) hasSword = true;
                result("LogoutSpots: Spot gespeichert=" + yes(get(LogoutSpots.class).count() >= 1) + "; VerlustListe: Tod gemerkt=" + yes(VerlustListe.deaths() > before || VerlustListe.deaths() == 15)
                        + ", Schwert mit Schärfe drin=" + yes(hasSword) + " " + ok(get(LogoutSpots.class).count() >= 1 && hasSword));
                off(get(LogoutSpots.class));
                get(VerlustListe.class).toggle();
                next();
            }
            case 842 -> {
                if (!after(10)) return true;
                SelfTest.shot2("107-verlustliste");
                mc.gui.setScreen(null);
                // Amboss-Planer: Schwert + 3 Bücher
                cmd("clear @s");
                cmd("item replace entity @s hotbar.0 with minecraft:diamond_sword");
                cmd("item replace entity @s inventory.0 with minecraft:enchanted_book[stored_enchantments={\"minecraft:sharpness\":5}]");
                cmd("item replace entity @s inventory.1 with minecraft:enchanted_book[stored_enchantments={\"minecraft:looting\":3}]");
                cmd("item replace entity @s inventory.2 with minecraft:enchanted_book[stored_enchantments={\"minecraft:unbreaking\":3}]");
                cmd("item replace entity @s inventory.3 with minecraft:enchanted_book[stored_enchantments={\"minecraft:mending\":1}]");
                next();
            }
            case 843 -> {
                if (!after(10)) return true;
                dev.teizen.client.util.Inv.select(0);
                var plan = AmbossPlaner.plan();
                String total = "";
                int steps = 0;
                for (var l : plan) { if (l.text().startsWith("Gesamt")) total = l.text(); if (l.text().contains("→")) steps++; }
                get(AmbossPlaner.class).toggle();
                result("AmbossPlaner: " + steps + " Schritte, " + total + " " + ok(steps == 4 && total.startsWith("Gesamt")));
                SelfTest.log2("Amboss: " + plan.stream().map(dev.teizen.client.gui.ListScreen.Line::text).toList());
                next();
            }
            case 844 -> {
                if (!after(10)) return true;
                SelfTest.shot2("108-ambossplaner");
                mc.gui.setScreen(null);
                // Elytra-Reichweite, Portal-Rechner, Raid, Trial, Zeitschaltung, Bot-Statistik
                cmd("clear @s");
                cmd("item replace entity @s armor.chest with minecraft:elytra");
                cmd("item replace entity @s inventory.0 with minecraft:firework_rocket 64");
                BlockPos b = mc.player.blockPosition();
                cmd("setblock " + (b.getX() + 3) + " " + b.getY() + " " + (b.getZ() - 3) + " minecraft:vault");
                cmd("summon minecraft:pillager " + (b.getX() + 8) + " " + b.getY() + " " + b.getZ() + " {NoAI:1b,PersistenceRequired:1b}");
                cmd("summon minecraft:vindicator " + (b.getX() + 9) + " " + b.getY() + " " + (b.getZ() + 2) + " {NoAI:1b,PersistenceRequired:1b}");
                on(get(ElytraReichweite.class));
                on(get(PortalRechner.class));
                on(get(RaidHelfer.class));
                on(get(TrialHelfer.class));
                get(Zeitschaltung.class).setting("modul").setText("Fullbright");
                get(Zeitschaltung.class).setting("minuten").setNumber(0.05); // 3 Sekunden
                get(Zeitschaltung.class).setting("dann").setText("an");
                on(get(Zeitschaltung.class));
                next();
            }
            case 845 -> {
                if (!after(170)) return true;
                SelfTest.shot2("109-elytra-raid-trial-portal");
                double[] e = get(ElytraReichweite.class).estimate();
                BlockPos lk = get(PortalRechner.class).linked();
                BlockPos me = mc.player.blockPosition();
                boolean portal = lk != null && lk.getX() == Math.floorDiv(me.getX(), 8) && lk.getZ() == Math.floorDiv(me.getZ(), 8);
                boolean fb = get(Fullbright.class).isEnabled();
                dev.teizen.client.core.BotStats.add("TestBot", net.minecraft.world.item.Items.OAK_LOG, 5);
                int stats = dev.teizen.client.core.BotStats.todayCount("TestBot");
                result("Elytra-Reichweite: " + (e == null ? "-" : (int) e[0] + " s, " + (int) e[1] + " Raketen, ≈" + Math.round(e[3]) + " m") + ", Portal-Gegenstück ÷8=" + yes(portal)
                        + ", Raider gezählt=" + get(RaidHelfer.class).count() + ", Tresore=" + get(TrialHelfer.class).vaultCount() + ", Zeitschaltung hat Fullbright angemacht=" + yes(fb)
                        + ", Bot-Statistik=" + stats + " " + ok(e != null && e[0] > 400 && e[1] == 64 && portal && get(RaidHelfer.class).count() >= 2 && get(TrialHelfer.class).vaultCount() >= 1 && fb && stats >= 5));
                off(get(ElytraReichweite.class)); off(get(PortalRechner.class)); off(get(RaidHelfer.class)); off(get(TrialHelfer.class)); off(get(Fullbright.class));
                cmd("kill @e[type=minecraft:pillager,distance=..20]");
                cmd("kill @e[type=minecraft:vindicator,distance=..20]");
                get(BotStatistik.class).toggle();
                next();
            }
            case 846 -> {
                if (!after(10)) return true;
                SelfTest.shot2("110-botstatistik");
                mc.gui.setScreen(null);
                cmd("clear @s");
                next();
            }
            // ------------------------------------------------ OreSim: Vorhersage aus dem Seed mit der echten Welt vergleichen
            case 847 -> {
                if (!after(5)) return true;
                simHome = mc.player.blockPosition();
                cmd("gamemode spectator");
                tp(3016.5, 40, 3080.5); // feste Stelle (Chunk 188,192): dort lag der 26.4-Fehler; vorher hing die Stelle vom Spielerort ab -> Fehler kam und ging
                next();
            }
            case 848 -> {
                if (!after(240)) return true; // Chunks laden
                dev.teizen.client.util.OreSimEngine.forceVanilla = false;
                dev.teizen.client.util.OreSimEngine.reset();
                next();
            }
            case 849 -> {
                OreSim.tickEngine(1, 3);
                if (dev.teizen.client.util.OreSimEngine.chunksDone < 9 && !after(400)) return true;
                simCompare("Server-Daten");
                try { // Diagnose (Tag 15): Erz-Features und Biome des mittleren Chunks, damit klar wird, warum Kupfer/Gold auf 26.4 daneben liegt
                    dev.teizen.client.util.OreSimEngine.DEBUG.clear(); SelfTest.log2("OreSim-Ort: Chunk " + (mc.player.getBlockX() >> 4) + "," + (mc.player.getBlockZ() >> 4) + " Pos " + mc.player.blockPosition().toShortString() + " Seed " + dev.teizen.client.util.OreSimEngine.seedNow());
                    dev.teizen.client.util.OreSimEngine.debugChunk = true;
                    dev.teizen.client.util.OreSimEngine.simulateChunk((mc.player.getBlockX() >> 4) - 1, mc.player.getBlockZ() >> 4); // westlicher Nachbar (echtes Kupfer lag bei x=3008, Chunk-Rand)
                    dev.teizen.client.util.OreSimEngine.simulateChunk(mc.player.getBlockX() >> 4, mc.player.getBlockZ() >> 4);
                    dev.teizen.client.util.OreSimEngine.debugChunk = false;
                    for (String dl : dev.teizen.client.util.OreSimEngine.DEBUG) if (dl.startsWith("biome") || dl.contains("ore_copper") || dl.contains("ore_gold") || dl.startsWith("   vein") || dl.startsWith("   ->")) SelfTest.log2("OreSim-Feature: " + dl);
                } catch (Throwable t) { dev.teizen.client.util.OreSimEngine.debugChunk = false; SelfTest.log2("OreSim-Diagnose Fehler: " + t); }
                dev.teizen.client.util.OreSimEngine.forceVanilla = true; // so wie auf einem fremden Server
                dev.teizen.client.util.OreSimEngine.reset();
                next();
            }
            case 850 -> {
                OreSim.tickEngine(1, 3);
                if (dev.teizen.client.util.OreSimEngine.chunksDone < 9 && !after(600)) return true;
                simCompare("Minecraft-Daten (wie Server)");
                // mit XRay zeigen (Erze im Stein "verstecken" wie Anti-XRay: nur Bild)
                get(XRay.class).setting("oresim").setBool(true);
                on(get(OreSim.class));
                next();
            }
            case 851 -> {
                if (!after(40)) return true;
                SelfTest.shot2("111-oresim");
                off(get(OreSim.class));
                get(XRay.class).setting("oresim").setBool(false);
                dev.teizen.client.util.OreSimEngine.forceVanilla = false;
                tp(simHome.getX() + 0.5, simHome.getY(), simHome.getZ() + 0.5);
                cmd("gamemode survival");
                SelfTest.jump(730);
            }
            // ------------------------------------------------ Neues Menü: AutoMine rechts, Kategorie Abbau, Schalter per Klick
            case 730 -> {
                if (!after(10)) return true;
                dev.teizen.client.gui.ClickGui gui = new dev.teizen.client.gui.ClickGui();
                mc.gui.setScreen(gui);
                gui.expand(get(AutoMine.class));
                next();
            }
            case 731 -> {
                if (!after(20)) return true;
                boolean open = mc.gui.screen() instanceof dev.teizen.client.gui.ClickGui;
                dev.teizen.client.gui.ClickGui gui = open ? (dev.teizen.client.gui.ClickGui) mc.gui.screen() : null;
                boolean sel = gui != null && gui.selected() == get(AutoMine.class);
                boolean listed = gui != null && gui.shownModules().contains(get(AutoMine.class)) && gui.shownModules().contains(get(XRay.class));
                SelfTest.shot2("94-neues-menue");
                // Einstellung rechts per Klick: "mitxray" umschalten
                Setting sx = get(AutoMine.class).setting("mitxray");
                boolean before = sx.on();
                if (gui != null) gui.clickSetting(get(AutoMine.class), sx, 0);
                boolean flipped = sx.on() != before;
                sx.setBool(before);
                result("Neues Menü: offen=" + yes(open) + ", AutoMine rechts gewählt=" + yes(sel) + ", Abbau-Liste zeigt AutoMine+XRay=" + yes(listed)
                        + ", Einstellung per Klick umgeschaltet=" + yes(flipped) + " " + ok(open && sel && listed && flipped));
                mc.gui.setScreen(null);
                mc.options.guiScale().set(2); // große GUI wie beim Spieler -> Menü wird verkleinert
                mc.resizeGui();
                SelfTest.jump(732);
            }
            case 732 -> {
                if (!after(20)) return true;
                dev.teizen.client.gui.ClickGui gui = new dev.teizen.client.gui.ClickGui();
                mc.gui.setScreen(gui);
                gui.expand(get(AutoMine.class));
                next();
            }
            case 733 -> {
                if (!after(10)) return true;
                if (mc.gui.screen() instanceof dev.teizen.client.gui.ClickGui gui) {
                    int w = gui.width, h = gui.height;
                    for (int i = 0; i < 60; i++) gui.mouseScrolled(w / 2.0, h / 2.0, 0, -1); // Mitte ganz runter
                    for (int i = 0; i < 60; i++) gui.mouseScrolled(w - 5.0, h / 2.0, 0, -1); // rechts ganz runter
                }
                next();
            }
            case 734 -> {
                if (!after(10)) return true;
                SelfTest.shot2("94b-menue-skaliert-unten");
                result("Menü skaliert + ganz runtergescrollt: Bild 94b");
                mc.gui.setScreen(null);
                mc.options.guiScale().set(0);
                mc.resizeGui();
                SelfTest.jump(735);
            }
            case 735 -> {
                // AutoAnchor (makro): Anker vor dir -> laden + zünden
                if (local() == 1) {
                    if (Round13Tests.b == null) Round13Tests.b = mc.player.blockPosition(); // Kurztest ab 730
                    BlockPos b = mc.player.blockPosition();
                    cmd("fill " + (b.getX() - 2) + " " + b.getY() + " " + (b.getZ() + 1) + " " + (b.getX() + 2) + " " + (b.getY() + 3) + " " + (b.getZ() + 5) + " air");
                    cmd("setblock " + b.getX() + " " + (b.getY() + 1) + " " + (b.getZ() + 4) + " minecraft:respawn_anchor");
                    cmd("item replace entity @s hotbar.0 with minecraft:respawn_anchor 4");
                    cmd("item replace entity @s hotbar.1 with minecraft:glowstone 16");
                    cmd("item replace entity @s hotbar.2 with minecraft:totem_of_undying");
                    cmd("item replace entity @s weapon.offhand with minecraft:totem_of_undying");
                    cmd("effect give @s minecraft:resistance 30 255 true");
                    return true;
                }
                if (local() == 30) {
                    mc.player.setYRot(0); mc.player.setXRot(0);
                    mc.player.setPos(Math.floor(mc.player.getX()) + 0.5, mc.player.getY(), Math.floor(mc.player.getZ()) + 0.5);
                    dev.teizen.client.util.Inv.select(0);
                    on(get(AutoAnchor.class));
                    return true;
                }
                if (local() < 90) return true;
                AutoAnchor aa = get(AutoAnchor.class);
                BlockPos b = mc.player.blockPosition();
                boolean gone = !mc.level.getBlockState(new BlockPos(b.getX(), b.getY() + 1, b.getZ() + 4)).is(net.minecraft.world.level.block.Blocks.RESPAWN_ANCHOR);
                log("AutoAnchor: geladen=" + aa.charged + " gezündet=" + aa.exploded + " weg=" + gone);
                result("AutoAnchor makro: geladen=" + aa.charged + " gezündet=" + aa.exploded + " Anker weg=" + yes(gone) + " " + ok(aa.charged >= 1 && aa.exploded >= 1 && gone));
                off(aa);
                SelfTest.jump(740);
            }
            // ------------------------------------------------ AutoBuild realistisch: Haus (Überleben, laufen, Treppen/Stämme/Stufen/Tür/Fackel)
            case 740 -> {
                if (!after(10)) return true;
                if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("litematica")) { result("AutoBuild Haus: Litematica fehlt – übersprungen"); SelfTest.jump(750); return true; }
                h = b.offset(40, 0, 1);
                house = buildHouse(h);
                dev.teizen.client.compat.LitematicaCompat.testOverride = house;
                cmd("fill " + blk(h.offset(-12, 0, -12)) + " " + blk(h.offset(18, 8, 12)) + " minecraft:air");
                cmd("fill " + blk(h.offset(-12, -1, -12)) + " " + blk(h.offset(18, -1, 12)) + " minecraft:stone");
                t("///set autobuild laufen an"); // ältere Tests schalten Laufen aus
                t("///set autobuild abbauen an");
                cmd("gamemode survival");
                cmd("clear @s");
                cmd("give @s minecraft:oak_planks 256");
                cmd("give @s minecraft:oak_log 16");
                cmd("give @s minecraft:oak_stairs 64");
                cmd("give @s minecraft:oak_slab 64");
                cmd("give @s minecraft:glass 8");
                cmd("give @s minecraft:oak_door 1");
                cmd("give @s minecraft:torch 4");
                cmd("give @s minecraft:hopper 1");
                cmd("give @s minecraft:observer 1");
                cmd("give @s minecraft:oak_sign 1");
                cmd("effect give @s minecraft:instant_health 1 10 true");
                tp(h.getX() + 3.5, h.getY(), h.getZ() - 9.5);
                next();
            }
            case 741 -> {
                if (!after(20)) return true;
                off(get(AutoBuild.class));
                on(get(AutoBuild.class));
                p0 = mc.player.position();
                walked = 0;
                next();
            }
            case 742 -> {
                Vec3 now = mc.player.position();
                walked += now.distanceTo(p0);
                p0 = now;
                int[] c = houseCheck();
                if (local() % 200 == 0) log("AutoBuild Haus " + local() + ": richtig " + c[0] + "/" + c[2] + ", falsch " + c[1] + ", gesetzt " + get(AutoBuild.class).placedTotal
                        + ", pos " + mc.player.blockPosition().toShortString() + ", gelaufen " + Math.round(walked));
                if (c[0] + c[1] < c[2] && !after(3600)) return true;
                SelfTest.shot2("95-autobuild-haus");
                off(get(AutoBuild.class));
                releaseKeys();
                logWrong();
                // wo sind Bretter gelandet, die nicht zum Haus gehören?
                int stray = 0;
                for (BlockPos q : BlockPos.betweenClosed(h.offset(-12, 0, -12), h.offset(18, 8, 12))) {
                    var st = mc.level.getBlockState(q);
                    if (st.isAir()) continue;
                    var want = house.get(q.immutable());
                    if (want != null && same(st, want)) continue;
                    if (stray++ < 15) log("AutoBuild Haus fremder Block bei " + q.subtract(h).toShortString() + ": " + st + " (soll " + want + ")");
                }
                log("AutoBuild Haus: " + stray + " fremde Blöcke; Inventar: " + invSummary());
                // wichtig ist: keine falschen/fremden Blöcke, nicht ziellos herumgelaufen, Großteil gebaut
                result(String.format(Locale.ROOT, "AutoBuild Haus (Überleben, laufen): richtig %d/%d, falsch %d, fremde %d, nach %d Ticks, %.0f Blöcke gelaufen %s",
                        c[0], c[2], c[1], stray, local(), walked, ok(c[1] == 0 && stray == 0 && c[0] >= c[2] * 40 / 100 && walked < 120)));
                dev.teizen.client.compat.LitematicaCompat.testOverride = null;
                cmd("fill " + blk(h.offset(-12, 0, -12)) + " " + blk(h.offset(18, 8, 12)) + " minecraft:air");
                cmd("gamemode survival");
                SelfTest.jump(743);
            }
            // ------------------------------------------------ AutoBuild schwer: 2 Stockwerke, Innentreppe, Gelände mit Stufen/Treppen davor
            case 743 -> {
                if (!after(10)) return true;
                h = b.offset(40, 0, 1);
                house = buildTower(h);
                dev.teizen.client.compat.LitematicaCompat.testOverride = house;
                cmd("fill " + blk(h.offset(-14, 0, -16)) + " " + blk(h.offset(22, 12, 20)) + " minecraft:air");
                cmd("fill " + blk(h.offset(-14, -1, -16)) + " " + blk(h.offset(22, -1, 20)) + " minecraft:grass_block");
                // unebenes Gelände vor dem Haus: Stufen, Treppen, ein Absatz
                for (int x = -6; x <= 14; x++) for (int z = -14; z <= -2; z++) {
                    int v = Math.floorMod(x * 7 + z * 13, 9);
                    BlockPos q = h.offset(x, 0, z);
                    if (v == 0) cmd("setblock " + blk(q) + " minecraft:oak_slab[type=bottom]");
                    else if (v == 3) cmd("setblock " + blk(q) + " minecraft:cobblestone_stairs[facing=" + (x % 2 == 0 ? "north" : "east") + "]");
                    else if (v == 5 && z < -8) cmd("setblock " + blk(q) + " minecraft:dirt");
                }
                cmd("fill " + blk(h.offset(9, 0, -1)) + " " + blk(h.offset(14, 0, 9)) + " minecraft:stone_slab[type=bottom]");
                t("///set autobuild laufen an");
                t("///set autobuild abbauen an");
                cmd("gamemode survival");
                cmd("clear @s");
                cmd("give @s minecraft:spruce_planks 256");
                cmd("give @s minecraft:stone_bricks 256");
                cmd("give @s minecraft:spruce_log 32");
                cmd("give @s minecraft:glass 32");
                cmd("give @s minecraft:spruce_slab 128");
                cmd("give @s minecraft:spruce_stairs 8");
                cmd("give @s minecraft:spruce_door 1");
                cmd("give @s minecraft:spruce_sign 2");
                cmd("give @s minecraft:hopper 1");
                cmd("give @s minecraft:barrel 1");
                cmd("effect give @s minecraft:instant_health 1 10 true");
                cmd("effect give @s minecraft:resistance 600 4 true");
                tp(h.getX() + 4.5, h.getY(), h.getZ() - 12.5);
                next();
            }
            case 744 -> {
                if (!after(20)) return true;
                off(get(AutoBuild.class));
                AutoBuild ab = get(AutoBuild.class);
                ab.jumps = 0; ab.turns = 0;
                on(ab);
                p0 = mc.player.position();
                walked = 0;
                next();
            }
            case 745 -> {
                Vec3 now = mc.player.position();
                walked += now.distanceTo(p0);
                p0 = now;
                int[] c = houseCheck();
                AutoBuild ab = get(AutoBuild.class);
                if (local() % 300 == 0) log("AutoBuild Turm " + local() + ": richtig " + c[0] + "/" + c[2] + ", falsch " + c[1] + ", gesetzt " + ab.placedTotal
                        + ", pos " + mc.player.position().subtract(h.getX(), h.getY(), h.getZ()) + ", gelaufen " + Math.round(walked) + ", Sprünge " + ab.jumps + ", Kehrtwenden " + ab.turns);
                if (c[0] + c[1] < c[2] && !after(6000)) return true;
                SelfTest.shot2("95b-autobuild-turm");
                off(ab);
                releaseKeys();
                logWrong();
                result(String.format(Locale.ROOT, "AutoBuild Turm (schwer): richtig %d/%d, falsch %d, %d Ticks, gelaufen %.0f, Sprünge %d, Kehrtwenden %d %s",
                        c[0], c[2], c[1], local(), walked, ab.jumps, ab.turns, ok(c[1] == 0 && c[0] >= c[2] * 85 / 100)));
                dev.teizen.client.compat.LitematicaCompat.testOverride = null;
                cmd("fill " + blk(h.offset(-14, 0, -16)) + " " + blk(h.offset(22, 12, 20)) + " minecraft:air");
                cmd("gamemode survival");
                SelfTest.jump(750);
            }
            // ------------------------------------------------ OffhandSwitch, FastSneak, SpawnerProtect
            case 750 -> {
                if (!after(10)) return true;
                releaseKeys();
                cmd("gamemode survival");
                cmd("clear @s");
                cmd("give @s minecraft:totem_of_undying");
                cmd("give @s minecraft:shield");
                cmd("effect give @s minecraft:instant_health 1 10 true");
                tp(b.getX() + 0.5, b.getY(), b.getZ() + 0.5);
                cmd("kill @e[type=!minecraft:player,distance=..30]");
                t("///set offhandswitch modus schlau");
                on(get(OffhandSwitch.class));
                next();
            }
            case 751 -> {
                if (!after(20)) return true;
                boolean totem = mc.player.getOffhandItem().is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING);
                // Gegner direkt daneben -> sollte auf Schild wechseln
                cmd(String.format(Locale.ROOT, "summon minecraft:zombie %.1f %d %.1f {NoAI:1b,PersistenceRequired:1b,Silent:1b}", b.getX() + 1.5, b.getY(), b.getZ() + 0.5));
                f1 = totem;
                next();
            }
            case 752 -> {
                if (!after(25)) return true;
                boolean shield = mc.player.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD);
                cmd("kill @e[type=minecraft:zombie,distance=..20]");
                f2 = shield;
                next();
            }
            case 753 -> {
                if (!after(30)) return true;
                boolean backToTotem = mc.player.getOffhandItem().is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING);
                off(get(OffhandSwitch.class));
                result("OffhandSwitch (schlau): erst Totem=" + yes(f1) + ", bei Gegner Schild=" + yes(f2) + ", danach wieder Totem=" + yes(backToTotem) + " "
                        + ok(f1 && f2 && backToTotem));
                next();
            }
            // FastSneak: Schleich-Tempo = 1.0
            case 754 -> {
                if (!after(5)) return true;
                var a = mc.player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SNEAKING_SPEED);
                double before = a == null ? -1 : a.getBaseValue();
                on(get(FastSneak.class));
                maxY = (float) before;
                next();
            }
            case 755 -> {
                if (!after(5)) return true;
                var a = mc.player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SNEAKING_SPEED);
                double now = a == null ? -1 : a.getBaseValue();
                off(get(FastSneak.class));
                result("FastSneak: Schleich-Tempo " + f(maxY) + " -> " + f((float) now) + " (soll 1.0) " + ok(Math.abs(now - 1.0) < 1e-6));
                next();
            }
            // SpawnerProtect: Spawner wird nicht abgebaut
            case 756 -> {
                if (!after(5)) return true;
                cmd("setblock " + blk(b.offset(2, 0, 2)) + " minecraft:spawner");
                tp(b.getX() + 2.5, b.getY(), b.getZ() + 0.5);
                on(get(SpawnerProtect.class));
                next();
            }
            case 757 -> {
                if (!after(10)) return true;
                BlockPos sp = b.offset(2, 0, 2);
                boolean prot = dev.teizen.client.util.Breaker.canBreak(sp) == false;
                // manuell abbauen versuchen
                for (int i = 0; i < 60; i++) { mc.gameMode.startDestroyBlock(sp, net.minecraft.core.Direction.UP); mc.gameMode.continueDestroyBlock(sp, net.minecraft.core.Direction.UP); }
                boolean still = mc.level.getBlockState(sp).is(net.minecraft.world.level.block.Blocks.SPAWNER);
                off(get(SpawnerProtect.class));
                boolean nowBreakable = dev.teizen.client.util.Breaker.canBreak(sp);
                cmd("setblock " + blk(sp) + " minecraft:air");
                result("SpawnerProtect: Spawner geschützt (canBreak=nein)=" + yes(prot) + ", nach 60 Versuchen noch da=" + yes(still) + ", aus -> wieder abbaubar=" + yes(nowBreakable) + " "
                        + ok(prot && still && nowBreakable));
                SelfTest.jump(760);
            }
            // ------------------------------------------------ BlockESP, Chunks (aktive Chunks), GodPvP+Crystal
            case 760 -> {
                if (!after(10)) return true;
                releaseKeys();
                cmd("setblock " + blk(b.offset(3, 0, 3)) + " minecraft:spawner");
                cmd("setblock " + blk(b.offset(3, 0, 5)) + " minecraft:spawner");
                tp(b.getX() + 0.5, b.getY(), b.getZ() + 0.5);
                t("///set blockesp bloecke spawner");
                on(get(BlockESP.class));
                next();
            }
            case 761 -> {
                if (!after(40)) return true;
                int found = get(BlockESP.class).results().size();
                off(get(BlockESP.class));
                cmd("setblock " + blk(b.offset(3, 0, 3)) + " minecraft:air");
                cmd("setblock " + blk(b.offset(3, 0, 5)) + " minecraft:air");
                result("BlockESP: 2 Spawner gesetzt, gefunden " + found + " " + ok(found >= 2));
                next();
            }
            case 762 -> {
                if (!after(5)) return true;
                on(get(Chunks.class));
                // hoch spawnen, damit die Perle noch fliegt, wenn wir gleich nachschauen (am Boden wird sie sofort entfernt)
                cmd(String.format(Locale.ROOT, "summon minecraft:ender_pearl %.1f %d %.1f", b.getX() + 2.5, b.getY() + 40, b.getZ() + 2.5));
                next();
            }
            case 763 -> {
                if (!after(8)) return true;
                int act = get(Chunks.class).activeCount;
                off(get(Chunks.class));
                cmd("kill @e[type=minecraft:ender_pearl,distance=..20]");
                result("Chunks: aktiver Chunk durch Ender-Perle erkannt=" + yes(act > 0) + " (" + act + ") " + ok(act > 0));
                next();
            }
            case 764 -> {
                if (!after(5)) return true;
                for (String m : new String[]{"autocrystal", "killaura", "godpvp"}) { Module mm = TeizenClient.modules().byName(m); if (mm != null && mm.isEnabled()) mm.setEnabled(false); }
                t("///set godpvp crystal an");
                on(get(GodPvP.class));
                boolean crystalOn = get(AutoCrystal.class).isEnabled();
                t("///godpvp");
                t("///set godpvp crystal aus");
                boolean crystalOff = !get(AutoCrystal.class).isEnabled();
                result("GodPvP+Crystal: AutoCrystal mit an=" + yes(crystalOn) + ", nach aus wieder aus=" + yes(crystalOff) + " " + ok(crystalOn && crystalOff));
                SelfTest.jump(766);
            }
            // ------------------------------------------------ TreeBot: kleiner Baum wird gefällt
            case 766 -> {
                if (!after(10)) return true;
                cmd("gamemode survival");
                cmd("clear @s");
                cmd("item replace entity @s hotbar.0 with minecraft:diamond_axe");
                cmd("fill " + blk(b.offset(5, 0, 5)) + " " + blk(b.offset(5, 3, 5)) + " minecraft:air");
                cmd("setblock " + blk(b.offset(5, -1, 5)) + " minecraft:dirt");
                cmd("setblock " + blk(b.offset(5, 0, 5)) + " minecraft:oak_log");
                cmd("setblock " + blk(b.offset(5, 1, 5)) + " minecraft:oak_log");
                cmd("setblock " + blk(b.offset(5, 2, 5)) + " minecraft:oak_log");
                cmd("effect give @s minecraft:instant_health 1 10 true");
                tp(b.getX() + 5.5, b.getY(), b.getZ() + 3.5);
                next();
            }
            case 767 -> {
                if (!after(20)) return true;
                if (local() == 20) { dev.teizen.client.util.Inv.select(0); t("///tree"); return true; }
                if (local() % 100 == 0) log("TreeBot " + local() + ": " + get(AutoMine.class).debugState());
                int logs = 0;
                for (int y = 0; y <= 2; y++) if (mc.level.getBlockState(b.offset(5, y, 5)).is(net.minecraft.world.level.block.Blocks.OAK_LOG)) logs++;
                // Stämme im Inventar (der TreeBot nimmt auch echte Bäume in der Nähe – große zuerst)
                int inv = 0;
                for (int i = 0; i < 36; i++) {
                    var st = mc.player.getInventory().getItem(i);
                    if (!st.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().endsWith("_log")) inv += st.getCount();
                }
                if (logs > 0 && inv < 3 && !after(1800)) return true;
                boolean farm = get(AutoMine.class).farmMode;
                t("///tree stop");
                result("TreeBot: Stämme gefällt und eingesammelt=" + inv + " (Testbaum noch " + logs + "/3), Farm-Modus=" + yes(farm) + " " + ok(farm && (inv >= 3 || logs == 0)));
                cmd("fill " + blk(b.offset(5, -1, 5)) + " " + blk(b.offset(5, 3, 5)) + " minecraft:air");
                SelfTest.jump(768);
            }
            // ------------------------------------------------ NoClip-Freecam: Interagieren frei + TP zur Kamera
            case 768 -> {
                if (!after(10)) return true;
                cmd("gamemode creative");
                cmd("fill " + blk(b.offset(-2, 0, -2)) + " " + blk(b.offset(2, 4, 12)) + " minecraft:air");
                tp(b.getX() + 0.5, b.getY(), b.getZ() + 0.5);
                t("///set noclip modus kamera");
                t("///set noclip tempo 0.6");
                get(Freecam.class).interact.setBool(false); // Ausgangszustand
                next();
            }
            case 769 -> {
                if (!after(10)) return true;
                if (local() == 10) { p0 = mc.player.position(); on(get(NoClip.class)); mc.player.setYRot(0); mc.player.setXRot(0); return true; }
                if (local() < 45) { mc.options.keyUp.setDown(true); return true; }
                mc.options.keyUp.setDown(false);
                Freecam fc = get(Freecam.class);
                boolean interactOn = fc.interact.on();
                boolean flying = get(NoClip.class).flying();
                double camDist = fc.cam == null ? 0 : fc.cam.distanceTo(mc.player);
                f1 = interactOn && flying && camDist > 4;
                d1 = fc.cam == null ? 0 : fc.cam.getZ();
                t("///camtp");
                next();
            }
            case 770 -> {
                if (!after(15)) return true;
                double movedZ = Math.abs(mc.player.getZ() - (b.getZ() + 0.5));
                boolean tped = Math.abs(mc.player.getZ() - d1) < 2.5; // Spieler jetzt ~bei der Kamera
                off(get(NoClip.class));
                boolean restored = !get(Freecam.class).interact.on(); // war vorher aus
                boolean camGone = mc.getCameraEntity() == mc.player;
                result("NoClip-Freecam: Interagieren frei + fliegt=" + yes(f1) + ", per ///camtp zur Kamera (Δz " + f((float) movedZ) + ")=" + yes(tped)
                        + ", danach interagieren zurück=" + yes(restored) + ", Kamera weg=" + yes(camGone) + " " + ok(f1 && tped && restored && camGone));
                cmd("gamemode survival");
                SelfTest.jump(771);
            }
            // ------------------------------------------------ PhantomMarket (nur Link, im Test nicht geöffnet)
            case 771 -> {
                if (!after(5)) return true;
                dev.teizen.client.util.ExternalLinks.lastUrl = null;
                t("///phantom");
                String pm = dev.teizen.client.util.ExternalLinks.lastUrl;
                boolean pmOk = "https://market.phantom-node.com".equals(pm);
                // Schematic-Fenster öffnen (Knöpfe werden gezeichnet)
                mc.gui.setScreen(new dev.teizen.client.gui.SchematicsScreen(null));
                result("Link: PhantomMarket=" + yes(pmOk) + " " + ok(pmOk));
                next();
            }
            case 772 -> {
                if (!after(10)) return true;
                boolean open = mc.gui.screen() instanceof dev.teizen.client.gui.SchematicsScreen;
                SelfTest.shot2("96-schematics-knoepfe");
                mc.gui.setScreen(null);
                result("Schematic-Fenster mit PhantomMarket-Knopf offen=" + yes(open) + " " + ok(open));
                SelfTest.jump(6000);
            }
            case 6000 -> {
                if (!after(5)) return true;
                // HUD-Editor: Größe ändern und Anzeige entfernen / wieder zeigen
                var ed = new dev.teizen.client.gui.HudEditorScreen(null);
                mc.gui.setScreen(ed);
                int p0 = dev.teizen.client.gui.Design.hudPercent("logo");
                ed.resize("logo", 20);
                int p1 = dev.teizen.client.gui.Design.hudPercent("logo");
                boolean sizeOk = p1 == p0 + 20 && Math.abs(dev.teizen.client.gui.Design.hudScale("logo") - p1 / 100f) < 0.01f;
                ed.toggleRemoved("logo");
                boolean gone = !dev.teizen.client.gui.Design.hudOn("logo") && dev.teizen.client.gui.Design.hudScale("logo") == 0f;
                ed.toggleRemoved("logo");
                boolean back = dev.teizen.client.gui.Design.hudOn("logo") && dev.teizen.client.gui.Design.hudScale("logo") > 0f;
                ed.resize("logo", -20);
                boolean reset = dev.teizen.client.gui.Design.hudPercent("logo") == p0;
                // Knöpfe erreichbar: Maus erst aufs Logo, dann zum Knopf daneben – Teil bleibt aktiv
                var lb = dev.teizen.client.gui.HudLayout.screenBox("logo");
                double bx = (lb.x1() + lb.x2()) / 2.0, by = (lb.y1() + lb.y2()) / 2.0;
                boolean onBox = ed.hoverId(bx, by) != null;
                int rx = lb.x2() + 1 + 6 + 12, ry = lb.y1() + 5; // mittlerer Knopf "+"
                boolean viaTool = "logo".equals(ed.hoverId(rx, ry)) || "logo".equals(ed.hoverId(lb.x1() - 18, ry));
                ed.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(rx, ry, new net.minecraft.client.input.MouseButtonInfo(dev.teizen.client.compat.V.rawMouse(0), 0)), false);
                boolean clicked = dev.teizen.client.gui.Design.hudPercent("logo") != p0;
                ed.resize("logo", p0 - dev.teizen.client.gui.Design.hudPercent("logo"));
                reset = reset && onBox && viaTool;
                mc.gui.setScreen(null);
                result("HUD-Editor: Größe " + p0 + "% -> " + p1 + "%=" + yes(sizeOk) + ", entfernt=" + yes(gone) + ", wieder gezeigt=" + yes(back) + ", Größe zurück=" + yes(reset) + ", Knopf per Klick neben dem Teil=" + yes(clicked)
                        + " " + ok(sizeOk && gone && back && reset && clicked));
                SelfTest.jump(6001);
            }
            case 6001 -> {
                if (!after(3)) return true;
                // Zoom: Sichtfeld wird kleiner und beim Ausschalten wieder hergestellt
                Object o0 = mc.options.fov().get();
                int f0 = o0 instanceof Number nn ? nn.intValue() : -1;
                get(Zoom.class).setEnabled(true);
                SelfTest.jump(6002);
                nz0 = f0;
            }
            case 6002 -> {
                if (!after(3)) return true;
                Object o1 = mc.options.fov().get();
                int f1 = o1 instanceof Number nn ? nn.intValue() : -1;
                get(Zoom.class).setEnabled(false);
                Object o2 = mc.options.fov().get();
                int f2 = o2 instanceof Number nn ? nn.intValue() : -1;
                boolean zoomOk = nz0 > 30 ? (f1 == 30 && f2 == nz0) : (f2 == nz0);
                result("Zoom: Sichtfeld " + nz0 + " -> " + f1 + " -> " + f2 + "=" + yes(zoomOk) + " " + ok(zoomOk));
                SelfTest.jump(6003);
            }
            case 6003 -> {
                // Leistungs-Messer: 3 Sekunden messen mit ItemESP und StorageESP an
                get(ItemESP.class).setEnabled(true);
                get(StorageESP.class).setEnabled(true);
                dev.teizen.client.util.Perf.lastReport = "";
                dev.teizen.client.util.Perf.start(3);
                SelfTest.jump(6004);
            }
            case 6004 -> {
                if (!after(90)) return true;
                boolean done = !dev.teizen.client.util.Perf.on && dev.teizen.client.util.Perf.lastReport.contains("Messung")
                        && dev.teizen.client.util.Perf.lastReport.contains("ItemESP");
                get(ItemESP.class).setEnabled(false);
                get(StorageESP.class).setEnabled(false);
                result("///perf: fertig=" + yes(!dev.teizen.client.util.Perf.on) + ", Bericht mit ItemESP=" + yes(done) + " ("
                        + String.format("%.1f FPS, %.2f ms/Bild", dev.teizen.client.util.Perf.lastFps, dev.teizen.client.util.Perf.lastHudMs) + ") " + ok(done));
                SelfTest.jump(6005);
            }
            case 6005 -> {
                // AutoWalk: Vorwärts-Taste wird gehalten, Spieler bewegt sich, beim Ausschalten wird losgelassen
                nzX = mc.player.getX(); nzZ = mc.player.getZ();
                get(AutoWalk.class).setEnabled(true);
                SelfTest.jump(6006);
            }
            case 6006 -> {
                if (!after(30)) return true;
                boolean held = mc.options.keyUp.isDown();
                double moved = Math.hypot(mc.player.getX() - nzX, mc.player.getZ() - nzZ);
                get(AutoWalk.class).setEnabled(false);
                boolean released = !mc.options.keyUp.isDown();
                boolean awOk = held && released && moved > 0.5;
                result("AutoWalk: Taste gehalten=" + yes(held) + ", gelaufen=" + String.format("%.1f", moved) + " Blöcke, losgelassen=" + yes(released) + " " + ok(awOk));
                SelfTest.jump(6007);
            }
            case 6007 -> {
                double a = AuctionSniper.parsePrice("Price: $1,500"), b = AuctionSniper.parsePrice("2.5k"), c = AuctionSniper.parsePrice("1m"), d = AuctionSniper.parsePrice("$12,345.5");
                boolean ok = a == 1500 && b == 2500 && c == 1000000 && Math.abs(d - 12345.5) < 0.01;
                boolean on = get(AuctionSniper.class) != null && get(AuctionSniper.class).category == Module.Category.DONUT;
                result("AuctionSniper: Preise gelesen " + a + ", " + b + ", " + c + ", " + d + "=" + yes(ok) + ", im Donut-Tab=" + yes(on) + " " + ok(ok && on));
                SelfTest.jump(6008);
            }
            case 6008 -> {
                ItemFlip f = get(ItemFlip.class);
                boolean fOk = f != null && f.category == Module.Category.DONUT;
                result("ItemFlip: im Donut-Tab=" + yes(fOk) + " " + ok(fOk));
                SelfTest.jump(6009);
            }
            case 6009 -> {
                TotemVerkauf t = get(TotemVerkauf.class);
                boolean tOk = t != null && t.category == Module.Category.DONUT;
                TotemVerkauf.chests.clear();
                t.setEnabled(true); // ohne Kisten muss er sich sofort wieder ausschalten
                boolean off = !t.isEnabled();
                result("TotemVerkauf: im Donut-Tab=" + yes(tOk) + ", ohne Kisten gleich aus=" + yes(off) + " " + ok(tOk && off));
                SelfTest.jump(6010);
            }
            case 6010 -> {
                // Blink: ab 26.3 gesperrt (Rauswurf-Schutz), darunter Pakete halten und schicken
                get(AutoWalk.class).setEnabled(true);
                get(Blink.class).setEnabled(true);
                SelfTest.jump(6011);
            }
            case 6011 -> {
                if (!after(30)) return true;
                int h = Blink.heldCount, rBefore = Blink.releasedCount;
                boolean wasOn = get(Blink.class).isEnabled();
                get(AutoWalk.class).setEnabled(false);
                get(Blink.class).setEnabled(false);
                int rAfter = Blink.releasedCount;
                boolean bOk = dev.teizen.client.compat.V.MULTI_MOVE_PACKETS
                        ? h >= 1 && rBefore == 0 && rAfter == h : !wasOn && h == 0;
                nzBlink = bOk;
                SelfTest.jump(6016);
            }
            case 6016 -> {
                if (!after(20)) return true;
                boolean connected = mc.getConnection() != null && mc.player != null
                        && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.DisconnectedScreen);
                result("Blink: " + (dev.teizen.client.compat.V.MULTI_MOVE_PACKETS ? "Pakete gehalten+geschickt" : "ab 26.3 gesperrt")
                        + "=" + yes(nzBlink) + ", nicht rausgeworfen=" + yes(connected) + " " + ok(nzBlink && connected));
                SelfTest.jump(6012);
            }
            case 6012 -> {
                // Tunnel: im Donut-Tab? nein – Abbau-Tab; einschalten baut den Stein vor dem Spieler ab
                Tunnel tn = get(Tunnel.class);
                cmd("setblock ~ ~ ~1 minecraft:stone");
                cmd("setblock ~2 ~ ~-2 minecraft:hopper");
                cmd("give @s minecraft:cobblestone 16");
                tn.setEnabled(true);
                SelfTest.jump(6013);
            }
            case 6013 -> {
                if (!after(60)) return true;
                Tunnel tn = get(Tunnel.class);
                boolean tOk = tn.mined >= 1 || !tn.isEnabled();
                result("Tunnel: Abbau-Modul, Blöcke abgebaut=" + tn.mined + ", Warnung bei Trichter=" + (tn.warnings > 0 ? "ja" : "nein") + ", läuft/aus ohne Fehler " + ok(tOk && tn.warnings > 0));
                tn.setEnabled(false);
                SelfTest.jump(6017);
            }
            case 6017 -> {
                // Tunnel-Bauen: Boden und Decke vor ihm fehlen -> er muss beides setzen (echter Platz-Test)
                Tunnel tn = get(Tunnel.class);
                tunnelP = mc.player.blockPosition();
                mc.player.setYRot(0); // Süden (+Z)
                cmd("give @s minecraft:cobblestone 32");
                cmd("fill ~-1 ~-1 ~-1 ~1 ~4 ~6 minecraft:air");
                cmd("setblock ~ ~-1 ~ minecraft:stone");
                cmd("setblock ~ ~3 ~1 minecraft:stone");
                cmd("setblock ~ ~-1 ~2 minecraft:stone");
                SelfTest.jump(6018);
            }
            case 6018 -> {
                if (!after(15)) return true;
                Tunnel tn = get(Tunnel.class);
                if (!tunnelStarted) { tunnelStarted = true; mc.player.setYRot(0); tn.setEnabled(true); tunnelT0 = mc.player.tickCount; return true; }
                if (mc.player.tickCount - tunnelT0 < 100) return true;
                tunnelStarted = false;
                BlockPos fl = tunnelP.below().south(), ce = tunnelP.south().above(2);
                boolean floorOk = !mc.level.getBlockState(fl).isAir(), ceilOk = !mc.level.getBlockState(ce).isAir();
                result("Tunnel baut: Boden vor ihm=" + yes(floorOk) + ", Decke über dem Gang=" + yes(ceilOk) + ", Setzen angenommen=" + tn.placed + " " + ok(floorOk && ceilOk));
                tn.setEnabled(false);
                SelfTest.jump(6019);
            }
            case 6019 -> {
                // Basefinder: Base nur aus Baublöcken (keine Kisten)
                tunnelP = mc.player.blockPosition();
                cmd("fill ~2 ~ ~2 ~6 ~2 ~6 minecraft:white_concrete");
                cmd("fill ~2 ~3 ~2 ~6 ~3 ~6 minecraft:oak_planks");
                var cf = get(ChunkFinder.class);
                off(cf); on(cf);
                SelfTest.jump(6020);
            }
            case 6020 -> {
                if (!after(140)) return true;
                var cf = get(ChunkFinder.class);
                int cx = tunnelP.getX() >> 4, cz = tunnelP.getZ() >> 4;
                var hit = cf.found.values().stream().filter(f -> Math.abs(f.cx() - cx) <= 1 && Math.abs(f.cz() - cz) <= 1 && f.what().contains("Baublöcke")).findFirst();
                result("Basefinder: Base nur aus Baublöcken gefunden=" + yes(hit.isPresent()) + hit.map(f -> " (" + Math.round(f.score()) + " Punkte: " + f.what() + ")").orElse("")
                        + ", Basen-Liste=" + cf.bases().size() + " " + ok(hit.isPresent() && !cf.bases().isEmpty()));
                SelfTest.jump(6021);
            }
            case 6021 -> {
                // Perlen-Finder: Enderperle in Wasser (Stasis-Kammer)
                cmd("fill ~8 ~ ~8 ~8 ~1 ~8 minecraft:water");
                cmd("summon minecraft:ender_pearl ~8.5 ~0.5 ~8.5 {NoGravity:1b}");
                SelfTest.jump(6022);
            }
            case 6022 -> {
                if (!after(40)) return true;
                var cf = get(ChunkFinder.class);
                boolean seen = !cf.pearls.isEmpty();
                boolean base = cf.found.values().stream().anyMatch(f -> f.what().contains("Enderperle"));
                result("Perlen-Finder: Enderperle erkannt=" + yes(seen) + ", als Base markiert=" + yes(base) + " " + ok(seen && base));
                off(cf);
                cmd("kill @e[type=minecraft:ender_pearl]");
                SelfTest.jump(6023);
            }
            case 6023 -> {
                // SpearSwap beim normalen Klicken: Gegner 4 Blöcke weg (Schwert reicht nicht) -> Speer-Stich
                cmd("item replace entity @s hotbar.0 with minecraft:diamond_sword");
                cmd("item replace entity @s hotbar.3 with minecraft:iron_spear");
                tunnelP = mc.player.blockPosition();
                cmd("fill ~-1 ~ ~1 ~1 ~2 ~6 minecraft:air");
                cmd("summon minecraft:husk ~ ~ ~4.3 {NoAI:1b,PersistenceRequired:1b,attributes:[{id:\"minecraft:max_health\",base:100}],Health:100f}");
                dev.teizen.client.util.Inv.select(0);
                var sp = get(SpearSwap.class);
                if (!sp.isEnabled()) sp.setEnabled(true);
                SelfTest.jump(6024);
            }
            case 6024 -> {
                if (!after(20)) return true;
                var sp = get(SpearSwap.class);
                var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Husk.class, mc.player.getBoundingBox().inflate(8)).stream().findFirst().orElse(null);
                if (!tunnelStarted) {
                    if (h == null) { result("SpearSwap Klick: kein Husk FEHLER"); SelfTest.jump(6014); return true; }
                    tunnelStarted = true; tunnelT0 = mc.player.tickCount;
                    float[] r = dev.teizen.client.util.Rot.to(h.getBoundingBox().getCenter());
                    mc.player.setYRot(r[0]); mc.player.setXRot(r[1]);
                    hp0 = h.getHealth(); n0 = sp.clickStabs;
                    return true;
                }
                int dt = mc.player.tickCount - tunnelT0;
                if (dt == 3) mc.options.keyAttack.setDown(true);
                if (dt == 5) mc.options.keyAttack.setDown(false);
                if (dt < 30) return true;
                tunnelStarted = false;
                float hp = h == null ? 0 : h.getHealth();
                boolean stab = sp.clickStabs > n0, hit = hp < hp0, back = dev.teizen.client.util.Inv.selected() == 0;
                result("SpearSwap Klick: Gegner " + (h == null ? "-" : String.format(java.util.Locale.ROOT, "%.1f", mc.player.distanceTo(h))) + " Blöcke, Speer-Stich=" + yes(stab)
                        + ", getroffen=" + yes(hit) + ", wieder Schwert=" + yes(back) + " " + ok(stab && hit && back));
                sp.setEnabled(false);
                cmd("kill @e[type=minecraft:husk]");
                SelfTest.jump(6025);
            }
            case 6025 -> {
                // ShieldBreaker + MaceSwap: im Fallen gegen blockenden Gegner -> Axt und gleich Streitkolben (Stun-Slam)
                cmd("clear @s");
                cmd("item replace entity @s hotbar.0 with minecraft:diamond_sword");
                cmd("item replace entity @s hotbar.1 with minecraft:diamond_axe");
                cmd("item replace entity @s hotbar.2 with minecraft:mace");
                tunnelP = mc.player.blockPosition();
                cmd("fill ~-2 ~ ~-2 ~2 ~12 ~3 minecraft:air");
                cmd("summon minecraft:husk ~ ~ ~1.5 {NoAI:1b,PersistenceRequired:1b,attributes:[{id:\"minecraft:max_health\",base:200}],Health:200f}");
                dev.teizen.client.util.Inv.select(0);
                n1 = 0;
                if (!get(ShieldBreaker.class).isEnabled()) get(ShieldBreaker.class).setEnabled(true);
                if (!get(MaceSwap.class).isEnabled()) get(MaceSwap.class).setEnabled(true);
                SelfTest.jump(6026);
            }
            case 6026 -> {
                if (!after(15)) return true;
                var h = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Husk.class, mc.player.getBoundingBox().inflate(8)).stream().findFirst().orElse(null);
                if (!tunnelStarted) {
                    if (h == null) { result("Stun-Slam: kein Husk FEHLER"); SelfTest.jump(6014); return true; }
                    tunnelStarted = true; tunnelT0 = mc.player.tickCount;
                    ShieldBreaker.testBlocking.add(h.getId());
                    hp0 = h.getHealth(); n0 = dev.teizen.client.util.WeaponSwap.stunSlams;
                    cmd("tp @s ~ ~8 ~");
                    return true;
                }
                int dt = mc.player.tickCount - tunnelT0;
                if (dt < 60 && n1 == 0 && h != null && mc.player.fallDistance > 3 && mc.player.distanceTo(h) < 3.5) {
                    float[] r = dev.teizen.client.util.Rot.to(h.getBoundingBox().getCenter());
                    mc.player.setYRot(r[0]); mc.player.setXRot(r[1]);
                    mc.gameMode.attack(mc.player, h);
                    dev.teizen.client.compat.V.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    n1 = 1;
                    return true;
                }
                if (dt < 80) return true;
                tunnelStarted = false;
                boolean slam = dev.teizen.client.util.WeaponSwap.stunSlams > n0;
                boolean mace = dev.teizen.client.util.WeaponSwap.lastWeapon == net.minecraft.world.item.Items.MACE;
                boolean back = dev.teizen.client.util.Inv.selected() == 0;
                float hp = h == null ? 0 : h.getHealth();
                result("Stun-Slam: geschlagen=" + yes(n1 == 1) + ", Axt+Streitkolben=" + yes(slam) + ", zuletzt Streitkolben=" + yes(mace)
                        + ", Schaden=" + String.format(java.util.Locale.ROOT, "%.1f", hp0 - hp) + ", wieder Schwert=" + yes(back) + " " + ok(slam && mace && back));
                n1 = 0;
                ShieldBreaker.testBlocking.clear();
                get(ShieldBreaker.class).setEnabled(false);
                get(MaceSwap.class).setEnabled(false);
                cmd("kill @e[type=minecraft:husk]");
                SelfTest.jump(6014);
            }
            case 6027 -> {
                // Tunnel-Decke über offener Höhle: Halt nur hinten (Block über dem Kopf) -> Decke muss trotzdem kommen
                tunnelP = mc.player.blockPosition();
                mc.player.setYRot(0);
                cmd("give @s minecraft:cobblestone 32");
                cmd("fill ~-3 ~-1 ~-1 ~3 ~6 ~8 minecraft:air");
                cmd("fill ~ ~-1 ~ ~ ~-1 ~6 minecraft:stone");
                cmd("setblock ~ ~2 ~ minecraft:stone");
                SelfTest.jump(6028);
            }
            case 6028 -> {
                if (!after(15)) return true;
                Tunnel tn = get(Tunnel.class);
                if (!tunnelStarted) { tunnelStarted = true; mc.player.setYRot(0); tn.setEnabled(true); tunnelT0 = mc.player.tickCount; n0 = tn.placed; return true; }
                int dt = mc.player.tickCount - tunnelT0;
                if (dt % 20 == 0) log("Tunnel-Decke: pos=" + mc.player.blockPosition().toShortString() + " an=" + tn.isEnabled() + " gesetzt=" + (tn.placed - n0));
                if (dt < 160) return true;
                tunnelStarted = false;
                int ceil = 0;
                for (int k = 1; k <= 3; k++) if (!mc.level.getBlockState(tunnelP.south(k).above(2)).isAir()) ceil++;
                result("Tunnel-Decke über Höhle: Deckenblöcke 1-3 gebaut=" + ceil + "/3, Setzen angenommen=" + (tn.placed - n0) + " " + ok(ceil == 3));
                tn.setEnabled(false);
                SelfTest.jump(6014);
            }
            case 6029 -> {
                // Profil-Menü: jetzige Cheats speichern, laden = genau diese an, andere aus; umbenennen, ändern, teilen, rückgängig
                for (Module m : dev.teizen.client.TeizenClient.modules().all()) if (m.isEnabled() && !(m instanceof PanicButton)) m.setEnabled(false);
                var empty = dev.teizen.client.core.Profiles.saveCurrentNew();
                boolean emptyOk = empty != null && empty.modules().isEmpty();
                if (empty != null) dev.teizen.client.core.Profiles.delete(empty.name());
                log("Profil leer anlegen: " + emptyOk);
                get(Fullbright.class).setEnabled(true);
                get(AutoSprint.class).setEnabled(true);
                var p = dev.teizen.client.core.Profiles.saveCurrentNew();
                boolean saved = p != null && p.modules().size() == 2;
                String nm = p == null ? "" : p.name();
                boolean ren = p != null && dev.teizen.client.core.Profiles.rename(nm, "Test Lade Platz");
                var tp = dev.teizen.client.core.Profiles.get("Test Lade Platz");
                if (tp != null) dev.teizen.client.core.Profiles.toggleModule(tp, "Zoom");
                get(Fullbright.class).setEnabled(false);
                get(AutoSprint.class).setEnabled(false);
                get(Radar.class).setEnabled(true);
                dev.teizen.client.core.Profiles.load("Test Lade Platz");
                boolean exact = get(Fullbright.class).isEnabled() && get(AutoSprint.class).isEnabled() && get(Zoom.class).isEnabled() && !get(Radar.class).isEnabled();
                dev.teizen.client.core.Profiles.undo();
                boolean undo = get(Radar.class).isEnabled() && !get(Fullbright.class).isEnabled();
                String ex = tp == null ? "" : dev.teizen.client.core.Profiles.export(tp);
                var imp = dev.teizen.client.core.Profiles.importText(ex);
                get(Radar.class).setEnabled(true);
                boolean addCur = tp != null && dev.teizen.client.core.Profiles.addCurrent(tp) >= 1 && tp.modules().stream().anyMatch(n -> n.equalsIgnoreCase("Radar"));
                log("Profil jetzige rein: " + addCur);
                // Rückgängig stellt auch Einstellungen wieder her (Profil "mit Einstellungen"); Import wirft Unbekanntes raus
                boolean setBack = false, impClean = false;
                try {
                    var zm = get(Zoom.class);
                    var zs = zm.setting("Faktor");
                    String zname = zs == null ? null : "Faktor";
                    if (zs == null) for (var e : zm.settings.entrySet()) if (e.getValue().type == dev.teizen.client.core.Setting.Type.NUMBER) { zs = e.getValue(); zname = e.getKey(); break; }
                    if (tp != null && zs != null) {
                        double orig = zs.num();
                        tp.withSettings = true;
                        tp.settings().computeIfAbsent("Zoom", k -> new java.util.LinkedHashMap<>()).put(zname, Double.toString(orig > 55.0 ? 45.0 : 70.0));
                        dev.teizen.client.core.Profiles.load("Test Lade Platz");
                        boolean changed = Math.abs(zs.num() - orig) > 0.01;
                        dev.teizen.client.core.Profiles.undo();
                        setBack = changed && Math.abs(zs.num() - orig) < 0.01;
                        log("Profil Rückgängig Einstellung: " + zname + " orig=" + orig + " geändert=" + changed + " danach=" + zs.num());
                        tp.withSettings = false;
                    }
                    String bad = "TEIZEN-PROFIL:" + java.util.Base64.getEncoder().encodeToString(
                            "{\"name\":\"Test Import Bad\",\"cheats\":[\"Zoom\",\"GibtsNicht\"]}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    var bp = dev.teizen.client.core.Profiles.importText(bad);
                    impClean = bp != null && bp.modules().size() == 1 && bp.modules().get(0).equals("Zoom");
                    if (bp != null) dev.teizen.client.core.Profiles.delete(bp.name());
                } catch (Throwable ex2) { log("Profil Einstellungen-Test Fehler: " + ex2); }
                log("Profil Rückgängig mit Einstellungen=" + setBack + ", Import ohne Unbekanntes=" + impClean);
                boolean cfgOk = false;
                try {
                    dev.teizen.client.core.Config.save();
                    java.nio.file.Path cf = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("teizenclient.json");
                    boolean noTmp = !java.nio.file.Files.exists(cf.resolveSibling("teizenclient.json.tmp"));
                    var parsed = dev.teizen.client.core.Config.parse(java.nio.file.Files.readString(cf));
                    cfgOk = noTmp && parsed != null && parsed.has("funktionen") && parsed.has("profile");
                    log("Config speichern: Hilfsdatei weg=" + noTmp + ", Datei lesbar=" + (parsed != null));
                } catch (Throwable ex3) { log("Config-Test Fehler: " + ex3); }
                boolean share = imp != null && imp.modules().size() == 3;
                result("Profil-Menü: speichern=" + yes(saved) + ", umbenennen=" + yes(ren) + ", laden genau=" + yes(exact) + ", rückgängig=" + yes(undo) + ", teilen=" + yes(share) + ", jetzige rein=" + yes(addCur) + ", leeres Profil=" + yes(emptyOk)
                        + ", Rückgängig mit Einstellungen=" + yes(setBack) + ", Import ohne Unbekanntes=" + yes(impClean) + ", Config sicher gespeichert=" + yes(cfgOk)
                        + " " + ok(saved && ren && exact && undo && share && addCur && emptyOk && setBack && impClean && cfgOk));
                if (imp != null) dev.teizen.client.core.Profiles.delete(imp.name());
                get(Radar.class).setEnabled(false);
                mc.gui.setScreen(new dev.teizen.client.gui.ProfilesScreen(null));
                SelfTest.jump(6030);
            }
            case 6030 -> {
                if (SelfTest.local() == 30) SelfTest.shot2("profil-menue");
                if (!after(50)) return true;
                boolean open = mc.gui.screen() instanceof dev.teizen.client.gui.ProfilesScreen;
                mc.gui.setScreen(null);
                boolean del = dev.teizen.client.core.Profiles.delete("Test Lade Platz") && dev.teizen.client.core.Profiles.get("Test Lade Platz") == null;
                result("Profil-Menü Fenster: offen und gezeichnet=" + yes(open) + ", löschen=" + yes(del) + " " + ok(open && del));
                SelfTest.jump(6014);
            }
            case 6014 -> {
                if (!after(5)) return true;
                // FreeLook: Maus dreht die Kamera, die Figur nicht
                nzType = mc.options.getCameraType();
                get(FreeLook.class).setEnabled(true);
                nzYaw = mc.player.getYRot();
                mc.player.turn(600, 0);
                SelfTest.jump(6015);
            }
            case 6015 -> {
                if (!after(10)) return true;
                FreeLook fl = get(FreeLook.class);
                var cam = mc.gameRenderer.mainCamera();
                float body = Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot() - nzYaw));
                float turned = Math.abs(net.minecraft.util.Mth.wrapDegrees(cam.yRot() - nzYaw));
                double away = cam.position().distanceTo(mc.player.getEyePosition());
                boolean camOk = cam.isDetached() && turned > 80 && turned < 100 && body < 1;
                fl.setEnabled(false);
                boolean restored = mc.options.getCameraType() == nzType;
                float before = mc.player.getYRot();
                mc.player.turn(100, 0);
                boolean normal = Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot() - before)) > 10;
                mc.player.setYRot(before);
                result("FreeLook: Kamera gedreht " + Math.round(turned) + "°, Figur " + Math.round(body) + "°, Abstand " + String.format("%.1f", away)
                        + ", Ansicht zurück=" + yes(restored) + ", Maus danach wieder normal=" + yes(normal) + " " + ok(camOk && restored && normal));
                SelfTest.jump(709);
            }
            case 709 -> {
                if (!after(10)) return true;
                cmd("forceload remove " + (b.getX() - 40) + " " + (b.getZ() - 40) + " " + (b.getX() + 120) + " " + (b.getZ() + 40));
                cmd("effect clear @s");
                SelfTest.jump(631);
            }
            default -> { return false; }
        }
        return true;
    }
}
