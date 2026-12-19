package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;

/** DonutRtp: schickt den Zufalls-Teleport-Befehl (normal /rtp) – einmal oder immer wieder, wenn die Wartezeit des Servers um ist. */
public final class DonutRtp extends Module {
    private final Setting cmd = add(Setting.text("befehl", "Befehl ohne Schrägstrich, z.B. rtp", "rtp"));
    private final Setting repeat = add(Setting.bool("wiederholen", "Immer wieder schicken (sonst nur einmal)", false));
    private final Setting wait = add(Setting.number("pause", "Sekunden Pause zwischen zwei Befehlen", 30, 5, 300));
    private int last;

    public DonutRtp() {
        super("DonutRtp", Category.DONUT, "Schickt /rtp für dich – einmal oder in einem Abstand, den du einstellst.");
    }

    @Override
    protected void onEnable() { last = -1000000; }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (mc.gui.screen() != null) return; // Menü offen: nichts schicken
        int t = mc.player.tickCount;
        if (t - last < wait.integer() * 20 && last >= 0) return;
        if (last < 0 || t - last >= wait.integer() * 20) {
            String c = cmd.str().trim();
            if (c.startsWith("/")) c = c.substring(1);
            if (!c.isEmpty()) mc.player.connection.sendCommand(c);
            last = t;
            if (!repeat.on()) { setEnabled(false); Chat.ok("DonutRtp: Befehl geschickt."); }
        }
    }
}
