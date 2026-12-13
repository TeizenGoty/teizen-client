package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.ModuleManager;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * AntiCheatSchutz: erkennt (wie GodPvP) ob der Server Anti-Cheat hat – Server-Software wie Paper/Spigot/Purpur,
 * der Server setzt dich zurück, oder Treffer aus großer Reichweite zählen nicht. Dann werden riskante Funktionen
 * (Fly, Speed, Timer …) ausgeschaltet und gesperrt, solange du auf diesem Server bist. Auf einem neuen Server
 * kommen sie wieder, wie sie waren. Welche Funktionen: einstellbar.
 */
public final class AntiCheatSchutz extends Module {
    private final Setting mode = add(Setting.choice("erkennung", "auto = erkennt Anti-Cheat selbst · immer = immer vorsichtig · aus", "auto", "auto", "immer", "aus"));
    private final Setting risky = add(Setting.dynamicMulti("abschalten", "Diese Funktionen gehen bei Anti-Cheat aus (und lassen sich dort nicht anschalten)", AntiCheatSchutz::names));

    static final String DEFAULT_RISKY = "Fly,Speed,Timer,BoatFly,BoatNoclip,Jesus,Spider,Step,HighJump,AirJump,NoClip,ClickTP,ElytraFly,FastBreak,Nuker,"
            + "FakeLag,NoSlowdown,FastPlace,AirPlace,FastClimb,TridentImmer,AntiHunger,Criticals,DolphinMode,ReverseStep,FastUse,GhostHand";

    /** Gerade Anti-Cheat erkannt? */
    public static volatile boolean detected;
    public static String reason = "";
    private final Set<String> switchedOff = new LinkedHashSet<>();
    private Object lastCon;
    private int ticks;

    public AntiCheatSchutz() {
        super("AntiCheatSchutz", Category.SONSTIGES, "Erkennt Anti-Cheat und schaltet dann riskante Funktionen ab.");
        defaultOn = true;
        risky.inverted = false;
        risky.setText(DEFAULT_RISKY);
    }

    private static List<String> names() {
        List<String> l = new ArrayList<>();
        for (Module m : TeizenClient.modules().all())
            if (!(m instanceof AntiCheatSchutz) && !(m instanceof dev.teizen.client.gui.Design) && ModuleManager.shown(m)) l.add(m.name);
        return l;
    }

    /** Vom Module.setEnabled: darf das gerade angeschaltet werden? */
    public static boolean blocks(Module m) {
        if (!detected || m instanceof AntiCheatSchutz) return false;
        AntiCheatSchutz a = TeizenClient.modules() == null ? null : TeizenClient.modules().get(AntiCheatSchutz.class);
        return a != null && a.isEnabled() && a.risky.isOn(m.name);
    }

    /** Erkennung (auch von GodPvP benutzt). null = kein Anti-Cheat. */
    public static String detect(String setting) {
        if ("aus".equals(setting)) return null;
        if ("immer".equals(setting)) return "immer an";
        if (mc.getSingleplayerServer() != null) return null; // eigene Welt
        String b = GodPvP.brand().toLowerCase(java.util.Locale.ROOT);
        for (String k : new String[]{"paper", "spigot", "bukkit", "purpur", "folia", "pufferfish", "velocity", "bungee", "waterfall", "leaf", "canvas"})
            if (b.contains(k)) return "Server läuft auf " + GodPvP.brand() + " (Plugins/Anti-Cheat üblich)";
        if (GodPvP.recentSetbacks() >= 2) return "Server setzt dich zurück";
        if (GodPvP.ghostHits >= 3) return "Treffer aus großer Reichweite zählen nicht";
        return null;
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (mc.getConnection() != lastCon) { lastCon = mc.getConnection(); release(); }
        if (++ticks < 20) return;
        ticks = 0;
        String why = detect(mode.str());
        if (why != null && !detected) engage(why);
        else if (why == null && detected && !mode.is("auto")) release(); // "aus" gewählt: freigeben
    }

    /** Selbsttest: sofort neu prüfen. */
    public void checkNow() { ticks = 100; }

    private void engage(String why) {
        detected = true;
        reason = why;
        switchedOff.clear();
        for (Module m : TeizenClient.modules().all())
            if (m.isEnabled() && risky.isOn(m.name) && !(m instanceof AntiCheatSchutz)) { m.setEnabled(false); switchedOff.add(m.name); }
        Chat.info("§eAnti-Cheat erkannt (" + why + ")" + (switchedOff.isEmpty() ? " – riskante Funktionen bleiben hier gesperrt."
                : " – aus: §f" + String.join(", ", switchedOff) + "§e (bleiben hier gesperrt)."));
    }

    /** Neuer Server oder Schutz aus: gesperrte Funktionen wieder so wie vorher. */
    private void release() {
        if (!detected) return;
        detected = false;
        reason = "";
        for (String n : switchedOff) {
            Module m = TeizenClient.modules().byName(n);
            if (m != null && !m.isEnabled()) m.setEnabled(true);
        }
        switchedOff.clear();
    }

    @Override
    protected void onDisable() { release(); }

    @Override
    public String info() { return detected ? "§eaktiv" : ""; }
}
