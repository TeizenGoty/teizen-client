package dev.teizen.client.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Draw;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Trial-Chamber-Helfer: zeigt über jedem Tresor, ob DU ihn schon geöffnet hast (wird gemerkt, je Server), und über
 * jedem Prüfungs-Spawner, ob er bereit ist oder wie lange er ungefähr noch abkühlt (30 Minuten).
 */
public final class TrialHelfer extends Module {
    private final Setting radius = add(Setting.number("radius", "Umkreis (Blöcke)", 40, 8, 64));

    private final Map<BlockPos, String> vaults = new HashMap<>(), spawners = new HashMap<>();
    private final Map<BlockPos, Long> cooldownSince = new HashMap<>();
    private final Set<String> opened = new HashSet<>();
    private boolean loaded;
    private int cd;

    public TrialHelfer() {
        super("TrialHelfer", Category.SICHT, "Trial Chambers: welche Tresore du schon geöffnet hast und wann die Spawner wieder bereit sind.");
    }

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("teizenclient-tresore.json"); }

    private String key(BlockPos p) {
        var sd = mc.getCurrentServer();
        String srv = sd != null ? sd.ip : "welt";
        return srv + "|" + mc.level.dimension().identifier().getPath() + "|" + p.getX() + "," + p.getY() + "," + p.getZ();
    }

    private void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(file())) return;
            for (var e : dev.teizen.client.core.Config.parse(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonArray("offen")) opened.add(e.getAsString());
        } catch (Exception ignored) {}
    }

    private void save() {
        try {
            JsonObject o = new JsonObject();
            JsonArray a = new JsonArray();
            for (String s : opened) a.add(s);
            o.add("offen", a);
            Files.writeString(file(), o.toString(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {}
    }

    private static String prop(BlockState s, String name) {
        for (Property<?> p : s.getProperties()) if (p.getName().equals(name)) return String.valueOf(s.getValue(p)).toLowerCase(java.util.Locale.ROOT);
        return "";
    }

    public boolean isOpened(BlockPos p) { load(); return opened.contains(key(p)); }

    /** Selbsttest / von Hand: Tresor als geöffnet merken. */
    public void markOpened(BlockPos p) { load(); opened.add(key(p)); save(); }

    @Override
    public void onTick() {
        if (!inGame()) return;
        load();
        // Tresor geht auf, während du mit Schlüssel davor stehst -> du hast ihn geöffnet
        boolean key = mc.player.getMainHandItem().is(net.minecraft.world.item.Items.TRIAL_KEY) || mc.player.getMainHandItem().is(net.minecraft.world.item.Items.OMINOUS_TRIAL_KEY)
                || mc.player.getOffhandItem().is(net.minecraft.world.item.Items.TRIAL_KEY) || mc.player.getOffhandItem().is(net.minecraft.world.item.Items.OMINOUS_TRIAL_KEY);
        for (var e : vaults.entrySet()) {
            String now = prop(mc.level.getBlockState(e.getKey()), "vault_state");
            if (!now.equals(e.getValue()) && (now.equals("unlocking") || now.equals("ejecting")) && key && e.getKey().distSqr(mc.player.blockPosition()) < 36) markOpened(e.getKey());
            e.setValue(now);
        }
        if (--cd > 0) return;
        cd = 20;
        int r = radius.integer();
        BlockPos c = mc.player.blockPosition();
        Map<BlockPos, String> v = new HashMap<>(), sp = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -16, -r), c.offset(r, 16, r))) {
            BlockState s = mc.level.getBlockState(p);
            if (s.is(Blocks.VAULT)) v.put(p.immutable(), vaults.getOrDefault(p.immutable(), prop(s, "vault_state")));
            else if (s.is(Blocks.TRIAL_SPAWNER)) {
                String st = prop(s, "trial_spawner_state");
                sp.put(p.immutable(), st);
                if (st.equals("cooldown")) cooldownSince.putIfAbsent(p.immutable(), System.currentTimeMillis());
                else cooldownSince.remove(p.immutable());
            }
        }
        vaults.clear(); vaults.putAll(v);
        spawners.clear(); spawners.putAll(sp);
    }

    @Override
    public void onHud(GuiGraphicsExtractor g, float partial) {
        if (!inGame()) return;
        for (var e : vaults.entrySet()) {
            boolean ominous = prop(mc.level.getBlockState(e.getKey()), "ominous").equals("true");
            boolean done = isOpened(e.getKey());
            label(g, e.getKey(), done ? "§a✔ Tresor schon geöffnet" : "§e○ Tresor noch offen" + (ominous ? " §5(unheilvoll)" : ""), done ? 0xFF22C55E : 0xFFEAB308);
        }
        for (var e : spawners.entrySet()) {
            String st = e.getValue(), t;
            Long since = cooldownSince.get(e.getKey());
            if (st.equals("cooldown") && since != null) {
                long left = Math.max(0, 30 * 60 - (System.currentTimeMillis() - since) / 1000);
                t = "§7Spawner kühlt ab: noch ~" + left / 60 + " min";
            } else if (st.equals("cooldown")) t = "§7Spawner kühlt ab (bis 30 min)";
            else if (st.equals("active")) t = "§cSpawner aktiv";
            else if (st.contains("ejecting") || st.contains("reward")) t = "§aSpawner: Belohnung!";
            else t = "§aSpawner bereit";
            label(g, e.getKey(), t, st.equals("cooldown") ? 0xFF71717A : 0xFF22C55E);
        }
    }

    private void label(GuiGraphicsExtractor g, BlockPos p, String text, int color) {
        double[] r = Draw.worldBox(g, new AABB(p), color, false);
        if (r == null) return;
        g.text(mc.font, text, (int) ((r[0] + r[2]) / 2) - mc.font.width(text) / 2, (int) r[1] - 10, 0xFFFFFFFF, true);
    }

    public int vaultCount() { return vaults.size(); }
    public int spawnerCount() { return spawners.size(); }
}
