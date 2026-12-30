package dev.teizen.client.gui;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.ModuleManager;
import dev.teizen.client.core.Profiles;
import dev.teizen.client.core.Profiles.Profile;
import dev.teizen.client.util.Chat;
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
 * Profil-Menü ("Ladeplätze"): beliebig viele Profile. "+ Speichern" packt alle Cheats, die gerade an sind, in ein
 * neues Profil. Laden = genau diese Cheats an, alle anderen aus (Einstellungen bleiben, außer "mit Einstellungen").
 * Links die Liste, rechts das gewählte Profil: umbenennen, Cheats rein/raus, Farbe, Favorit, Taste, kopieren,
 * teilen (Zwischenablage), löschen. Öffnen: Menü-Knopf "Profile" oder ///profil.
 */
public final class ProfilesScreen extends TeizenScreen {
    private static final int BG = 0xE80E0A18, PANEL = 0xF0181226, ROW = 0xC0221A36, ROW_H = 0xE0302448, SEL = 0xF03A2A66,
            BTN = 0xD02A2048, BTN_H = 0xFF4A34A0, GOOD = 0xD0245038, GOOD_H = 0xFF2E9A50, BAD = 0xD0602020, BAD_H = 0xFFC03030;
    private static final int TOP = 46, ROW_HEIGHT = 22;

    private final Screen parent;
    private final Minecraft mc = Minecraft.getInstance();
    private boolean textOn;

    private String selected;
    private final SearchBox search = new SearchBox(), cheatSearch = new SearchBox();
    private int listScroll, cheatScroll;
    /** Name wird gerade bearbeitet. */
    private boolean renaming;
    private String nameEdit = "";
    /** Wartet auf eine Taste für das Profil. */
    private boolean waitKey;
    /** Löschen: erster Klick fragt, zweiter löscht. */
    private long deleteAsk;
    private String toast = "";
    private long toastUntil;

    // Klick-Bereiche
    private final List<Btn> buttons = new ArrayList<>();
    private int listX, listW, listBottom, detX, detW, cheatTop;

    private record Btn(int x, int y, int w, int h, Runnable action, Runnable right) {}

    public ProfilesScreen(Screen parent) {
        super(Component.literal("Profile"));
        this.parent = parent;
        search.autoType = false;
        cheatSearch.autoType = false;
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

    private List<Profile> shownProfiles() {
        String q = search.query.toLowerCase(Locale.ROOT).trim();
        List<Profile> out = new ArrayList<>();
        for (Profile p : Profiles.sorted()) {
            if (q.isEmpty() || p.name().toLowerCase(Locale.ROOT).contains(q)
                    || p.modules().stream().anyMatch(m -> m.toLowerCase(Locale.ROOT).contains(q))) out.add(p);
        }
        return out;
    }

    private List<Module> shownCheats(Profile p) {
        String q = cheatSearch.query.toLowerCase(Locale.ROOT).trim();
        List<Module> in = new ArrayList<>(), rest = new ArrayList<>();
        for (Module m : TeizenClient.modules().all()) {
            if (!ModuleManager.shown(m)) continue;
            if (!q.isEmpty() && !m.name.toLowerCase(Locale.ROOT).contains(q) && !m.category.title.toLowerCase(Locale.ROOT).contains(q)) continue;
            (has(p, m) ? in : rest).add(m);
        }
        in.addAll(rest); // Cheats im Profil zuerst
        return in;
    }

    private static boolean has(Profile p, Module m) {
        for (String s : p.modules()) if (s.equalsIgnoreCase(m.name)) return true;
        return false;
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    private void button(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String label, int col, int hov, int mx, int my, Runnable a) {
        button(g, font, x, y, w, h, label, col, hov, mx, my, a, null);
    }

    private void button(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String label, int col, int hov, int mx, int my, Runnable a, Runnable right) {
        boolean hv = in(mx, my, x, y, w, h);
        g.fill(x, y, x + w, y + h, hv ? hov : col);
        g.fill(x, y + h - 1, x + w, y + h, 0x40000000);
        g.centeredText(font, label, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        buttons.add(new Btn(x, y, w, h, a, right));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        if (!textOn) { textOn = true; TextFocus.on(); }
        Font font = getFont();
        buttons.clear();
        g.fill(0, 0, width, height, BG);

        // ---- Kopf
        g.fill(0, 0, width, 30, 0xF01A0E30);
        g.fill(0, 30, width, 31, 0xFF8B5CF6);
        g.text(font, "§5§lTeizen §f§lProfile", 10, 6, 0xFFFFFFFF, true);
        int on = 0;
        for (Module m : TeizenClient.modules().all()) if (m.isEnabled() && ModuleManager.shown(m)) on++;
        g.text(font, "§7" + Profiles.ownCount() + " eigene · " + on + " Cheats gerade an" + (Profiles.active != null ? " · aktiv: §a" + Profiles.active : ""), 10, 18, 0xFFFFFFFF, false);
        int bx = width - 10;
        int w1 = font.width("Rückgängig") + 14;
        bx -= w1;
        if (Profiles.canUndo()) button(g, font, bx, 7, w1, 16, "Rückgängig", BTN, BTN_H, mx, my, () -> { Profiles.undo(); say("§aWie vorher."); });
        else { g.fill(bx, 7, bx + w1, 23, 0x60202020); g.centeredText(font, "§8Rückgängig", bx + w1 / 2, 11, 0xFFFFFFFF); }
        int w2 = font.width("Alles aus") + 14;
        bx -= w2 + 4;
        button(g, font, bx, 7, w2, 16, "Alles aus", BAD, BAD_H, mx, my, () -> say("§c" + Profiles.allOff() + " Cheats aus §7(Rückgängig geht)"));
        int w3 = font.width("Einfügen") + 14;
        bx -= w3 + 4;
        button(g, font, bx, 7, w3, 16, "Einfügen", BTN, BTN_H, mx, my, this::importClip);
        int w4 = font.width("+ Jetzige Cheats speichern") + 16;
        bx -= w4 + 4;
        button(g, font, bx, 7, w4, 16, "§l+ §fJetzige Cheats speichern", GOOD, GOOD_H, mx, my, this::saveNew);

        // ---- Links: Liste
        listX = 10; listW = Math.max(170, Math.min(260, width * 2 / 5)); listBottom = height - 18;
        search.render(g, font, listX, TOP - 12, listW, mx, my);
        List<Profile> profs = shownProfiles();
        Profile cur = sel();
        int rows = Math.max(1, (listBottom - TOP - 4) / ROW_HEIGHT);
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, profs.size() - rows)));
        int y = TOP + 4;
        for (int i = listScroll; i < profs.size() && y + ROW_HEIGHT <= listBottom; i++) {
            Profile p = profs.get(i);
            boolean act = Profiles.isActive(p), isSel = cur == p, hv = in(mx, my, listX, y, listW, ROW_HEIGHT - 2);
            g.fill(listX, y, listX + listW, y + ROW_HEIGHT - 2, isSel ? SEL : hv ? ROW_H : ROW);
            g.fill(listX, y, listX + 3, y + ROW_HEIGHT - 2, Profiles.COLORS[Math.floorMod(p.color, Profiles.COLORS.length)]);
            String star = p.fav ? "§e★ " : "";
            String nm = star + (act ? "§a§l" : "§f") + p.name();
            int loadW = act ? 40 : 44;
            g.text(font, cut(font, nm, listW - loadW - 14), listX + 8, y + 3, 0xFFFFFFFF, false);
            String sub = "§7" + p.modules().size() + " Cheats" + (p.builtIn() ? " · fertig" : "") + (p.key >= 0 ? " · Taste " + dev.teizen.client.util.Keys.name(p.key) : "");
            g.text(font, cut(font, sub, listW - loadW - 14), listX + 8, y + 12, 0xFFFFFFFF, false);
            final String pn = p.name();
            // Zeile anklicken = auswählen, Rechtsklick = sofort laden
            buttons.add(new Btn(listX, y, listW - loadW - 4, ROW_HEIGHT - 2, () -> { selected = pn; renaming = false; waitKey = false; cheatScroll = 0; }, () -> Profiles.load(pn)));
            button(g, font, listX + listW - loadW - 3, y + 3, loadW, ROW_HEIGHT - 8, act ? "§aAN" : "Laden", act ? GOOD : BTN, act ? GOOD_H : BTN_H, mx, my,
                    () -> { selected = pn; Profiles.load(pn); });
            y += ROW_HEIGHT;
        }
        if (profs.isEmpty()) g.centeredText(font, "§7Kein Profil gefunden.", listX + listW / 2, TOP + 20, 0xFFFFFFFF);
        if (profs.size() > rows) {
            int track = listBottom - TOP - 4, th = Math.max(12, track * rows / profs.size());
            int ty = TOP + 4 + (track - th) * listScroll / Math.max(1, profs.size() - rows);
            g.fill(listX + listW + 2, ty, listX + listW + 4, ty + th, 0xFF8B5CF6);
        }

        // ---- Rechts: gewähltes Profil
        detX = listX + listW + 12; detW = width - detX - 10;
        g.fill(detX, TOP - 12, detX + detW, listBottom, PANEL);
        if (cur != null) details(g, font, cur, mx, my);

        // ---- Fuß
        g.fill(0, height - 14, width, height, 0xC0000000);
        String foot = System.currentTimeMillis() < toastUntil ? toast
                : "§8Esc schließen · Klick = auswählen · Rechtsklick/Laden = genau diese Cheats an, andere aus · Mausrad = scrollen";
        g.centeredText(font, foot, width / 2, height - 11, 0xFFFFFFFF);
    }

    private void details(GuiGraphicsExtractor g, Font font, Profile p, int mx, int my) {
        int x = detX + 8, y = TOP - 6, w = detW - 16;
        int col = Profiles.COLORS[Math.floorMod(p.color, Profiles.COLORS.length)];
        g.fill(detX, TOP - 12, detX + detW, TOP - 10, col);
        // Name (klicken = umbenennen)
        if (renaming) {
            g.fill(x - 1, y - 1, x + w + 1, y + 15, 0xFFFFD040);
            g.fill(x, y, x + w, y + 14, 0xF0100820);
            g.text(font, "§f" + nameEdit + ((System.currentTimeMillis() / 500) % 2 == 0 ? "§e_" : ""), x + 4, y + 3, 0xFFFFFFFF, false);
            g.text(font, "§7Enter = speichern · Esc = abbrechen", x, y + 17, 0xFFFFFFFF, false);
        } else {
            g.text(font, (p.fav ? "§e★ " : "") + "§l" + p.name(), x, y + 2, 0xFFFFFFFF, true);
            if (!p.builtIn()) {
                int nw = font.width((p.fav ? "★ " : "") + "§l" + p.name()) + 8;
                button(g, font, x + nw, y, 70, 13, "Umbenennen", BTN, BTN_H, mx, my, () -> { renaming = true; nameEdit = p.name(); });
            }
            String info = "§7" + p.modules().size() + " Cheats · " + (p.uses == 0 ? "noch nie geladen" : p.uses + "× geladen, zuletzt " + ago(p.lastUsed))
                    + (p.builtIn() ? " · §bfertiges Profil (kopieren zum Ändern)" : "");
            g.text(font, cut(font, info, w), x, y + 17, 0xFFFFFFFF, false);
        }
        y += 30;

        // Schalter-Reihe
        int bw = (w - 3 * 4) / 4;
        button(g, font, x, y, bw, 15, p.fav ? "§e★ Favorit" : "☆ Favorit", BTN, BTN_H, mx, my, () -> { p.fav = !p.fav; dev.teizen.client.core.Config.save(); });
        if (!p.builtIn()) {
            button(g, font, x + (bw + 4), y, bw, 15, "Farbe: " + Profiles.COLOR_NAMES[Math.floorMod(p.color, Profiles.COLORS.length)], BTN, BTN_H, mx, my,
                    () -> { p.color = Math.floorMod(p.color + 1, Profiles.COLORS.length); dev.teizen.client.core.Config.save(); },
                    () -> { p.color = Math.floorMod(p.color - 1, Profiles.COLORS.length); dev.teizen.client.core.Config.save(); });
            button(g, font, x + 2 * (bw + 4), y, bw, 15, p.withSettings ? "§aMit Einstellungen" : "§7Ohne Einstellungen", BTN, BTN_H, mx, my,
                    () -> { p.withSettings = !p.withSettings; dev.teizen.client.core.Config.save();
                        say(p.withSettings ? "§aBeim Laden kommen auch die gespeicherten Einstellungen." : "§7Beim Laden bleiben deine jetzigen Einstellungen."); });
        }
        String keyLabel = waitKey ? "§eTaste drücken …" : p.key >= 0 ? "Taste: " + dev.teizen.client.util.Keys.name(p.key) : "Taste: keine";
        button(g, font, x + 3 * (bw + 4), y, bw, 15, keyLabel, BTN, BTN_H, mx, my, () -> waitKey = !waitKey,
                () -> { p.key = -1; waitKey = false; dev.teizen.client.core.Config.save(); say("§7Taste entfernt."); });
        y += 19;

        // Aktionen
        boolean act = Profiles.isActive(p);
        int aw = (w - 4 * 4) / 5;
        button(g, font, x, y, aw, 16, act ? "§lZurück" : "§lLaden", GOOD, GOOD_H, mx, my, () -> Profiles.load(p.name()));
        if (!p.builtIn()) button(g, font, x + (aw + 4), y, aw, 16, "Überschreiben", BTN, BTN_H, mx, my,
                () -> { if (Profiles.overwrite(p.name())) say("§aMit den jetzigen Cheats überschrieben."); });
        button(g, font, x + 2 * (aw + 4), y, aw, 16, "Kopieren", BTN, BTN_H, mx, my,
                () -> { Profile c = Profiles.duplicate(p.name()); if (c != null) { selected = c.name(); say("§aKopie: §f" + c.name()); } });
        button(g, font, x + 3 * (aw + 4), y, aw, 16, "Teilen", BTN, BTN_H, mx, my, () -> {
            setClip(Profiles.export(p));
            say("§aIn der Zwischenablage – andere können es mit \"Einfügen\" laden.");
        });
        if (!p.builtIn()) {
            boolean ask = System.currentTimeMillis() - deleteAsk < 3000;
            button(g, font, x + 4 * (aw + 4), y, aw, 16, ask ? "§lSicher?" : "Löschen", BAD, BAD_H, mx, my, () -> {
                if (System.currentTimeMillis() - deleteAsk < 3000) { Profiles.delete(p.name()); selected = null; deleteAsk = 0; }
                else deleteAsk = System.currentTimeMillis();
            });
        }
        y += 22;

        // Cheats im Profil (anklicken = rein/raus)
        g.text(font, p.builtIn() ? "§7Cheats in diesem Profil:" : "§7Cheats (anklicken = rein/raus):", x, y, 0xFFFFFFFF, false);
        y += 11;
        cheatSearch.render(g, font, x, y, w, mx, my);
        y += 16;
        cheatTop = y;
        List<Module> list = p.builtIn() ? p.modules().stream().map(n -> TeizenClient.modules().byName(n)).filter(m -> m != null && ModuleManager.shown(m)).toList() : shownCheats(p);
        int cols = Math.max(1, w / 120), cw = (w - (cols - 1) * 4) / cols, rh = 14;
        int rows = Math.max(1, (listBottom - 6 - y) / rh);
        int maxScroll = Math.max(0, (list.size() + cols - 1) / cols - rows);
        cheatScroll = Math.max(0, Math.min(cheatScroll, maxScroll));
        for (int i = cheatScroll * cols; i < list.size(); i++) {
            int r = i / cols - cheatScroll, c = i % cols;
            if (r >= rows) break;
            Module m = list.get(i);
            int cx = x + c * (cw + 4), cy = y + r * rh;
            boolean inside = has(p, m), hv = in(mx, my, cx, cy, cw, rh - 2);
            g.fill(cx, cy, cx + cw, cy + rh - 2, inside ? (hv ? 0xFF2E7A50 : 0xC0245038) : (hv ? ROW_H : 0x90201830));
            g.text(font, cut(font, (inside ? "§a✔ §f" : "§8· §7") + m.name + (m.isEnabled() ? " §8(an)" : ""), cw - 6), cx + 4, cy + 2, 0xFFFFFFFF, false);
            if (!p.builtIn()) buttons.add(new Btn(cx, cy, cw, rh - 2, () -> Profiles.toggleModule(p, m.name), null));
        }
        if (maxScroll > 0) g.text(font, "§8Mausrad für mehr", x + w - font.width("Mausrad für mehr"), listBottom - 10, 0xFFFFFFFF, false);
    }

    private static String ago(long t) {
        long s = Math.max(0, (System.currentTimeMillis() - t) / 1000);
        if (s < 60) return "gerade eben";
        if (s < 3600) return "vor " + s / 60 + " Min";
        if (s < 86400) return "vor " + s / 3600 + " Std";
        return "vor " + s / 86400 + " Tag" + (s / 86400 == 1 ? "" : "en");
    }

    private static String cut(Font font, String s, int w) {
        if (font.width(s) <= w) return s;
        while (s.length() > 1 && font.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private void saveNew() {
        Profile p = Profiles.saveCurrentNew();
        if (p != null) { selected = p.name(); renaming = true; nameEdit = p.name(); say("§aGespeichert – gib ihm gleich einen Namen."); }
    }

    private void importClip() {
        Profile p = Profiles.importText(getClip());
        if (p == null) say("§cIn der Zwischenablage ist kein Teizen-Profil.");
        else { selected = p.name(); say("§aEingefügt: §f" + p.name()); }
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
        double mx = e.x(), my = e.y();
        if (search.click(mx, my)) { cheatSearch.focused = false; return true; }
        if (cheatSearch.click(mx, my)) { search.focused = false; return true; }
        for (Btn b : new ArrayList<>(buttons)) {
            if (!in(mx, my, b.x, b.y, b.w, b.h)) continue;
            if (e.button() == 1) { if (b.right != null) b.right.run(); }
            else b.action.run();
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
        if (Profiles.rename(p.name(), nameEdit)) { selected = nameEdit.trim(); say("§aUmbenannt."); }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int d = -(int) Math.signum(sy);
        if (mx < detX) listScroll = Math.max(0, listScroll + d);
        else cheatScroll = Math.max(0, cheatScroll + d);
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (renaming) {
            if (e.isAllowedChatCharacter() && nameEdit.length() < 24) nameEdit += e.codepointAsString();
            return true;
        }
        if (search.charTyped(e)) { listScroll = 0; return true; }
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
                p.key = -1; say("§7Taste entfernt.");
            } else if (k == TeizenClient.menuKey) {
                say("§cDas ist die Menü-Taste – nimm eine andere.");
            } else {
                p.key = k; say("§aTaste " + dev.teizen.client.util.Keys.name(k) + " lädt jetzt §f" + p.name());
            }
            dev.teizen.client.core.Config.save();
            return true;
        }
        if (renaming) {
            if (k == dev.teizen.client.compat.K.BACKSPACE) { if (!nameEdit.isEmpty()) nameEdit = nameEdit.substring(0, nameEdit.length() - 1); return true; }
            if (k == dev.teizen.client.compat.K.ENTER || k == dev.teizen.client.compat.K.KP_ENTER) { commitRename(); return true; }
            if (k == dev.teizen.client.compat.K.ESCAPE) { renaming = false; return true; }
            return true;
        }
        if (search.keyPressed(e)) { listScroll = 0; return true; }
        if (cheatSearch.keyPressed(e)) { cheatScroll = 0; return true; }
        if (k == dev.teizen.client.compat.K.ESCAPE) { onClose(); return true; }
        return super.keyPressed(e);
    }

    // -------- Selbsttest
    public void testSelect(String name) { selected = name; }

    @Override
    public void onClose() { mc.gui.setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
