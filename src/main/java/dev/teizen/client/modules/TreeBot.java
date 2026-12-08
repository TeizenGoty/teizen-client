package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Inv;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * TreeBot: fällt von selbst alle Bäume in der Nähe – immer den ganzen Baum – und sammelt Holz, Setzlinge und Äpfel
 * ein. Holzhäuser und verbautes Holz bleiben stehen: nur Stämme mit echten (natürlichen) Blättern zählen als Baum.
 * Läuft, gräbt und baut hoch über den AutoMiner; pflanzt auf Wunsch einen Setzling nach.
 */
public final class TreeBot extends Module {
    private static final String LOGS = "oak_log,spruce_log,birch_log,jungle_log,acacia_log,dark_oak_log,mangrove_log,cherry_log,pale_oak_log";

    private final Setting replant = add(Setting.bool("nachpflanzen", "Nach dem Fällen einen Setzling an den Stamm pflanzen (wenn du einen hast)", true));
    private final Setting onlyTrees = add(Setting.bool("nurbaeume", "Nur echte Bäume (mit natürlichen Blättern) – Holzhäuser und verbautes Holz bleiben stehen", true));

    /** Stamm-Füße der gefällten Bäume (zum Nachpflanzen) mit der Holzart. */
    private final Map<BlockPos, String> bases = new HashMap<>();
    /** Gecachte Baum-Prüfung je Stamm-Block (Tick der Prüfung, Ergebnis). */
    private final Map<BlockPos, long[]> treeCache = new HashMap<>();
    private int replantCd;
    /** Der Baum, der gerade gefällt wird: erst wenn er ganz weg ist, kommt der nächste dran. */
    private Set<BlockPos> current = new HashSet<>();
    /** Für den Selbsttest. */
    public int planted;
    /** Für den Selbsttest: wie oft ein unerreichbarer Baum losgelassen wurde. */
    public int stuckTrees;

    public TreeBot() {
        super("TreeBot", Category.ABBAU, "Fällt von selbst alle Bäume in der Nähe (immer den ganzen Baum) und sammelt alles ein.");
    }

    private AutoMine miner() { return TeizenClient.modules().get(AutoMine.class); }

    @Override
    protected void onEnable() {
        bases.clear();
        treeCache.clear();
        planted = 0;
        stuckTrees = 0;
        AutoMine m = miner();
        current = new HashSet<>();
        m.targetFilter = this::allowed;
        m.onFarmBreak = this::broke;
        m.nearestFirst = true;
        m.startFarm(LOGS, false);
        Chat.ok("TreeBot: fällt Bäume in der Nähe. Für hohe Bäume Erde oder Cobblestone mitnehmen (zum Hochbauen).");
    }

    @Override
    protected void onDisable() {
        AutoMine m = miner();
        m.targetFilter = null;
        m.onFarmBreak = null;
        m.nearestFirst = false;
        if (m.isEnabled() && m.farmMode) m.setEnabled(false);
        bases.clear();
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        AutoMine m = miner();
        // AutoMine wurde woanders ausgeschaltet -> TreeBot auch aus
        if (!m.isEnabled() || !m.farmMode) { setEnabled(false); return; }
        m.targetFilter = this::allowed;
        if (mc.player.tickCount % 200 == 0) treeCache.clear();
        // gerade angefangener Baum: alle seine Stämme merken
        BlockPos t = m.currentTarget();
        if (t != null && !current.contains(t) && isLog(mc.level.getBlockState(t))) current = trunk(t);
        // Stämme, an die AutoMine nicht rankommt (z.B. zu hoch ohne Blöcke zum Hochbauen), nicht ewig festhalten
        current.removeIf(p -> !isLog(mc.level.getBlockState(p)) || m.gaveUp(p));
        // nichts mehr vom angefangenen Baum erreichbar -> loslassen und zum nächsten Baum (vorher blieb er hier stehen)
        if (m.noTarget && m.currentTarget() == null && !current.isEmpty()) { current.clear(); stuckTrees++; }
        if (replant.on()) replantTick();
    }

    /** Darf AutoMine diesen Stamm als nächstes nehmen? Erst den angefangenen Baum ganz fertig machen. */
    private boolean allowed(BlockPos p) {
        if (!current.isEmpty()) return current.contains(p);
        return !onlyTrees.on() || isTreeLog(p);
    }

    /** Alle verbundenen Stämme (auch schräg, z.B. Akazie). */
    private Set<BlockPos> trunk(BlockPos start) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(start.immutable());
        seen.add(start.immutable());
        while (!q.isEmpty() && seen.size() < 300) {
            BlockPos p = q.poll();
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = -1; dy <= 1; dy++)
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos n = p.offset(dx, dy, dz);
                        if (isLog(mc.level.getBlockState(n)) && seen.add(n.immutable())) q.add(n.immutable());
                    }
        }
        return seen;
    }

    // ------------------------------------------------------------ Was ist ein Baum?

    private static boolean isLog(BlockState s) { return s.is(BlockTags.LOGS); }

    /** Natürliche Blätter (nicht vom Spieler gesetzt). */
    private static boolean naturalLeaves(BlockState s) {
        return s.getBlock() instanceof LeavesBlock && s.hasProperty(LeavesBlock.PERSISTENT) && !s.getValue(LeavesBlock.PERSISTENT);
    }

    /** Gehört dieser Stamm-Block zu einem echten Baum? (verbundenes Holz hat natürliche Blätter dran) */
    private boolean isTreeLog(BlockPos start) {
        long now = mc.player.tickCount;
        long[] c = treeCache.get(start);
        if (c != null && now - c[0] < 200) return c[1] == 1;
        boolean tree = false;
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(start);
        seen.add(start);
        int leaves = 0;
        while (!q.isEmpty() && seen.size() < 160 && !tree) {
            BlockPos p = q.poll();
            for (int dx = -1; dx <= 1 && !tree; dx++)
                for (int dy = -1; dy <= 1 && !tree; dy++)
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos n = p.offset(dx, dy, dz);
                        BlockState st = mc.level.getBlockState(n);
                        if (naturalLeaves(st)) { if (++leaves >= 3) { tree = true; break; } }
                        else if (isLog(st) && seen.add(n)) q.add(n);
                    }
        }
        // Ergebnis für alle Stämme dieses Baums merken
        for (BlockPos p : seen) treeCache.put(p, new long[]{now, tree ? 1 : 0});
        return tree;
    }

    // ------------------------------------------------------------ Nachpflanzen

    /** AutoMine hat einen Stamm abgebaut: liegt er auf Erde/Gras, ist er der Fuß des Baums. */
    private void broke(BlockPos p) {
        BlockState below = mc.level.getBlockState(p.below());
        if (!below.is(BlockTags.DIRT)) return;
        // die Holzart steht nicht mehr da (schon Luft) -> aus den Nachbarn oder dem Inventar raten, beim Pflanzen
        bases.put(p.immutable(), "");
    }

    private void replantTick() {
        if (bases.isEmpty() || --replantCd > 0) return;
        replantCd = 5;
        var it = bases.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            BlockPos b = e.getKey();
            BlockState here = mc.level.getBlockState(b);
            if (!mc.level.getBlockState(b.below()).is(BlockTags.DIRT) || !(here.isAir() || here.canBeReplaced()) || here.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock) {
                it.remove();
                continue;
            }
            // erst wenn der ganze Baum weg ist (kein Holz mehr direkt darüber)
            boolean logsLeft = false;
            for (int y = 1; y <= 12 && !logsLeft; y++) if (isLog(mc.level.getBlockState(b.above(y)))) logsLeft = true;
            if (logsLeft) continue;
            if (mc.player.getEyePosition().distanceTo(Vec3.atCenterOf(b)) > mc.player.blockInteractionRange()) continue;
            if (mc.player.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(b))) continue; // steht drauf
            int prev = Inv.selected();
            if (!Inv.ensureInHand(TreeBot::isSapling)) { it.remove(); continue; }
            if (dev.teizen.client.util.Placer.place(b, true)) planted++;
            Inv.select(prev);
            it.remove();
            return;
        }
    }

    private static boolean isSapling(ItemStack s) {
        if (!(s.getItem() instanceof BlockItem bi)) return false;
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        if (id.equals("dark_oak_sapling") || id.equals("pale_oak_sapling")) return false; // wachsen nur zu viert
        return bi.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock || id.equals("mangrove_propagule");
    }

    @Override
    public String info() {
        AutoMine m = miner();
        return m.isEnabled() ? m.info() : "";
    }
}
