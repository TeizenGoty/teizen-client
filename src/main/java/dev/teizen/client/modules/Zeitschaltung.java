package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;

import java.util.ArrayList;
import java.util.List;

/** Modul-Zeitschaltung: schaltet eine Funktion nach X Minuten automatisch aus (oder an). */
public final class Zeitschaltung extends Module {
    private final Setting target = add(Setting.dynamicChoice("modul", "Welche Funktion", "AutoMine", Zeitschaltung::names));
    private final Setting minutes = add(Setting.number("minuten", "Nach wie vielen Minuten", 30, 0.1, 600));
    private final Setting action = add(Setting.choice("dann", "Was dann passiert: aus = ausschalten, an = einschalten", "aus", "aus", "an"));

    private long due;

    public Zeitschaltung() {
        super("Zeitschaltung", Category.SONSTIGES, "Schaltet eine Funktion nach X Minuten automatisch aus (z.B. AutoMine nach 30 Minuten).");
    }

    private static List<String> names() {
        List<String> l = new ArrayList<>();
        for (Module m : TeizenClient.modules().all()) if (dev.teizen.client.core.ModuleManager.shown(m) && !(m instanceof Zeitschaltung)) l.add(m.name);
        return l;
    }

    @Override
    protected void onEnable() {
        due = System.currentTimeMillis() + (long) (minutes.num() * 60_000);
        Chat.info("Zeitschaltung: §f" + target.str() + "§7 geht in " + Setting.fmt(minutes.num()) + " min " + action.str() + ".");
    }

    @Override
    public void onTick() {
        if (System.currentTimeMillis() < due) return;
        Module m = TeizenClient.modules().byName(target.str());
        if (m != null) {
            boolean on = action.is("an");
            if (m.isEnabled() != on) m.setEnabled(on);
            Chat.ok("Zeitschaltung: " + m.name + " ist jetzt " + (on ? "an" : "aus") + ".");
        }
        setEnabled(false);
    }

    @Override
    public String info() {
        long left = Math.max(0, (due - System.currentTimeMillis()) / 1000);
        return target.str() + " " + left / 60 + ":" + String.format("%02d", left % 60);
    }
}
