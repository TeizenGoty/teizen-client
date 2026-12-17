package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * ESP-Stil: gemeinsame Einstellungen für alle Anzeigen in der Welt (ItemESP, StorageESP, PortalFinder, BarrierSicht).
 * Die Einstellungen gelten immer, auch wenn der Schalter aus ist.
 */
public final class ESPStil extends Module {
    private final Setting text = add(Setting.number("text", "Größe der Texte über Dingen in Prozent", 70, 30, 150));
    private final Setting icon = add(Setting.number("symbol", "Größe der Item-Symbole in Prozent", 60, 30, 150));
    private final Setting perf = add(Setting.choice("leistung", "Wie viel Leistung die Anzeigen brauchen: sparsam = wenig (seltener aktualisieren, weniger Rahmen), normal, hoch = alles",
            "normal", "sparsam", "normal", "hoch"));

    public ESPStil() {
        super("ESPStil", Category.SICHT, "Größe und Leistungsverbrauch aller Anzeigen (Items, Kisten, Portale, Barrieren) einstellen.");
    }

    private static ESPStil get() { return TeizenClient.modules() == null ? null : TeizenClient.modules().get(ESPStil.class); }

    public static float textScale() { ESPStil s = get(); return s == null ? 0.7f : (float) (s.text.num() / 100.0); }
    public static float iconScale() { ESPStil s = get(); return s == null ? 0.6f : (float) (s.icon.num() / 100.0); }

    private static int level() { ESPStil s = get(); return s == null ? 1 : s.perf.is("sparsam") ? 0 : s.perf.is("hoch") ? 2 : 1; }

    /** Alle wie viele Ticks die Anzeigen neu suchen. */
    public static int interval() { return new int[]{8, 4, 2}[level()]; }
    /** Höchstens so viele normale Items. */
    public static int maxItems() { return new int[]{40, 120, 300}[level()]; }
    /** Höchstens so viele Rahmen (Barrieren). */
    public static int maxBoxes() { return new int[]{150, 600, 4000}[level()]; }
    /** Höchstens so viele Texte pro Bild. */
    public static int maxLabels() { return new int[]{12, 40, 80}[level()]; }

    /** Text in eingestellter Größe, waagerecht um cx zentriert. */
    public static void label(GuiGraphicsExtractor g, Font font, String t, int cx, int y, int color) {
        float s = textScale();
        if (s > 0.98f && s < 1.02f) { g.text(font, t, cx - font.width(t) / 2, y, color, true); return; }
        g.pose().pushMatrix();
        g.pose().translate((float) cx, (float) y);
        g.pose().scale(s, s);
        g.text(font, t, -font.width(t) / 2, 0, color, true);
        g.pose().popMatrix();
    }
}
