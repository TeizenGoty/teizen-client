package dev.teizen.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Kleine Popups auf dem Bildschirm (Position, Größe und Dauer in den Einstellungen). */
public final class Popup {
    private Popup() {}

    private record Msg(String text, long start, int color, float scale) {}

    private static final List<Msg> LIST = new ArrayList<>();
    /** Für den Selbsttest. */
    public static String last;
    public static int shown;

    public static void show(String text) { show(text, 0xFF8B5CF6); }

    public static void show(String text, int color) { show(text, color, 1f); }

    /** Popup mit eigener Größe (z.B. Werkzeug-Warnung). */
    public static void show(String text, int color, float scale) {
        synchronized (LIST) {
            LIST.removeIf(m -> m.text.equals(text) || m.text.replaceAll("[0-9]", "").equals(text.replaceAll("[0-9]", "")));
            LIST.add(new Msg(text, System.currentTimeMillis(), color, scale));
            while (LIST.size() > 5) LIST.remove(0);
        }
        last = text.replaceAll("§.", "");
        shown++;
    }

    public static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.font == null) return;
        Design d = Design.get();
        long dur = (long) ((d == null ? 3 : d.popupDauer.num()) * 1000);
        float sc = d == null ? 1f : (float) (d.popupGroesse.num() / 100.0);
        String pos = d == null ? "oben" : d.popupOrt.str();
        long now = System.currentTimeMillis();
        List<Msg> l;
        synchronized (LIST) {
            LIST.removeIf(m -> now - m.start > dur);
            if (LIST.isEmpty()) return;
            l = new ArrayList<>(LIST);
        }
        int sw = (int) (g.guiWidth() / sc), sh = (int) (g.guiHeight() / sc);
        g.pose().pushMatrix();
        g.pose().scale(sc, sc);
        int lh = 16;
        int total = l.size() * lh;
        int y = switch (pos) {
            case "mitte" -> sh / 2 - total / 2 - 20;
            case "unten" -> sh - 70 - total;
            case "untenrechts" -> sh - 10 - total;
            default -> 8; // oben, obenrechts
        };
        boolean right = pos.endsWith("rechts");
        int corner = Math.round(4 * Design.cornerScale());
        for (Msg m : l) {
            long age = now - m.start;
            float a = Math.min(1f, Math.min(age / 150f, (dur - age) / 300f));
            if (a <= 0.02f) { y += lh; continue; }
            int tw = mc.font.width(m.text);
            int w = tw + 14;
            int x = right ? sw - w - 6 : (sw - w) / 2;
            float ms = m.scale;
            g.pose().pushMatrix();
            if (Math.abs(ms - 1f) > 0.01f) {
                float ax = right ? sw - 6 : sw / 2f;
                g.pose().translate(ax, y);
                g.pose().scale(ms, ms);
                g.pose().translate(-ax, -y);
            }
            int bg = ((int) (0xD8 * a) << 24) | 0x0E0E16;
            ClickGui.rr(g, x, y, x + w, y + lh - 2, corner, bg);
            g.fill(x + 2, y + 2, x + 4, y + lh - 4, ((int) (255 * a) << 24) | (m.color & 0xFFFFFF));
            g.text(mc.font, m.text, x + 8, y + 3, ((int) (255 * a) << 24) | 0xFFFFFF, false);
            g.pose().popMatrix();
            y += Math.round(lh * ms);
        }
        g.pose().popMatrix();
    }
}
