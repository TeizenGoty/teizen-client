package dev.teizen.client.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.teizen.client.core.Module;
import dev.teizen.client.gui.ListScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Verlust-Liste: merkt sich bei jedem Tod, was du dabei hattest und wo. Anschauen nur im eigenen Fenster
 * (Funktion einschalten / Taste) – nichts erscheint von selbst auf dem Bildschirm. Die letzten 15 Tode.
 */
public final class VerlustListe extends Module {
    private static boolean wasDead;
    private static final List<JsonObject> DEATHS = new ArrayList<>();
    private static boolean loaded;

    public VerlustListe() {
        super("VerlustListe", Category.SONSTIGES, "Fenster mit allem, was du bei deinen letzten Toden verloren hast – und wo.");
    }

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("teizenclient-tode.json"); }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(file())) return;
            JsonObject root = dev.teizen.client.core.Config.parse(Files.readString(file(), StandardCharsets.UTF_8));
            for (var e : root.getAsJsonArray("tode")) DEATHS.add(e.getAsJsonObject());
        } catch (Exception ex) { dev.teizen.client.TeizenClient.LOG.warn("Tode laden", ex); }
    }

    private static void save() {
        try {
            JsonObject root = new JsonObject();
            JsonArray a = new JsonArray();
            for (JsonObject o : DEATHS) a.add(o);
            root.add("tode", a);
            Files.writeString(file(), dev.teizen.client.core.Config.pretty(root), StandardCharsets.UTF_8);
        } catch (Exception ex) { dev.teizen.client.TeizenClient.LOG.warn("Tode speichern", ex); }
    }

    /** Jeden Tick (auch wenn die Funktion aus ist): Tod erkennen und Inventar merken. */
    public static void globalTick() {
        if (mc.player == null || mc.level == null) { wasDead = false; return; }
        boolean dead = mc.player.isDeadOrDying();
        if (dead && !wasDead) record();
        wasDead = dead;
    }

    /** Jetzt einen Tod mit dem aktuellen Inventar eintragen (auch für den Selbsttest). */
    public static void record() {
        load();
        JsonObject o = new JsonObject();
        o.addProperty("zeit", System.currentTimeMillis());
        o.addProperty("x", mc.player.getBlockX()); o.addProperty("y", mc.player.getBlockY()); o.addProperty("z", mc.player.getBlockZ());
        o.addProperty("dim", mc.level.dimension().identifier().getPath());
        o.addProperty("xp", mc.player.experienceLevel);
        JsonArray items = new JsonArray();
        var inv = mc.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            JsonObject it = new JsonObject();
            it.addProperty("id", BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
            it.addProperty("n", s.getCount());
            it.addProperty("name", s.getHoverName().getString());
            StringBuilder en = new StringBuilder();
            for (var comp : new net.minecraft.world.item.enchantment.ItemEnchantments[]{s.get(DataComponents.ENCHANTMENTS), s.get(DataComponents.STORED_ENCHANTMENTS)}) {
                if (comp == null) continue;
                for (var e : comp.entrySet()) en.append(en.length() > 0 ? ", " : "").append(e.getKey().value().description().getString()).append(' ').append(dev.teizen.client.gui.Suggest.roman(e.getIntValue()));
            }
            if (en.length() > 0) it.addProperty("ench", en.toString());
            items.add(it);
        }
        o.add("items", items);
        DEATHS.add(0, o);
        while (DEATHS.size() > 15) DEATHS.remove(DEATHS.size() - 1);
        save();
    }

    private static String dimName(String d) { return d.contains("nether") ? "Nether" : d.contains("end") ? "End" : d.equals("overworld") ? "Oberwelt" : d; }

    public static int deaths() { load(); return DEATHS.size(); }

    public static List<ListScreen.Line> lines() {
        load();
        List<ListScreen.Line> l = new ArrayList<>();
        if (DEATHS.isEmpty()) { l.add(ListScreen.Line.text("§7Noch kein Tod gespeichert.")); return l; }
        int k = 1;
        for (JsonObject o : DEATHS) {
            long ago = Math.max(1, (System.currentTimeMillis() - o.get("zeit").getAsLong()) / 60000);
            String when = ago < 60 ? "vor " + ago + " min" : ago < 1440 ? "vor " + ago / 60 + " h" : "vor " + ago / 1440 + " Tagen";
            l.add(ListScreen.Line.head("Tod " + k++ + ": " + o.get("x").getAsInt() + " " + o.get("y").getAsInt() + " " + o.get("z").getAsInt()
                    + " (" + dimName(o.get("dim").getAsString()) + ") – " + when + " – Level " + o.get("xp").getAsInt()));
            for (var e : o.getAsJsonArray("items")) {
                JsonObject it = e.getAsJsonObject();
                ItemStack icon;
                try { icon = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(it.get("id").getAsString())), Math.max(1, it.get("n").getAsInt())); }
                catch (Throwable t) { icon = ItemStack.EMPTY; }
                l.add(ListScreen.Line.of(icon, "§f" + it.get("n").getAsInt() + "× " + it.get("name").getAsString() + (it.has("ench") ? " §d(" + it.get("ench").getAsString() + ")" : "")));
            }
        }
        return l;
    }

    @Override
    public void toggle() { ListScreen.open("Verlust-Liste – was du beim Tod dabei hattest", "verlustliste", VerlustListe::lines); }

    @Override
    protected void onEnable() {
        ListScreen.open("Verlust-Liste – was du beim Tod dabei hattest", "verlustliste", VerlustListe::lines);
        setEnabled(false);
    }
}
