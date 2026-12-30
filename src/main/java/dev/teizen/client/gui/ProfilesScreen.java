package dev.teizen.client.gui;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Config;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.ModuleManager;
import dev.teizen.client.core.Profiles;
import dev.teizen.client.core.Profiles.Profile;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Keys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Profil-Menü im Stil des Teizen-Menüs. Nur eigene Profile: "+ Neues Profil" speichert die Cheats, die gerade an
 * sind. Laden = genau diese Cheats an, alle anderen aus (Einstellungen bleiben). Rechts: umbenennen, Cheats
 * rein/raus, Farbe, Favorit, Taste, kopieren, teilen, löschen.
 */
public final class ProfilesScreen extends TeizenScreen {
    private static final int TEXT = 0xFFF4F4F8, SOFT = 0xFFD2D2DE, MUTED = 0xFFA3A3B5, DIM = 0xFF7C7C8E,
            SURF = 0x16FFFFFF, SURF_H = 0x2CFFFFFF, EDGE = 0x34FFFFFF, ON_TEXT = 0xFF6EE7B7, FAV = 0xFFFBBF24,
            RED = 0xC0DC2626, RED_H = 0xFFEF4444, GREEN = 0xC0168A55, GREEN_H = 0xFF22C55E;
    private static final int VIRTUAL_W = 720, VIRTUAL_H = 400;

    private final Screen parent;
    private final Minecraft mc = Minecraft.getInstance();
    private boolean textOn;
    private float uiScale = 1f;

    private String selected;
    private final SearchBox cheatSearch = new SearchBox();
    private int listScroll, cheatScroll;
    private boolean renaming, waitKey;
    private String nameEdit = "";
    private long deleteAsk;
    private String toast = "";
    private long toastUntil;

    private final List<Btn> buttons = new ArrayList<>();
    private int wx, wy, ww, wh, sideW;

    private record Btn(int x, int y, int w, int h, Runnable action, Runnable right) {}

    public ProfilesScreen(Screen parent) {
        super(Component.literal("Profile"));
        this.parent = parent;
        cheatSearch.autoType = false;
        cheatSearch.clean = true;
    }

    @Override
    public void removed() {
        TextFocus.off();
        textOn = false;
        super.removed();
    }

    private void say(String s) { toast = s; toastUntil = System.currentTimeMillis() + 2500; }

    private Profile sel() {
        Profile p = Profiles.get(selected);
        if (p == null) {
            List<Profile> l = Profiles.sorted();
            p = l.isEmpty() ? null : l.get(0);
            selected = p == null ? null : p.name();
        }
        return p;
    }

    private static boolean has(Profile p, Module m) {
        for (String s : p.modules()) if (s.equalsIgnoreCase(m.name)) return true;
        return false;
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    private static int col(Profile p) { return Profiles.COLORS[Math.floorMod(p.color, Profiles.COLORS.length)]; }

    // -------------------------------------------------------- Zeichnen

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        if (!textOn) { textOn = true; TextFocus.on(); }
        int realW = width, realH = height;
        ClickGui.updateColors();
        uiScale = Math.min(1f, Math.min(realW / (float) VIRTUAL_W, realH / (float) VIRTUAL_H)) * Design.menuScale();
        uiScale = Math.min(uiScale, Math.min(realW / 480f, realH / 280f));
        width = Math.round(realW / uiScale);
        height = Math.round(realH / uiScale);
        g.fill(0, 0, realW, realH, 0x60000000);
        g.pose().pushMatrix();
        g.pose().scale(uiScale, uiScale);
        MenuFont.active = true;
        try {
            draw(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale));
        } catch (RuntimeException e) {
            TeizenClient.LOG.warn("Profil-Menü zeichnen", e);
        } finally {
            MenuFont.active = false;
            g.pose().popMatrix();
            width = realW;
            height = realH;
        }
    }

    private void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int c) { MenuFont.text(g, f, s, x, y, c, false); }

    private int tw(Font f, String s) { return MenuFont.width(f, s); }

    private void btn(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String label, int c, int ch, int tc, int mx, int my, Runnable a, Runnable right) {
        boolean hv = in(mx, my, x, y, w, h);
        ClickGui.rr(g, x, y, x + w, y + h, 4, hv ? ch : c);
        MenuFont.centered(g, f, label, x + w / 2, y + (h - 8) / 2, hv ? TEXT : tc);
        buttons.add(new Btn(x, y, w, h, a, right));
    }

    private void btn(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String label, int mx, int my, Runnable a) {
        btn(g, f, x, y, w, h, label, SURF, SURF_H, SOFT, mx, my, a, null);
    }

    private void draw(GuiGraphicsExtractor g, int mx, int my) {
        Font f = getFont();
        buttons.clear();
        ww = Math.min(width - 24, 760);
        wh = Math.min(height - 20, 420);
        wx = (width - ww) / 2;
        wy = (height - wh) / 2;
        sideW = Math.max(150, Math.min(200, ww / 4));
        ClickGui.rr(g, wx - 1, wy - 1, wx + ww + 1, wy + wh + 1, 9, EDGE);
        ClickGui.rr(g, wx, wy, wx + ww, wy + wh, 8, ClickGui.BODY);
        ClickGui.rr(g, wx, wy, wx + sideW, wy + wh, 8, ClickGui.SIDE, true, false);

        side(g, f, mx, my);
        Profile p = sel();
        int bx = wx + sideW + 14, bw = ww - sideW - 28;
        if (p == null) empty(g, f, bx, bw);
        else details(g, f, p, bx, bw, mx, my);

        boolean t = System.currentTimeMillis() < toastUntil;
        String foot = t ? toast : "Esc schließen · Rechtsklick auf ein Profil = sofort laden · Rechtsklick auf \"Jetzige rein\" = nur die jetzigen";
        MenuFont.centered(g, f, foot, wx + sideW + (ww - sideW) / 2, wy + wh - 13, t ? ClickGui.ACCENT_HI : DIM);
    }

    private void side(GuiGraphicsExtractor g, Font f, int mx, int my) {
        int x = wx + 10, w = sideW - 20, y = wy + 12;
        text(g, f, "Profile", x, y, TEXT);
        String cnt = String.valueOf(Profiles.ownCount());
        text(g, f, cnt, x + w - tw(f, cnt), y, DIM);
        y += 16;
        btn(g, f, x, y, w, 16, "+ Neues Profil aus jetzigen", ClickGui.acc(0xC0), ClickGui.ACCENT_HI, TEXT, mx, my, this::saveNew, null);
        y += 20;
        int half = (w - 4) / 2;
        btn(g, f, x, y, half, 14, "Alles aus", mx, my, () -> say(Profiles.allOff() + " Cheats aus – Rückgängig geht"));
        if (Profiles.canUndo()) btn(g, f, x + half + 4, y, half, 14, "Rückgängig", mx, my, () -> { Profiles.undo(); say("Wie vorher."); });
        else { ClickGui.rr(g, x + half + 4, y, x + w, y + 14, 4, 0x0AFFFFFF); MenuFont.centered(g, f, "Rückgängig", x + half + 4 + half / 2, y + 3, 0xFF4A4A58); }
        y += 18;
        btn(g, f, x, y, w, 14, "Profil einfügen", mx, my, this::importClip);
        y += 22;
        ClickGui.rr(g, x, y - 5, x + w, y - 4, 0, 0x14FFFFFF);

        List<Profile> list = Profiles.sorted();
        int rh = 22, bottom = wy + wh - 10;
        int rows = Math.max(1, (bottom - y) / rh);
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, list.size() - rows)));
        Profile cur = sel();
        for (int i = listScroll; i < list.size() && y + rh <= bottom; i++) {
            Profile p = list.get(i);
            boolean act = Profiles.isActive(p), s = p == cur, hv = in(mx, my, x, y, w, rh - 2);
            ClickGui.rr(g, x, y, x + w, y + rh - 2, 5, s ? ClickGui.SEL : hv ? SURF_H : SURF);
            ClickGui.rr(g, x + 4, y + 5, x + 7, y + rh - 7, 1, col(p));
            text(g, f, MenuFont.cut(f, p.name(), w - 30), x + 12, y + 3, s ? TEXT : SOFT);
            String sub = p.modules().size() + " Cheats" + (p.key >= 0 ? " · " + Keys.name(p.key) : "");
            text(g, f, MenuFont.cut(f, sub, w - 30), x + 12, y + 11, DIM);
            if (p.fav) text(g, f, "★", x + w - 10, y + 3, FAV);
            if (act) text(g, f, "an", x + w - 4 - tw(f, "an"), y + 11, ON_TEXT);
            final String pn = p.name();
            buttons.add(new Btn(x, y, w, rh - 2, () -> { selected = pn; renaming = false; waitKey = false; cheatScroll = 0; }, () -> { selected = pn; Profiles.load(pn); }));
            y += rh;
        }
    }

    private void empty(GuiGraphicsExtractor g, Font f, int x, int w) {
        int cy = wy + wh / 2 - 20;
        MenuFont.centered(g, f, "Noch keine Profile", x + w / 2, cy, TEXT);
        MenuFont.centered(g, f, "Schalte die Cheats an, die du willst,", x + w / 2, cy + 16, MUTED);
        MenuFont.centered(g, f, "und klick links auf \"+ Neues Profil\".", x + w / 2, cy + 27, MUTED);
    }

    private void details(GuiGraphicsExtractor g, Font f, Profile p, int x, int w, int mx, int my) {
        int y = wy + 12;
        if (renaming) {
            ClickGui.rr(g, x, y - 2, x + w, y + 14, 4, ClickGui.acc(0x60));
            ClickGui.rr(g, x + 1, y - 1, x + w - 1, y + 13, 4, 0xF0121218);
            text(g, f, nameEdit + ((System.currentTimeMillis() / 500) % 2 == 0 ? "_" : ""), x + 5, y + 2, TEXT);
            text(g, f, "Enter = fertig · Esc = abbrechen", x, y + 18, DIM);
        } else {
            String nm = MenuFont.cut(f, p.name(), w - 90);
            text(g, f, nm, x, y, TEXT);
            btn(g, f, x + tw(f, nm) + 8, y - 3, 70, 14, "Umbenennen", mx, my, () -> { renaming = true; nameEdit = p.name(); });
            String info = p.modules().size() + " Cheats · " + (p.uses == 0 ? "noch nie geladen" : p.uses + "× geladen, zuletzt " + ago(p.lastUsed));
            text(g, f, MenuFont.cut(f, info, w), x, y + 14, MUTED);
        }
        y += 30;

        boolean act = Profiles.isActive(p);
        int lw = 96;
        btn(g, f, x, y, lw, 18, act ? "Zurück" : "Laden", act ? SURF : GREEN, act ? SURF_H : GREEN_H, TEXT, mx, my, () -> Profiles.load(p.name()), null);
        int ax = x + lw + 6, aw = (w - lw - 6 - 3 * 4) / 4;
        btn(g, f, ax, y, aw, 18, "Jetzige rein", SURF, SURF_H, SOFT, mx, my, () -> say(Profiles.addCurrent(p) + " Cheats dazu, die gerade an sind."), () -> {
            if (Profiles.overwrite(p.name())) say("Nur noch die Cheats, die gerade an sind.");
        });
        btn(g, f, ax + (aw + 4), y, aw, 18, "Kopieren", mx, my, () -> { Profile c = Profiles.duplicate(p.name()); if (c != null) { selected = c.name(); say("Kopie: " + c.name()); } });
        btn(g, f, ax + 2 * (aw + 4), y, aw, 18, "Teilen", mx, my, () -> { setClip(Profiles.export(p)); say("In der Zwischenablage – mit \"Profil einfügen\" übernehmen."); });
        boolean ask = System.currentTimeMillis() - deleteAsk < 3000;
        btn(g, f, ax + 3 * (aw + 4), y, aw, 18, ask ? "Sicher?" : "Löschen", ask ? RED : SURF, RED_H, ask ? TEXT : SOFT, mx, my, () -> {
            if (System.currentTimeMillis() - deleteAsk < 3000) { Profiles.delete(p.name()); selected = null; deleteAsk = 0; }
            else deleteAsk = System.currentTimeMillis();
        }, null);
        y += 24;

        int cw = (w - 3 * 4) / 4;
        chip(g, f, x, y, cw, "Favorit", p.fav ? "ja" : "nein", p.fav, mx, my, () -> { p.fav = !p.fav; Config.save(); }, null);
        chip(g, f, x + (cw + 4), y, cw, "Farbe", Profiles.COLOR_NAMES[Math.floorMod(p.color, Profiles.COLORS.length)], true, mx, my,
                () -> { p.color = Math.floorMod(p.color + 1, Profiles.COLORS.length); Config.save(); },
                () -> { p.color = Math.floorMod(p.color - 1, Profiles.COLORS.length); Config.save(); });
        ClickGui.rr(g, x + (cw + 4) + cw - 12, y + 4, x + (cw + 4) + cw - 6, y + 10, 2, col(p));
        chip(g, f, x + 2 * (cw + 4), y, cw, "Einstellungen", p.withSettings ? "mit" : "ohne", p.withSettings, mx, my,
                () -> { p.withSettings = !p.withSettings; Config.save(); say(p.withSettings ? "Beim Laden kommen auch die gespeicherten Einstellungen." : "Beim Laden bleiben deine Einstellungen."); }, null);
        chip(g, f, x + 3 * (cw + 4), y, cw, "Taste", waitKey ? "drücken…" : p.key >= 0 ? Keys.name(p.key) : "keine", p.key >= 0 || waitKey, mx, my,
                () -> waitKey = !waitKey, () -> { p.key = -1; waitKey = false; Config.save(); say("Taste entfernt."); });
        y += 22;

        text(g, f, "Cheats im Profil", x, y, SOFT);
        String hint = "anklicken = rein/raus · grünes an = gerade eingeschaltet";
        text(g, f, hint, x + w - tw(f, hint), y, DIM);
        y += 12;
        cheatSearch.render(g, f, x, y, w, mx, my);
        y += 20;
        String q = cheatSearch.query.toLowerCase(Locale.ROOT).trim();
        List<Module> list = new ArrayList<>(), rest = new ArrayList<>();
        for (Module m : TeizenClient.modules().all()) {
            if (!ModuleManager.shown(m)) continue;
            if (!q.isEmpty() && !m.name.toLowerCase(Locale.ROOT).contains(q) && !m.category.title.toLowerCase(Locale.ROOT).contains(q)) continue;
            (has(p, m) ? list : rest).add(m);
        }
        list.addAll(rest);
        int cols = Math.max(1, w / 128), cwid = (w - (cols - 1) * 4) / cols, rh = 16;
        int bottom = wy + wh - 20;
        int rows = Math.max(1, (bottom - y) / rh);
        int maxScroll = Math.max(0, (list.size() + cols - 1) / cols - rows);
        cheatScroll = Math.max(0, Math.min(cheatScroll, maxScroll));
        for (int i = cheatScroll * cols; i < list.size(); i++) {
            int r = i / cols - cheatScroll, c = i % cols;
            if (r >= rows) break;
            Module m = list.get(i);
            int cx = x + c * (cwid + 4), cy = y + r * rh;
            boolean on = has(p, m), hv = in(mx, my, cx, cy, cwid, rh - 3);
            ClickGui.rr(g, cx, cy, cx + cwid, cy + rh - 3, 4, on ? (hv ? ClickGui.SEL_H : ClickGui.SEL) : (hv ? SURF_H : SURF));
            int sx = cx + cwid - 18;
            ClickGui.rr(g, sx, cy + 3, sx + 14, cy + rh - 6, 3, on ? ClickGui.ACCENT : 0x46FFFFFF);
            ClickGui.rr(g, on ? sx + 8 : sx + 1, cy + 4, on ? sx + 13 : sx + 6, cy + rh - 7, 2, TEXT);
            String label = MenuFont.cut(f, m.name, cwid - 26 - (m.isEnabled() ? tw(f, " an") : 0));
            text(g, f, label, cx + 5, cy + 3, on ? TEXT : MUTED);
            if (m.isEnabled()) text(g, f, "an", cx + 5 + tw(f, label) + 4, cy + 3, ON_TEXT);
            buttons.add(new Btn(cx, cy, cwid, rh - 3, () -> Profiles.toggleModule(p, m.name), null));
        }
    }

    private void chip(GuiGraphicsExtractor g, Font f, int x, int y, int w, String label, String value, boolean on, int mx, int my, Runnable a, Runnable right) {
        boolean hv = in(mx, my, x, y, w, 15);
        ClickGui.rr(g, x, y, x + w, y + 15, 4, hv ? SURF_H : SURF);
        text(g, f, label, x + 5, y + 4, MUTED);
        int vx = x + w - 5 - tw(f, value) - (label.equals("Farbe") ? 10 : 0);
        text(g, f, value, vx, y + 4, on ? ClickGui.ACCENT_HI : DIM);
        buttons.add(new Btn(x, y, w, 15, a, right));
    }

    private static String ago(long t) {
        long s = Math.max(0, (System.currentTimeMillis() - t) / 1000);
        if (s < 60) return "gerade eben";
        if (s < 3600) return "vor " + s / 60 + " Min";
        if (s < 86400) return "vor " + s / 3600 + " Std";
        return "vor " + s / 86400 + " Tag" + (s / 86400 == 1 ? "" : "en");
    }

    private void saveNew() {
        Profile p = Profiles.saveCurrentNew();
        if (p == null) { say("Ging nicht."); return; }
        selected = p.name(); renaming = true; nameEdit = p.name();
        say(p.modules().isEmpty() ? "Leeres Profil – klick rechts die Cheats an, die rein sollen." : "Gespeichert – gib ihm einen Namen.");
    }

    private void importClip() {
        Profile p = Profiles.importText(getClip());
        if (p == null) say("In der Zwischenablage ist kein Teizen-Profil.");
        else { selected = p.name(); say("Eingefügt: " + p.name()); }
    }

    private void setClip(String s) {
        try { mc.keyboardHandler.setClipboard(s); } catch (Throwable t) { Chat.error("Zwischenablage geht nicht."); }
    }

    private String getClip() {
        try { return mc.keyboardHandler.getClipboard(); } catch (Throwable t) { return ""; }
    }

    // -------------------------------------------------------- Eingabe

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        double mx = e.x() / uiScale, my = e.y() / uiScale;
        if (cheatSearch.click(mx, my)) return true;
        for (Btn b : new ArrayList<>(buttons)) {
            if (!in(mx, my, b.x, b.y, b.w, b.h)) continue;
            if (renaming) commitRename();
            if (e.button() == 1) { if (b.right != null) b.right.run(); }
            else if (b.action != null) b.action.run();
            Clicks.play(1f);
            return true;
        }
        if (renaming) commitRename();
        return super.mouseClicked(e, doubleClick);
    }

    private void commitRename() {
        Profile p = sel();
        renaming = false;
        if (p == null || nameEdit.trim().equals(p.name())) return;
        if (Profiles.rename(p.name(), nameEdit)) { selected = nameEdit.trim(); say("Umbenannt."); }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int d = -(int) Math.signum(sy);
        if (mx / uiScale < wx + sideW) listScroll = Math.max(0, listScroll + d);
        else cheatScroll = Math.max(0, cheatScroll + d);
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (renaming) {
            if (e.isAllowedChatCharacter() && nameEdit.length() < 24) nameEdit += e.codepointAsString();
            return true;
        }
        if (cheatSearch.charTyped(e)) { cheatScroll = 0; return true; }
        return super.charTyped(e);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (waitKey) {
            Profile p = sel();
            waitKey = false;
            if (p == null) return true;
            if (k == dev.teizen.client.compat.K.ESCAPE || k == dev.teizen.client.compat.K.BACKSPACE || k == dev.teizen.client.compat.K.DELETE) {
                p.key = -1; say("Taste entfernt.");
            } else if (k == TeizenClient.menuKey) {
                say("Das ist die Menü-Taste – nimm eine andere.");
            } else {
                p.key = k; say("Taste " + Keys.name(k) + " lädt jetzt " + p.name());
            }
            Config.save();
            return true;
        }
        if (renaming) {
            if (k == dev.teizen.client.compat.K.BACKSPACE) { if (!nameEdit.isEmpty()) nameEdit = nameEdit.substring(0, nameEdit.length() - 1); return true; }
            if (k == dev.teizen.client.compat.K.ENTER || k == dev.teizen.client.compat.K.KP_ENTER) { commitRename(); return true; }
            if (k == dev.teizen.client.compat.K.ESCAPE) { renaming = false; return true; }
            return true;
        }
        if (cheatSearch.keyPressed(e)) { cheatScroll = 0; return true; }
        if (k == dev.teizen.client.compat.K.ESCAPE) { onClose(); return true; }
        return super.keyPressed(e);
    }

    @Override
    public void onClose() { mc.gui.setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
