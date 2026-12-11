package dev.teizen.client.core;

import dev.teizen.client.TeizenClient;

import java.util.Set;

/** "Alle Bots stoppen": alles, was von selbst läuft, baut, gräbt oder fliegt. */
public final class Bots {
    private Bots() {}

    public static final Set<String> BOTS = Set.of("AutoMine", "TreeBot", "Autopilot", "AutoBuild", "HighwayBuilder", "Nuker", "VeinMiner",
            "AutoBrush", "AutoFish", "BookBot", "VillagerRoller", "AutoBreed", "AutoBrewer", "LiquidFiller", "Swarm", "AutoWasp", "ChestStealer",
            "FeldBot", "AutoOfen", "LagerSortierer", "MaterialSucher", "Ausbauer", "Heimweg", "AutoRescue");

    public static int stopAll() {
        int n = 0;
        for (Module m : TeizenClient.modules().all())
            if (m.isEnabled() && BOTS.contains(m.name)) { m.setEnabled(false); n++; }
        if (dev.teizen.client.modules.VillagerListe.scanning()) { dev.teizen.client.modules.VillagerListe.stopScan(); n++; }
        if (dev.teizen.client.modules.ShulkerUnpacker.busy()) { dev.teizen.client.modules.ShulkerUnpacker.stop(); n++; }
        Config.save();
        return n;
    }
}
