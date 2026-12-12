package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Config;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.ModuleManager;
import dev.teizen.client.core.Setting;
import dev.teizen.client.gui.ClickGui;
import dev.teizen.client.gui.Clicks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Schnellmenü: Taste gedrückt halten -> ein Rad mit deinen Lieblings-Funktionen erscheint. Maus in eine Richtung,
 * Taste loslassen = diese Funktion an/aus. (Taste im Menü bei "Schnellmenü" festlegen.)
 */
public final class QuickMenu extends Module {
    private final Setting what = add(Setting.choice("inhalt", "Was im Rad ist: deine Favoriten (bis 8) oder die zuletzt benutzten", "favoriten", "favoriten", "zuletzt"));

    public QuickMenu() {
        super("Schnellmenue", Category.SONSTIGES, "Taste halten = Rad mit 8 Lieblings-Funktionen, Maus hinbewegen, loslassen = an/aus.");
    }

    public List<Module> entries() {
        List<Module> l = new ArrayList<>();
        List<Module> src = what.is("zuletzt") ? ClickGui.recent() : TeizenClient.modules().favorites();
        for (Module m : src) if (ModuleManager.shown(m) && !(m instanceof QuickMenu) && l.size() < 8) l.add(m);
        return l;
    }

    @Override
    public void toggle() {
        if (mc.gui.screen() != null || mc.player == null) return;
        mc.gui.setScreen(new Wheel(this));
    }

    @Override
    public void setEnabled(boolean on) { if (on) toggle(); }

    /** Das Rad. */
    public static final class Wheel extends dev.teizen.client.gui.TeizenScreen {
        private final QuickMenu owner;
        private final List<Module> list;
        private int hovered = -1;
        private int lastMx = Integer.MIN_VALUE, lastMy = Integer.MIN_VALUE;
        public boolean released;

        Wheel(QuickMenu owner) {
            super(Component.literal("Schnellmenü"));
            this.owner = owner;
            this.list = owner.entries();
        }

        @Override
        public boolean isPauseScreen() { return false; }

        /** Kein verschwommener Hintergrund – die Welt bleibt klar. */
        @Override
        public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {}

        @Override
        public void tick() {
            // Taste losgelassen -> gewählte Funktion umschalten und zu
            if (owner.key >= 0 && !dev.teizen.client.compat.V.isKeyDown(owner.key)) finish();
        }

        /** Gewählte Funktion umschalten und schließen (auch per Klick). */
        public void finish() {
            if (released) return;
            released = true;
            net.minecraft.client.Minecraft.getInstance().gui.setScreen(null);
            if (hovered >= 0 && hovered < list.size()) {
                Module m = list.get(hovered);
                m.toggle();
                ClickGui.noteUsed(m);
                Config.save();
            }
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean dbl) { finish(); return true; }

        /** Selbsttest. */
        public void hover(int i) { hovered = i; }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
            int cx = width / 2, cy = height / 2, r = 70;
            if (list.isEmpty()) {
                g.centeredText(font, "§7Noch keine Favoriten – im Menü Sterne setzen", cx, cy, 0xFFFFFFFF);
                return;
            }
            double dx = mx - cx, dy = my - cy;
            if (lastMx == Integer.MIN_VALUE) { lastMx = mx; lastMy = my; } // erstes Bild: Maus steht noch in der Mitte
            boolean moved = mx != lastMx || my != lastMy;
            lastMx = mx; lastMy = my;
            if (!moved) { /* Auswahl bleibt, bis die Maus bewegt wird */ }
            else if (dx * dx + dy * dy > 18 * 18) {
                double ang = Math.atan2(dy, dx) + Math.PI / 2;
                if (ang < 0) ang += Math.PI * 2;
                hovered = (int) Math.round(ang / (Math.PI * 2) * list.size()) % list.size();
            } else hovered = -1;
            ClickGui.rr(g, cx - 14, cy - 14, cx + 14, cy + 14, 14, 0xA0000000);
            for (int i = 0; i < list.size(); i++) {
                double a = i * Math.PI * 2 / list.size() - Math.PI / 2;
                int x = cx + (int) (Math.cos(a) * r), y = cy + (int) (Math.sin(a) * r);
                Module m = list.get(i);
                String t = m.name;
                int w = font.width(t) + 14;
                boolean h = i == hovered;
                int col = h ? 0xE0000000 | (ClickGui.accentNow() & 0xFFFFFF) : 0xC0101018;
                ClickGui.rr(g, x - w / 2, y - 9, x + w / 2, y + 9, 6, col);
                g.fill(x - w / 2 + 3, y - 2, x - w / 2 + 6, y + 2, m.isEnabled() ? 0xFF22C55E : 0xFF71717A);
                g.text(font, t, x - w / 2 + 9, y - 4, 0xFFFFFFFF, false);
            }
        }
    }
}
