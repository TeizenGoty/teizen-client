package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.gui.HudLayout;
import dev.teizen.client.util.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.raid.Raider;

import java.util.List;

/** Raid-Helfer: zählt die Raider in der Nähe, markiert sie (auch durch Wände) und zeigt, wo der nächste ist. */
public final class RaidHelfer extends Module {
    private final Setting radius = add(Setting.number("radius", "So weit werden Raider gesucht (Blöcke)", 96, 16, 160));
    private final Setting boxes = add(Setting.bool("markieren", "Raider mit Kasten markieren (auch durch Wände)", true));
    private List<Raider> raiders = List.of();

    public RaidHelfer() {
        super("RaidHelfer", Category.KAMPF, "Zeigt, wie viele Raider noch übrig sind, und markiert sie durch Wände.");
    }

    @Override
    public void onTick() {
        if (!inGame() || mc.player.tickCount % 5 != 0) return;
        double r = radius.num();
        raiders = mc.level.getEntitiesOfClass(Raider.class, mc.player.getBoundingBox().inflate(r), e -> e.isAlive());
    }

    public int count() { return raiders.size(); }

    @Override
    public void onHud(GuiGraphicsExtractor g, float partial) {
        if (!inGame()) return;
        Raider near = null;
        double best = Double.MAX_VALUE;
        for (Raider r : raiders) {
            if (!r.isAlive()) continue;
            if (boxes.on()) Draw.worldBox(g, r.getBoundingBox(), r.isCaptain() ? 0xFFFFD020 : 0xFFFF4040, false);
            double d = r.distanceToSqr(mc.player);
            if (d < best) { best = d; near = r; }
        }
        String t = raiders.isEmpty() ? "§7Raid: keine Raider in der Nähe" : "§cRaid: §f" + raiders.size() + " Raider §7· nächster " + Math.round(Math.sqrt(best)) + " m"
                + (near != null ? " (" + near.getName().getString() + ")" : "");
        int x = g.guiWidth() / 2 - mc.font.width(t) / 2, y = 26;
        HudLayout.report("raid", x - 2, y - 2, x + mc.font.width(t) + 2, y + 10);
        HudLayout.push(g, "raid");
        g.text(mc.font, t, x, y, 0xFFFFFFFF, true);
        HudLayout.pop(g);
    }

    @Override
    public String info() { return String.valueOf(raiders.size()); }
}
