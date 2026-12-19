package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Draw;
import dev.teizen.client.util.Projector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** SkeletonESP: zeichnet bei anderen Spielern ein Strichmännchen (Kopf, Körper, Arme, Beine) durch Wände. */
public final class SkeletonESP extends Module {
    private final Setting range = add(Setting.number("reichweite", "Wie weit weg (Blöcke)", 64, 8, 200));
    private final Setting color = add(Setting.choice("farbe", "Farbe", "weiss", "weiss", "rot", "cyan", "gelb"));
    public int drawn;

    public SkeletonESP() {
        super("SkeletonESP", Category.SICHT, "Zeigt andere Spieler als Strichmännchen durch Wände.");
    }

    private int col() {
        return color.is("rot") ? 0xFFFF4040 : color.is("cyan") ? 0xFF33EBFF : color.is("gelb") ? 0xFFFFE040 : 0xFFFFFFFF;
    }

    private static void seg(GuiGraphicsExtractor g, Vec3 a, Vec3 b, int c) {
        double[] p = Projector.project(a.x, a.y, a.z), q = Projector.project(b.x, b.y, b.z);
        if (p == null || q == null) return;
        Draw.line(g, p[0], p[1], q[0], q[1], c);
    }

    @Override
    public void onHud(GuiGraphicsExtractor g, float partial) {
        if (!inGame()) return;
        int c = col();
        drawn = 0;
        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive()) continue;
            if (mc.player.distanceTo(p) > range.num()) continue;
            Vec3 o = p.getPosition(partial);
            double yaw = Math.toRadians(p.yBodyRot);
            double rx = Math.cos(yaw), rz = Math.sin(yaw); // nach rechts
            double h = p.getBbHeight() / 1.8;
            Vec3 head = o.add(0, 1.62 * h, 0), neck = o.add(0, 1.4 * h, 0), hip = o.add(0, 0.75 * h, 0);
            Vec3 shL = neck.add(-rx * 0.3, -0.1, -rz * 0.3), shR = neck.add(rx * 0.3, -0.1, rz * 0.3);
            Vec3 hdL = shL.add(0, -0.6 * h, 0), hdR = shR.add(0, -0.6 * h, 0);
            Vec3 hpL = hip.add(-rx * 0.12, 0, -rz * 0.12), hpR = hip.add(rx * 0.12, 0, rz * 0.12);
            Vec3 ftL = o.add(-rx * 0.12, 0, -rz * 0.12), ftR = o.add(rx * 0.12, 0, rz * 0.12);
            seg(g, head, neck, c); seg(g, neck, hip, c);
            seg(g, shL, shR, c); seg(g, shL, hdL, c); seg(g, shR, hdR, c);
            seg(g, hpL, hpR, c); seg(g, hpL, ftL, c); seg(g, hpR, ftR, c);
            drawn++;
        }
    }

    @Override
    public String info() { return String.valueOf(drawn); }
}
