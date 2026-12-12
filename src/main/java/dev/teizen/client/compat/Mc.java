package dev.teizen.client.compat;

/** Welche Minecraft-Version läuft? (ohne Minecraft-Klassen, darf auch früh im Mixin-Plugin benutzt werden) */
public final class Mc {
    private Mc() {}

    /** Code-Familie: "26.3" für 26.3 und neuer (26.4 nutzt denselben Versions-Code), sonst "26.2". */
    public static String running() {
        String v = exact();
        return v.startsWith("26.2") ? "26.2" : "26.3";
    }

    /** Genaue Minecraft-Version, z.B. "26.4" oder "26.4.1". */
    public static String exact() {
        try {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("minecraft")
                    .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("26.2");
        } catch (Throwable t) {
            return "26.2";
        }
    }
}
