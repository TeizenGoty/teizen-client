package dev.teizen.client.gui;

import com.google.gson.JsonObject;
import dev.teizen.client.compat.K;
import dev.teizen.client.modules.VillagerListe;
import dev.teizen.client.modules.VillagerListe.V;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/**
 * Villager-Liste: jeder gemerkte Dorfbewohner als eigene Karte mit allen seinen Trades. Suchen (einfach tippen),
 * sortieren, auswählen (wird in der Welt markiert, VillagerRoller nimmt ihn), hinlaufen, vergessen.
 */
public final class VillagerListScreen extends TeizenScreen {
    private final Screen parent;
    private int scroll, maxScroll;
    private String query = "";
    /** 0 = Entfernung, 1 = bester Preis, 2 = Beruf. */
    private static int sort;
    private static boolean onlyKnown;
    private final List<Object[]> hits = new ArrayList<>();
    private long clearAsk;
    /** Selbsttest: gezeigte Villager (Reihenfolge wie im Fenster). */
    public final List<UUID> shown = new ArrayList<>();

    private static final int[] RATE_COL = {0xFF22C55E, 0xFFEAB308, 0xFFEF4444};
    private static final String[] RATE_TXT = {"gut", "mittel", "schlecht"};

    public VillagerListScreen(Screen parent) {
        super(Component.literal("Villager-Liste"));
        this.parent = parent;
    }

    public static void open(Screen parent) {
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(new VillagerListScreen(parent)));
    }

    /** Aus dem Chat: einen Tick später öffnen (sonst schließt der Chat das Fenster gleich wieder). */
    public static void openLater() {
        var mc = Minecraft.getInstance();
        mc.execute(() -> mc.execute(() -> mc.gui.setScreen(new VillagerListScreen(null))));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------ Daten

    private boolean matches(JsonObject o) {
        if (query.isBlank()) return true;
        String t = VillagerListe.searchText(o), q = query.trim().toLowerCase(Locale.ROOT).replace('_', ' ');
        if (t.contains(q)) return true;
        for (var en : Suggest.match(Suggest.all(Suggest.Source.ENCHANTS, null), q))
            if (t.contains(en.id().toLowerCase(Locale.ROOT).replace('_', ' ')) || t.contains(en.label().toLowerCase(Locale.ROOT))) return true;
        return false;
    }

    private List<JsonObject> rows(V v) {
        if (v.offers == null) return null;
        List<JsonObject> l = new ArrayList<>();
        for (JsonObject o : v.offers) if (matches(o)) l.add(o);
        return l;
    }

    private static int bestPrice(List<JsonObject> rows) {
        int b = Integer.MAX_VALUE;
        if (rows != null) for (JsonObject o : rows) if (o.get("a").getAsString().endsWith("emerald")) b = Math.min(b, o.get("ab").getAsInt());
        return b;
    }

    private List<V> list() {
        var mc = Minecraft.getInstance();
        String dim = mc.level == null ? "" : mc.level.dimension().identifier().toString();
        List<V> l = new ArrayList<>();
        for (V v : VillagerListe.ALL.values()) {
            if (onlyKnown && v.offers == null) continue;
            if (!query.isBlank()) {
                List<JsonObject> r = rows(v);
                boolean profHit = VillagerListe.profName(v.prof).toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
                if (!profHit && (r == null || r.isEmpty())) continue;
            }
            l.add(v);
        }
        Comparator<V> byDist = Comparator.comparingDouble(v -> (v.dim.equals(dim) ? 0 : 1e7) + VillagerListe.distance(v));
        Comparator<V> c = switch (sort) {
            case 1 -> Comparator.<V>comparingInt(v -> bestPrice(rows(v))).thenComparing(byDist);
            case 2 -> Comparator.<V, String>comparing(v -> VillagerListe.profName(v.prof)).thenComparing(Comparator.<V>comparingInt(v -> -v.level)).thenComparing(byDist);
            default -> byDist;
        };
        l.sort(c);
        // ausgewählter immer oben
        l.sort(Comparator.comparingInt(v -> v.id.equals(VillagerListe.selected) ? 0 : 1));
        return l;
    }

    // ------------------------------------------------------------ Zeichnen

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        ClickGui.updateColors();
        boolean full = Design.fullscreen("villagerhandel");
        int x0 = full ? 6 : Math.max(6, width / 2 - 320), y0 = full ? 6 : Math.max(6, height / 2 - 175);
        int x1 = full ? width - 6 : Math.min(width - 6, width / 2 + 320), y1 = full ? height - 6 : Math.min(height - 6, height / 2 + 175);
        g.fill(0, 0, width, height, 0x60000000);
        ClickGui.rr(g, x0, y0, x1, y1, 9, ClickGui.BODY | 0x40000000);
        hits.clear();
        MenuFont.active = true;
        try {
            // ---- links
            int sx = x0 + 8, sw = 124, y = y0 + 10;
            MenuFont.text(g, font, "§lVILLAGER-LISTE", sx, y, 0xFFFFFFFF, false);
            y += 13;
            int known = 0;
            for (V v : VillagerListe.ALL.values()) if (v.offers != null) known++;
            MenuFont.text(g, font, "§7" + VillagerListe.ALL.size() + " Villager · " + known + " mit Trades", sx, y, 0xFFFFFFFF, false);
            y += 14;
            boolean sc = VillagerListe.scanning();
            y = button(g, sx, y, sw, sc ? "§lScan stoppen" : "§lScannen (hinlaufen)", sc ? 0xFFEF4444 : 0xFF10B981, "scan", mx, my);
            if (sc) { MenuFont.text(g, font, MenuFont.cut(font, "§7" + VillagerListe.scanInfo, sw), sx, y, 0xFFFFFFFF, false); y += 11; }
            y += 4;
            MenuFont.text(g, font, "§8SORTIEREN", sx + 2, y, 0xFFFFFFFF, false);
            y += 11;
            String[] sorts = {"Entfernung", "Bester Preis", "Beruf"};
            for (int i = 0; i < 3; i++) y = tab(g, sx, y, sw, sorts[i], sort == i, "sort" + i, mx, my);
            y += 4;
            MenuFont.text(g, font, "§8ANZEIGEN", sx + 2, y, 0xFFFFFFFF, false);
            y += 11;
            y = tab(g, sx, y, sw, (onlyKnown ? "✔ " : "") + "Nur mit Trades", onlyKnown, "known", mx, my);
            y += 6;
            V sel = VillagerListe.selected == null ? null : VillagerListe.ALL.get(VillagerListe.selected);
            MenuFont.text(g, font, "§8AUSGEWÄHLT", sx + 2, y, 0xFFFFFFFF, false);
            y += 11;
            if (sel == null) { MenuFont.text(g, font, "§7keiner – auf eine Karte klicken", sx + 2, y, 0xFFFFFFFF, false); y += 12; }
            else {
                g.item(VillagerListe.profIcon(sel.prof), sx, y - 2);
                MenuFont.text(g, font, MenuFont.cut(font, "§a" + VillagerListe.profName(sel.prof) + " §7" + Math.round(VillagerListe.distance(sel)) + " m", sw - 20), sx + 19, y + 2, 0xFFFFFFFF, false);
                y += 18;
                y = button(g, sx, y, sw, "Abwählen", 0x40FFFFFF, "unsel", mx, my);
            }
            if (y + 24 < y1 - 26) {
                MenuFont.text(g, font, "§8Ausgewählt = grün markiert,", sx + 2, y + 2, 0xFFFFFFFF, false);
                MenuFont.text(g, font, "§8VillagerRoller nimmt ihn.", sx + 2, y + 12, 0xFFFFFFFF, false);
            }
            // unten links: leeren
            boolean ask = System.currentTimeMillis() - clearAsk < 6000;
            button(g, sx, y1 - 24, sw, ask ? "§lWirklich leeren?" : "Liste leeren", ask ? 0xFFEF4444 : 0x30FFFFFF, "clear", mx, my);

            // ---- oben rechts: zurück / zu
            String back = parent != null ? "§lZurück" : "§lSchließen";
            int bw = 70, bx0 = x1 - 10 - bw, by = y0 + 7;
            boolean hb = mx >= bx0 && mx < bx0 + bw && my >= by && my < by + 15;
            ClickGui.rr(g, bx0, by, bx0 + bw, by + 15, 5, hb ? ClickGui.ACCENT_HI : ClickGui.ACCENT);
            MenuFont.centered(g, font, back, bx0 + bw / 2, by + 4, 0xFFFFFFFF);
            hits.add(new Object[]{bx0, by, bx0 + bw, by + 15, "back"});

            int cx = sx + sw + 10, cw = x1 - cx - 10;
            // Suche
            int sby = y0 + 8, sbw = Math.min(cw - bw - 12, 300);
            ClickGui.rr(g, cx, sby, cx + sbw, sby + 13, 4, 0x22FFFFFF);
            boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
            MenuFont.text(g, font, MenuFont.cut(font, query.isEmpty() ? "§7Tippen zum Suchen (z.B. mending, diamant, bibliothekar)" + (blink ? "_" : "")
                    : "§f" + query + (blink ? "_" : "") + " §8(Rücktaste = löschen)", sbw - 8), cx + 5, sby + 3, 0xFFFFFFFF, false);

            int top = y0 + 28, bottom = y1 - 8;
            List<V> l = list();
            shown.clear();
            scroll = Math.max(0, Math.min(scroll, maxScroll));
            g.enableScissor(cx, top, x1, bottom);
            int cols = cw >= 600 ? 2 : 1, gap = 8, colW = (cw - gap * (cols - 1)) / cols;
            int[] colY = new int[cols];
            for (int i = 0; i < cols; i++) colY[i] = top - scroll;
            if (l.isEmpty()) {
                String msg = VillagerListe.ALL.isEmpty() ? "§7Noch keine Villager. Klick einen Villager an oder drück §fScannen§7."
                        : "§7Nichts gefunden für \"" + query + "\".";
                MenuFont.text(g, font, msg, cx, top + 4, 0xFFFFFFFF, false);
            }
            for (V v : l) {
                int c = 0;
                for (int i = 1; i < cols; i++) if (colY[i] < colY[c]) c = i;
                int x = cx + c * (colW + gap);
                colY[c] += card(g, v, x, colY[c], colW, mx, my, top, bottom) + 6;
                shown.add(v.id);
            }
            g.disableScissor();
            int content = 0;
            for (int cy : colY) content = Math.max(content, cy + scroll - top);
            maxScroll = Math.max(0, content - (bottom - top));
            scroll = Math.max(0, Math.min(scroll, maxScroll));
        } finally {
            MenuFont.active = false;
        }
    }

    private int button(GuiGraphicsExtractor g, int x, int y, int w, String label, int col, String id, int mx, int my) {
        boolean hv = mx >= x && mx < x + w && my >= y && my < y + 15;
        ClickGui.rr(g, x, y, x + w, y + 15, 5, hv ? (col | 0xFF000000) : col);
        MenuFont.centered(g, font, label, x + w / 2, y + 4, 0xFFFFFFFF);
        hits.add(new Object[]{x, y, x + w, y + 15, id});
        return y + 18;
    }

    private int tab(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean cur, String id, int mx, int my) {
        boolean hv = mx >= x && mx < x + w && my >= y && my < y + 13;
        if (cur || hv) ClickGui.rr(g, x, y, x + w, y + 13, 4, cur ? ClickGui.SEL : 0x22FFFFFF);
        MenuFont.text(g, font, (cur ? "§f§l" : "§7") + label, x + 6, y + 3, 0xFFFFFFFF, false);
        hits.add(new Object[]{x, y, x + w, y + 13, id});
        return y + 14;
    }

    private void hit(int x0, int y0, int x1, int y1, int top, int bottom, Object id) {
        if (y1 > top && y0 < bottom) hits.add(new Object[]{x0, Math.max(top, y0), x1, Math.min(bottom, y1), id});
    }

    /** Eine Villager-Karte. @return Höhe */
    private int card(GuiGraphicsExtractor g, V v, int x, int y, int w, int mx, int my, int top, int bottom) {
        List<JsonObject> rows = rows(v);
        int n = rows == null ? 1 : Math.max(1, rows.size());
        int h = 28 + n * 18 + 4;
        if (y > bottom || y + h < top) return h; // nicht sichtbar: nur Platz
        boolean sel = v.id.equals(VillagerListe.selected);
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + h && my >= top && my < bottom;
        ClickGui.rr(g, x, y, x + w, y + h, 6, sel ? 0x3022C55E : hov ? 0x22FFFFFF : 0x14FFFFFF);
        if (sel) { g.fill(x, y + 4, x + 2, y + h - 4, 0xFF22C55E); }
        // Kopf
        g.item(VillagerListe.profIcon(v.prof), x + 5, y + 5);
        var mc = Minecraft.getInstance();
        boolean here = mc.level != null && v.dim.equals(mc.level.dimension().identifier().toString());
        String where = (here ? Math.round(VillagerListe.distance(v)) + " m" : v.dim.replace("minecraft:", "")) + " · " + (int) Math.floor(v.x) + " " + (int) Math.floor(v.y) + " " + (int) Math.floor(v.z);
        // Knöpfe rechts
        int bx = x + w - 6;
        String[][] btns = {{"✕", "forget:"}, {"Hingehen", "walk:"}, {sel ? "✔ Ausgewählt" : "Auswählen", "sel:"}};
        for (String[] b : btns) {
            int bw = MenuFont.width(font, b[0]) + 12;
            bx -= bw;
            boolean hb = mx >= bx && mx < bx + bw && my >= y + 5 && my < y + 19 && my >= top && my < bottom;
            int col = b[1].equals("sel:") ? (sel ? 0xE022C55E : hb ? ClickGui.ACCENT_HI : ClickGui.ACCENT) : b[1].equals("forget:") ? (hb ? 0xC0EF4444 : 0x30FFFFFF) : (hb ? 0x50FFFFFF : 0x30FFFFFF);
            ClickGui.rr(g, bx, y + 5, bx + bw, y + 19, 5, col);
            MenuFont.centered(g, font, b[0], bx + bw / 2, y + 8, 0xFFFFFFFF);
            hit(bx, y + 5, bx + bw, y + 19, top, bottom, b[1] + v.id);
            bx -= 4;
        }
        int textW = bx - (x + 25) - 4;
        MenuFont.text(g, font, MenuFont.cut(font, "§f§l" + VillagerListe.profName(v.prof) + " §r§7· " + VillagerListe.levelName(v.level), textW), x + 25, y + 4, 0xFFFFFFFF, false);
        MenuFont.text(g, font, MenuFont.cut(font, "§8" + where + (v.scanned > 0 ? " · " + ago(v.scanned) : ""), textW), x + 25, y + 14, 0xFFFFFFFF, false);
        // ganze Kopfzeile anklickbar = auswählen
        hit(x, y, bx, y + 24, top, bottom, "sel:" + v.id);
        // Trades
        int ty = y + 28;
        if (rows == null) {
            MenuFont.text(g, font, "§7Trades noch unbekannt – Villager anklicken oder Scannen", x + 8, ty + 4, 0xFFFFFFFF, false);
            return h;
        }
        if (rows.isEmpty()) {
            MenuFont.text(g, font, "§7(Beruf passt zur Suche, kein Trade)", x + 8, ty + 4, 0xFFFFFFFF, false);
            return h;
        }
        for (JsonObject o : rows) {
            int px = x + 8;
            boolean out = o.get("out").getAsBoolean();
            g.item(new ItemStack(VillagerListe.item(o.get("a").getAsString())), px, ty);
            String an = String.valueOf(o.get("an").getAsInt());
            MenuFont.text(g, font, "§f" + an, px + 17, ty + 5, 0xFFFFFFFF, false);
            px += 20 + MenuFont.width(font, an);
            if (o.has("b")) {
                g.item(new ItemStack(VillagerListe.item(o.get("b").getAsString())), px, ty);
                String bn = String.valueOf(o.get("bn").getAsInt());
                MenuFont.text(g, font, "§f" + bn, px + 17, ty + 5, 0xFFFFFFFF, false);
                px += 20 + MenuFont.width(font, bn);
            }
            px = Math.max(px, x + 78);
            MenuFont.text(g, font, "§8→", px, ty + 5, 0xFFFFFFFF, false);
            px += 10;
            g.item(new ItemStack(VillagerListe.item(o.get("r").getAsString())), px, ty);
            px += 19;
            // Name / Verzauberungen
            String name;
            int rate = -1;
            if (o.has("ench")) {
                StringBuilder sb = new StringBuilder();
                for (var e : o.getAsJsonArray("ench")) {
                    JsonObject en = e.getAsJsonObject();
                    int lv = en.get("lv").getAsInt(), max = en.get("max").getAsInt();
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(en.get("name").getAsString()).append(max > 1 ? " " + Suggest.roman(lv) : "").append(lv >= max ? " §a(max)§f" : "");
                    if (en.has("rate")) rate = en.get("rate").getAsInt();
                }
                name = sb.toString();
            } else name = o.get("name").getAsString() + (o.get("rn").getAsInt() > 1 ? " ×" + o.get("rn").getAsInt() : "");
            int badge = rate >= 0 ? 52 : 0, outW = out ? MenuFont.width(font, "ausverkauft") + 6 : 0;
            MenuFont.text(g, font, MenuFont.cut(font, (out ? "§8" : "§f") + name, x + w - px - 8 - badge - outW), px, ty + 5, 0xFFFFFFFF, false);
            int rx = x + w - 8;
            if (out) { rx -= outW; MenuFont.text(g, font, "§causverkauft", rx, ty + 5, 0xFFFFFFFF, false); }
            if (rate >= 0) {
                rx -= badge;
                ClickGui.rr(g, rx, ty + 3, rx + 48, ty + 15, 5, (RATE_COL[rate] & 0xFFFFFF) | 0xC0000000);
                MenuFont.centered(g, font, "§l" + RATE_TXT[rate], rx + 24, ty + 5, 0xFFFFFFFF);
            }
            ty += 18;
        }
        return h;
    }

    private static String ago(long t) {
        long m = Math.max(0, (System.currentTimeMillis() - t) / 60000);
        return m < 1 ? "gerade gescannt" : m < 60 ? "vor " + m + " min" : m < 1440 ? "vor " + m / 60 + " h" : "vor " + m / 1440 + " Tagen";
    }

    // ------------------------------------------------------------ Bedienung

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        for (Object[] h : hits) {
            if (e.x() < (int) h[0] || e.x() >= (int) h[2] || e.y() < (int) h[1] || e.y() >= (int) h[3]) continue;
            Clicks.play(1f);
            String a = (String) h[4];
            act(a);
            return true;
        }
        return super.mouseClicked(e, dbl);
    }

    /** Auch für den Selbsttest. */
    public void act(String a) {
        var mc = Minecraft.getInstance();
        if (a.equals("back")) onClose();
        else if (a.equals("scan")) {
            if (VillagerListe.scanning()) VillagerListe.stopScan();
            else { mc.gui.setScreen(null); VillagerListe.startScan(); }
        } else if (a.startsWith("sort")) { sort = a.charAt(4) - '0'; scroll = 0; }
        else if (a.equals("known")) { onlyKnown = !onlyKnown; scroll = 0; }
        else if (a.equals("unsel")) VillagerListe.select(null);
        else if (a.equals("clear")) {
            if (System.currentTimeMillis() - clearAsk < 6000) { VillagerListe.clearAll(); clearAsk = 0; }
            else clearAsk = System.currentTimeMillis();
        } else if (a.startsWith("sel:")) VillagerListe.select(UUID.fromString(a.substring(4)));
        else if (a.startsWith("walk:")) {
            UUID id = UUID.fromString(a.substring(5));
            if (!id.equals(VillagerListe.selected)) VillagerListe.select(id);
            if (mc.player != null) mc.player.closeContainer();
            mc.gui.setScreen(null);
            VillagerListe.walkTo(id);
        } else if (a.startsWith("forget:")) VillagerListe.forget(UUID.fromString(a.substring(7)));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (sy * 24)));
        return true;
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent e) {
        if (e.isAllowedChatCharacter() && query.length() < 30) { query += e.codepointAsString(); scroll = 0; return true; }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == K.ESCAPE) { onClose(); return true; }
        if (e.key() == K.BACKSPACE && !query.isEmpty()) { query = query.substring(0, query.length() - 1); scroll = 0; return true; }
        return super.keyPressed(e);
    }

    @Override
    public void onClose() { Minecraft.getInstance().gui.setScreen(parent); }

    public void setQuery(String q) { query = q; scroll = 0; }

    public static void setSort(int s) { sort = s; }

    public int maxScroll() { return maxScroll; }
}
