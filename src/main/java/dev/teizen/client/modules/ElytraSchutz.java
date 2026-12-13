package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;

/**
 * ElytraSchutz: kein Schaden, wenn du mit der Elytra gegen eine Wand fliegst. Den Wand-Schaden rechnet der Server
 * nur während des Elytra-Flugs. Kommt gleich eine Wand, klappt ElytraSchutz die Elytra kurz davor zu (dasselbe
 * Paket wie "Elytra öffnen" beendet beim Server einen laufenden Flug) – du prallst wie beim normalen Fallen ab,
 * ohne Wand-Schaden. Danach einfach wieder Leertaste zum Öffnen.
 */
public final class ElytraSchutz extends Module {
    /** Selbsttest: so oft einen Wand-Stoß verschwiegen. */
    public int hidden;
    private static boolean restore;

    public ElytraSchutz() {
        super("ElytraSchutz", Category.BEWEGUNG, "Kein Schaden beim Elytra-Flug gegen Wände.");
    }

    /** Selbsttest: so oft vor einer Wand die Elytra zugeklappt. */
    public int braked;
    private int lastClose = -100;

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
        if (!wall || h < 0.35 || p.tickCount - lastClose < 10) return; // langsamer als 0,35: Aufprall macht eh keinen Schaden
        lastClose = p.tickCount;
        p.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(p,
                net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
        p.stopFallFlying();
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
