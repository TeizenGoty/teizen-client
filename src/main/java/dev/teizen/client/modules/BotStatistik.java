package dev.teizen.client.modules;

import dev.teizen.client.core.BotStats;
import dev.teizen.client.core.Module;
import dev.teizen.client.gui.ListScreen;

/** Fenster: was deine Bots heute (und insgesamt) geschafft haben. */
public final class BotStatistik extends Module {
    public BotStatistik() {
        super("BotStatistik", Category.SONSTIGES, "Fenster: was deine Bots heute geschafft haben (z.B. TreeBot 340 Holz, AutoMine 12 Diamanten).");
    }

    private void open() { ListScreen.open("Bot-Statistik", "botstatistik", BotStats::lines); }

    @Override
    public void toggle() { open(); }

    @Override
    protected void onEnable() { open(); setEnabled(false); }
}
