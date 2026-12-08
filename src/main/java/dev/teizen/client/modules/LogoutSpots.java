package dev.teizen.client.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.teizen.client.core.FarPlayers;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Draw;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Logout-Spots: merkt sich automatisch, wo Spieler das Spiel verlassen haben (alle, die du gesehen hast – auch weit
 * weg, wenn PlayerFinder/Radar sie kennt). Wird je Server gespeichert, steht in der Welt als Kasten mit Namen und auf
 * Xaero's Minimap/World Map. Kommt der Spieler wieder, verschwindet sein Spot.
 */
public final class LogoutSpots extends Module {
    private final Setting show = add(Setting.bool("inderwelt", "Kästen mit Namen in der Welt zeigen", true));
    private final Setting onMap = add(Setting.bool("aufkarte", "Auf Xaero's Minimap/World Map zeigen", true));
    private final Setting msg = add(Setting.bool("meldung", "Im Chat melden, wenn jemand rausgeht (mit Ort)", true));
    { add(Setting.action("liste", "Alle gespeicherten Logout-Spots im Chat zeigen", "Liste zeigen", this::list)); }
    { add(Setting.action("leeren", "Alle Logout-Spots dieses Servers löschen", "Löschen", this::clearAll)); }

    public record Spot(UUID id, String name, double x, double y, double z, String dim, long time) {}

    /** Letzter bekannter Ort je Spieler. */
    private final Map<UUID, Spot> lastSeen = new HashMap<>();
    private final Map<UUID, Spot> spots = new LinkedHashMap<>();
    private Set<UUID> online = new HashSet<>();
    private String server = "";
    private int cd;

    public LogoutSpots() {
        super("LogoutSpots", Category.SICHT, "Merkt sich automatisch, wo Spieler rausgegangen sind – in der Welt und auf Xaero's Karte.");
        dev.teizen.client.compat.XaeroCompat.EXTRA.put("logout", () -> {
            List<FarPlayers.P> l = new ArrayList<>();
            if (!isEnabled() || !onMap.on() || mc.level == null) return l;
            for (Spot s : spots.values())
                l.add(new FarPlayers.P(s.id(), s.name() + " (raus)", s.x(), s.y(), s.z(), dimKey(s.dim()), 0));
            return l;
        });
    }

    private static ResourceKey<Level> dimKey(String d) {
        try { return ResourceKey.create(Registries.DIMENSION, Identifier.parse(d)); } catch (Throwable t) { return Level.OVERWORLD; }
    }

    private static String serverKey() {
        var sd = mc.getCurrentServer();
        if (sd != null) return sd.ip.replaceAll("[^A-Za-z0-9._-]", "_");
        var srv = mc.getSingleplayerServer();
        return srv != null ? "welt_" + srv.getWorldData().getLevelName().replaceAll("[^A-Za-z0-9._-]", "_") : "unbekannt";
    }

    private Path file() { return FabricLoader.getInstance().getConfigDir().resolve("teizenclient-logout").resolve(server + ".json"); }

    private void load() {
        spots.clear();
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            JsonArray a = dev.teizen.client.core.Config.parse("{\"a\":" + Files.readString(f, StandardCharsets.UTF_8) + "}").getAsJsonArray("a");
            for (var e : a) {
                JsonObject o = e.getAsJsonObject();
                Spot s = new Spot(UUID.fromString(o.get("id").getAsString()), o.get("name").getAsString(), o.get("x").getAsDouble(), o.get("y").getAsDouble(),
                        o.get("z").getAsDouble(), o.get("dim").getAsString(), o.get("zeit").getAsLong());
                spots.put(s.id(), s);
            }
        } catch (Exception ex) {
            dev.teizen.client.TeizenClient.LOG.warn("Logout-Spots laden", ex);
        }
    }

    private void save() {
        try {
            JsonArray a = new JsonArray();
            for (Spot s : spots.values()) {
                JsonObject o = new JsonObject();
                o.addProperty("id", s.id().toString()); o.addProperty("name", s.name());
                o.addProperty("x", s.x()); o.addProperty("y", s.y()); o.addProperty("z", s.z());
                o.addProperty("dim", s.dim()); o.addProperty("zeit", s.time());
                a.add(o);
            }
            Files.createDirectories(file().getParent());
            Files.writeString(file(), a.toString(), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            dev.teizen.client.TeizenClient.LOG.warn("Logout-Spots speichern", ex);
        }
    }

    @Override
    protected void onEnable() { server = ""; online = new HashSet<>(); lastSeen.clear(); }

    @Override
    public void onTick() {
        if (!inGame() || mc.getConnection() == null) return;
        ensureServer();
        if (onMap.on()) { dev.teizen.client.compat.XaeroCompat.tick(); FarPlayers.want(); }
        String dim = mc.level.dimension().identifier().toString();
        // wo sind alle gerade?
        for (Player p : mc.level.players()) {
            if (p == mc.player) continue;
            lastSeen.put(p.getUUID(), new Spot(p.getUUID(), p.getName().getString(), p.getX(), p.getY(), p.getZ(), dim, System.currentTimeMillis()));
        }
        for (FarPlayers.P p : FarPlayers.all())
            lastSeen.put(p.id(), new Spot(p.id(), p.name(), p.x(), p.y(), p.z(), p.dim() == null ? dim : p.dim().identifier().toString(), System.currentTimeMillis()));
        if (--cd > 0) return;
        cd = 10;
        Set<UUID> now = new HashSet<>();
        for (var info : mc.getConnection().getOnlinePlayers()) now.add(info.getProfile().id());
        boolean changed = false;
        for (UUID id : online) {
            if (now.contains(id)) continue;
            Spot s = lastSeen.get(id);
            if (s == null) continue; // nie gesehen -> Ort unbekannt
            Spot sp = new Spot(id, s.name(), s.x(), s.y(), s.z(), s.dim(), System.currentTimeMillis());
            spots.put(id, sp);
            changed = true;
            if (msg.on()) Chat.info("§f" + s.name() + "§7 ist rausgegangen bei §f" + Math.round(s.x()) + " " + Math.round(s.y()) + " " + Math.round(s.z()) + " §7(" + shortDim(s.dim()) + ")");
        }
        // wieder da -> Spot weg
        if (spots.keySet().removeIf(now::contains)) changed = true;
        while (spots.size() > 500) { spots.remove(spots.keySet().iterator().next()); changed = true; }
        online = now;
        if (changed) save();
    }

    private static String shortDim(String d) { return d.endsWith("nether") ? "Nether" : d.endsWith("the_end") ? "End" : "Oberwelt"; }

    private void ensureServer() {
        String key = serverKey();
        if (!key.equals(server)) { server = key; load(); online = new HashSet<>(); lastSeen.clear(); }
    }

    /** Selbsttest: so tun, als wäre jemand bei x y z rausgegangen. */
    public void addForTest(UUID id, String name, double x, double y, double z) {
        ensureServer();
        spots.put(id, new Spot(id, name, x, y, z, mc.level.dimension().identifier().toString(), System.currentTimeMillis()));
        save();
    }

    public int count() { return spots.size(); }

    private void clearAll() { spots.clear(); save(); Chat.ok("Logout-Spots gelöscht."); }

    private void list() {
        if (spots.isEmpty()) { Chat.info("Keine Logout-Spots gespeichert."); return; }
        Chat.info("Logout-Spots (" + spots.size() + "):");
        for (Spot s : spots.values())
            Chat.raw("§7- §f" + s.name() + " §7" + Math.round(s.x()) + " " + Math.round(s.y()) + " " + Math.round(s.z()) + " (" + shortDim(s.dim()) + ", vor "
                    + Math.max(1, (System.currentTimeMillis() - s.time()) / 60000) + " min)");
    }

    @Override
    public void onHud(GuiGraphicsExtractor g, float partial) {
        if (!show.on() || !inGame()) return;
        String dim = mc.level.dimension().identifier().toString();
        for (Spot s : spots.values()) {
            if (!s.dim().equals(dim)) continue;
            AABB box = new AABB(s.x() - 0.3, s.y(), s.z() - 0.3, s.x() + 0.3, s.y() + 1.8, s.z() + 0.3);
            double[] r = Draw.worldBox(g, box, 0xFFF59E0B, false);
            if (r != null) {
                String t = "§6" + s.name() + " §7(raus, " + Math.round(Math.sqrt(mc.player.distanceToSqr(s.x(), s.y(), s.z()))) + " m)";
                g.text(mc.font, t, (int) ((r[0] + r[2]) / 2) - mc.font.width(t) / 2, (int) r[1] - 10, 0xFFFFFFFF, true);
            }
        }
    }
}
