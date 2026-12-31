package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Draw;
import dev.teizen.client.util.Ids;
import dev.teizen.client.util.OreSimEngine;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * OreSim: rechnet aus dem Seed aus, wo die Erze liegen – auch auf Servern mit Anti-XRay. Braucht den Seed
 * (Einzelspieler automatisch, sonst ///seed &lt;zahl&gt;). Ist mit XRay (Einstellung "oresim") und AutoMine (Einstellung
 * "oresim") verbunden.
 */
public final class OreSim extends Module {
    public final Setting ores = add(Setting.multi("erze", "Welche Erze gezeigt werden", XRay.DEFAULT_ORES, XRay.ALL_ORES));
    public final Setting radius = add(Setting.number("radius", "Wie weit gerechnet wird (Chunks)", 5, 1, 10));
    private final Setting speed = add(Setting.number("tempo", "Chunks pro Tick (mehr = schneller fertig, kann ruckeln)", 2, 1, 8));
    private final Setting onlyHidden = add(Setting.bool("nurversteckte", "Nur Erze zeigen, die du nicht schon siehst (z.B. vom Anti-XRay als Stein versteckt)", false));
    private final Setting maxShown = add(Setting.number("anzahl", "Höchstens so viele Markierungen (die nächsten)", 400, 20, 3000));

    private Set<Block> wanted = new HashSet<>();
    private String lastOres = "";
    private List<BlockPos> shown = new ArrayList<>();
    private int sortCd;

    public OreSim() {
        super("OreSim", Category.SICHT, "Rechnet aus dem Seed, wo die Erze liegen – auch bei Anti-XRay. Mit XRay und AutoMine verbunden.");
    }

    @Override
    protected void onEnable() {
        Long s = OreSimEngine.seedNow();
        if (s == null) dev.teizen.client.util.Chat.error("OreSim braucht den Seed der Welt: ///seed <zahl> (oder Seed-Mod).");
        // Ehrlicher Hinweis: im Selbsttest auf 26.4 stimmen Kupfer und Gold nicht sicher (etwa 3 von 4 Treffern richtig)
        if (dev.teizen.client.compat.Mc.exact().startsWith("26.4"))
            dev.teizen.client.util.Chat.info("OreSim auf 26.4: Kupfer und Gold können falsch liegen (Test: ca. 75 % richtig). Eisen, Lapis und Redstone stimmten im Test.");
    }

    /** Gehört der Block zu den gewählten Erzen? (auch für XRay/AutoMine) */
    public static boolean matches(Block b, String oreList) {
        for (String part : oreList.split(",")) if (Ids.resolve(part.trim()).contains(b)) return true;
        return false;
    }

    /** Vorhergesagte Erze (gewählte Sorten) in der Nähe, nächste zuerst, ohne abgebaute. */
    public static List<BlockPos> nearby(Set<Block> filter, boolean onlyHidden, int max) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        BlockPos me = mc.player.blockPosition();
        List<BlockPos> l = new ArrayList<>();
        for (Map.Entry<BlockPos, Block> e : OreSimEngine.all()) {
            if (!filter.contains(e.getValue())) continue;
            var st = mc.level.getBlockState(e.getKey());
            if (st.isAir() || !st.getFluidState().isEmpty()) continue; // schon abgebaut
            if (onlyHidden && st.is(e.getValue())) continue;
            l.add(e.getKey());
        }
        l.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(me)));
        return l.size() > max ? new ArrayList<>(l.subList(0, max)) : l;
    }

    public static void tickEngine(int radius, int perTick) {
        try { OreSimEngine.tick(radius, perTick); } catch (Throwable t) { TeizenClient.LOG.warn("OreSim", t); }
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (!ores.str().equals(lastOres)) {
            lastOres = ores.str();
            wanted = new HashSet<>();
            for (String part : lastOres.split(",")) wanted.addAll(Ids.resolve(part.trim()));
        }
        tickEngine(radius.integer(), speed.integer());
        if (--sortCd <= 0) { sortCd = 10; shown = nearby(wanted, onlyHidden.on(), maxShown.integer()); }
    }

    @Override
    public void onHud(GuiGraphicsExtractor g, float partial) {
        if (!inGame()) return;
        for (int i = shown.size() - 1; i >= 0; i--) {
            BlockPos p = shown.get(i);
            Block b = OreSimEngine.at(p);
            if (b == null) continue;
            Draw.worldBox(g, new AABB(p), Ids.oreColor(b), false);
        }
    }

    @Override
    public String info() { return OreSimEngine.status; }

    public int shownCount() { return shown.size(); }
}
