package dev.teizen.client.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.teizen.client.TeizenClient;
import dev.teizen.client.util.Chat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Profile: mit einem Klick mehrere Cheats an (z.B. PvP, Farmen, Bauen).
 * Eigene Profile speichern die gerade eingeschalteten Cheats samt ihren Einstellungen.
 * Profil aus = nur das wieder ausschalten, was das Profil eingeschaltet hat, und alte Einstellungen zurück.
 */
public final class Profiles {
    private Profiles() {}

    /** Ein Ladeplatz. Fertige Profile (builtIn) kann man nicht ändern, nur kopieren. */
    public static final class Profile {
        private String name;
        private final List<String> modules;
        private final Map<String, Map<String, String>> settings;
        private final boolean builtIn;
        /** Favorit: steht oben in der Liste. */
        public boolean fav;
        /** Farbe im Menü (Index in COLORS). */
        public int color;
        /** Taste zum Laden (-1 = keine). */
        public int key = -1;
        /** Beim Laden auch die gespeicherten Einstellungen übernehmen (sonst bleiben deine jetzigen). */
        public boolean withSettings;
        /** Wie oft geladen / wann zuletzt (ms). */
        public int uses;
        public long lastUsed;
        public final long created;

        public Profile(String name, List<String> modules, Map<String, Map<String, String>> settings, boolean builtIn) {
            this(name, modules, settings, builtIn, System.currentTimeMillis());
        }

        public Profile(String name, List<String> modules, Map<String, Map<String, String>> settings, boolean builtIn, long created) {
            this.name = name;
            this.modules = new ArrayList<>(modules);
            this.settings = new LinkedHashMap<>(settings);
            this.builtIn = builtIn;
            this.created = created;
        }

        public String name() { return name; }
        public List<String> modules() { return modules; }
        public Map<String, Map<String, String>> settings() { return settings; }
        public boolean builtIn() { return builtIn; }
    }

    /** Farben für Profile im Menü. */
    public static final int[] COLORS = {0xFF8B5CF6, 0xFFEF4444, 0xFF22C55E, 0xFF3B82F6, 0xFFF59E0B, 0xFFEC4899, 0xFF14B8A6, 0xFFA3A3A3};
    public static final String[] COLOR_NAMES = {"Lila", "Rot", "Grün", "Blau", "Gelb", "Pink", "Türkis", "Grau"};

    private static final Map<String, Profile> ALL = new LinkedHashMap<>();
    /** Gerade aktives Profil (oder null). */
    public static String active;
    private static final Set<String> turnedOn = new LinkedHashSet<>();
    private static final Map<String, Map<String, String>> oldSettings = new HashMap<>();


    private static int builtInColor;

    private static void builtIn(String name, String... mods) {
        Profile p = new Profile(name, List.of(mods), Map.of(), true, 0);
        p.color = 1 + (builtInColor++ % (COLORS.length - 1));
        ALL.put(key(name), p);
    }

    private static String key(String n) { return n.toLowerCase(Locale.ROOT); }

    public static List<Profile> all() { return new ArrayList<>(ALL.values()); }

    public static Profile get(String name) { return name == null ? null : ALL.get(key(name)); }

    public static boolean isActive(Profile p) { return active != null && key(active).equals(key(p.name())); }

    /** Profil an/aus. */
    public static void toggle(String name) {
        Profile p = get(name);
        if (p == null) { Chat.error("Kein Profil \"" + name + "\". Alle: ///profil"); return; }
        if (isActive(p)) { off(true); return; }
        if (active != null) off(false);
        ModuleManager mm = TeizenClient.modules();
        turnedOn.clear();
        oldSettings.clear();
        int n = 0;
        for (String mn : p.modules()) {
            Module m = mm.byName(mn);
            if (m == null || !ModuleManager.shown(m)) continue;
            Map<String, String> want = p.settings().get(m.name);
            if (want != null) {
                Map<String, String> old = new HashMap<>();
                for (Map.Entry<String, String> e : want.entrySet()) {
                    Setting s = m.setting(e.getKey());
                    if (s == null) continue;
                    old.put(e.getKey(), value(s));
                    set(s, e.getValue());
                }
                oldSettings.put(m.name, old);
            }
            if (!m.isEnabled()) {
                m.setEnabled(true);
                if (m.isEnabled()) { turnedOn.add(m.name); n++; }
            }
        }
        active = p.name();
        Config.save();
        Chat.ok("Profil §f" + p.name() + "§a an – " + n + " Cheats dazu eingeschaltet.");
    }

    /** Einstellungen, die ein An/Aus-Profil geändert hat, wieder zurücksetzen. */
    private static void restoreOldSettings(ModuleManager mm) {
        for (Map.Entry<String, Map<String, String>> e : oldSettings.entrySet()) {
            Module m = mm.byName(e.getKey());
            if (m == null) continue;
            for (Map.Entry<String, String> s : e.getValue().entrySet()) {
                Setting st = m.setting(s.getKey());
                if (st != null) set(st, s.getValue());
            }
        }
    }

    /** Aktives Profil aus: eingeschaltete Cheats aus, alte Einstellungen zurück. */
    public static void off(boolean say) {
        if (active == null) { if (say) Chat.info("Kein Profil an."); return; }
        ModuleManager mm = TeizenClient.modules();
        for (String mn : turnedOn) {
            Module m = mm.byName(mn);
            if (m != null && m.isEnabled()) m.setEnabled(false);
        }
        for (Map.Entry<String, Map<String, String>> e : oldSettings.entrySet()) {
            Module m = mm.byName(e.getKey());
            if (m == null) continue;
            for (Map.Entry<String, String> s : e.getValue().entrySet()) {
                Setting st = m.setting(s.getKey());
                if (st != null) set(st, s.getValue());
            }
        }
        String was = active;
        active = null;
        turnedOn.clear();
        oldSettings.clear();
        Config.save();
        if (say) Chat.ok("Profil §f" + was + "§a aus.");
    }

    /** Eigenes Profil aus den gerade eingeschalteten Cheats (mit Einstellungen) speichern. */
    public static boolean save(String name) { return save(name, false); }

    /** @param allowEmpty auch ohne eingeschaltete Cheats speichern (leeres Profil, Cheats dann im Menü anklicken) */
    public static boolean save(String name, boolean allowEmpty) {
        if (!validName(name)) {
            Chat.error("Name: nur Buchstaben/Zahlen/Leerzeichen, höchstens 24 Zeichen, z.B. ///profil speichern mein_pvp");
            return false;
        }
        Profile old = get(name);
        if (old != null && old.builtIn()) { Chat.error("\"" + old.name() + "\" ist ein fertiges Profil – nimm einen anderen Namen."); return false; }
        List<String> mods = new ArrayList<>();
        Map<String, Map<String, String>> settings = new LinkedHashMap<>();
        for (Module m : TeizenClient.modules().all()) {
            if (!m.isEnabled() || m instanceof dev.teizen.client.modules.PanicButton) continue;
            mods.add(m.name);
            Map<String, String> s = new LinkedHashMap<>();
            for (Map.Entry<String, Setting> e : m.settings.entrySet()) {
                if (e.getValue().type == Setting.Type.ACTION) continue;
                s.put(e.getKey(), value(e.getValue()));
            }
            if (!s.isEmpty()) settings.put(m.name, s);
        }
        if (mods.isEmpty() && !allowEmpty) { Chat.error("Es ist gerade kein Cheat an. Erst die Cheats einschalten, dann speichern."); return false; }
        Profile np = new Profile(name, mods, settings, false);
        if (old != null) { np.fav = old.fav; np.color = old.color; np.key = old.key; np.withSettings = old.withSettings; np.uses = old.uses; np.lastUsed = old.lastUsed; }
        else np.color = ALL.size() % COLORS.length;
        ALL.put(key(name), np);
        Config.save();
        Chat.ok("Profil §f" + name + "§a gespeichert (" + mods.size() + " Cheats): §7" + String.join(", ", mods));
        return true;
    }

    public static boolean validName(String name) {
        return name != null && !name.isBlank() && name.trim().length() <= 24 && name.matches("[A-Za-z0-9_äöüÄÖÜß \\-]+");
    }

    /** Freier Name wie "Profil 3". */
    public static String freeName(String base) {
        if (get(base) == null) return base;
        for (int i = 2; ; i++) if (get(base + " " + i) == null) return base + " " + i;
    }

    // ------------------------------------------------------------ Laden-Menü (genau diese Cheats)

    /** Vorheriger Zustand für "Rückgängig": welche Cheats an waren. */
    private static List<String> undoState;
    private static String undoActive;
    /** Einstellungen von vor dem Laden (nur wenn das Profil "mit Einstellungen" geladen wurde) – für "Rückgängig". */
    private static Map<String, Map<String, String>> undoSettings;

    /** Wird vom Laden nie ausgeschaltet. */
    private static boolean keep(Module m) {
        return m instanceof dev.teizen.client.modules.PanicButton || !ModuleManager.shown(m);
    }

    /**
     * Profil laden: GENAU seine Cheats sind danach an, alle anderen aus. Einstellungen bleiben, wie sie sind –
     * außer beim Profil ist "mit Einstellungen" an. Nochmal laden (wenn aktiv) = zurück wie vorher.
     */
    public static void load(String name) {
        Profile p = get(name);
        if (p == null) { Chat.error("Kein Profil \"" + name + "\"."); return; }
        if (isActive(p) && undoState != null) { undo(); return; }
        ModuleManager mm = TeizenClient.modules();
        List<String> before = new ArrayList<>();
        for (Module m : mm.all()) if (m.isEnabled()) before.add(m.name);
        String beforeActive = active;
        restoreOldSettings(mm); // war vorher ein An/Aus-Profil aktiv: dessen geänderte Einstellungen zurück, nicht hängen lassen
        turnedOn.clear();
        oldSettings.clear();
        Map<String, Map<String, String>> savedSettings = new HashMap<>();
        Set<String> want = new LinkedHashSet<>();
        for (String mn : p.modules()) { Module m = mm.byName(mn); if (m != null) want.add(m.name); }
        int off = 0, on = 0;
        for (Module m : mm.all()) {
            if (m.isEnabled() && !want.contains(m.name) && !keep(m)) { m.setEnabled(false); off++; }
        }
        for (String mn : want) {
            Module m = mm.byName(mn);
            if (m == null || !ModuleManager.shown(m)) continue;
            if (p.withSettings) {
                Map<String, String> st = p.settings().get(m.name);
                if (st != null) {
                    Map<String, String> old = new HashMap<>();
                    for (Map.Entry<String, String> e : st.entrySet()) {
                        Setting s = m.setting(e.getKey());
                        if (s == null) continue;
                        old.put(e.getKey(), value(s));
                        set(s, e.getValue());
                    }
                    if (!old.isEmpty()) savedSettings.put(m.name, old);
                }
            }
            if (!m.isEnabled()) { m.setEnabled(true); if (m.isEnabled()) on++; }
        }
        int nowOn = 0;
        for (String mn : want) { Module m = mm.byName(mn); if (m != null && m.isEnabled()) nowOn++; }
        int missing = want.size() - nowOn;
        undoState = before;
        undoActive = beforeActive;
        undoSettings = savedSettings.isEmpty() ? null : savedSettings;
        active = p.name();
        p.uses++;
        p.lastUsed = System.currentTimeMillis();
        Config.save();
        Chat.ok("Profil §f" + p.name() + "§a geladen – " + nowOn + " Cheats an" + (off > 0 ? ", " + off + " andere aus" : "") + (missing > 0 ? ", " + missing + " nicht verfügbar" : "") + (p.withSettings ? " (mit Einstellungen)" : "") + ".");
    }

    public static boolean canUndo() { return undoState != null; }

    /** Zurück zu den Cheats von vor dem letzten Laden. */
    public static void undo() {
        if (undoState == null) { Chat.info("Nichts zum Rückgängig machen."); return; }
        ModuleManager mm = TeizenClient.modules();
        Set<String> want = new LinkedHashSet<>(undoState);
        for (Module m : mm.all()) if (m.isEnabled() && !want.contains(m.name) && !keep(m)) m.setEnabled(false);
        for (String mn : want) { Module m = mm.byName(mn); if (m != null && !m.isEnabled()) m.setEnabled(true); }
        boolean settingsBack = undoSettings != null;
        if (undoSettings != null) {
            for (Map.Entry<String, Map<String, String>> e : undoSettings.entrySet()) {
                Module m = mm.byName(e.getKey());
                if (m == null) continue;
                for (Map.Entry<String, String> v : e.getValue().entrySet()) { Setting st = m.setting(v.getKey()); if (st != null) set(st, v.getValue()); }
            }
        }
        active = undoActive;
        undoState = null;
        undoActive = null;
        undoSettings = null;
        Config.save();
        Chat.ok("Rückgängig – Cheats" + (settingsBack ? " und Einstellungen" : "") + " wie vorher.");
    }

    /** Alle Cheats aus (außer Notaus). */
    public static int allOff() {
        ModuleManager mm = TeizenClient.modules();
        List<String> before = new ArrayList<>();
        int n = 0;
        for (Module m : mm.all()) {
            if (!m.isEnabled()) continue;
            before.add(m.name);
            if (!keep(m)) { m.setEnabled(false); n++; }
        }
        undoState = before;
        undoActive = active;
        undoSettings = null;
        active = null;
        Config.save();
        return n;
    }

    public static boolean rename(String oldName, String newName) {
        Profile p = get(oldName);
        if (p == null || p.builtIn()) { Chat.error("Fertige Profile kann man nicht umbenennen – erst kopieren."); return false; }
        newName = newName == null ? "" : newName.trim();
        if (!validName(newName)) { Chat.error("Name: nur Buchstaben/Zahlen/Leerzeichen, höchstens 24 Zeichen."); return false; }
        Profile other = get(newName);
        if (other != null && other != p) { Chat.error("\"" + other.name() + "\" gibt es schon."); return false; }
        boolean wasActive = isActive(p);
        ALL.remove(key(p.name()));
        p.name = newName;
        ALL.put(key(newName), p);
        if (wasActive) active = newName;
        Config.save();
        return true;
    }

    /** Kopie (auch von fertigen Profilen) – die kann man dann ändern. */
    public static Profile duplicate(String name) {
        Profile p = get(name);
        if (p == null) return null;
        String nn = freeName(p.name() + " Kopie");
        if (nn.length() > 24) nn = freeName("Kopie");
        Profile c = new Profile(nn, p.modules(), deepCopy(p.settings()), false);
        c.color = p.color; c.withSettings = p.withSettings;
        ALL.put(key(nn), c);
        Config.save();
        return c;
    }

    private static Map<String, Map<String, String>> deepCopy(Map<String, Map<String, String>> in) {
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, String>> e : in.entrySet()) out.put(e.getKey(), new LinkedHashMap<>(e.getValue()));
        return out;
    }

    /** Jetzt eingeschaltete Cheats als neues Profil (Name automatisch). */
    public static Profile saveCurrentNew() {
        String n = freeName("Profil " + (ownCount() + 1));
        return save(n, true) ? get(n) : null;
    }

    /** Profil mit den jetzt eingeschalteten Cheats überschreiben (Name, Farbe, Taste bleiben). */
    public static boolean overwrite(String name) {
        Profile p = get(name);
        if (p == null || p.builtIn()) { Chat.error("Fertige Profile kann man nicht überschreiben – erst kopieren."); return false; }
        return save(p.name());
    }

    /** Einen Cheat ins Profil rein oder raus. */
    public static void toggleModule(Profile p, String module) {
        if (p == null || p.builtIn()) return;
        if (p.modules().removeIf(m -> m.equalsIgnoreCase(module))) p.settings().remove(module);
        else {
            p.modules().add(module);
            Module m = TeizenClient.modules().byName(module);
            if (m != null) {
                Map<String, String> s = new LinkedHashMap<>();
                for (Map.Entry<String, Setting> e : m.settings.entrySet()) if (e.getValue().type != Setting.Type.ACTION) s.put(e.getKey(), value(e.getValue()));
                if (!s.isEmpty()) p.settings().put(m.name, s);
            }
        }
        Config.save();
    }

    /** Alle Cheats, die gerade an sind, ins Profil dazunehmen (die anderen bleiben drin). */
    public static int addCurrent(Profile p) {
        if (p == null || p.builtIn()) return 0;
        int n = 0;
        for (Module m : TeizenClient.modules().all()) {
            if (!m.isEnabled() || keep(m)) continue;
            boolean in = false;
            for (String s : p.modules()) if (s.equalsIgnoreCase(m.name)) { in = true; break; }
            if (!in) { toggleModule(p, m.name); n++; }
        }
        return n;
    }

    public static int ownCount() { int n = 0; for (Profile p : ALL.values()) if (!p.builtIn()) n++; return n; }

    /** Reihenfolge fürs Menü: Favoriten, dann eigene (zuletzt benutzt zuerst), dann fertige. */
    public static List<Profile> sorted() {
        List<Profile> l = all();
        l.sort((a, b) -> {
            if (a.fav != b.fav) return a.fav ? -1 : 1;
            if (a.builtIn() != b.builtIn()) return a.builtIn() ? 1 : -1;
            return Long.compare(b.lastUsed == 0 ? b.created : b.lastUsed, a.lastUsed == 0 ? a.created : a.lastUsed);
        });
        return l;
    }

    /** Profil als Text (zum Teilen über die Zwischenablage). */
    public static String export(Profile p) {
        JsonObject o = one(p);
        return "TEIZEN-PROFIL:" + java.util.Base64.getEncoder().encodeToString(o.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** Profil aus Text (Zwischenablage). */
    public static Profile importText(String text) {
        if (text == null) return null;
        text = text.trim();
        if (!text.startsWith("TEIZEN-PROFIL:")) return null;
        try {
            String json = new String(java.util.Base64.getDecoder().decode(text.substring(14)), java.nio.charset.StandardCharsets.UTF_8);
            JsonObject o = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
            Profile p = parse(o);
            String nn = freeName(validName(p.name()) ? p.name() : "Import");
            // Unbekannte Cheat-Namen (Tippfehler, anderer Client) nicht übernehmen
            ModuleManager mm = TeizenClient.modules();
            List<String> known = new ArrayList<>();
            Map<String, Map<String, String>> knownSet = new LinkedHashMap<>();
            for (String mn : p.modules()) {
                Module m = mm.byName(mn);
                if (m == null) continue;
                known.add(m.name);
                Map<String, String> st = p.settings().get(mn);
                if (st != null) knownSet.put(m.name, st);
            }
            Profile c = new Profile(nn, known, knownSet, false);
            c.color = p.color; c.withSettings = p.withSettings;
            ALL.put(key(nn), c);
            Config.save();
            int dropped = p.modules().size() - known.size();
            if (dropped > 0) Chat.info("Import: " + dropped + " unbekannte(r) Cheat(s) ignoriert.");
            return c;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Taste gedrückt: passendes Profil laden. */
    public static boolean keyPressed(int key) {
        for (Profile p : ALL.values()) if (p.key == key && key >= 0) { load(p.name()); return true; }
        return false;
    }

    public static boolean delete(String name) {
        Profile p = get(name);
        if (p == null) { Chat.error("Kein Profil \"" + name + "\"."); return false; }
        if (p.builtIn()) { Chat.error("Fertige Profile kann man nicht löschen."); return false; }
        if (isActive(p)) off(false);
        ALL.remove(key(p.name()));
        Config.save();
        Chat.ok("Profil §f" + p.name() + "§a gelöscht.");
        return true;
    }

    public static void list() {
        StringBuilder sb = new StringBuilder("§7Profile: ");
        for (Profile p : ALL.values()) sb.append(isActive(p) ? "§a§l" : (p.builtIn() ? "§f" : "§d")).append(p.name()).append("§7, ");
        Chat.info(sb.substring(0, sb.length() - 2));
        Chat.info("§d///profil <Name> §7an/aus · §d///profil speichern <Name> §7(jetzige Cheats) · §d///profil loeschen <Name> §7· §d///profil aus");
    }

    private static String value(Setting s) {
        return switch (s.type) {
            case NUMBER -> Double.toString(s.num());
            case BOOL -> Boolean.toString(s.on());
            default -> s.str();
        };
    }

    private static void set(Setting s, String v) {
        try {
            switch (s.type) {
                case NUMBER -> s.setNumber(Double.parseDouble(v));
                case BOOL -> s.setBool(Boolean.parseBoolean(v));
                case ACTION -> { }
                default -> s.setText(v);
            }
        } catch (RuntimeException ignored) {}
    }

    // ------------------------------------------------------------ Config

    public static JsonObject toJson() {
        JsonObject root = new JsonObject();
        JsonObject own = new JsonObject();
        JsonObject marks = new JsonObject();
        for (Profile p : ALL.values()) {
            if (p.builtIn()) {
                if (p.fav || p.key >= 0 || p.uses > 0) {
                    JsonObject m = new JsonObject();
                    m.addProperty("fav", p.fav); m.addProperty("taste", p.key); m.addProperty("benutzt", p.uses); m.addProperty("zuletzt", p.lastUsed);
                    marks.add(key(p.name()), m);
                }
                continue;
            }
            own.add(key(p.name()), one(p));
        }
        root.add("eigene", own);
        root.add("fertig", marks);
        return root;
    }

    private static JsonObject one(Profile p) {
        JsonObject o = new JsonObject();
        o.addProperty("name", p.name());
        JsonArray mods = new JsonArray();
        for (String m : p.modules()) mods.add(m);
        o.add("cheats", mods);
        JsonObject set = new JsonObject();
        for (Map.Entry<String, Map<String, String>> e : p.settings().entrySet()) {
            JsonObject s = new JsonObject();
            for (Map.Entry<String, String> v : e.getValue().entrySet()) s.addProperty(v.getKey(), v.getValue());
            set.add(e.getKey(), s);
        }
        o.add("einstellungen", set);
        o.addProperty("fav", p.fav);
        o.addProperty("farbe", p.color);
        o.addProperty("taste", p.key);
        o.addProperty("mitEinstellungen", p.withSettings);
        o.addProperty("benutzt", p.uses);
        o.addProperty("zuletzt", p.lastUsed);
        o.addProperty("erstellt", p.created);
        return o;
    }

    private static Profile parse(JsonObject o) {
        String name = o.get("name").getAsString();
        List<String> mods = new ArrayList<>();
        for (JsonElement m : o.getAsJsonArray("cheats")) mods.add(m.getAsString());
        Map<String, Map<String, String>> settings = new LinkedHashMap<>();
        if (o.has("einstellungen")) {
            for (Map.Entry<String, JsonElement> s : o.getAsJsonObject("einstellungen").entrySet()) {
                Map<String, String> v = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> x : s.getValue().getAsJsonObject().entrySet()) v.put(x.getKey(), x.getValue().getAsString());
                settings.put(s.getKey(), v);
            }
        }
        Profile p = new Profile(name, mods, settings, false, o.has("erstellt") ? o.get("erstellt").getAsLong() : System.currentTimeMillis());
        if (o.has("fav")) p.fav = o.get("fav").getAsBoolean();
        if (o.has("farbe")) p.color = Math.floorMod(o.get("farbe").getAsInt(), COLORS.length);
        if (o.has("taste")) p.key = o.get("taste").getAsInt();
        if (o.has("mitEinstellungen")) p.withSettings = o.get("mitEinstellungen").getAsBoolean();
        if (o.has("benutzt")) p.uses = o.get("benutzt").getAsInt();
        if (o.has("zuletzt")) p.lastUsed = o.get("zuletzt").getAsLong();
        return p;
    }

    public static void fromJson(JsonObject root) {
        if (root == null) return;
        if (root.has("eigene")) for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("eigene").entrySet()) {
            try {
                Profile p = parse(e.getValue().getAsJsonObject());
                if (get(p.name()) != null && get(p.name()).builtIn()) continue;
                ALL.put(key(p.name()), p);
            } catch (RuntimeException ex) {
                TeizenClient.LOG.warn("Profil konnte nicht geladen werden: " + e.getKey(), ex);
            }
        }
        if (root.has("fertig")) for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("fertig").entrySet()) {
            try {
                Profile p = ALL.get(e.getKey());
                if (p == null || !p.builtIn()) continue;
                JsonObject m = e.getValue().getAsJsonObject();
                p.fav = m.has("fav") && m.get("fav").getAsBoolean();
                if (m.has("taste")) p.key = m.get("taste").getAsInt();
                if (m.has("benutzt")) p.uses = m.get("benutzt").getAsInt();
                if (m.has("zuletzt")) p.lastUsed = m.get("zuletzt").getAsLong();
            } catch (RuntimeException ignored) {}
        }
    }

}
