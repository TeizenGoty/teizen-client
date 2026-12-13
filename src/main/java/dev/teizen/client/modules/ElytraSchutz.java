package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;

/**
 * ElytraSchutz: kein Schaden, wenn du mit der Elytra gegen eine Wand fliegst. Der Schaden hängt davon ab, wie
 * schnell du beim Aufprall bist (Tempo x 10 - 3). Kommt gleich eine Wand, bremst ElytraSchutz dich kurz davor auf
 * Schritt-Tempo – der Aufprall tut dann nicht mehr weh. Zusätzlich meldet das Bewegungs-Paket keinen Wand-Stoß.
 */
public final class ElytraSchutz extends Module {
    /** Selbsttest: so oft einen Wand-Stoß verschwiegen. */
    public int hidden;
    private static boolean restore;

    public ElytraSchutz() {
        super("ElytraSchutz", Category.BEWEGUNG, "Kein Schaden beim Elytra-Flug gegen Wände.");
    }

    /** Selbsttest: so oft vor einer Wand abgebremst. */
    public int braked;

    @Override
    public void onTick() {
        var p = mc.player;
        if (p == null || mc.level == null || !p.isFallFlying()) return;
        var v = p.getDeltaMovement();
        double h = Math.sqrt(v.x * v.x + v.z * v.z);
        if (h <= 0.22) return;
        // 2 Ticks vorausschauen (nur waagrecht – Boden ist Fallschaden, nicht Wand)
        var box = p.getBoundingBox();
        boolean wall = false;
        for (double f : new double[]{0.5, 1.0, 1.5, 2.0}) {
            if (!mc.level.noCollision(p, box.move(v.x * f, 0, v.z * f))) { wall = true; break; }
        }
        if (!wall) return;
        double k = 0.2 / h;
        p.setDeltaMovement(v.x * k, v.y, v.z * k);
        braked++;
    }

    /** Vor dem Bewegungs-Paket. */
    public static void beforeSend() {
        var p = mc.player;
        if (p == null || !p.horizontalCollision || !p.isFallFlying()) return;
        ElytraSchutz m = TeizenClient.modules().get(ElytraSchutz.class);
        if (m == null || !m.isEnabled()) return;
        p.horizontalCollision = false;
        restore = true;
        m.hidden++;
    }

    /** Nach dem Paket: wieder echt (Bewegung im Spiel bleibt unverändert). */
    public static void afterSend() {
        if (restore && mc.player != null) mc.player.horizontalCollision = true;
        restore = false;
    }
}
