package dev.teizen.client.gui;

import dev.teizen.client.compat.K;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** "Alle anzeigen": der ganze Bildschirm voll mit allem, was man in das Feld eintragen kann – mit Bild und Suche. */
public final class SuggestScreen extends TeizenScreen {
    private final Screen parent;
    private final String title;
    private final List<Suggest.Entry> all;
    private final Consumer<Suggest.Entry> pick;
    private String query = "";
    private int scroll, maxScroll;
    private final List<int[]> cells = new ArrayList<>();
    private List<Suggest.Entry> shown = List.of();

    public SuggestScreen(Screen parent, String title, List<Suggest.Entry> all, Consumer<Suggest.Entry> pick) {
        super(Component.literal("Alle: " + title));
        this.parent = parent;
        this.title = title;
        this.all = all;
        this.pick = pick;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private static final int CW = 132, CH = 20;

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        ClickGui.updateColors();
        g.fill(0, 0, width, height, 0xE00B0B11);
        MenuFont.active = true;
        try {
            MenuFont.text(g, font, "§l" + title + " – alles zur Auswahl", 14, 10, 0xFFFFFFFF, false);
            // Suchfeld
            ClickGui.rr(g, 14, 24, Math.min(width - 14, 320), 40, 5, 0x22FFFFFF);
            boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
            MenuFont.text(g, font, query.isEmpty() ? "§7Tippen zum Suchen…" + (blink ? "_" : "") : "§f" + query + (blink ? "_" : ""), 20, 29, 0xFFFFFFFF, false);
            shown = query.isBlank() ? all : Suggest.match(all, query);
            MenuFont.text(g, font, "§7" + shown.size() + " Einträge · Klick = übernehmen · Esc = zurück", Math.min(width - 14, 320) + 8, 29, 0xFFFFFFFF, false);
            int cols = Math.max(1, (width - 28) / (CW + 4));
            int top = 48, bottom = height - 8;
            int rows = (shown.size() + cols - 1) / cols;
            int content = rows * (CH + 3);
            maxScroll = Math.max(0, content - (bottom - top));
            scroll = Math.max(0, Math.min(scroll, maxScroll));
            cells.clear();
            g.enableScissor(0, top, width, bottom);
            for (int i = 0; i < shown.size(); i++) {
                int c = i % cols, r = i / cols;
                int x = 14 + c * (CW + 4), y = top + r * (CH + 3) - scroll;
                if (y + CH < top || y > bottom) continue;
                Suggest.Entry e = shown.get(i);
                boolean h = mx >= x && mx < x + CW && my >= y && my < y + CH && my >= top && my < bottom;
                ClickGui.rr(g, x, y, x + CW, y + CH, 5, h ? ClickGui.acc(0x70) : 0x16FFFFFF);
                if (e.icon() != null && !e.icon().isEmpty()) g.item(e.icon(), x + 2, y + 2);
                MenuFont.text(g, font, MenuFont.cut(font, "§f" + e.label(), CW - 24), x + 21, y + 3, 0xFFFFFFFF, false);
                MenuFont.text(g, font, MenuFont.cut(font, "§8" + e.id() + (e.maxLevel() > 0 ? " · max " + Suggest.roman(e.maxLevel()) : ""), CW - 24), x + 21, y + 11, 0xFFFFFFFF, false);
                cells.add(new int[]{x, Math.max(y, top), x + CW, Math.min(y + CH, bottom), i});
            }
            g.disableScissor();
        } finally {
            MenuFont.active = false;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        for (int[] c : cells)
            if (e.x() >= c[0] && e.x() < c[2] && e.y() >= c[1] && e.y() < c[3]) {
                Suggest.Entry en = shown.get(c[4]);
                Clicks.play(1.1f);
                net.minecraft.client.Minecraft.getInstance().gui.setScreen(parent);
                pick.accept(en);
                return true;
            }
        return super.mouseClicked(e, dbl);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (sy * 24)));
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (e.isAllowedChatCharacter() && query.length() < 40) { query += e.codepointAsString(); scroll = 0; }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (k == K.BACKSPACE && !query.isEmpty()) { query = query.substring(0, query.length() - 1); scroll = 0; return true; }
        if (k == K.ESCAPE) { net.minecraft.client.Minecraft.getInstance().gui.setScreen(parent); return true; }
        if ((k == K.ENTER || k == K.KP_ENTER) && !shown.isEmpty()) {
            Suggest.Entry en = shown.get(0);
            net.minecraft.client.Minecraft.getInstance().gui.setScreen(parent);
            pick.accept(en);
            return true;
        }
        return true;
    }

    /** Selbsttest. */
    public void setQuery(String q) { query = q; }

    public int shownCount() { return shown.size(); }
}
