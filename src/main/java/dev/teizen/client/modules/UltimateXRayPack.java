package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.TexturePacks;

/**
 * UltimateXRayPack: schaltet das Texturpaket "Ultimate XRay" direkt an und aus (Modul an = Paket an, aus = aus) –
 * auch per Taste. Eigenes Modul, hat nichts mit dem XRay-Modul zu tun. Findet jedes Paket mit "xray" im Namen;
 * liegt keins im resourcepacks-Ordner, wird "Fake Xray Ultimate" von Modrinth geladen.
 */
public final class UltimateXRayPack extends Module {
    private final Setting name = add(Setting.text("name", "Teil vom Paket-Namen (z.B. ultimate xray)", "xray"));
    private final Setting load = add(Setting.bool("laden", "Fehlt das Paket: automatisch von Modrinth laden", true));

    public UltimateXRayPack() {
        super("UltimateXRayPack", Category.SICHT, "Texturpaket Ultimate XRay direkt an/aus.");
    }

    private String pack() {
        String n = name.str().isBlank() ? "xray" : name.str();
        return TexturePacks.find(n, "xray", "x-ray");
    }

    @Override
    protected void onEnable() {
        if (mc.getResourcePackRepository() == null) return;
        String id = pack();
        if (id != null) { TexturePacks.set(id, true); return; }
        if (!load.on()) {
            Chat.error("Kein XRay-Texturpaket im resourcepacks-Ordner. ///textur → \"Ordner öffnen\" und die .zip reinlegen.");
            setEnabled(false);
            return;
        }
        Chat.info("Kein XRay-Paket gefunden – lade \"Fake Xray Ultimate\" von Modrinth …");
        new Thread(() -> {
            String url = modrinthUrl();
            mc.execute(() -> {
                if (url == null) { Chat.error("Download-Link nicht gefunden. Leg das Paket selbst in den resourcepacks-Ordner."); setEnabled(false); }
                else TexturePacks.download(url); // lädt und macht es gleich an
            });
        }, "teizen-xraypack").start();
    }

    @Override
    protected void onDisable() {
        if (mc.getResourcePackRepository() == null) return;
        String id = pack();
        if (id != null) TexturePacks.set(id, false);
    }

    /** Neueste passende Version von "fake-xray-ultimate" für diese Minecraft-Version. */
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
            dev.teizen.client.TeizenClient.LOG.warn("XRay-Paket-Link", e);
        }
        return null;
    }
}
