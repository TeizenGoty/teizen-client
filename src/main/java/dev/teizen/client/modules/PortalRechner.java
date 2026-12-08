package dev.teizen.client.modules;

import dev.teizen.client.core.FarPlayers;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.gui.HudLayout;
import dev.teizen.client.gui.ListScreen;
import dev.teizen.client.util.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Portal-Rechner: zeigt, wo das passende Portal in der anderen Dimension hin muss (Oberwelt ÷ 8 = Nether, Nether × 8 =
 * Oberwelt) – für das Portal in deiner Nähe oder deinen Standort. Auch als Punkt auf Xaero's Karte und als Markierung
 * in der Welt, wenn du in der anderen Dimension bist.
 */
public final class PortalRechner extends Module {
    private final Setting onMap = add(Setting.bool("aufkarte", "Den Bau-Punkt auf Xaero's Karte zeigen", true));
    { add(Setting.action("fenster", "Alle Portale in der Nähe mit ihren Gegenstücken als Liste", "Fenster öffnen", () ->
            ListScreen.open("Portal-Rechner", "portalrechner", this::lines))); }

    /** Gemerkt: Portal (Dimension, Position) -> wo das Gegenstück hin soll. */
    private BlockPos portal, linked;
    private boolean fromNether;
    private int cd;

    public PortalRechner() {
        super("PortalRechner", Category.SICHT, "Zeigt, wo das passende Nether-/Oberwelt-Portal hin muss (auch auf Xaero's Karte).");
        dev.teizen.client.compat.XaeroCompat.EXTRA.put("portal", () -> {
            List<FarPlayers.P> l = new ArrayList<>();
            if (!isEnabled() || !onMap.on() || linked == null || mc.level == null) return l;
            l.add(new FarPlayers.P(UUID.nameUUIDFromBytes("teizen-portal".getBytes()), "Portal hier bauen", linked.getX() + 0.5, linked.getY(), linked.getZ() + 0.5,
                    fromNether ? Level.OVERWORLD : Level.NETHER, 0));
            return l;
        });
    }

    /** Gegenstück einer Position. */
    public static BlockPos link(BlockPos p, boolean inNether) {
        if (inNether) return new BlockPos(p.getX() * 8, Math.max(60, p.getY()), p.getZ() * 8);
        return new BlockPos(Math.floorDiv(p.getX(), 8), Math.max(32, Math.min(118, p.getY())), Math.floorDiv(p.getZ(), 8));
    }

    private BlockPos nearestPortal(int r) {
        BlockPos c = mc.player.blockPosition(), best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -r / 2, -r), c.offset(r, r / 2, r))) {
            if (!mc.level.getBlockState(p).is(Blocks.NETHER_PORTAL)) continue;
            double d = p.distSqr(c);
            if (d < bd) { bd = d; best = p.immutable(); }
        }
        return best;
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (onMap.on()) dev.teizen.client.compat.XaeroCompat.tick();
        if (--cd > 0) return;
        cd = 20;
        boolean nether = mc.level.dimension() == Level.NETHER;
        if (mc.level.dimension() != Level.OVERWORLD && !nether) return;
        BlockPos p = nearestPortal(16);
        if (p != null) { portal = p; fromNether = nether; linked = link(p, nether); }
        else if (portal == null || fromNether != nether) { fromNether = nether; linked = link(mc.player.blockPosition(), nether); }
    }

    @Override
    public void onHud(GuiGraphicsExtractor g, float partial) {
        if (!inGame() || linked == null) return;
        boolean nether = mc.level.dimension() == Level.NETHER;
        String other = fromNether ? "Oberwelt" : "Nether";
        String t;
        if (fromNether == nether) t = "§5Portal-Rechner §7(" + (portal != null ? "Portal hier" : "dein Standort") + ") → " + other + ": §f" + linked.getX() + " " + linked.getY() + " " + linked.getZ();
        else {
            // jetzt in der anderen Dimension: dort hin bauen
            double d = Math.sqrt(linked.distSqr(mc.player.blockPosition()));
            t = "§5Portal hier bauen: §f" + linked.getX() + " " + linked.getY() + " " + linked.getZ() + " §7(" + Math.round(d) + " m)";
            Draw.worldBox(g, new AABB(linked.getX(), linked.getY(), linked.getZ(), linked.getX() + 1, linked.getY() + 3, linked.getZ() + 1), 0xFFB040FF, true);
        }
        int x = g.guiWidth() / 2 - mc.font.width(t) / 2, y = 38;
        HudLayout.report("portal", x - 2, y - 2, x + mc.font.width(t) + 2, y + 10);
        HudLayout.push(g, "portal");
        g.text(mc.font, t, x, y, 0xFFFFFFFF, true);
        HudLayout.pop(g);
    }

    private List<ListScreen.Line> lines() {
        List<ListScreen.Line> l = new ArrayList<>();
        if (!inGame()) return l;
        boolean nether = mc.level.dimension() == Level.NETHER;
        BlockPos me = mc.player.blockPosition(), lk = link(me, nether);
        l.add(ListScreen.Line.head("Du: " + me.getX() + " " + me.getY() + " " + me.getZ() + (nether ? " (Nether)" : " (Oberwelt)")));
        l.add(ListScreen.Line.text("§7Gegenstück " + (nether ? "in der Oberwelt" : "im Nether") + ": §f" + lk.getX() + " " + lk.getY() + " " + lk.getZ()));
        l.add(ListScreen.Line.head("Portale in der Nähe"));
        java.util.Set<String> seen = new java.util.HashSet<>();
        BlockPos c = mc.player.blockPosition();
        int r = 48, n = 0;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -24, -r), c.offset(r, 24, r))) {
            if (!mc.level.getBlockState(p).is(Blocks.NETHER_PORTAL)) continue;
            String k = (p.getX() >> 2) + "," + (p.getY() >> 2) + "," + (p.getZ() >> 2);
            if (!seen.add(k)) continue;
            BlockPos o = link(p, nether);
            l.add(ListScreen.Line.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OBSIDIAN),
                    "§f" + p.getX() + " " + p.getY() + " " + p.getZ() + " §7→ §d" + o.getX() + " " + o.getY() + " " + o.getZ() + " §7(" + Math.round(Math.sqrt(p.distSqr(c))) + " m weg)"));
            if (++n >= 20) break;
        }
        if (n == 0) l.add(ListScreen.Line.text("§7Kein Portal in 48 Blöcken."));
        l.add(ListScreen.Line.text("§8Tipp: Im Nether genau dort bauen, dann verbinden sich die Portale sicher."));
        return l;
    }

    public BlockPos linked() { return linked; }
}
