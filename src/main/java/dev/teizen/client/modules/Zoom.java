package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;

/** Zoom: verkleinert das Sichtfeld (wie OptiFine-Zoom), solange das Modul an ist. Beim Ausschalten kommt dein altes Sichtfeld zurück. */
public final class Zoom extends Module {
    private final Setting level = add(Setting.number("zoom", "Sichtfeld beim Zoomen (kleiner = näher ran, 30 ist das Minimum)", 30, 30, 110));
    private int saved = -1;

    public Zoom() {
        super("Zoom", Category.SICHT, "Zoomt ran (kleineres Sichtfeld). Ausschalten stellt dein Sichtfeld wieder her.");
    }

    /** Aktuelles Sichtfeld aus den Optionen (Grad), -1 wenn nicht lesbar. */
    private static int read() {
        try {
            Object v = mc.options.fov().get();
            return v instanceof Number n ? n.intValue() : -1;
        } catch (Throwable t) { return -1; }
    }

    @SuppressWarnings("unchecked")
    private static void write(int v) {
        try { ((net.minecraft.client.OptionInstance<Integer>) mc.options.fov()).set(v); } catch (Throwable ignored) { }
    }

    @Override
    protected void onEnable() {
        if (mc.options == null) return;
        int cur = read();
        if (cur > 0) saved = cur;
        write(level.integer());
    }

    @Override
    protected void onDisable() {
        if (mc.options != null && saved > 0) write(saved);
        saved = -1;
    }

    @Override
    public void onTick() {
        // Einstellung live nachführen
        if (mc.options != null && saved > 0 && read() != level.integer()) write(level.integer());
    }

    /** Für den Selbsttest. */
    public int savedFov() { return saved; }

    @Override
    public String info() { return level.integer() + "°"; }
}
