package dev.teizen.client.gui;

import dev.teizen.client.core.Config;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import dev.teizen.client.compat.K;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Einstellungs-Zeilen eines Cheats – gemeinsam für das Menü und den Bearbeiten-Bildschirm.
 * Schalter: Klick = an/aus · Auswahl: Klick = weiter · Zahl/Text: Klick, eintippen, Enter ·
 * Liste (z.B. Erze): Klick klappt auf, "alle" = alle an/aus, dann einzeln an/aus.
 */
public final class SettingRows {
    public enum Kind { SETTING, MULTI_ALL, MULTI_OPTION, CHOICE_OPTION }

    public record Row(Kind kind, Setting setting, String option) {}

    private static final Set<String> openMulti = new HashSet<>();

    static {
        // Erz-Listen gleich aufgeklappt zeigen: ein Klick auf "alle", dann einzeln abwählen
        openMulti.add("XRay/erze");
        openMulti.add("AutoMine/erze");
        openMulti.add("StructureFinder/strukturen");
        openMulti.add("Autopilot/wegpunkt"); // Wegpunkte gleich als Liste zeigen
        openMulti.add("XRay/schematicfehler"); // Fehler-Arten gleich zum Anhaken zeigen
        openMulti.add("XRay/schematicbloecke"); // Blöcke gleich zum Anhaken zeigen
    }

    private Setting editing;
    private Module editingModule;
    private String buffer = "";
    private String error = "";

    private static String key(Module m, Setting s) { return m.name + "/" + s.name; }

    /** Alle Zeilen eines Cheats (aufgeklappte Listen mit ihren Einträgen). */
    public static List<Row> rows(Module m) {
        List<Row> out = new ArrayList<>();
        for (Setting s : m.settings.values()) {
            out.add(new Row(Kind.SETTING, s, null));
            if (s.type == Setting.Type.MULTI && openMulti.contains(key(m, s))) {
                out.add(new Row(Kind.MULTI_ALL, s, null));
                for (String c : s.choiceList()) out.add(new Row(Kind.MULTI_OPTION, s, c));
            }
            // Auswahl mit Live-Liste (Wegpunkte): aufgeklappt jede Möglichkeit als eigene Zeile zum Anklicken
            if (s.type == Setting.Type.CHOICE && s.isDynamic() && openMulti.contains(key(m, s)))
                for (String c : s.choiceList()) out.add(new Row(Kind.CHOICE_OPTION, s, c));
        }
        return out;
    }

    /** Liste sofort aufklappen (z.B. Erze beim XRay). */
    public static void open(Module m, Setting s) { openMulti.add(key(m, s)); }

    public boolean isEditing() { return editing != null; }

    // ------------------------------------------------------------ Autokorrektur
    private int editX, editY, editW, editH;
    private boolean editSeen;
    private int suggSel, suggScroll;
    private String suggFor = null;
    private final List<int[]> suggHits = new ArrayList<>();
    private final List<Suggest.Entry> suggShown = new ArrayList<>();
    private int[] allBtn;
    /** Für den Selbsttest: zuletzt gezeigte Vorschläge. */
    public static List<String> lastSuggestions = new ArrayList<>();

    private Suggest.Source source() { return editing == null ? null : Suggest.sourceFor(editingModule, editing); }

    private List<Suggest.Entry> currentSuggestions() {
        Suggest.Source src = source();
        if (src == null) return List.of();
        boolean multi = Suggest.multi(editing);
        String tok = Suggest.token(buffer, multi);
        List<Suggest.Entry> l = Suggest.match(Suggest.all(src, editing), tok);
        if (!tok.equals(suggFor)) { suggFor = tok; suggSel = 0; suggScroll = 0; }
        return l;
    }

    /** Vorschläge sichtbar? (5 Zeilen, scrollbar, darunter "Alle anzeigen") */
    public void renderSuggestions(GuiGraphicsExtractor g, Font font, int mx, int my, int screenH) {
        suggHits.clear();
        suggShown.clear();
        allBtn = null;
        if (editing == null || !editSeen) return;
        List<Suggest.Entry> l = currentSuggestions();
        lastSuggestions = new ArrayList<>();
        for (int i = 0; i < Math.min(5, l.size()); i++) lastSuggestions.add(l.get(i).id());
        if (l.isEmpty() && source() == null) return;
        int rows = Math.min(5, l.size());
        int rh = 13, boxH = rows * rh + 13 + 2;
        int x = editX, w = Math.max(editW, 150), y = editY + editH + 1;
        if (y + boxH > screenH - 2) y = editY - boxH - 1;
        suggScroll = Math.max(0, Math.min(suggScroll, Math.max(0, l.size() - 5)));
        ClickGui.rr(g, x, y, x + w, y + boxH, 4, 0xF0141420);
        for (int i = 0; i < rows; i++) {
            int idx = suggScroll + i;
            Suggest.Entry e = l.get(idx);
            int ry = y + 1 + i * rh;
            boolean sel = idx == suggSel, hov = mx >= x && mx < x + w && my >= ry && my < ry + rh;
            if (sel || hov) ClickGui.rr(g, x + 1, ry, x + w - 1, ry + rh, 3, sel ? ClickGui.acc(0x60) : 0x22FFFFFF);
            if (e.icon() != null && !e.icon().isEmpty()) {
                g.pose().pushMatrix();
                g.pose().translate(x + 3, ry + 1);
                g.pose().scale(0.7f, 0.7f);
                g.item(e.icon(), 0, 0);
                g.pose().popMatrix();
            }
            String t = "§f" + e.label() + (e.label().equalsIgnoreCase(e.id()) ? "" : " §8" + e.id());
            MenuFont.text(g, font, MenuFont.cut(font, t, w - 20), x + 17, ry + 3, 0xFFFFFFFF, false);
            suggHits.add(new int[]{x, ry, x + w, ry + rh, idx});
            suggShown.add(e);
        }
        if (l.size() > 5) { // Scrollbalken
            int view = rows * rh, th = Math.max(8, view * 5 / l.size());
            int ty = y + 1 + (int) ((long) (view - th) * suggScroll / Math.max(1, l.size() - 5));
            g.fill(x + w - 3, ty, x + w - 1, ty + th, 0x90FFFFFF);
        }
        int by = y + 1 + rows * rh;
        boolean hb = mx >= x && mx < x + w && my >= by && my < by + 13;
        ClickGui.rr(g, x + 1, by, x + w - 1, by + 13, 3, hb ? ClickGui.acc(0x80) : 0x18FFFFFF);
        String al = l.isEmpty() ? "§7Nichts passt – §fAlle anzeigen ▸" : "§fAlle anzeigen ▸ §7(" + Suggest.all(source(), editing).size() + ")";
        MenuFont.text(g, font, al, x + 6, by + 3, 0xFFFFFFFF, false);
        allBtn = new int[]{x, by, x + w, by + 13};
    }

    /** Klick in die Vorschläge? */
    public boolean clickSuggestion(double mx, double my) {
        if (editing == null) return false;
        for (int[] h : suggHits)
            if (mx >= h[0] && mx < h[2] && my >= h[1] && my < h[3]) { take(currentSuggestions().get(h[4])); return true; }
        if (allBtn != null && mx >= allBtn[0] && mx < allBtn[2] && my >= allBtn[1] && my < allBtn[3]) {
            Suggest.Source src = source();
            Setting s = editing;
            var mc = net.minecraft.client.Minecraft.getInstance();
            var back = mc.gui.screen();
            mc.gui.setScreen(new SuggestScreen(back, s.name, Suggest.all(src, s), e -> { if (editing == s) take(e); }));
            return true;
        }
        return false;
    }

    public boolean scrollSuggestion(double mx, double my, double dy) {
        if (editing == null || suggHits.isEmpty()) return false;
        int[] f = suggHits.get(0), l = suggHits.get(suggHits.size() - 1);
        if (mx < f[0] || mx >= f[2] || my < f[1] || my >= l[3]) return false;
        suggScroll = Math.max(0, suggScroll - (int) Math.signum(dy));
        return true;
    }

    /** Vorschlag übernehmen. */
    public void take(Suggest.Entry e) {
        boolean multi = Suggest.multi(editing);
        boolean wantLevel = source() == Suggest.Source.ITEMS_AND_ENCHANTS || source() == Suggest.Source.ENCHANTS;
        buffer = Suggest.apply(buffer, e, multi, wantLevel);
        suggFor = null;
        error = "";
        Clicks.play(1.1f);
    }

    /** Selbsttest: so tun, als würde getippt. */
    public void typeForTest(String text) { buffer = text; error = ""; }

    public String buffer() { return buffer; }

    public Setting editing() { return editing; }

    private static void checkbox(GuiGraphicsExtractor g, int x, int y, boolean on) {
        ClickGui.rr(g, x, y, x + 8, y + 8, 2, on ? ClickGui.ACCENT : 0x40FFFFFF);
        if (on) g.fill(x + 3, y + 3, x + 5, y + 5, 0xFFFFFFFF);
    }

    public void render(GuiGraphicsExtractor g, Font font, Module m, Row r, int x, int y, int w, int h, int mouseX, int mouseY) {
        Setting s = r.setting();
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int ty = y + (h - 8) / 2;
        switch (r.kind()) {
            case MULTI_ALL -> {
                ClickGui.rr(g, x, y, x + w, y + h, 3, hover ? 0x2AFFFFFF : 0x10FFFFFF);
                checkbox(g, x + 12, ty, s.allSelected());
                MenuFont.text(g, font, "§falle " + (s.allSelected() ? "§7(alle aus)" : "§7(alle an)"), x + 24, ty, 0xFFFFFFFF, false);
                return;
            }
            case MULTI_OPTION -> {
                ClickGui.rr(g, x, y, x + w, y + h, 3, hover ? 0x2AFFFFFF : 0x10FFFFFF);
                boolean on = s.isOn(r.option());
                checkbox(g, x + 18, ty, on);
                String label = s.optionLabel(r.option());
                if (MenuFont.width(font, label) > w - 34) label = MenuFont.cut(font, label, w - 34);
                MenuFont.text(g, font, (on ? "§f" : "§7") + label, x + 30, ty, 0xFFFFFFFF, false);
                return;
            }
            case CHOICE_OPTION -> {
                boolean on = r.option().equalsIgnoreCase(s.str());
                ClickGui.rr(g, x, y, x + w, y + h, 3, on ? ClickGui.acc(0x50) : (hover ? 0x2AFFFFFF : 0x10FFFFFF));
                ClickGui.rr(g, x + 12, ty, x + 20, ty + 8, 4, on ? ClickGui.ACCENT : 0x40FFFFFF);
                if (on) ClickGui.rr(g, x + 14, ty + 2, x + 18, ty + 6, 2, 0xFFFFFFFF);
                String label = s.optionLabel(r.option());
                if (MenuFont.width(font, label) > w - 30) label = MenuFont.cut(font, label, w - 30);
                MenuFont.text(g, font, (on ? "§f" : "§7") + label, x + 25, ty, 0xFFFFFFFF, false);
                return;
            }
            default -> { }
        }
        if (s.type == Setting.Type.ACTION) {
            // Knopf
            ClickGui.rr(g, x, y, x + w, y + h, 3, hover ? ClickGui.acc(0xA0) : ClickGui.acc(0x66));
                        String l = "§f▶ " + s.str();
            if (MenuFont.width(font, l) > w - 10) l = MenuFont.cut(font, l, w - 10);
            MenuFont.text(g, font, l, x + 8, ty, 0xFFFFFFFF, false);
            if (hover) ClickGui.tip(g, font, MenuFont.comp(s.description), mouseX, mouseY);
            return;
        }
        boolean isEditing = s == editing;
        if (isEditing) { editX = x; editY = y; editW = w; editH = h; editSeen = true; }
        ClickGui.rr(g, x, y, x + w, y + h, 3, isEditing ? ClickGui.acc(0x50) : (hover ? 0x2AFFFFFF : 0x14FFFFFF));
        String label;
        if (isEditing) {
            boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
            String vis = buffer;
            boolean cut = false;
            while (!vis.isEmpty() && MenuFont.width(font, "§7" + s.name + ": §e" + (cut ? "…" : "") + vis + "_") > w - 10) {
                vis = vis.substring(1);
                cut = true;
            }
            label = "§7" + s.name + ": §e" + (cut ? "…" : "") + vis + (blink ? "_" : " ");
            g.fill(x + 3, y + h - 1, x + w - 3, y + h, ClickGui.ACCENT_HI);
        } else {
            String value = switch (s.type) {
                case BOOL -> s.on() ? "§aan" : "§caus";
                case MULTI -> "§f" + s.display() + (openMulti.contains(key(m, s)) ? " §7▾" : " §7▸");
                case CHOICE -> "§f" + s.display() + (s.isDynamic() ? (openMulti.contains(key(m, s)) ? " §7▾" : " §7▸") : "");
                default -> "§f" + s.display();
            };
            label = "§7" + s.name + ": " + value;
            if (MenuFont.width(font, label) > w - 10) label = MenuFont.cut(font, label, w - 10);
        }
        MenuFont.text(g, font, label, x + 8, ty, 0xFFFFFFFF, false);
        if (hover && !isEditing) {
            String extra = switch (s.type) {
                case NUMBER -> " (anklicken = Zahl eintippen, " + Setting.fmt(s.min) + " bis " + Setting.fmt(s.max) + ")";
                case TEXT -> " (anklicken = Text eintippen)";
                case MULTI -> " (anklicken = Liste auf/zu, Rechtsklick = Text eintippen)";
                case CHOICE -> s.choiceList().size() <= 6 ? " (" + String.join(" / ", s.choiceList()) + ")" : " (" + s.choiceList().size() + " zur Auswahl – klicken)";
                default -> "";
            };
            ClickGui.tip(g, font, MenuFont.comp(s.description + extra), mouseX, mouseY);
        }
    }

    /** Klick auf eine Zeile. */
    public void click(Module m, Row r, int button) {
        Setting s = r.setting();
        switch (r.kind()) {
            case MULTI_ALL -> s.toggleAll();
            case MULTI_OPTION -> s.toggleOption(r.option());
            case CHOICE_OPTION -> s.setText(r.option());
            case SETTING -> {
                switch (s.type) {
                    case BOOL -> s.setBool(!s.on());
                    case CHOICE -> {
                        if (s.isDynamic()) { // Liste auf/zu, gewählt wird in der Liste
                            if (!openMulti.remove(key(m, s))) openMulti.add(key(m, s));
                            break;
                        }
                        List<String> c = s.choiceList();
                        int i = Math.max(0, c.indexOf(s.str()));
                        s.setText(c.get((i + (button == 1 ? c.size() - 1 : 1)) % c.size()));
                    }
                    case NUMBER, TEXT -> startEdit(m, s);
                    case MULTI -> {
                        if (button == 1) startEdit(m, s);
                        else if (!openMulti.remove(key(m, s))) openMulti.add(key(m, s));
                    }
                    case ACTION -> { if (s.action != null) s.action.run(); }
                }
            }
        }
        Config.save();
    }

    public void startEdit(Module m, Setting s) {
        editSeen = false;
        suggFor = null;
        editing = s;
        editingModule = m;
        buffer = s.type == Setting.Type.MULTI ? s.str() : s.display();
        error = "";
    }

    /** @return false wenn der Wert ungültig war (Eingabe bleibt offen) */
    public boolean finish(boolean apply) {
        if (editing == null) return true;
        if (apply) {
            // nur Sachen, die es wirklich gibt (Autokorrektur-Liste)
            String bad = Suggest.invalid(Suggest.sourceFor(editingModule, editing), editing, buffer, Suggest.multi(editing));
            if (bad != null) {
                error = "\"" + bad + "\" gibt es hier nicht – Vorschlag auswählen oder Esc";
                return false;
            }
            String err = editing.parse(buffer);
            if (err != null) {
                error = err + " – nochmal eintippen oder Esc";
                return false;
            }
            Chat.ok(editingModule.name + " " + editing.name + " = " + editing.display());
            Config.save();
        }
        editing = null;
        editingModule = null;
        error = "";
        return true;
    }

    /** Hinweiszeile während der Eingabe (oder null). */
    public String hint() {
        if (editing == null) return null;
        if (!error.isEmpty()) return "§c" + error;
        return "§e" + editingModule.name + " " + editing.name + ": eintippen, §fEnter§e = übernehmen, §fEsc§e = abbrechen"
                + (editing.type == Setting.Type.NUMBER ? " §7(" + Setting.fmt(editing.min) + " bis " + Setting.fmt(editing.max) + ")" : "");
    }

    public boolean charTyped(CharacterEvent e) {
        if (editing == null) return false;
        String c = e.codepointAsString();
        if (editing.type == Setting.Type.NUMBER) {
            if (c.matches("[0-9.,-]")) buffer += c;
        } else if (e.isAllowedChatCharacter() && buffer.length() < 256) {
            buffer += c;
        }
        error = "";
        return true;
    }

    /** @return true wenn die Taste von der Eingabe verbraucht wurde */
    public boolean keyPressed(KeyEvent e) {
        if (editing == null) return false;
        int k = e.key();
        List<Suggest.Entry> sug = source() == null ? List.of() : currentSuggestions();
        if (!sug.isEmpty()) {
            if (k == K.DOWN) { suggSel = Math.min(sug.size() - 1, suggSel + 1); if (suggSel >= suggScroll + 5) suggScroll = suggSel - 4; return true; }
            if (k == K.UP) { suggSel = Math.max(0, suggSel - 1); if (suggSel < suggScroll) suggScroll = suggSel; return true; }
            String tok = Suggest.token(buffer, Suggest.multi(editing)).trim();
            boolean exact = false;
            for (Suggest.Entry x : sug) if (x.id().equalsIgnoreCase(tok)) exact = true;
            if (k == K.TAB || ((k == K.ENTER || k == K.KP_ENTER) && !exact && !tok.isEmpty())) {
                take(sug.get(Math.max(0, Math.min(suggSel, sug.size() - 1))));
                return true;
            }
        }
        if (k == K.ENTER || k == K.KP_ENTER) finish(true);
        else if (k == K.ESCAPE) finish(false);
        else if (k == K.BACKSPACE && !buffer.isEmpty()) { buffer = buffer.substring(0, buffer.length() - 1); error = ""; }
        else if (k == K.DELETE) { buffer = ""; error = ""; }
        return true;
    }
}
