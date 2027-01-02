package dev.teizen.client.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.teizen.client.TeizenClient;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Speichert Einstellungen, Tasten und Freunde in config/teizenclient.json. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Version der Datei: bei neuen Standard-Tasten werden alte "keine Taste"-Einträge nicht übernommen. */
    private static final int VERSION = 3;

    /** Funktionen, deren neue Standard-Taste übernommen werden soll (auch in den Minecraft-Optionen). */
    public static final java.util.Set<String> keepDefaultKey = new java.util.HashSet<>();

    private Config() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("teizenclient.json");
    }

    /** Funktionen, die schon mal gespeichert wurden (neue mit defaultOn gehen beim ersten Mal an). */
    public static final java.util.Set<String> SAVED_NAMES = new java.util.HashSet<>();

    /** Standard-Einstellungen (vor dem Laden der Datei gemerkt) – für "Zurücksetzen". */
    public static JsonObject DEFAULTS;

    /**
     * Erst in eine Hilfsdatei schreiben, dann austauschen: bricht das Spiel mitten im Speichern ab (Absturz, Prozess beendet),
     * bleibt die alte Datei ganz statt halb geschrieben zu sein. Nur ein Speichern gleichzeitig.
     */
    public static synchronized void save() {
        try {
            Path f = file();
            Path tmp = f.resolveSibling("teizenclient.json.tmp");
            Files.writeString(tmp, GSON.toJson(toJson()), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            TeizenClient.LOG.warn("Config konnte nicht gespeichert werden", e);
        }
    }

    public static String pretty(JsonObject o) { return GSON.toJson(o); }

    public static JsonObject parse(String s) { return GSON.fromJson(s, JsonObject.class); }

    /** Alle Einstellungen als JSON (so wie in der Datei). */
    public static JsonObject toJson() {
        {
            JsonObject root = new JsonObject();
            JsonObject mods = new JsonObject();
            for (Module m : TeizenClient.modules().all()) {
                JsonObject o = new JsonObject();
                o.addProperty("an", m.isEnabled());
                o.addProperty("taste", dev.teizen.client.compat.K.toGlfw(m.key));
                // genau so, wie das Spiel die Taste kennt – sonst gehen auf 26.3 Tasten wie Ä, Ö, Ü, #, + verloren
                o.addProperty("tasteNativ", m.key);
                o.addProperty("tasteMods", m.mods);
                o.addProperty("favorit", m.favorite);
                JsonObject set = new JsonObject();
                for (Map.Entry<String, Setting> e : m.settings.entrySet()) {
                    Setting s = e.getValue();
                    if (s.type == Setting.Type.ACTION) continue;
                    switch (s.type) {
                        case NUMBER -> set.addProperty(e.getKey(), s.num());
                        case BOOL -> set.addProperty(e.getKey(), s.on());
                        default -> set.addProperty(e.getKey(), s.str());
                    }
                }
                o.add("einstellungen", set);
                mods.add(m.name, o);
            }
            root.add("funktionen", mods);
            JsonArray fr = new JsonArray();
            for (String f : Friends.NAMES) fr.add(f);
            root.add("freunde", fr);
            root.addProperty("menuTaste", dev.teizen.client.compat.K.toGlfw(TeizenClient.menuKey));
            root.addProperty("menuTasteNativ", TeizenClient.menuKey);
            root.addProperty("tastenSystem", dev.teizen.client.compat.K.SYSTEM);
            root.addProperty("version", VERSION);
            root.addProperty("opAusblenden", ModuleManager.hideOp);
            root.addProperty("hudGroesse", dev.teizen.client.gui.Hud.scale);
            root.addProperty("hudLetzte", dev.teizen.client.gui.Hud.lastScale);
            root.addProperty("seedProgressHud", dev.teizen.client.core.Seed.showProgress);
            root.addProperty("logoHud", dev.teizen.client.gui.Hud.showLogo);
            root.addProperty("menuFont", dev.teizen.client.gui.MenuFont.enabled);
            root.addProperty("toggleSound", Module.sound);
            root.addProperty("toggleSoundName", Module.soundName);
            root.addProperty("toggleSoundV2", true);
            root.addProperty("noclipV2", true);
            {
                var sa = new com.google.gson.JsonObject();
                if (dev.teizen.client.compat.SeedMapCompat.savedLayer != null) sa.addProperty("layer", dev.teizen.client.compat.SeedMapCompat.savedLayer);
                if (dev.teizen.client.compat.SeedMapCompat.savedStructures != null) sa.addProperty("structures", dev.teizen.client.compat.SeedMapCompat.savedStructures);
                var mk = new com.google.gson.JsonObject();
                for (var e : dev.teizen.client.compat.SeedMapCompat.savedMarkers.entrySet()) mk.addProperty(e.getKey(), e.getValue());
                sa.add("markers", mk);
                var ot = new com.google.gson.JsonObject();
                for (var e : dev.teizen.client.compat.SeedMapCompat.savedOther.entrySet()) {
                    if (e.getValue() instanceof Boolean b) ot.addProperty(e.getKey(), b); else ot.addProperty(e.getKey(), (Number) e.getValue());
                }
                sa.add("other", ot);
                root.add("seedAtlas", sa);
            }
            if (dev.teizen.client.modules.NoClip.savedPrev != null) root.addProperty("noclipPrev", dev.teizen.client.modules.NoClip.savedPrev);
            root.addProperty("menuKlick", dev.teizen.client.gui.Clicks.current);
            root.addProperty("merken", Restore.enabled);
            JsonObject ms = new JsonObject();
            for (var e : dev.teizen.client.core.Seed.MANUAL.entrySet()) ms.addProperty(e.getKey(), e.getValue());
            root.add("eigeneSeeds", ms);
            root.add("profile", Profiles.toJson());
            root.add("hudPositionen", dev.teizen.client.gui.HudLayout.toJson());
            root.add("panik", dev.teizen.client.modules.PanicButton.toJson());
            return root;
        }
    }

    /** Fehler beim letzten Laden (dann wird vor dem Überschreiben eine Kopie gemacht). */
    public static int loadErrors;

    private static void part(Runnable r) {
        try { r.run(); } catch (Throwable t) { loadErrors++; TeizenClient.LOG.warn("Config-Teil übersprungen: " + t); }
    }

    public static void load() {
        if (DEFAULTS == null) { try { DEFAULTS = toJson(); } catch (Throwable t) { TeizenClient.LOG.warn("Standard merken", t); } }
        Path f = file();
        if (!Files.exists(f)) return;
        try {
            JsonObject root = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), JsonObject.class);
            if (root == null) return;
            apply(root, false);
            if (loadErrors > 0) backupBroken(f);
        } catch (Exception e) {
            TeizenClient.LOG.warn("Config konnte nicht geladen werden", e);
            backupBroken(f);
        }
    }

    /** Datei, die nicht ganz geladen werden konnte, aufheben – bevor das nächste Speichern sie überschreibt. */
    private static void backupBroken(Path f) {
        try { Files.copy(f, f.resolveSibling("teizenclient-ladefehler.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING); } catch (Exception ignored) {}
    }

    /**
     * Einstellungen übernehmen. live = gerade im Spiel (Profil laden / Zurücksetzen): Cheats gleich an/aus statt
     * erst beim Betreten einer Welt.
     */
    public static void apply(JsonObject root, boolean live) {
        loadErrors = 0;
        try {
            boolean sameSystem = root.has("tastenSystem") && dev.teizen.client.compat.K.SYSTEM.equals(root.get("tastenSystem").getAsString());
            part(() -> {
                if (sameSystem && root.has("menuTasteNativ")) { int mk = root.get("menuTasteNativ").getAsInt(); if (mk >= 0) TeizenClient.menuKey = mk; }
                else if (root.has("menuTaste")) { int mk = dev.teizen.client.compat.K.fromGlfw(root.get("menuTaste").getAsInt()); if (mk >= 0) TeizenClient.menuKey = mk; }
            });
            part(() -> {
                if (root.has("opAusblenden")) ModuleManager.hideOp = root.get("opAusblenden").getAsBoolean();
            });
            part(() -> {
                if (root.has("hudGroesse")) dev.teizen.client.gui.Hud.scale = Math.max(0f, Math.min(2f, root.get("hudGroesse").getAsFloat()));
            });
            part(() -> {
                if (root.has("hudLetzte")) dev.teizen.client.gui.Hud.lastScale = Math.max(0.1f, Math.min(2f, root.get("hudLetzte").getAsFloat()));
            });
            part(() -> {
                if (root.has("merken")) Restore.enabled = root.get("merken").getAsBoolean();
            });
            part(() -> {
                if (root.has("seedProgressHud")) dev.teizen.client.core.Seed.showProgress = root.get("seedProgressHud").getAsBoolean();
                if (root.has("logoHud")) dev.teizen.client.gui.Hud.showLogo = root.get("logoHud").getAsBoolean();
            });
            part(() -> {
                if (root.has("menuFont")) dev.teizen.client.gui.MenuFont.enabled = root.get("menuFont").getAsBoolean();
            });
            part(() -> {
                if (root.has("toggleSound")) Module.sound = root.get("toggleSound").getAsBoolean();
            });
            part(() -> {
                if (root.has("toggleSoundName")) Module.soundName = root.get("toggleSoundName").getAsString();
            });
            part(() -> {
                dev.teizen.client.modules.NoClip.savedPrev = root.has("noclipPrev") ? root.get("noclipPrev").getAsString() : null;
            });
            part(() -> {
                if (root.has("seedAtlas") && root.get("seedAtlas").isJsonObject()) {
                    var sa = root.getAsJsonObject("seedAtlas");
                    dev.teizen.client.compat.SeedMapCompat.savedLayer = sa.has("layer") ? sa.get("layer").getAsBoolean() : null;
                    dev.teizen.client.compat.SeedMapCompat.savedStructures = sa.has("structures") ? sa.get("structures").getAsBoolean() : null;
                    dev.teizen.client.compat.SeedMapCompat.savedMarkers.clear();
                    if (sa.has("markers")) for (var e : sa.getAsJsonObject("markers").entrySet()) dev.teizen.client.compat.SeedMapCompat.savedMarkers.put(e.getKey(), e.getValue().getAsBoolean());
                    dev.teizen.client.compat.SeedMapCompat.savedOther.clear();
                    if (sa.has("other")) for (var e : sa.getAsJsonObject("other").entrySet()) {
                        var pv = e.getValue().getAsJsonPrimitive();
                        dev.teizen.client.compat.SeedMapCompat.savedOther.put(e.getKey(), pv.isBoolean() ? (Object) pv.getAsBoolean() : (Object) pv.getAsInt());
                    }
                }
            });
            part(() -> {
                if (root.has("menuKlick")) dev.teizen.client.gui.Clicks.current = Math.max(0, Math.min(dev.teizen.client.gui.Clicks.NAMES.length - 1, root.get("menuKlick").getAsInt()));
            });
            // alter Standard "klick" (Minecraft-Knopf) -> einmalig auf den neuen Pop umstellen
            part(() -> {
                if (!root.has("toggleSoundV2")) { if (Module.soundName.equals("klick")) Module.soundName = "teizen"; }
            });
            part(() -> {
                if (root.has("eigeneSeeds")) for (var e : root.getAsJsonObject("eigeneSeeds").entrySet()) dev.teizen.client.core.Seed.MANUAL.put(e.getKey(), e.getValue().getAsLong());
            });
            part(() -> {
                if (root.has("profile")) Profiles.fromJson(root.getAsJsonObject("profile"));
            });
            part(() -> {
                if (root.has("hudPositionen")) dev.teizen.client.gui.HudLayout.fromJson(root.getAsJsonObject("hudPositionen"));
            });
            part(() -> {
                if (root.has("panik") && root.get("panik").isJsonObject()) dev.teizen.client.modules.PanicButton.fromJson(root.getAsJsonObject("panik"));
            });
            part(() -> {
                if (root.has("freunde")) for (JsonElement e : root.getAsJsonArray("freunde")) Friends.add(e.getAsString());
            });
            if (!root.has("funktionen")) return;
            JsonObject mods = root.getAsJsonObject("funktionen");
            SAVED_NAMES.addAll(mods.keySet());
            int version = root.has("version") ? root.get("version").getAsInt() : 1;
            for (Module m : TeizenClient.modules().all()) {
                if (!mods.has(m.name)) continue;
                try {
                JsonObject o = mods.getAsJsonObject(m.name);
                if (o.has("taste") || o.has("tasteNativ")) {
                    int k = sameSystem && o.has("tasteNativ") ? o.get("tasteNativ").getAsInt()
                            : dev.teizen.client.compat.K.fromGlfw(o.get("taste").getAsInt());
                    // neue Standard-Taste (z.B. AutoCrystal = J) nicht durch ein altes "keine Taste" überschreiben
                    if (version < 2 && k == -1 && m.key >= 0) keepDefaultKey.add(m.name.toLowerCase(java.util.Locale.ROOT));
                    else m.key = k;
                }
                m.mods = o.has("tasteMods") ? o.get("tasteMods").getAsInt() : 0;
                if (o.has("favorit")) m.favorite = o.get("favorit").getAsBoolean();
                if (o.has("einstellungen")) {
                    JsonObject set = o.getAsJsonObject("einstellungen");
                    for (Map.Entry<String, Setting> e : m.settings.entrySet()) {
                        if (!set.has(e.getKey())) continue;
                        Setting s = e.getValue();
                        if (s.type == Setting.Type.ACTION) continue;
                        // Version 3: Pfeile sind kleiner geworden – alte große Pfeil-Größe nicht übernehmen
                        if (version < 3 && e.getKey().equals("pfeilgroesse")) continue;
                        // NoClip einmalig auf "auto" (durch Wände): alte Dateien hatten "abbauen"/"fliegen" gespeichert
                        if (!root.has("noclipV2") && m instanceof dev.teizen.client.modules.NoClip && e.getKey().equals("modus")) continue;
                        try {
                            switch (s.type) {
                                case NUMBER -> s.setNumber(set.get(e.getKey()).getAsDouble());
                                case BOOL -> s.setBool(set.get(e.getKey()).getAsBoolean());
                                default -> s.setText(set.get(e.getKey()).getAsString());
                            }
                        } catch (Throwable t) {
                            // alter Wert passt nicht mehr (Einstellung umgebaut): Standard behalten, Rest weiter laden
                            loadErrors++;
                            TeizenClient.LOG.warn("Einstellung " + m.name + "." + e.getKey() + " übersprungen: " + t);
                        }
                    }
                }
                // eingeschaltete Funktionen merken: beim ersten Betreten einer Welt wieder an (siehe Restore)
                boolean an = o.has("an") && o.get("an").getAsBoolean();
                if (live) { if (m.isEnabled() != an) m.setEnabled(an); }
                else if (an) Restore.PENDING.add(m.name);
                } catch (Throwable t) {
                    loadErrors++;
                    TeizenClient.LOG.warn("Funktion " + m.name + " nicht ganz geladen: " + t);
                }
            }
        } catch (Exception e) {
            TeizenClient.LOG.warn("Config konnte nicht übernommen werden", e);
        }
    }
}
