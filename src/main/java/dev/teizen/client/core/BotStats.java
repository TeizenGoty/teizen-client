package dev.teizen.client.core;

import com.google.gson.JsonObject;
import dev.teizen.client.TeizenClient;
import dev.teizen.client.gui.ListScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Bot-Statistik: was deine Bots heute (und insgesamt) eingesammelt haben – Tag -> Bot -> Item -> Anzahl. */
public final class BotStats {
    private BotStats() {}

    private static final Minecraft mc = Minecraft.getInstance();
    /** Tag -> Bot -> Item-ID -> Anzahl */
    private static final Map<String, Map<String, Map<String, Integer>>> DATA = new TreeMap<>();
    private static Map<Item, Integer> last;
    private static boolean loaded, dirty;
    private static int cd, saveCd;

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("teizenclient-botstatistik.json"); }

    private static String today() { return java.time.LocalDate.now().toString(); }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(file())) return;
            JsonObject root = Config.parse(Files.readString(file(), StandardCharsets.UTF_8));
            for (var d : root.entrySet()) {
                Map<String, Map<String, Integer>> bots = new HashMap<>();
                for (var b : d.getValue().getAsJsonObject().entrySet()) {
                    Map<String, Integer> items = new HashMap<>();
                    for (var i : b.getValue().getAsJsonObject().entrySet()) items.put(i.getKey(), i.getValue().getAsInt());
                    bots.put(b.getKey(), items);
                }
                DATA.put(d.getKey(), bots);
            }
        } catch (Exception ex) { TeizenClient.LOG.warn("Bot-Statistik laden", ex); }
    }

    private static void save() {
        try {
            JsonObject root = new JsonObject();
            for (var d : DATA.entrySet()) {
                JsonObject bo = new JsonObject();
                for (var b : d.getValue().entrySet()) {
                    JsonObject io = new JsonObject();
                    for (var i : b.getValue().entrySet()) io.addProperty(i.getKey(), i.getValue());
                    bo.add(b.getKey(), io);
                }
                root.add(d.getKey(), bo);
            }
            Files.writeString(file(), Config.pretty(root), StandardCharsets.UTF_8);
        } catch (Exception ex) { TeizenClient.LOG.warn("Bot-Statistik speichern", ex); }
    }

    private static Map<Item, Integer> inventory() {
        Map<Item, Integer> m = new HashMap<>();
        for (int i = 0; i < 36; i++) { ItemStack s = mc.player.getInventory().getItem(i); if (!s.isEmpty()) m.merge(s.getItem(), s.getCount(), Integer::sum); }
        return m;
    }

    private static String runningBot() {
        for (Module m : TeizenClient.modules().all())
            if (m.isEnabled() && Bots.BOTS.contains(m.name) && !m.name.equals("AutoMine")) return m.name;
        Module am = TeizenClient.modules().byName("AutoMine");
        return am != null && am.isEnabled() ? "AutoMine" : null;
    }

    /** Jeden Tick. */
    public static void tick() {
        if (mc.player == null || mc.level == null) { last = null; return; }
        if (dirty && --saveCd <= 0) { save(); dirty = false; }
        if (--cd > 0) return;
        cd = 10;
        String bot = runningBot();
        if (bot == null) { last = null; return; }
        load();
        Map<Item, Integer> now = inventory();
        if (last != null) {
            for (var e : now.entrySet()) {
                int d = e.getValue() - last.getOrDefault(e.getKey(), 0);
                if (d <= 0) continue;
                add(bot, e.getKey(), d);
            }
        }
        last = now;
    }

    public static void add(String bot, Item it, int n) {
        load();
        DATA.computeIfAbsent(today(), k -> new HashMap<>()).computeIfAbsent(bot, k -> new HashMap<>())
                .merge(BuiltInRegistries.ITEM.getKey(it).getPath(), n, Integer::sum);
        dirty = true;
        saveCd = 600;
    }

    public static int todayCount(String bot) {
        load();
        var b = DATA.getOrDefault(today(), Map.of()).get(bot);
        if (b == null) return 0;
        int n = 0;
        for (int v : b.values()) n += v;
        return n;
    }

    public static List<ListScreen.Line> lines() {
        load();
        List<ListScreen.Line> l = new ArrayList<>();
        var day = DATA.get(today());
        l.add(ListScreen.Line.head("Heute (" + today() + ")"));
        if (day == null || day.isEmpty()) l.add(ListScreen.Line.text("§7Heute hat noch kein Bot etwas eingesammelt."));
        else addBots(l, day);
        Map<String, Map<String, Integer>> total = new HashMap<>();
        for (var d : DATA.values()) for (var b : d.entrySet()) for (var i : b.getValue().entrySet())
            total.computeIfAbsent(b.getKey(), k -> new HashMap<>()).merge(i.getKey(), i.getValue(), Integer::sum);
        l.add(ListScreen.Line.head("Insgesamt (" + DATA.size() + " Tage)"));
        if (total.isEmpty()) l.add(ListScreen.Line.text("§7Noch nichts."));
        else addBots(l, total);
        return l;
    }

    private static void addBots(List<ListScreen.Line> l, Map<String, Map<String, Integer>> bots) {
        for (var b : bots.entrySet()) {
            int sum = 0;
            for (int v : b.getValue().values()) sum += v;
            l.add(ListScreen.Line.text("§d§l" + b.getKey() + "§7: " + sum + " Items"));
            b.getValue().entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(12).forEach(i -> {
                ItemStack icon;
                try { icon = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(i.getKey()))); } catch (Throwable t) { icon = ItemStack.EMPTY; }
                l.add(ListScreen.Line.of(icon, "§f" + i.getValue() + "× " + (icon.isEmpty() ? i.getKey() : icon.getHoverName().getString())));
            });
        }
    }
}
