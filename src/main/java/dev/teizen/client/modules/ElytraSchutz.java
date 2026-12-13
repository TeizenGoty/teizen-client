package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;

/**
 * ElytraSchutz: kein Schaden, wenn du mit der Elytra gegen eine Wand fliegst. Der Server rechnet den Wand-Schaden
 * nur, wenn dein Bewegungs-Paket "seitlich angestoßen" meldet – beim Elytra-Flug sagt es jetzt immer "nein".
 * Nur für dieses eine Paket; im Spiel selbst bremst die Wand dich ganz normal.
 */
public final class ElytraSchutz extends Module {
    /** Selbsttest: so oft einen Wand-Stoß verschwiegen. */
    public int hidden;
    private static boolean restore;

    public ElytraSchutz() {
        super("ElytraSchutz", Category.BEWEGUNG, "Kein Schaden beim Elytra-Flug gegen Wände.");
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
