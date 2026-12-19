package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;

/** AutoSell: schickt in einem festen Abstand deinen Verkaufs-Befehl (z.B. /sell), damit du nicht dauernd tippen musst. */
public final class AutoSell extends Module {
    private final Setting cmd = add(Setting.text("befehl", "Befehl ohne Schrägstrich, z.B. sell", "sell"));
    private final Setting wait = add(Setting.number("pause", "Sekunden zwischen zwei Befehlen", 20, 3, 600));
    private final Setting full = add(Setting.bool("nurvoll", "Nur wenn das Inventar fast voll ist (höchstens 2 freie Plätze)", true));
    private int last;
    public int sent;

    public AutoSell() {
        super("AutoSell", Category.DONUT, "Schickt regelmäßig deinen Verkaufs-Befehl (nur wenn das Inventar voll ist, einstellbar).");
    }

    @Override
    protected void onEnable() { last = 0; }

    private int freeSlots() {
        int free = 0;
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).isEmpty()) free++;
        return free;
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (mc.gui.screen() != null) return; // Menü offen: nichts schicken
        int t = mc.player.tickCount;
        if (t - last < wait.integer() * 20) return;
        if (full.on() && freeSlots() > 2) return;
        String c = cmd.str().trim();
        if (c.startsWith("/")) c = c.substring(1);
        if (c.isEmpty()) return;
        mc.player.connection.sendCommand(c);
        sent++;
        last = t;
    }

    @Override
    public String info() { return String.valueOf(sent); }
}
