package dev.teizen.client.gui;

import com.google.gson.JsonObject;
import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Config;
import dev.teizen.client.util.Chat;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Einstellungen sichern/laden: Profile (config/teizenclient-profile/NAME.json), Export/Import
 * (.minecraft/teizenclient-export.json), Zurücksetzen mit Sicherheitsfrage und Sicherung davor.
 */
public final class SettingsFiles {
    private SettingsFiles() {}

    private static Path dir() { return FabricLoader.getInstance().getConfigDir().resolve("teizenclient-profile"); }
    private static Path backup() { return FabricLoader.getInstance().getConfigDir().resolve("teizenclient-sicherung.json"); }
    public static Path exportFile() { return FabricLoader.getInstance().getGameDir().resolve("teizenclient-export.json"); }

    private static String clean(String n) {
        String s = n == null ? "" : n.trim().replaceAll("[^A-Za-z0-9ÄÖÜäöüß _-]", "");
        return s.isEmpty() ? "Profil" : s;
    }

    public static List<String> profiles() {
        List<String> out = new ArrayList<>();
        try (var st = Files.list(dir())) {
            st.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .forEach(p -> out.add(p.getFileName().toString().replaceAll("\\.json$", "")));
        } catch (Exception ignored) {}
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    private static boolean write(Path p, JsonObject o) {
        try {
            Files.createDirectories(p.getParent());
            Files.writeString(p, Config.pretty(o), StandardCharsets.UTF_8);
            return true;
        } catch (Exception e) {
            TeizenClient.LOG.warn("Schreiben " + p, e);
            Chat.error("Konnte " + p.getFileName() + " nicht schreiben: " + e.getMessage());
            return false;
        }
    }

    private static JsonObject read(Path p) {
        try {
            return Config.parse(Files.readString(p, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return null;
        }
    }

    /** Jetzige Einstellungen als Sicherung ablegen (vor Laden/Zurücksetzen/Import). */
    private static void makeBackup() { write(backup(), Config.toJson()); }

    private static void apply(JsonObject o) {
        Config.apply(o, true);
        Config.save();
    }

    public static boolean saveProfile(String name) {
        String n = clean(name);
        if (!write(dir().resolve(n + ".json"), Config.toJson())) return false;
        Design d = Design.get();
        if (d != null) d.profil.setText(n);
        Chat.ok("Einstellungen als Profil \"" + n + "\" gesichert.");
        return true;
    }

    public static boolean loadProfile(String name) {
        if (name == null || name.isBlank()) { Chat.error("Erst ein Profil auswählen."); return false; }
        JsonObject o = read(dir().resolve(clean(name) + ".json"));
        if (o == null) { Chat.error("Profil \"" + name + "\" gibt es nicht."); return false; }
        makeBackup();
        apply(o);
        Chat.ok("Profil \"" + name + "\" geladen. (Vorher gesichert – \"Zurückholen\" macht es rückgängig.)");
        return true;
    }

    public static boolean export() {
        if (!write(exportFile(), Config.toJson())) return false;
        Chat.ok("Exportiert nach " + exportFile().getFileName() + " (im .minecraft-Ordner). Datei kopieren und auf dem anderen PC importieren.");
        return true;
    }

    public static boolean importFile() {
        JsonObject o = read(exportFile());
        if (o == null) { Chat.error("Keine " + exportFile().getFileName() + " im .minecraft-Ordner gefunden."); return false; }
        makeBackup();
        apply(o);
        Chat.ok("Einstellungen importiert. (Vorher gesichert – \"Zurückholen\" macht es rückgängig.)");
        return true;
    }

    private static long askedAt;

    /** Zurücksetzen: erster Klick fragt, zweiter Klick innerhalb von 6 s macht es. */
    public static void resetAsk() {
        long now = System.currentTimeMillis();
        if (now - askedAt > 6000) {
            askedAt = now;
            Chat.error("Wirklich ALLES zurücksetzen? Nochmal klicken zum Bestätigen (6 Sekunden).");
            Popup.show("§cNochmal klicken = alles zurücksetzen");
            return;
        }
        askedAt = 0;
        reset();
    }

    public static boolean reset() {
        if (Config.DEFAULTS == null) { Chat.error("Standard-Einstellungen nicht bekannt."); return false; }
        makeBackup();
        apply(Config.DEFAULTS);
        Chat.ok("Alles zurückgesetzt. Deine alten Einstellungen sind gesichert – \"Zurückholen\" holt sie wieder.");
        return true;
    }

    public static boolean restoreBackup() {
        JsonObject o = read(backup());
        if (o == null) { Chat.error("Keine Sicherung da."); return false; }
        JsonObject now = Config.toJson();
        apply(o);
        write(backup(), now); // nochmal klicken = wieder zurück
        Chat.ok("Sicherung zurückgeholt.");
        return true;
    }
}
