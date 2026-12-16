package dev.teizen.client.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Config;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.ModuleManager;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * PanicButton: ein Klick (oder Taste) und die Cheats sind sofort aus. Einstellbar: welche anbleiben (z.B. Fullbright),
 * ob auch die Anzeigen auf dem Bildschirm verschwinden, und ob nochmal drücken alles wieder anmacht.
 */
public final class PanicButton extends Module {
    private final Setting keep = add(Setting.dynamicMulti("bleibenan", "Diese Funktionen bleiben bei Panik an (z.B. Fullbright)", PanicButton::names));
    private final Setting hide = add(Setting.bool("anzeigenweg", "Bei Panik auch alle Anzeigen auf dem Bildschirm ausblenden (Liste oben rechts usw.)", true));
    private final Setting back = add(Setting.bool("zurueck", "Nochmal Panik drücken = alles wieder an, was vorher an war", true));

    /** Was vor der Panik an war (zum Wiederherstellen). */
    private static final Set<String> wasOn = new LinkedHashSet<>();
    private static boolean active;
    private static boolean restoring;

    /**
     * Du schaltest selbst etwas ein, während Panik aktiv ist -> Panik ist vorbei (sonst bleiben die Anzeigen
     * unsichtbar und ESPs zeigen scheinbar nichts).
     */
    public static void userEnabled(Module m) {
        if (!active || restoring || m instanceof PanicButton) return;
        active = false;
        wasOn.clear();
        Config.save();
    }

    public PanicButton() {
        super("PanicButton", Category.SONSTIGES, "Ein Klick: Cheats sofort aus. Nochmal = wieder an (einstellbar).");
        keep.inverted = false; // Text = angehakte (Standard: keine bleibt an)
        keep.setText("");
    }

    private static List<String> names() {
        List<String> l = new ArrayList<>();
        for (Module m : TeizenClient.modules().all())
            if (!(m instanceof PanicButton) && !(m instanceof dev.teizen.client.gui.Design) && ModuleManager.shown(m)) l.add(m.name);
        return l;
    }

    private static PanicButton self() { return TeizenClient.modules().get(PanicButton.class); }

    public static boolean active() { return active; }

    /** Anzeigen gerade wegen Panik aus? */
    public static boolean hideHud() {
        if (!active) return false;
        try { return self().hide.on(); } catch (Throwable t) { return false; }
    }

    /** Darf diese Funktion bei Panik anbleiben? */
    private static boolean keeps(Module m) {
        try {
            return self().keep.isOn(m.name);
        } catch (Throwable t) { return false; }
    }

    /**
     * Panik (auch über ///panic und den roten Knopf im Menü). Ist Panik schon aktiv und "zurueck" an, wird alles
     * wieder eingeschaltet. @return Anzahl ausgeschaltet (positiv) oder wieder eingeschaltet (negativ)
     */
    public static int panic() {
        PanicButton pb = self();
        if (active && pb.back.on()) return -restore();
        int n = 0;
        if (!active) wasOn.clear();
        for (Module m : TeizenClient.modules().all()) {
            if (m.isEnabled() && !(m instanceof PanicButton) && !keeps(m)) {
                m.setEnabled(false);
                wasOn.add(m.name);
                n++;
            }
        }
        // auch ein laufendes Shulker-Ausräumen abbrechen
        if (ShulkerUnpacker.busy()) { ShulkerUnpacker.stop(); n++; }
        active = true;
        Config.save();
        return n;
    }

    /** Wirklich alles aus, ohne Ausnahmen und ohne "nochmal = wieder an" (Selbsttest, Notfall). */
    public static int allOff() {
        int n = 0;
        for (Module m : TeizenClient.modules().all())
            if (m.isEnabled() && !(m instanceof PanicButton)) { m.setEnabled(false); n++; }
        if (ShulkerUnpacker.busy()) { ShulkerUnpacker.stop(); n++; }
        wasOn.clear();
        active = false;
        Config.save();
        return n;
    }

    /** Alles wieder an, was vor der Panik an war. */
    public static int restore() {
        int n = 0;
        restoring = true;
        try {
        for (String name : new ArrayList<>(wasOn)) {
            Module m = TeizenClient.modules().byName(name);
            if (m != null && !m.isEnabled()) { m.setEnabled(true); if (m.isEnabled()) n++; }
        }
        } finally { restoring = false; }
        wasOn.clear();
        active = false;
        Config.save();
        return n;
    }

    /** Text für den Knopf / Chat. */
    public static String message(int n) {
        return n < 0 ? "Panik vorbei: " + (-n) + " Funktionen wieder an." : "PANIK: " + n + " Cheats ausgeschaltet." + (self().back.on() ? " Nochmal drücken = wieder an." : "");
    }

    @Override
    protected void onEnable() {
        int n = panic();
        if (n < 0) Chat.ok(message(n)); else Chat.raw("§5§lTeizen §8» §a" + message(n)); // Panik-Meldung nur im Chat, kein Popup
        setEnabled(false);
    }

    @Override
    public void toggle() {
        // Taste: kein "an/aus"-Text, nur die Panik
        setEnabled(true);
    }

    // ------------------------------------------------------------ Speichern (Panik übersteht einen Neustart)

    public static JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("aktiv", active);
        JsonArray a = new JsonArray();
        for (String s : wasOn) a.add(s);
        o.add("warAn", a);
        return o;
    }

    public static void fromJson(JsonObject o) {
        active = o.has("aktiv") && o.get("aktiv").getAsBoolean();
        wasOn.clear();
        if (o.has("warAn")) for (var e : o.getAsJsonArray("warAn")) wasOn.add(e.getAsString());
    }
}
