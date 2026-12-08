package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Waypoints;

/**
 * Notfall-Heimweg: eine Taste, und der Autopilot bringt dich zu deinem Heim-Wegpunkt (Base/Bett) – mit Elytra,
 * Raketen, Fly oder zu Fuß. Nochmal drücken = abbrechen.
 */
public final class Heimweg extends Module {
    private final Setting wp = add(Setting.dynamicChoice("wegpunkt", "Dein Zuhause: Xaero-Wegpunkt (\"auto\" = der erste mit base/home/bett/zuhause im Namen)", "auto", Heimweg::choices));
    private final Setting art = add(Setting.choice("art", "Wie: elytra, raketen (Elytra + Raketen), fly oder laufen", "raketen", "elytra", "raketen", "fly", "laufen"));

    public Heimweg() {
        super("Heimweg", Category.BEWEGUNG, "Notfall: eine Taste bringt dich mit dem Autopilot nach Hause (Xaero-Wegpunkt). Nochmal = abbrechen.");
    }

    private static java.util.List<String> choices() {
        java.util.List<String> l = new java.util.ArrayList<>();
        l.add("auto");
        l.addAll(Waypoints.names());
        return l;
    }

    @Override
    protected void onEnable() {
        if (!inGame()) { setEnabled(false); return; }
        Waypoints.W w = null;
        if (wp.str().equalsIgnoreCase("auto") || wp.str().isBlank()) {
            for (var x : Waypoints.all()) {
                String n = x.name().toLowerCase(java.util.Locale.ROOT);
                if (n.contains("base") || n.contains("home") || n.contains("bett") || n.contains("bed") || n.contains("zuhause") || n.contains("haus")) { w = x; break; }
            }
        } else w = Waypoints.find(wp.str());
        if (w == null) { Chat.error("Heimweg: kein Zuhause-Wegpunkt. Erstell auf Xaero's Karte einen Wegpunkt \"Base\" oder wähl einen aus."); setEnabled(false); return; }
        Chat.ok("Heimweg → §f" + w.name());
        TeizenClient.modules().get(Autopilot.class).go(w.x() + 0.5, w.z() + 0.5, w.name(), art.str(), true);
    }

    @Override
    public void onTick() {
        Autopilot ap = TeizenClient.modules().get(Autopilot.class);
        if (!ap.isEnabled()) setEnabled(false);
    }

    @Override
    protected void onDisable() {
        Autopilot ap = TeizenClient.modules().get(Autopilot.class);
        if (ap != null && ap.isEnabled() && inGame() && mc.player.onGround()) ap.setEnabled(false);
    }
}
