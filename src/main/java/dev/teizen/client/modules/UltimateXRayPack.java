package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.TexturePacks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * UltimateXRayPack: XRay wie das Texturpaket "Ultimate XRay" – direkt an/aus, auch per Taste. Eigenes Modul,
 * hat nichts mit dem XRay-Modul zu tun.
 * <ul>
 *   <li><b>schnell</b> (Standard): sofort, ohne Neuladen – alle Blöcke außer Erzen &amp; Co. werden einfach nicht
 *   gezeichnet (wie Wurst-XRay), nur die Chunks werden neu aufgebaut.</li>
 *   <li><b>texturpaket</b>: schaltet das echte Texturpaket (dauert, weil Minecraft alle Texturen neu lädt).
 *   Fehlt es, wird "Xray Ultimate" von Modrinth geladen.</li>
 * </ul>
 */
public final class UltimateXRayPack extends Module {
    private final Setting mode = add(Setting.choice("modus", "schnell = sofort ohne Neuladen (wie Wurst) · texturpaket = echtes Paket (lädt neu)", "schnell", "schnell", "texturpaket"));
    private final Setting visible = add(Setting.text("sichtbar", "Schnell-Modus: diese Blöcke bleiben sichtbar (Rest unsichtbar)", DEFAULT_VISIBLE).suggest(dev.teizen.client.gui.Suggest.Source.BLOCKS));
    private final Setting bright = add(Setting.bool("hell", "Schnell-Modus: dabei alles hell machen (Fullbright)", true));
    private final Setting name = add(Setting.text("name", "Texturpaket-Modus: Teil vom Paket-Namen", "xray"));
    private final Setting load = add(Setting.bool("laden", "Texturpaket-Modus: fehlt das Paket, von Modrinth laden", true));

    static final String DEFAULT_VISIBLE = "coal_ore,deepslate_coal_ore,iron_ore,deepslate_iron_ore,copper_ore,deepslate_copper_ore,gold_ore,deepslate_gold_ore,"
            + "redstone_ore,deepslate_redstone_ore,emerald_ore,deepslate_emerald_ore,lapis_ore,deepslate_lapis_ore,diamond_ore,deepslate_diamond_ore,"
            + "nether_gold_ore,nether_quartz_ore,ancient_debris,raw_iron_block,raw_copper_block,raw_gold_block,iron_block,gold_block,diamond_block,"
            + "emerald_block,lapis_block,redstone_block,netherite_block,spawner,trial_spawner,vault,chest,trapped_chest,ender_chest,barrel,"
            + "amethyst_block,budding_amethyst,amethyst_cluster,obsidian,crying_obsidian,lava,water,suspicious_sand,suspicious_gravel";

    /** Schnell-Modus gerade an (vom Mixin gelesen, muss schnell sein). */
    public static volatile boolean FAST;
    private static volatile Set<Block> SHOW = Collections.emptySet();
    private boolean madeBright;
    /** Selbsttest: so oft die Chunks neu aufgebaut. */
    public int rebuilds;

    public UltimateXRayPack() {
        super("UltimateXRayPack", Category.SICHT, "XRay wie das Ultimate-XRay-Paket – sofort an/aus.");
    }

    /** Vom Mixin: wird dieser Block ausgeblendet? */
    public static boolean hidden(BlockBehaviour.BlockStateBase s) {
        if (s.isAir()) return false;
        return !SHOW.contains(s.getBlock());
    }

    private static Set<Block> parse(String list) {
        Set<Block> out = Collections.newSetFromMap(new IdentityHashMap<>());
        for (String part : list.split(",")) {
            String id = part.trim().toLowerCase(java.util.Locale.ROOT);
            if (id.isEmpty()) continue;
            try {
                Identifier rl = id.contains(":") ? Identifier.parse(id) : Identifier.withDefaultNamespace(id);
                BuiltInRegistries.BLOCK.getOptional(rl).ifPresent(out::add);
            } catch (Exception ignored) {}
        }
        return out;
    }

    private void rebuild() {
        // alle Chunks neu bauen (Texturen bleiben, deshalb sofort)
        if (mc.levelRenderer != null && mc.level != null)
            mc.levelRenderer.invalidateCompiledGeometry(mc.level, mc.options, mc.gameRenderer.mainCamera(), mc.getBlockColors());
        rebuilds++;
    }

    @Override
    protected void onEnable() {
        if (mode.is("schnell")) {
            SHOW = parse(visible.str());
            FAST = true;
            mc.smartCull = false; // sonst blendet Minecraft Höhlen hinter "festen" Chunks aus
            Fullbright fb = TeizenClient.modules().get(Fullbright.class);
            madeBright = bright.on() && fb != null && !fb.isEnabled();
            if (madeBright) fb.setEnabled(true);
            rebuild();
            return;
        }
        packOn();
    }

    @Override
    protected void onDisable() {
        if (FAST) {
            FAST = false;
            mc.smartCull = true;
            if (madeBright) { Fullbright fb = TeizenClient.modules().get(Fullbright.class); if (fb != null) fb.setEnabled(false); }
            madeBright = false;
            rebuild();
        }
        if (mode.is("texturpaket") && mc.getResourcePackRepository() != null) {
            String id = pack();
            if (id != null) TexturePacks.set(id, false);
        }
    }

    @Override
    public void onTick() {
        // Liste im Schnell-Modus geändert -> gleich übernehmen
        if (FAST && ticksSinceCheck++ > 20) {
            ticksSinceCheck = 0;
            if (!visible.str().equals(lastList)) { lastList = visible.str(); SHOW = parse(lastList); rebuild(); }
        }
    }

    private int ticksSinceCheck;
    private String lastList = "";

    // ------------------------------------------------------------ Texturpaket-Modus

    private String pack() {
        String n = name.str().isBlank() ? "xray" : name.str();
        return TexturePacks.find(n, "xray", "x-ray");
    }

    private void packOn() {
        if (mc.getResourcePackRepository() == null) return;
        String id = pack();
        if (id != null) { TexturePacks.set(id, true); return; }
        if (!load.on()) {
            Chat.error("Kein XRay-Texturpaket im resourcepacks-Ordner. ///textur → \"Ordner öffnen\" und die .zip reinlegen.");
            setEnabled(false);
            return;
        }
        Chat.info("Kein XRay-Paket gefunden – lade \"Xray Ultimate\" von Modrinth …");
        new Thread(() -> {
            String url = modrinthUrl();
            mc.execute(() -> {
                if (url == null) { Chat.error("Download-Link nicht gefunden. Leg das Paket selbst in den resourcepacks-Ordner."); setEnabled(false); }
                else TexturePacks.download(url);
            });
        }, "teizen-xraypack").start();
    }

    private static String modrinthUrl() {
        try {
            String mcv = dev.teizen.client.compat.Mc.exact();
            var client = java.net.http.HttpClient.newHttpClient();
            for (String q : new String[]{"?game_versions=%5B%22" + mcv + "%22%5D", ""}) {
                var req = java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://api.modrinth.com/v2/project/fake-xray-ultimate/version" + q))
                        .header("User-Agent", "TeizenClient").GET().build();
                String body = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofString()).body();
                var arr = com.google.gson.JsonParser.parseString(body).getAsJsonArray();
                if (arr.isEmpty()) continue;
                return arr.get(0).getAsJsonObject().getAsJsonArray("files").get(0).getAsJsonObject().get("url").getAsString();
            }
        } catch (Exception e) {
            TeizenClient.LOG.warn("XRay-Paket-Link", e);
        }
        return null;
    }

    @Override
    public String info() { return mode.is("schnell") ? "schnell" : "Paket"; }
}
