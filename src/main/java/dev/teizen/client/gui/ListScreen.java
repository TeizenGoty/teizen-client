package dev.teizen.client.gui;

import dev.teizen.client.compat.K;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Supplier;

/** Einfaches Teizen-Fenster mit einer Liste (Bild + Text), scrollbar – für Verlust-Liste, Amboss-Planer, Bot-Statistik … */
public final class ListScreen extends TeizenScreen {
    /** Eine Zeile: Bild (oder leer) und Text; header = Überschrift. */
    public record Line(ItemStack icon, String text, boolean header) {
        public static Line of(ItemStack i, String t) { return new Line(i, t, false); }
        public static Line text(String t) { return new Line(ItemStack.EMPTY, t, false); }
        public static Line head(String t) { return new Line(ItemStack.EMPTY, t, true); }
    }

    private final String title, window;
    private final Supplier<List<Line>> lines;
    private int scroll, maxScroll;
    /** Selbsttest: zuletzt gezeigte Zeilen. */
    public List<Line> shown = List.of();

    public ListScreen(String title, String window, Supplier<List<Line>> lines) {
        super(Component.literal(title));
        this.title = title;
        this.window = window;
        this.lines = lines;
    }

    public static void open(String title, String window, Supplier<List<Line>> lines) {
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(new ListScreen(title, window, lines)));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        ClickGui.updateColors();
        boolean full = Design.fullscreen(window);
        int x0 = full ? 6 : Math.max(6, width / 2 - 220), y0 = full ? 6 : Math.max(6, height / 2 - 150);
        int x1 = full ? width - 6 : Math.min(width - 6, width / 2 + 220), y1 = full ? height - 6 : Math.min(height - 6, height / 2 + 150);
        g.fill(0, 0, width, height, 0x60000000);
        ClickGui.rr(g, x0, y0, x1, y1, 9, ClickGui.BODY | 0x40000000);
        MenuFont.active = true;
        try {
            MenuFont.text(g, font, "§l" + title, x0 + 12, y0 + 10, 0xFFFFFFFF, false);
            MenuFont.text(g, font, "§7Esc = zu · Mausrad = scrollen", x1 - 12 - MenuFont.width(font, "§7Esc = zu · Mausrad = scrollen"), y0 + 10, 0xFFFFFFFF, false);
            try { shown = lines.get(); } catch (Throwable t) { shown = List.of(Line.text("§cFehler: " + t)); }
            int top = y0 + 26, bottom = y1 - 8;
            scroll = Math.max(0, Math.min(scroll, maxScroll));
            int y = top - scroll, content = 0;
            g.enableScissor(x0, top, x1, bottom);
            for (Line l : shown) {
                int h = l.header() ? 16 : (l.icon() != null && !l.icon().isEmpty() ? 18 : 11);
                if (y + h > top && y < bottom) {
                    if (l.header()) {
                        ClickGui.rr(g, x0 + 10, y + 2, x1 - 10, y + 14, 4, ClickGui.acc(0x40));
                        MenuFont.text(g, font, "§l" + l.text(), x0 + 16, y + 4, 0xFFFFFFFF, false);
                    } else if (l.icon() != null && !l.icon().isEmpty()) {
                        g.item(l.icon(), x0 + 14, y + 1);
                        g.itemDecorations(font, l.icon(), x0 + 14, y + 1);
                        MenuFont.text(g, font, MenuFont.cut(font, l.text(), x1 - x0 - 50), x0 + 36, y + 5, 0xFFFFFFFF, false);
                    } else MenuFont.text(g, font, MenuFont.cut(font, l.text(), x1 - x0 - 30), x0 + 16, y + 1, 0xFFFFFFFF, false);
                }
                y += h;
                content += h;
            }
            g.disableScissor();
            maxScroll = Math.max(0, content - (bottom - top));
            scroll = Math.max(0, Math.min(scroll, maxScroll));
        } finally {
            MenuFont.active = false;
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (sy * 20)));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == K.ESCAPE) { onClose(); return true; }
        return super.keyPressed(e);
    }
}
