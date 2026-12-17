package dev.teizen.client.gui;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;

import java.util.ArrayList;
import java.util.List;

/**
 * Menü-Einstellungen ("Einstellungen" links im Menü): Aussehen, Schrift, Klick, Popups, Chat, Anzeigen auf dem
 * Bildschirm und Sichern/Laden. Ist kein Cheat: lässt sich nicht an-/ausschalten, steht nicht in der Liste.
 */
public final class Design extends Module {
    public static final String[] ACCENTS = {"lila", "blau", "cyan", "gruen", "rot", "orange", "pink", "gold", "weiss", "eigene"};
    private static final int[] ACCENT_RGB = {0x8B5CF6, 0x3B82F6, 0x06B6D4, 0x22C55E, 0xEF4444, 0xF97316, 0xEC4899, 0xEAB308, 0xD4D4D8, 0x8B5CF6};

    // ------------------------------------------------ Aussehen
    public final Setting durchsichtig = add(Setting.number("durchsichtig", "Wie durchsichtig das Menü ist (0 = gar nicht, 100 = fast unsichtbar)", 30, 0, 100));
    public final Setting akzent = add(Setting.choice("akzentfarbe", "Farbe für Schalter, Auswahl und Markierungen", "lila", ACCENTS));
    public final Setting eigeneFarbe = add(Setting.text("eigenefarbe", "Eigene Akzentfarbe als Hex (z.B. 00FFAA) – gilt bei Akzentfarbe \"eigene\"", "8B5CF6"));
    public final Setting hintergrund = add(Setting.choice("hintergrund", "Hinter dem Menü: klar, leicht dunkel, dunkel oder verschwommen", "verschwommen", "klar", "leicht", "dunkel", "verschwommen"));
    public final Setting ecken = add(Setting.number("ecken", "Wie rund die Ecken sind (0 = eckig)", 9, 0, 16));
    public final Setting groesse = add(Setting.number("menuegroesse", "Größe vom Menü in Prozent", 100, 70, 140));
    // ------------------------------------------------ Schrift
    public final Setting schrift = add(Setting.choice("schrift", "Schriftart im Menü (Windows-Schriften kommen von deinem PC)", "teizen",
            "teizen", "minecraft", "segoe", "arial", "calibri", "verdana", "tahoma", "consolas", "trebuchet"));
    public final Setting schriftgroesse = add(Setting.choice("schriftgroesse", "Schriftgröße im Menü", "normal", "klein", "normal", "gross"));
    // ------------------------------------------------ Animationen
    public final Setting animationen = add(Setting.bool("animationen", "Weiche Bewegungen: Menü blendet ein, rechter Bereich schiebt sich rein, Schalter gleiten", true));
    public final Setting tempo = add(Setting.number("animationstempo", "Wie lange eine Bewegung dauert (Millisekunden)", 180, 50, 600));
    // ------------------------------------------------ Vollbild pro Fenster
    public static final String[] WINDOWS = {"menue", "villagerhandel", "verlustliste", "ambossplaner", "portalrechner", "botstatistik"};
    public final Setting vollbild = add(Setting.multi("vollbild", "Welche Fenster den ganzen Bildschirm füllen (die \"Alle anzeigen\"-Liste ist immer groß)", "villagerhandel,verlustliste,ambossplaner,botstatistik", WINDOWS)
            .labels(w -> switch (w) {
                case "menue" -> "Teizen-Menü";
                case "villagerhandel" -> "Villager-Handel (Bücher)";
                case "verlustliste" -> "Verlust-Liste";
                case "ambossplaner" -> "Amboss-Planer";
                case "portalrechner" -> "Portal-Rechner";
                case "botstatistik" -> "Bot-Statistik";
                default -> w;
            }));
    // ------------------------------------------------ Klick
    public final Setting klick = add(Setting.choice("klick", "Klick-Geräusch im Menü", "Pop", Clicks.NAMES));
    public final Setting lautstaerke = add(Setting.number("klicklautstaerke", "Lautstärke vom Klick in Prozent", 70, 0, 100));
    // ------------------------------------------------ Popups
    public final Setting popupOrt = add(Setting.choice("popupposition", "Wo Popups erscheinen", "oben", "oben", "mitte", "unten", "obenrechts", "untenrechts"));
    public final Setting popupGroesse = add(Setting.number("popupgroesse", "Größe der Popups in Prozent", 100, 50, 200));
    public final Setting popupDauer = add(Setting.number("popupdauer", "Wie lange ein Popup bleibt (Sekunden)", 3, 1, 15));
    // ------------------------------------------------ Chat
    public final Setting chat = add(Setting.choice("teizenchat", "Nachrichten von Teizen: im Chat, als Popup oder gar nicht", "chat", "chat", "popup", "beides", "aus"));
    // ------------------------------------------------ Anzeigen auf dem Bildschirm
    public final List<Setting> hudOn = new ArrayList<>();
    public final List<Setting> hudSize = new ArrayList<>();

    public Design() {
        super("Einstellungen", Category.SONSTIGES, "Aussehen vom Menü, Schrift, Klick, Popups, Chat, Anzeigen auf dem Bildschirm und Sichern/Laden.");
        for (var e : HudLayout.NAMES.entrySet()) {
            hudOn.add(add(Setting.bool("anzeige_" + e.getKey(), "Anzeige \"" + e.getValue() + "\" auf dem Bildschirm zeigen", true)));
            hudSize.add(add(Setting.number("groesse_" + e.getKey(), "Größe von \"" + e.getValue() + "\" in Prozent", 100, 30, 250)));
        }
        add(Setting.action("speichern", "Alle Einstellungen unter einem Namen sichern (Profil). Name in \"profilname\" eintragen", "Sichern",
                () -> SettingsFiles.saveProfile(profilName.str())));
        add(Setting.action("laden", "Das Profil aus \"profil\" laden (deine jetzigen Einstellungen werden vorher gesichert)", "Laden",
                () -> SettingsFiles.loadProfile(profil.str())));
        add(Setting.action("exportieren", "Alle Einstellungen in die Datei teizenclient-export.json (im .minecraft-Ordner) schreiben", "Exportieren", SettingsFiles::export));
        add(Setting.action("importieren", "Einstellungen aus teizenclient-export.json laden", "Importieren", SettingsFiles::importFile));
        add(Setting.action("zuruecksetzen", "Alles auf Standard – 2x klicken zum Bestätigen. Vorher wird alles gesichert", "Zurücksetzen", SettingsFiles::resetAsk));
        add(Setting.action("wiederherstellen", "Die Einstellungen von vor dem letzten Zurücksetzen/Laden zurückholen", "Zurückholen", SettingsFiles::restoreBackup));
    }

    public final Setting profilName = add(Setting.text("profilname", "Name für das nächste gesicherte Profil (z.B. Server, EigeneWelt)", "Server"));
    public final Setting profil = add(Setting.dynamicChoice("profil", "Gesichertes Profil zum Laden", "", SettingsFiles::profiles));

    /** Kein Cheat: nie einschalten. */
    @Override
    public void setEnabled(boolean on) { super.setEnabled(false); }

    @Override
    public void toggle() {}

    public static Design get() {
        try { return TeizenClient.modules().get(Design.class); } catch (Throwable t) { return null; }
    }

    // ------------------------------------------------------------ Werte für die Zeichnung

    public static int accentRgb() {
        Design d = get();
        if (d == null) return 0x8B5CF6;
        String a = d.akzent.str();
        if (a.equals("eigene")) {
            try { return Integer.parseInt(d.eigeneFarbe.str().replace("#", "").trim(), 16) & 0xFFFFFF; } catch (RuntimeException ignored) { return 0x8B5CF6; }
        }
        for (int i = 0; i < ACCENTS.length; i++) if (ACCENTS[i].equals(a)) return ACCENT_RGB[i];
        return 0x8B5CF6;
    }

    /** Hellere Variante (für Text und Hover). */
    public static int lighter(int rgb, float f) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        r += (int) ((255 - r) * f); g += (int) ((255 - g) * f); b += (int) ((255 - b) * f);
        return (r << 16) | (g << 8) | b;
    }

    /** Deckkraft des Menü-Körpers (0..255). */
    public static int bodyAlpha() {
        Design d = get();
        double t = d == null ? 30 : d.durchsichtig.num();
        return (int) Math.round(250 * (1 - t / 100.0 * 0.92));
    }

    public static float cornerScale() {
        Design d = get();
        return d == null ? 1f : (float) (d.ecken.num() / 9.0);
    }

    public static float menuScale() {
        Design d = get();
        return d == null ? 1f : (float) (d.groesse.num() / 100.0);
    }

    public static boolean anim() {
        Design d = get();
        return d == null || d.animationen.on();
    }

    public static float animMs() {
        Design d = get();
        return d == null ? 180f : (float) d.tempo.num();
    }

    public static float volume() {
        Design d = get();
        return d == null ? 0.7f : (float) (d.lautstaerke.num() / 100.0);
    }

    /** Soll dieses Fenster den ganzen Bildschirm füllen? */
    public static boolean fullscreen(String window) {
        Design d = get();
        return d != null && d.vollbild.isSelected(window);
    }

    /** Schrift-Datei (ohne Endung) für die gewählte Schrift, oder null = Minecraft-Schrift. */
    public static String fontKey(boolean bold) {
        Design d = get();
        String f = d == null ? "teizen" : d.schrift.str();
        String s = d == null ? "normal" : d.schriftgroesse.str();
        if (f.equals("minecraft")) return null;
        if (f.equals("teizen") && s.equals("normal")) return bold ? "menu_bold" : "menu";
        return "f_" + f + "_" + s + (bold ? "_b" : "");
    }

    /** Größe (Faktor) einer Bildschirm-Anzeige, 0 = aus. */
    public static float hudScale(String id) {
        Design d = get();
        if (d == null) return 1f;
        Setting on = d.setting("anzeige_" + id), sz = d.setting("groesse_" + id);
        if (on != null && !on.on()) return 0f;
        return sz == null ? 1f : (float) (sz.num() / 100.0);
    }

    /** Ist die Anzeige eingeschaltet (nicht per Editor/Einstellung entfernt)? */
    public static boolean hudOn(String id) {
        Design d = get();
        Setting on = d == null ? null : d.setting("anzeige_" + id);
        return on == null || on.on();
    }

    /** Anzeige entfernen / wieder zeigen. */
    public static void setHudOn(String id, boolean v) {
        Design d = get();
        Setting on = d == null ? null : d.setting("anzeige_" + id);
        if (on != null) on.setBool(v);
    }

    /** Größe in Prozent (30–250). */
    public static int hudPercent(String id) {
        Design d = get();
        Setting sz = d == null ? null : d.setting("groesse_" + id);
        return sz == null ? 100 : (int) Math.round(sz.num());
    }

    public static void setHudPercent(String id, int pct) {
        Design d = get();
        Setting sz = d == null ? null : d.setting("groesse_" + id);
        if (sz != null) sz.setNumber(Math.max(30, Math.min(250, pct)));
    }
}
