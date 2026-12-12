package dev.teizen.client.compat;

import dev.teizen.client.TeizenClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Seed-Karten verbinden:
 * - SeedMapper (Mod, Karte im Spiel: /sm:seedmap)
 * - Seed Atlas for Xaero's World Map (Strukturen direkt auf Xaero's Weltkarte)
 * - sonst Chunkbase Seed Map im Browser.
 * Der Seed wird automatisch an die Mods übergeben.
 */
public final class SeedMapCompat {
    private static final Minecraft mc = Minecraft.getInstance();
    /** Welcher Seed zuletzt an die Mods gegeben wurde. */
    private static Long givenSeedMapper, givenAtlas;
    /** Für den Selbsttest: zuletzt gebaute Chunkbase-Adresse. */
    public static String lastUrl = "";

    private SeedMapCompat() {}

    public static boolean seedMapper() { return FabricLoader.getInstance().isModLoaded("seedmapper"); }

    public static boolean seedAtlas() { return FabricLoader.getInstance().isModLoaded("seedatlas_xaero"); }

    /** Befehl eines Client-Mods ausführen (ohne "/"); Fabric fängt Client-Befehle beim Senden selbst ab. */
    public static boolean clientCommand(String command) {
        if (mc.player == null) return false;
        mc.player.connection.sendCommand(command);
        return true;
    }

    /**
     * Client-Befehl direkt ausführen (z.B. "sm:locate feature structure village").
     * @return null wenn er lief, sonst die Fehlermeldung (z.B. "Couldn't locate structure ...")
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static String runClientCommand(String command) {
        try {
            // Fabric API: neu "ClientCommands", alt "ClientCommandManager"
            com.mojang.brigadier.CommandDispatcher d = null;
            for (String cn : new String[]{"net.fabricmc.fabric.api.client.command.v2.ClientCommands",
                    "net.fabricmc.fabric.api.client.command.v2.ClientCommandManager"}) {
                try {
                    d = (com.mojang.brigadier.CommandDispatcher) Class.forName(cn).getMethod("getActiveDispatcher").invoke(null);
                    if (d != null) break;
                } catch (ClassNotFoundException | NoSuchMethodException ignored) {}
            }
            if (d == null || mc.getConnection() == null) return "Client-Befehle nicht bereit";
            Object src = dev.teizen.client.compat.Ui.suggestionSource(mc.getConnection());
            d.execute(command, src);
            return null;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return e.getRawMessage().getString();
        } catch (java.lang.reflect.InvocationTargetException e) {
            return String.valueOf(e.getCause());
        } catch (Throwable t) {
            return t.toString();
        }
    }

    /** Unsere Struktur-Namen -> Seed-Atlas-Markierungen. */
    private static String atlasMarker(String name) {
        return switch (name) {
            case "village" -> "VILLAGE";
            case "stronghold" -> "STRONGHOLD";
            case "fortress" -> "NETHER_FORTRESS";
            case "bastion" -> "BASTION";
            case "monument" -> "OCEAN_MONUMENT";
            case "mansion" -> "WOODLAND_MANSION";
            case "ancient_city" -> "ANCIENT_CITY";
            case "end_city" -> "END_CITY";
            case "trial_chambers" -> "TRIAL_CHAMBERS";
            case "desert_pyramid" -> "DESERT_PYRAMID";
            case "jungle_pyramid" -> "JUNGLE_TEMPLE";
            case "igloo" -> "IGLOO";
            case "swamp_hut" -> "SWAMP_HUT";
            case "pillager_outpost" -> "PILLAGER_OUTPOST";
            case "ruined_portal" -> "RUINED_PORTAL";
            case "shipwreck" -> "SHIPWRECK";
            case "ocean_ruin" -> "OCEAN_RUINS";
            case "mineshaft" -> "MINESHAFT";
            case "buried_treasure" -> "BURIED_TREASURE";
            case "trail_ruins" -> "TRAIL_RUINS";
            default -> null;
        };
    }

    /** Seed Atlas: Karten-Ebene und Struktur-Markierungen einschalten (die gewählten Strukturen auf jeden Fall). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean atlasShowStructures(java.util.List<String> selected) {
        if (!seedAtlas()) return false;
        try {
            Class<?> st = Class.forName("org.seedatlas.xaero.config.SeedAtlasClientState");
            st.getMethod("setLayerEnabled", boolean.class).invoke(null, true);
            st.getMethod("setStructuresEnabled", boolean.class).invoke(null, true);
            Class mt = Class.forName("org.seedatlas.xaero.config.MarkerType");
            Method setMarker = st.getMethod("setMarkerEnabled", String.class, boolean.class);
            for (String n : selected) {
                String e = atlasMarker(n);
                if (e == null) continue;
                Object m = Enum.valueOf(mt, e);
                String id = (String) mt.getMethod("id").invoke(m);
                setMarker.invoke(null, id, true);
            }
            return true;
        } catch (Throwable t) {
            TeizenClient.LOG.warn("Seed Atlas: Strukturen einschalten ging nicht", t);
            return false;
        }
    }

    /** Seed Atlas: Ebene, Strukturen und ALLE Markierungen (auch Festung/Stronghold) einschalten. @return Anzahl Markierungen */
    @SuppressWarnings({"rawtypes"})
    public static int atlasShowAll() {
        if (!seedAtlas()) return -1;
        try {
            Class<?> st = Class.forName("org.seedatlas.xaero.config.SeedAtlasClientState");
            st.getMethod("setLayerEnabled", boolean.class).invoke(null, true);
            st.getMethod("setStructuresEnabled", boolean.class).invoke(null, true);
            Class mt = Class.forName("org.seedatlas.xaero.config.MarkerType");
            Method setMarker = st.getMethod("setMarkerEnabled", String.class, boolean.class);
            int n = 0;
            for (Object m : mt.getEnumConstants()) {
                setMarker.invoke(null, (String) mt.getMethod("id").invoke(m), true);
                n++;
            }
            return n;
        } catch (Throwable t) {
            TeizenClient.LOG.warn("Seed Atlas: alle Markierungen einschalten ging nicht", t);
            return -1;
        }
    }

    // ------------------------------------------------------------ Einstellungen von Seed Atlas merken

    /** Gemerkter Zustand: layer, structures und je Markierung an/aus (wird in der Teizen-Config gespeichert). */
    public static Boolean savedLayer, savedStructures;
    public static final java.util.Map<String, Boolean> savedMarkers = new java.util.LinkedHashMap<>();
    /** Weitere Einstellungen von Seed Atlas (Deckkraft, Markergröße, Gelände-Stil …): Name -> Boolean/Integer. */
    public static final java.util.Map<String, Object> savedOther = new java.util.LinkedHashMap<>();
    /** getter -> setter in SeedAtlasClientState (gleicher Name mit set…). */
    private static final String[] OTHER = {"opacity", "markerSize", "terrainStyle", "overlayExplored", "biomeHighlightEnabled",
            "biomeResolution", "workerThreads", "prefetchRadius", "largeBiomes", "overworldY", "netherY", "endY"};
    public static boolean hasSaved() { return savedLayer != null || savedStructures != null || !savedMarkers.isEmpty(); }
    /** Erst merken, wenn nach dem Betreten wiederhergestellt wurde (sonst merkt man sich den zurückgesetzten Stand). */
    private static long restoredAt = -1;
    /** Für Selbsttest/Fehlersuche: wie der Zustand gelesen wird. */
    public static String stateApi = "";

    private static Object atlasConfig() throws Exception {
        Class<?> st = Class.forName("org.seedatlas.xaero.config.SeedAtlasClientState");
        return st.getMethod("config").invoke(null);
    }

    private static Object call0(Object o, String name) {
        try { var m = o.getClass().getMethod(name); m.setAccessible(true); return m.invoke(o); } catch (Throwable t) { return null; }
    }

    /** Ist diese Markierung an? null = nicht lesbar. */
    private static Boolean markerOn(Object cfg, String id) {
        Class<?> st;
        try { st = Class.forName("org.seedatlas.xaero.config.SeedAtlasClientState"); } catch (Throwable t) { return null; }
        for (String n : new String[]{"isMarkerEnabled", "markerEnabled", "getMarkerEnabled"}) {
            try { Object r = st.getMethod(n, String.class).invoke(null, id); if (r instanceof Boolean b) { stateApi = "State." + n; return b; } } catch (Throwable ignored) {}
            try { Object r = cfg.getClass().getMethod(n, String.class).invoke(cfg, id); if (r instanceof Boolean b) { stateApi = "Config." + n; return b; } } catch (Throwable ignored) {}
        }
        // eine Liste/Map der Markierungen in der Config
        for (var m : cfg.getClass().getMethods()) {
            if (m.getParameterCount() != 0 || !m.getName().toLowerCase(java.util.Locale.ROOT).contains("marker")) continue;
            try {
                Object v = m.invoke(cfg);
                if (v instanceof java.util.Map<?, ?> map) {
                    Object b = map.get(id);
                    if (b instanceof Boolean bb) { stateApi = "Config." + m.getName() + "(Map)"; return bb; }
                    for (var e : map.entrySet()) if (String.valueOf(e.getKey()).equalsIgnoreCase(id) && e.getValue() instanceof Boolean bb) { stateApi = "Config." + m.getName() + "(Map)"; return bb; }
                    stateApi = "Config." + m.getName() + "(Map, fehlt=an)";
                    return !map.containsKey(id) || !(map.get(id) instanceof Boolean) || (Boolean) map.get(id);
                }
                if (v instanceof java.util.Collection<?> c) {
                    boolean has = false;
                    for (Object o : c) if (String.valueOf(o).equalsIgnoreCase(id) || (o instanceof Enum<?> en && en.name().equalsIgnoreCase(id))) has = true;
                    boolean disabled = m.getName().toLowerCase(java.util.Locale.ROOT).contains("disabled") || m.getName().toLowerCase(java.util.Locale.ROOT).contains("hidden");
                    stateApi = "Config." + m.getName() + "(Liste" + (disabled ? ", aus" : "") + ")";
                    return disabled != has;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    @SuppressWarnings({"rawtypes"})
    private static java.util.List<String> markerIds() {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            Class mt = Class.forName("org.seedatlas.xaero.config.MarkerType");
            for (Object m : mt.getEnumConstants()) out.add((String) mt.getMethod("id").invoke(m));
        } catch (Throwable ignored) {}
        return out;
    }

    /** Selbsttest: Markierung lesen / setzen, Methoden der Config auflisten. */
    public static Boolean atlasMarkerOn(String id) { try { return markerOn(atlasConfig(), id); } catch (Throwable t) { return null; } }
    public static void atlasSetMarker(String id, boolean on) {
        try { Class.forName("org.seedatlas.xaero.config.SeedAtlasClientState").getMethod("setMarkerEnabled", String.class, boolean.class).invoke(null, id, on); } catch (Throwable ignored) {}
    }
    public static Object atlasGet(String name) { try { return call0(atlasConfig(), name); } catch (Throwable t) { return null; } }
    public static void atlasSet(String name, Object v) {
        try {
            Class<?> st = Class.forName("org.seedatlas.xaero.config.SeedAtlasClientState");
            String set = "set" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
            if (v instanceof Boolean b) st.getMethod(set, boolean.class).invoke(null, b); else st.getMethod(set, int.class).invoke(null, ((Number) v).intValue());
        } catch (Throwable ignored) {}
    }
    public static String atlasFirstMarker() { var l = markerIds(); return l.isEmpty() ? null : l.get(l.size() > 3 ? 3 : 0); }
    public static String atlasConfigMethods() {
        try {
            Object cfg = atlasConfig();
            StringBuilder b = new StringBuilder(cfg.getClass().getName() + ":");
            for (var m : cfg.getClass().getMethods()) if (m.getDeclaringClass() == cfg.getClass()) b.append(' ').append(m.getName()).append('/').append(m.getParameterCount()).append("->").append(m.getReturnType().getSimpleName());
            return b.toString();
        } catch (Throwable t) { return "keine Config: " + t; }
    }

    /** Aktuellen Zustand von Seed Atlas merken. @return true wenn sich etwas geändert hat */
    public static boolean atlasSnapshot() {
        if (!seedAtlas()) return false;
        try {
            Object cfg = atlasConfig();
            Boolean layer = (Boolean) call0(cfg, "layerEnabled"), str = (Boolean) call0(cfg, "structuresEnabled");
            java.util.Map<String, Boolean> mk = new java.util.LinkedHashMap<>();
            for (String id : markerIds()) { Boolean b = markerOn(cfg, id); if (b != null) mk.put(id, b); }
            java.util.Map<String, Object> ot = new java.util.LinkedHashMap<>();
            for (String n : OTHER) { Object v = call0(cfg, n); if (v instanceof Boolean || v instanceof Integer) ot.put(n, v); }
            boolean changed = !java.util.Objects.equals(layer, savedLayer) || !java.util.Objects.equals(str, savedStructures) || !mk.equals(savedMarkers) || !ot.equals(savedOther);
            if (changed) {
                savedLayer = layer;
                savedStructures = str;
                savedMarkers.clear();
                savedMarkers.putAll(mk);
                savedOther.clear();
                savedOther.putAll(ot);
            }
            return changed;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Gemerkten Zustand wieder einstellen. @return Anzahl gesetzter Markierungen, -1 = nichts gemerkt */
    public static int atlasRestore() {
        if (!seedAtlas() || (savedLayer == null && savedStructures == null && savedMarkers.isEmpty())) return -1;
        try {
            Class<?> st = Class.forName("org.seedatlas.xaero.config.SeedAtlasClientState");
            if (savedLayer != null) st.getMethod("setLayerEnabled", boolean.class).invoke(null, savedLayer);
            if (savedStructures != null) st.getMethod("setStructuresEnabled", boolean.class).invoke(null, savedStructures);
            Method setMarker = st.getMethod("setMarkerEnabled", String.class, boolean.class);
            int n = 0;
            for (var e : savedMarkers.entrySet()) { setMarker.invoke(null, e.getKey(), e.getValue()); n++; }
            Object cfg = atlasConfig();
            for (var e : savedOther.entrySet()) {
                try {
                    Object now = call0(cfg, e.getKey());
                    if (java.util.Objects.equals(now, e.getValue())) continue; // nur setzen, was abweicht
                    String set = "set" + Character.toUpperCase(e.getKey().charAt(0)) + e.getKey().substring(1);
                    if (e.getValue() instanceof Boolean b) st.getMethod(set, boolean.class).invoke(null, b);
                    else st.getMethod(set, int.class).invoke(null, ((Number) e.getValue()).intValue());
                } catch (Throwable ignored) {}
            }
            return n;
        } catch (Throwable t) {
            TeizenClient.LOG.warn("Seed Atlas: Einstellungen wiederherstellen ging nicht", t);
            return -1;
        }
    }

    /** Jede Sekunde: Änderungen, die du in Seed Atlas machst, merken (erst ein paar Sekunden nach dem Wiederherstellen). */
    private static String watchWorld;
    public static void atlasWatch() {
        if (!seedAtlas() || mc.player == null) return;
        // jede Welt/Server: erst deinen gemerkten Stand einstellen, dann Änderungen mitschreiben – auch ohne bekannten Seed
        String w = dev.teizen.client.core.Seed.worldKey();
        if (!w.equals(watchWorld)) {
            watchWorld = w;
            atlasRestore();
            restoredAt = System.currentTimeMillis();
            return;
        }
        if (System.currentTimeMillis() - restoredAt < 4000) return;
        if (atlasSnapshot()) dev.teizen.client.core.Config.save();
    }

    private static String autoWorld;
    /** Für Selbsttest/Meldung: was die automatische Übergabe zuletzt gemacht hat. */
    public static String autoInfo = "";

    /**
     * Läuft jede Sekunde: ist der Seed dieser Welt bekannt (eigene Welt immer), bekommt Seed Atlas ihn von selbst
     * und zeigt alle Strukturen – auch ohne dass der StructureFinder an ist.
     */
    public static void autoAtlas() {
        if (!seedAtlas() || mc.player == null) return;
        String w = dev.teizen.client.core.Seed.worldKey();
        if (w.equals(autoWorld)) return;
        // nur wenn der Seed ohne Nachfragen zu haben ist (eigene Welt oder schon bekannt) – kein /seed auf Servern
        if (mc.getSingleplayerServer() == null && dev.teizen.client.core.Seed.known() == null) return;
        autoWorld = w;
        dev.teizen.client.core.Seed.fetch(sd -> {
            if (sd == null) { autoWorld = null; return; }
            if (clientCommand("seedatlas seed " + sd)) givenAtlas = sd;
            // deine eigenen Einstellungen wiederherstellen; nur beim allerersten Mal (noch nichts gemerkt) alles an
            int n = atlasRestore();
            String how = "deine Einstellungen (" + n + " Markierungen)";
            if (n < 0) { n = atlasShowAll(); how = n + " Markierungen an (erstes Mal)"; atlasSnapshot(); dev.teizen.client.core.Config.save(); }
            restoredAt = System.currentTimeMillis();
            autoInfo = "Seed " + sd + ", " + how;
            TeizenClient.LOG.info("Seed Atlas automatisch: " + autoInfo);
        });
    }

    /** Sind bei Seed Atlas die Strukturen an? (Selbsttest) */
    public static boolean atlasStructuresOn() {
        try {
            Class<?> st = Class.forName("org.seedatlas.xaero.config.SeedAtlasClientState");
            Object cfg = st.getMethod("config").invoke(null);
            return (Boolean) cfg.getClass().getMethod("structuresEnabled").invoke(cfg);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Xaero's Weltkarte öffnen (wie ein Druck auf ihre Taste). @return true wenn die Taste gefunden wurde */
    public static boolean openXaeroWorldMap() {
        try {
            for (net.minecraft.client.KeyMapping k : mc.options.keyMappings) {
                String n = k.getName().toLowerCase(Locale.ROOT);
                if (n.contains("xaero") && n.contains("map") && !n.contains("minimap") && (n.contains("open") || n.endsWith("world_map") || n.endsWith("worldmap"))) {
                    java.lang.reflect.Field f = net.minecraft.client.KeyMapping.class.getDeclaredField("clickCount");
                    f.setAccessible(true);
                    f.setInt(k, f.getInt(k) + 1);
                    TeizenClient.LOG.info("Xaero-Weltkarte über Taste " + k.getName() + " geöffnet");
                    return true;
                }
            }
        } catch (Throwable t) {
            TeizenClient.LOG.warn("Xaero-Weltkarte öffnen ging nicht", t);
        }
        return false;
    }

    /** Namen aller Xaero-Tasten (Selbsttest-Log). */
    public static String xaeroKeys() {
        StringBuilder sb = new StringBuilder();
        for (net.minecraft.client.KeyMapping k : mc.options.keyMappings) if (k.getName().toLowerCase(Locale.ROOT).contains("xaero")) sb.append(k.getName()).append(' ');
        return sb.toString();
    }

    /** Seed an alle installierten Karten-Mods geben (nur wenn er sich geändert hat, außer force). */
    public static void giveSeed(long seed, boolean force) {
        giveSeed(seed, force, java.util.List.of());
    }

    /** Seed geben; bei Seed Atlas auch gleich die Strukturen einschalten. */
    public static void giveSeed(long seed, boolean force, java.util.List<String> structures) {
        if (seedMapper() && (force || givenSeedMapper == null || givenSeedMapper != seed)) {
            if (clientCommand("sm:config Seed set " + seed)) givenSeedMapper = seed;
        }
        if (seedAtlas() && (force || givenAtlas == null || givenAtlas != seed)) {
            if (clientCommand("seedatlas seed " + seed)) givenAtlas = seed;
        }
        // nur solange du noch nichts eingestellt hast – danach bleiben deine Seed-Atlas-Einstellungen, wie sie sind
        if (seedAtlas() && !hasSaved()) atlasShowStructures(structures);
    }

    public static Long givenSeedMapper() { return givenSeedMapper; }

    public static Long givenAtlas() { return givenAtlas; }

    /** Chunkbase Seed Map mit Seed und deiner Position. */
    public static String chunkbaseUrl(long seed) {
        String dim = "overworld";
        int x = 0, z = 0;
        if (mc.player != null && mc.level != null) {
            if (mc.level.dimension() == Level.NETHER) dim = "nether";
            else if (mc.level.dimension() == Level.END) dim = "end";
            x = mc.player.blockPosition().getX();
            z = mc.player.blockPosition().getZ();
        }
        return String.format(Locale.ROOT, "https://www.chunkbase.com/apps/seed-map#seed=%d&dimension=%s&x=%d&z=%d&zoom=0.5", seed, dim, x, z);
    }

    /**
     * Karte öffnen. modus: auto / seedmapper / seedatlas / chunkbase.
     * @return was geöffnet wurde (für die Chat-Meldung)
     */
    public static String open(long seed, String mode, java.util.List<String> structures) {
        giveSeed(seed, false, structures);
        boolean auto = mode.equals("auto");
        if ((auto || mode.equals("seedmapper")) && seedMapper()) {
            clientCommand("sm:seedmap");
            return "SeedMapper-Karte";
        }
        if ((auto || mode.equals("seedatlas")) && seedAtlas()) {
            if (openXaeroWorldMap()) return "Xaero's Weltkarte mit allen Strukturen (Seed Atlas)";
            return "Xaero's Weltkarte (Seed Atlas) – drück die Karten-Taste (Standard M)";
        }
        String url = chunkbaseUrl(seed);
        lastUrl = url;
        // Chunkbase kennt die neuen Versionen (26.x) noch nicht – nur bis ~1.21. Für die richtige Version: SeedMapper oder Seed Atlas.
        dev.teizen.client.util.Chat.info("§eChunkbase geht nur bis ~1.21 – für " + dev.teizen.client.compat.V.MC
                + " stimmen die Strukturen dort evtl. nicht. Installier §fSeedMapper§e oder §fSeed Atlas§e (zeigt die Karte im Spiel, richtige Version).");
        try {
            dev.teizen.client.util.Browser.open(url);
        } catch (Throwable t) {
            TeizenClient.LOG.warn("Browser konnte nicht geöffnet werden", t);
            return "Chunkbase (Adresse im Chat)";
        }
        return "Chunkbase Seed Map im Browser (nur bis ~1.21)";
    }
}
