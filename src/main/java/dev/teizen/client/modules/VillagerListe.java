package dev.teizen.client.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Draw;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Villager-Liste: merkt sich JEDEN Dorfbewohner (Beruf, Stufe, Ort) und alle seine Trades – sobald du ihn anklickst
 * oder mit "Scannen" (läuft selbst zu jedem hin und schaut rein). Im Fenster siehst du jeden Villager einzeln mit jedem
 * Trade, kannst suchen (z.B. "mending") und einen auswählen: er wird in der Welt markiert, du kannst hinlaufen, und
 * der VillagerRoller nimmt genau diesen.
 */
public final class VillagerListe extends Module {
    public final Setting radius = add(Setting.number("radius", "Scannen: Villager bis so viele Blöcke weg", 24, 4, 64));
    public final Setting mark = add(Setting.bool("markieren", "Ausgewählten Villager in der Welt markieren (Kasten + Linie)", true));
    { add(Setting.action("scannen", "Zu jedem Villager in der Nähe laufen und seine Trades anschauen", "Scannen", VillagerListe::startScan)); }
    { add(Setting.action("leeren", "Alle gemerkten Villager dieses Servers vergessen", "Liste leeren", VillagerListe::clearAll)); }

    /** Ein gemerkter Dorfbewohner. offers == null: Trades noch unbekannt. */
    public static final class V {
        public UUID id;
        public String prof = "none", dim = "minecraft:overworld";
        public int level;
        public double x, y, z;
        public long seen, scanned;
        public List<JsonObject> offers;
    }

    public static final Map<UUID, V> ALL = new LinkedHashMap<>();
    public static UUID selected;
    private static String server = "";
    private static boolean dirty;
    private static int ticks;
    private static Villager lastClicked;
    private static long clickedAt;
    private static Object capturedMenu;
    private static Villager menuVillager;
    private static long capturedAt;

    public VillagerListe() {
        super("VillagerListe", Category.SONSTIGES, "Jeder Villager mit jedem Trade: suchen, auswählen, hinlaufen.");
    }

    @Override
    public void toggle() { dev.teizen.client.gui.VillagerListScreen.open(null); }

    @Override
    protected void onEnable() { dev.teizen.client.gui.VillagerListScreen.open(null); setEnabled(false); }

    // ------------------------------------------------------------ Namen

    private static final Map<String, Object[]> PROF = new HashMap<>();
    static {
        Object[][] p = {
                {"armorer", "Rüstungsschmied", Items.BLAST_FURNACE}, {"butcher", "Fleischer", Items.SMOKER}, {"cartographer", "Kartograf", Items.CARTOGRAPHY_TABLE},
                {"cleric", "Geistlicher", Items.BREWING_STAND}, {"farmer", "Bauer", Items.COMPOSTER}, {"fisherman", "Fischer", Items.BARREL},
                {"fletcher", "Pfeilmacher", Items.FLETCHING_TABLE}, {"leatherworker", "Gerber", Items.CAULDRON}, {"librarian", "Bibliothekar", Items.LECTERN},
                {"mason", "Steinmetz", Items.STONECUTTER}, {"shepherd", "Schäfer", Items.LOOM}, {"toolsmith", "Werkzeugschmied", Items.SMITHING_TABLE},
                {"weaponsmith", "Waffenschmied", Items.GRINDSTONE}, {"nitwit", "Nichtsnutz", Items.WHEAT_SEEDS}, {"none", "Arbeitslos", Items.WHEAT_SEEDS},
        };
        for (Object[] o : p) PROF.put((String) o[0], new Object[]{o[1], o[2]});
    }
    private static final String[] LEVELS = {"", "Neuling", "Lehrling", "Geselle", "Experte", "Meister"};

    public static String profName(String p) { Object[] o = PROF.get(p); return o == null ? p : (String) o[0]; }
    public static ItemStack profIcon(String p) { Object[] o = PROF.get(p); return new ItemStack(o == null ? Items.EMERALD : (Item) o[1]); }
    public static String levelName(int l) { return l >= 1 && l <= 5 ? LEVELS[l] : "Stufe " + l; }

    public static Item item(String id) {
        try { return BuiltInRegistries.ITEM.getValue(Identifier.parse(id)); } catch (Throwable t) { return Items.BARRIER; }
    }

    private static String prof(Villager v) {
        try { return v.getVillagerData().profession().unwrapKey().map(k -> k.identifier().getPath()).orElse("none"); } catch (Throwable t) { return "none"; }
    }

    // ------------------------------------------------------------ Merken

    public static void register() {
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClientSide() && entity instanceof Villager v) { lastClicked = v; clickedAt = System.currentTimeMillis(); }
            return net.minecraft.world.InteractionResult.PASS;
        });
    }

    private static String serverKey() {
        var sd = mc.getCurrentServer();
        if (sd != null) return sd.ip.replaceAll("[^A-Za-z0-9._-]", "_");
        var srv = mc.getSingleplayerServer();
        return srv != null ? "welt_" + srv.getWorldData().getLevelName().replaceAll("[^A-Za-z0-9._-]", "_") : "unbekannt";
    }

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("teizenclient-villager").resolve(server + ".json"); }

    private static void ensureServer() {
        String k = serverKey();
        if (k.equals(server)) return;
        if (dirty && !server.isEmpty()) save();
        server = k;
        selected = null;
        load();
    }

    private static void load() {
        ALL.clear();
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            JsonObject root = dev.teizen.client.core.Config.parse(Files.readString(f, StandardCharsets.UTF_8));
            for (var e : root.getAsJsonArray("villager")) {
                JsonObject o = e.getAsJsonObject();
                V v = new V();
                v.id = UUID.fromString(o.get("id").getAsString());
                v.prof = o.get("prof").getAsString();
                v.level = o.get("lv").getAsInt();
                v.x = o.get("x").getAsDouble(); v.y = o.get("y").getAsDouble(); v.z = o.get("z").getAsDouble();
                v.dim = o.get("dim").getAsString();
                v.seen = o.get("seen").getAsLong();
                v.scanned = o.has("scanned") ? o.get("scanned").getAsLong() : 0;
                if (o.has("offers")) { v.offers = new ArrayList<>(); for (var x : o.getAsJsonArray("offers")) v.offers.add(x.getAsJsonObject()); }
                ALL.put(v.id, v);
            }
            if (root.has("selected")) selected = UUID.fromString(root.get("selected").getAsString());
        } catch (Exception ex) {
            TeizenClient.LOG.warn("Villager-Liste laden", ex);
        }
    }

    public static void save() {
        if (server.isEmpty()) return;
        try {
            JsonObject root = new JsonObject();
            JsonArray a = new JsonArray();
            for (V v : ALL.values()) {
                JsonObject o = new JsonObject();
                o.addProperty("id", v.id.toString()); o.addProperty("prof", v.prof); o.addProperty("lv", v.level);
                o.addProperty("x", v.x); o.addProperty("y", v.y); o.addProperty("z", v.z); o.addProperty("dim", v.dim);
                o.addProperty("seen", v.seen); o.addProperty("scanned", v.scanned);
                if (v.offers != null) { JsonArray of = new JsonArray(); v.offers.forEach(of::add); o.add("offers", of); }
                a.add(o);
            }
            root.add("villager", a);
            if (selected != null) root.addProperty("selected", selected.toString());
            Files.createDirectories(file().getParent());
            Files.writeString(file(), root.toString(), StandardCharsets.UTF_8);
            dirty = false;
        } catch (Exception ex) {
            TeizenClient.LOG.warn("Villager-Liste speichern", ex);
        }
    }

    /** Ein Angebot als kleines JSON (Namen, Preise, Bewertung) – reicht zum Anzeigen, auch nach Neustart. */
    private static JsonObject offerJson(MerchantOffer o) {
        JsonObject j = new JsonObject();
        ItemStack r = o.getResult();
        j.addProperty("r", BuiltInRegistries.ITEM.getKey(r.getItem()).toString());
        j.addProperty("rn", r.getCount());
        j.addProperty("name", r.getHoverName().getString());
        j.addProperty("a", BuiltInRegistries.ITEM.getKey(o.getCostA().getItem()).toString());
        j.addProperty("an", o.getCostA().getCount());
        j.addProperty("ab", o.getBaseCostA().getCount());
        if (!o.getCostB().isEmpty()) { j.addProperty("b", BuiltInRegistries.ITEM.getKey(o.getCostB().getItem()).toString()); j.addProperty("bn", o.getCostB().getCount()); }
        j.addProperty("out", o.isOutOfStock());
        var ench = r.get(DataComponents.STORED_ENCHANTMENTS);
        if (ench == null || ench.isEmpty()) ench = r.get(DataComponents.ENCHANTMENTS);
        if (ench != null && !ench.isEmpty()) {
            JsonArray en = new JsonArray();
            for (var e : ench.entrySet()) {
                JsonObject x = new JsonObject();
                x.addProperty("id", e.getKey().unwrapKey().map(k -> k.identifier().getPath()).orElse(""));
                x.addProperty("name", e.getKey().value().description().getString());
                x.addProperty("lv", e.getIntValue());
                x.addProperty("max", e.getKey().value().getMaxLevel());
                if (o.getBaseCostA().is(Items.EMERALD) && r.is(Items.ENCHANTED_BOOK))
                    x.addProperty("rate", dev.teizen.client.gui.TradeScreen.rating(o.getBaseCostA().getCount(), dev.teizen.client.gui.TradeScreen.priceRange(e.getKey(), e.getIntValue())));
                en.add(x);
            }
            j.add("ench", en);
        }
        return j;
    }

    /** Text, in dem die Suche sucht. */
    public static String searchText(JsonObject o) {
        StringBuilder b = new StringBuilder(o.get("name").getAsString()).append(' ').append(o.get("r").getAsString());
        if (o.has("ench")) for (var e : o.getAsJsonArray("ench")) {
            JsonObject x = e.getAsJsonObject();
            b.append(' ').append(x.get("name").getAsString()).append(' ').append(x.get("id").getAsString().replace('_', ' '));
        }
        return b.toString().toLowerCase(Locale.ROOT);
    }

    private static V touch(Villager v) {
        V d = ALL.computeIfAbsent(v.getUUID(), u -> { V n = new V(); n.id = u; dirty = true; return n; });
        String p = prof(v);
        int lv = v.getVillagerData().level();
        if (!p.equals(d.prof) || lv != d.level) dirty = true;
        // Beruf gewechselt (z.B. VillagerRoller): alte Trades gelten nicht mehr
        if (!p.equals(d.prof) && d.offers != null && !d.prof.equals("none")) d.offers = null;
        d.prof = p;
        d.level = lv;
        d.x = v.getX(); d.y = v.getY(); d.z = v.getZ();
        d.dim = mc.level.dimension().identifier().toString();
        d.seen = System.currentTimeMillis();
        return d;
    }

    /** Offenes Handels-Fenster bei diesem Villager speichern. */
    public static boolean capture(Villager v, MerchantMenu menu) {
        if (v == null || menu.getOffers().isEmpty()) return false;
        V d = touch(v);
        List<JsonObject> l = new ArrayList<>();
        for (MerchantOffer o : menu.getOffers()) l.add(offerJson(o));
        d.offers = l;
        d.scanned = System.currentTimeMillis();
        dirty = true;
        return true;
    }

    /** Jeden Tick (auch wenn die Funktion aus ist). */
    public static void globalTick() {
        if (mc.player == null || mc.level == null) { if (dirty) save(); server = ""; scan = null; return; }
        ensureServer();
        ticks++;
        // Handels-Fenster offen: Trades merken (auch nach dem Kaufen aktualisieren)
        if (mc.gui.screen() instanceof MerchantScreen ms || mc.gui.screen() instanceof dev.teizen.client.gui.TradeScreen) {
            MerchantMenu menu = mc.player.containerMenu instanceof MerchantMenu mm ? mm : null;
            if (menu != null && !menu.getOffers().isEmpty() && (capturedMenu != menu || System.currentTimeMillis() - capturedAt > 1000)) {
                // welcher Villager? beim ersten Mal festlegen: angeklickt (Maus/Bot), sonst der, den du anschaust
                if (capturedMenu != menu) menuVillager = whoIsTrading();
                if (menuVillager != null) capture(menuVillager, menu);
                capturedMenu = menu;
                capturedAt = System.currentTimeMillis();
            }
        }
        if (ticks % 20 == 0) {
            for (Villager v : mc.level.getEntitiesOfClass(Villager.class, mc.player.getBoundingBox().inflate(96))) if (!v.isBaby()) touch(v);
        }
        scanTick();
        if (dirty && ticks % 600 == 0) save();
    }

    /** Zu welchem Villager gehört das gerade offene Handels-Fenster? */
    private static Villager whoIsTrading() {
        if (lastClicked != null && lastClicked.isAlive() && lastClicked.distanceToSqr(mc.player) < 64 && System.currentTimeMillis() - clickedAt < 4000) return lastClicked;
        if (mc.crosshairPickEntity instanceof Villager v) return v;
        // sonst: der Villager, auf den du am genauesten schaust (bis 6 Blöcke)
        var eye = mc.player.getEyePosition();
        var look = mc.player.getViewVector(1f);
        Villager best = null;
        double bestDot = 0.85;
        for (Villager v : mc.level.getEntitiesOfClass(Villager.class, mc.player.getBoundingBox().inflate(6))) {
            var to = v.getBoundingBox().getCenter().subtract(eye).normalize();
            double dot = to.dot(look);
            if (dot > bestDot) { bestDot = dot; best = v; }
        }
        if (best != null) return best;
        // nur ein Villager in Handels-Reichweite: der muss es sein
        var near = mc.level.getEntitiesOfClass(Villager.class, mc.player.getBoundingBox().inflate(4.5));
        return near.size() == 1 ? near.get(0) : null;
    }

    public static void clearAll() {
        ALL.clear();
        selected = null;
        dirty = true;
        save();
        Chat.ok("Villager-Liste geleert.");
    }

    public static void forget(UUID id) { ALL.remove(id); if (id.equals(selected)) selected = null; dirty = true; save(); }

    public static void select(UUID id) {
        selected = id == null || id.equals(selected) ? null : id;
        dirty = true;
        save();
    }

    /** Geladener Villager zu dieser UUID (oder null). */
    public static Villager entity(UUID id) {
        if (mc.level == null || id == null || mc.player == null) return null;
        for (Villager v : mc.level.getEntitiesOfClass(Villager.class, mc.player.getBoundingBox().inflate(128))) if (v.getUUID().equals(id)) return v;
        return null;
    }

    /** Ausgewählter Villager, falls in der Nähe geladen (für den VillagerRoller). */
    public static Villager selectedEntity() { return entity(selected); }

    public static double distance(V v) {
        if (mc.player == null) return 1e9;
        return Math.sqrt(mc.player.distanceToSqr(v.x, v.y, v.z));
    }

    // ------------------------------------------------------------ Hinlaufen

    public static void walkTo(UUID id) {
        V v = ALL.get(id);
        if (v == null || mc.player == null) return;
        var ap = TeizenClient.modules().get(Autopilot.class);
        if (distance(v) > 40 && ap != null) { ap.go((int) v.x, (int) v.z, profName(v.prof), "laufen", true); return; }
        AutoMine m = TeizenClient.modules().get(AutoMine.class);
        if (m.isEnabled() && !m.walkOnly) { Chat.error("Villager-Liste: erst AutoMine ausschalten."); return; }
        walking = id;
        m.startWalk();
        m.walkTo(BlockPos.containing(v.x, v.y, v.z), 3.0, false, false);
    }

    private static UUID walking;

    // ------------------------------------------------------------ Scannen (hinlaufen, aufmachen, merken, zu)

    private static final class Scan { final Deque<UUID> todo = new ArrayDeque<>(); UUID cur; int stage, timer, done; BlockPos target; }
    private static Scan scan;
    public static String scanInfo = "";

    public static boolean scanning() { return scan != null; }

    public static void startScan() {
        if (mc.player == null || mc.level == null) return;
        ensureServer();
        AutoMine m = TeizenClient.modules().get(AutoMine.class);
        if (m.isEnabled() && !m.walkOnly) { Chat.error("Villager-Liste: erst AutoMine ausschalten."); return; }
        var mod = TeizenClient.modules().get(VillagerListe.class);
        int r = mod == null ? 24 : mod.radius.integer();
        List<Villager> list = new ArrayList<>();
        for (Villager v : mc.level.getEntitiesOfClass(Villager.class, mc.player.getBoundingBox().inflate(r))) {
            String p = prof(v);
            if (v.isBaby() || p.equals("none") || p.equals("nitwit")) continue;
            list.add(v);
        }
        // nächster zuerst, dann immer der nächste vom vorherigen aus (kurzer Weg)
        Scan s = new Scan();
        var from = mc.player.position();
        while (!list.isEmpty()) {
            Villager best = null; double bd = 1e18;
            for (Villager v : list) { double d = v.position().distanceToSqr(from); if (d < bd) { bd = d; best = v; } }
            list.remove(best);
            s.todo.add(best.getUUID());
            from = best.position();
        }
        if (s.todo.isEmpty()) { Chat.error("Villager-Liste: kein Villager mit Beruf in " + r + " Blöcken."); return; }
        scan = s;
        if (mc.gui.screen() != null) { mc.player.closeContainer(); mc.gui.setScreen(null); }
        Chat.info("Villager-Liste: scanne §f" + s.todo.size() + "§7 Villager …");
    }

    public static void stopScan() {
        if (scan == null) return;
        int n = scan.done;
        scan = null;
        AutoMine m = TeizenClient.modules().get(AutoMine.class);
        if (m.isEnabled() && m.walkOnly) { m.walkStop(); m.setEnabled(false); }
        save();
        scanInfo = n + " gescannt";
        Chat.ok("Villager-Liste: " + n + " Villager gescannt. Öffnen mit §f///villager");
    }

    private static void scanTick() {
        // einfaches Hinlaufen (Knopf "Hingehen")
        if (walking != null && scan == null) {
            AutoMine m = TeizenClient.modules().get(AutoMine.class);
            if (!m.isEnabled() || !m.walkOnly) walking = null;
            else if (m.gotoState != 0) { m.walkStop(); m.setEnabled(false); walking = null; }
        }
        Scan s = scan;
        if (s == null) return;
        AutoMine m = TeizenClient.modules().get(AutoMine.class);
        if (s.cur == null) {
            if (s.todo.isEmpty()) { stopScan(); return; }
            s.cur = s.todo.poll();
            s.stage = 0;
            s.timer = 400;
            s.target = null;
        }
        Villager v = entity(s.cur);
        if (v == null || !v.isAlive()) { s.cur = null; return; }
        scanInfo = "scanne " + (s.done + 1) + "/" + (s.done + 1 + s.todo.size()) + ": " + profName(prof(v));
        switch (s.stage) {
            case 0 -> { // hinlaufen
                if (mc.player.getEyePosition().distanceTo(v.position().add(0, 1, 0)) <= 3.2) {
                    if (m.isEnabled() && m.walkOnly) m.walkStop();
                    s.stage = 1; s.timer = 10; return;
                }
                if (!m.isEnabled()) m.startWalk();
                BlockPos t = v.blockPosition();
                if (s.target == null || s.target.distSqr(t) > 4) s.target = t;
                m.walkTo(s.target, 3.0, false, false);
                if (m.gotoState == -1 || --s.timer <= 0) {
                    // kein Weg: wenn er trotzdem in Reichweite ist, einfach versuchen
                    if (mc.player.getEyePosition().distanceTo(v.position().add(0, 1, 0)) <= 4.4) { m.walkStop(); s.stage = 1; s.timer = 5; return; }
                    TeizenClient.LOG.info("Villager-Scan: komme nicht hin zu " + v.blockPosition());
                    Chat.info("Villager-Liste: komme nicht hin zum " + profName(prof(v)) + " bei " + v.getBlockX() + " " + v.getBlockY() + " " + v.getBlockZ());
                    s.cur = null;
                }
            }
            case 1 -> { // aufmachen
                if (--s.timer > 0) return;
                if (mc.gui.screen() != null) { mc.player.closeContainer(); mc.gui.setScreen(null); }
                lastClicked = v;
                clickedAt = System.currentTimeMillis();
                mc.gameMode.interact(mc.player, v, new EntityHitResult(v), InteractionHand.MAIN_HAND);
                s.stage = 2; s.timer = 40;
            }
            case 2 -> { // warten, merken, zu
                if (mc.player.containerMenu instanceof MerchantMenu mm && !mm.getOffers().isEmpty()) {
                    capture(v, mm);
                    mc.player.closeContainer();
                    mc.gui.setScreen(null);
                    s.done++;
                    s.cur = null;
                    return;
                }
                if (--s.timer <= 0) { s.cur = null; }
            }
        }
    }

    // ------------------------------------------------------------ Markieren

    /** Vom HUD jedes Bild aufgerufen. */
    public static void hud(GuiGraphicsExtractor g) {
        if (selected == null || mc.player == null || mc.level == null) return;
        var mod = TeizenClient.modules().get(VillagerListe.class);
        if (mod != null && !mod.mark.on()) return;
        V d = ALL.get(selected);
        if (d == null || !d.dim.equals(mc.level.dimension().identifier().toString())) return;
        Villager v = entity(selected);
        AABB box = v != null ? v.getBoundingBox().inflate(0.1) : new AABB(d.x - 0.4, d.y, d.z - 0.4, d.x + 0.4, d.y + 2, d.z + 0.4);
        double[] r = Draw.worldBox(g, box, 0xFF22C55E, false);
        var c = box.getCenter();
        if (distance(d) > 4) Draw.tracer(g, c.x, c.y, c.z, 0xC022C55E);
        if (r != null) {
            String t = "§a" + profName(d.prof) + " §7(" + levelName(d.level) + ", " + Math.round(distance(d)) + " m)";
            g.text(mc.font, t, (int) ((r[0] + r[2]) / 2) - mc.font.width(t) / 2, (int) r[1] - 10, 0xFFFFFFFF, true);
        }
    }
}
