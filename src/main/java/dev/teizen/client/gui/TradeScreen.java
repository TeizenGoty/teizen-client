package dev.teizen.client.gui;

import dev.teizen.client.compat.K;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.ArrayList;
import java.util.List;

/**
 * Villager-Handel, groß: alle Angebote dieses Dorfbewohners mit Preis-Bewertung (gut / mittel / schlecht) und eine
 * Übersicht ALLER Verzauberungen nach Rüstung/Werkzeug/Waffe – immer nur bis zur echten höchsten Stufe, mit der
 * Preisspanne, die ein Bibliothekar dafür verlangen kann.
 */
public final class TradeScreen extends Screen {
    private final MerchantScreen parent;
    /** Gewählter Reiter: -1 = dieser Villager, -2 = alle Verzauberungen, sonst Index in SLOTS. */
    private int tab = -1;
    private int scroll;
    private final List<Object[]> hits = new ArrayList<>();

    /** Gegenstand -> Name (Reihenfolge = Reiter). */
    private static final Object[][] SLOTS = {
            {"Rüstung", null}, {"Helm", Items.DIAMOND_HELMET}, {"Brust", Items.DIAMOND_CHESTPLATE}, {"Hose", Items.DIAMOND_LEGGINGS},
            {"Schuhe", Items.DIAMOND_BOOTS}, {"Elytra", Items.ELYTRA},
            {"Werkzeuge", null}, {"Spitzhacke", Items.DIAMOND_PICKAXE}, {"Axt", Items.DIAMOND_AXE}, {"Schaufel", Items.DIAMOND_SHOVEL},
            {"Hacke", Items.DIAMOND_HOE}, {"Angel", Items.FISHING_ROD}, {"Schere", Items.SHEARS},
            {"Waffen", null}, {"Schwert", Items.DIAMOND_SWORD}, {"Bogen", Items.BOW}, {"Armbrust", Items.CROSSBOW},
            {"Dreizack", Items.TRIDENT}, {"Streitkolben", Items.MACE},
    };

    public TradeScreen(MerchantScreen parent) {
        super(Component.literal("Villager-Handel"));
        this.parent = parent;
    }

    /** Knopf "Bücher & Preise" im Handels-Fenster, und bei Vollbild gleich groß öffnen. */
    public static void register() {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof MerchantScreen ms)) return;
            int left = (w - 276) / 2, top = (h - 166) / 2;
            var btn = net.minecraft.client.gui.components.Button.builder(
                    Component.literal("§dBücher & Preise"), b -> client.gui.setScreen(new TradeScreen(ms))).bounds(left, Math.max(2, top - 22), 110, 18).build();
            try {
                for (Class<?> c = Screen.class; c != null; c = c.getSuperclass())
                    for (var m : c.getDeclaredMethods())
                        if (m.getName().equals("addRenderableWidget") && m.getParameterCount() == 1) { m.setAccessible(true); m.invoke(ms, btn); return; }
            } catch (Throwable t) {
                dev.teizen.client.TeizenClient.LOG.warn("Knopf im Handel", t);
            }
        });
    }

    /** Auto-Öffnen, wenn das Handels-Fenster aufgeht und "Vollbild: Villager-Handel" an ist (einmal je Fenster). */
    private static Object autoOpenedFor;

    public static void tick(Minecraft mc) {
        if (mc.gui.screen() instanceof MerchantScreen ms && autoOpenedFor != ms.getMenu() && Design.fullscreen("villagerhandel")
                && !ms.getMenu().getOffers().isEmpty()) {
            autoOpenedFor = ms.getMenu();
            mc.gui.setScreen(new TradeScreen(ms));
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------ Preise

    /** Niedrigster / höchster Preis, den ein Bibliothekar für diese Stufe verlangen kann (Minecraft-Formel). */
    public static int[] priceRange(Holder<Enchantment> e, int level) {
        int min = 2 + 3 * level, max = 6 + 13 * level;
        if (e.is(EnchantmentTags.DOUBLE_TRADE_PRICE)) { min *= 2; max *= 2; }
        return new int[]{Math.min(64, min), Math.min(64, max)};
    }

    /** 0 = gut, 1 = mittel, 2 = schlecht. */
    public static int rating(int price, int[] range) {
        if (range[1] <= range[0]) return 0;
        double f = (price - range[0]) / (double) (range[1] - range[0]);
        return f <= 1 / 3.0 ? 0 : f <= 2 / 3.0 ? 1 : 2;
    }

    private static final int[] RATE_COL = {0xFF22C55E, 0xFFEAB308, 0xFFEF4444};
    private static final String[] RATE_TXT = {"gut", "mittel", "schlecht"};

    private static String roman(int n) { return Suggest.roman(n); }

    private List<Holder<Enchantment>> allEnchants() {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return List.of();
        List<Holder<Enchantment>> l = new ArrayList<>(mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().toList());
        l.sort(java.util.Comparator.comparing(h -> h.value().description().getString()));
        return l;
    }

    private static boolean fits(Holder<Enchantment> e, Item item) {
        try { return e.value().isSupportedItem(new ItemStack(item)); } catch (Throwable t) { return false; }
    }

    // ------------------------------------------------------------ Zeichnen

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        ClickGui.updateColors();
        boolean full = Design.fullscreen("villagerhandel");
        int x0 = full ? 6 : Math.max(6, width / 2 - 300), y0 = full ? 6 : Math.max(6, height / 2 - 170);
        int x1 = full ? width - 6 : Math.min(width - 6, width / 2 + 300), y1 = full ? height - 6 : Math.min(height - 6, height / 2 + 170);
        g.fill(0, 0, width, height, 0x60000000);
        ClickGui.rr(g, x0, y0, x1, y1, 9, ClickGui.BODY | 0x40000000);
        hits.clear();
        MenuFont.active = true;
        try {
            // links: Reiter
            int sx = x0 + 8, sw = 112, y = y0 + 10;
            MenuFont.text(g, font, "§lVILLAGER", sx, y, 0xFFFFFFFF, false);
            y += 14;
            y = tabBtn(g, sx, y, sw, "Dieser Villager", -1, mx, my);
            y = tabBtn(g, sx, y, sw, "Alle Verzauberungen", -2, mx, my);
            y += 4;
            for (int i = 0; i < SLOTS.length; i++) {
                if (SLOTS[i][1] == null) { MenuFont.text(g, font, "§8" + ((String) SLOTS[i][0]).toUpperCase(java.util.Locale.ROOT), sx + 2, y + 2, 0xFFFFFFFF, false); y += 11; continue; }
                y = tabBtn(g, sx, y, sw, (String) SLOTS[i][0], i, mx, my);
            }
            // zurück
            int by = y1 - 22;
            boolean hb = mx >= sx && mx < sx + sw && my >= by && my < by + 15;
            ClickGui.rr(g, sx, by, sx + sw, by + 15, 5, hb ? ClickGui.ACCENT_HI : ClickGui.ACCENT);
            MenuFont.centered(g, font, "§lZum Handel", sx + sw / 2, by + 4, 0xFFFFFFFF);
            hits.add(new Object[]{sx, by, sx + sw, by + 15, "back"});

            int cx = sx + sw + 10, cw = x1 - cx - 10;
            int top = y0 + 30, bottom = y1 - 24;
            String head = tab == -1 ? "Angebote von diesem Dorfbewohner" : tab == -2 ? "Alle Verzauberungen" : "Verzauberungen für " + SLOTS[tab][0];
            MenuFont.text(g, font, "§l" + head, cx, y0 + 10, 0xFFFFFFFF, false);
            // Legende unten
            int lx = cx;
            for (int r = 0; r < 3; r++) {
                ClickGui.rr(g, lx, y1 - 17, lx + 8, y1 - 9, 4, RATE_COL[r]);
                String t = "§7" + RATE_TXT[r] + (r == 0 ? " (unteres Drittel)" : r == 1 ? " (Mitte)" : " (oberes Drittel)");
                MenuFont.text(g, font, t, lx + 11, y1 - 17, 0xFFFFFFFF, false);
                lx += MenuFont.width(font, t) + 22;
            }
            MenuFont.text(g, font, "§8Preise in Smaragden, Grundpreis ohne Rabatt", lx, y1 - 17, 0xFFFFFFFF, false);
            g.enableScissor(cx, top, x1, bottom);
            int content = tab == -1 ? drawOffers(g, cx, top - scroll, cw, mx, my, top, bottom) : drawCatalog(g, cx, top - scroll, cw, mx, my, top, bottom);
            g.disableScissor();
            scroll = Math.max(0, Math.min(scroll, Math.max(0, content - (bottom - top))));
        } finally {
            MenuFont.active = false;
        }
    }

    private int tabBtn(GuiGraphicsExtractor g, int x, int y, int w, String label, int id, int mx, int my) {
        boolean cur = tab == id, h = mx >= x && mx < x + w && my >= y && my < y + 13;
        if (cur || h) ClickGui.rr(g, x, y, x + w, y + 13, 4, cur ? ClickGui.SEL : 0x22FFFFFF);
        MenuFont.text(g, font, (cur ? "§f§l" : "§7") + label, x + 6, y + 3, 0xFFFFFFFF, false);
        hits.add(new Object[]{x, y, x + w, y + 13, id});
        return y + 14;
    }

    private int drawOffers(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my, int top, int bottom) {
        MerchantMenu menu = parent.getMenu();
        var offers = menu.getOffers();
        int start = y;
        if (offers.isEmpty()) { MenuFont.text(g, font, "§7Keine Angebote.", x, y, 0xFFFFFFFF, false); return 20; }
        for (int i = 0; i < offers.size(); i++) {
            MerchantOffer o = offers.get(i);
            ItemStack res = o.getResult();
            int rh = 26;
            boolean hov = mx >= x && mx < x + w && my >= y && my < y + rh && my >= top && my < bottom;
            ClickGui.rr(g, x, y, x + w, y + rh - 2, 5, hov ? 0x2AFFFFFF : 0x14FFFFFF);
            g.item(res, x + 4, y + 4);
            String name = res.getHoverName().getString() + (res.getCount() > 1 ? " ×" + res.getCount() : "");
            String sub = "";
            int rate = -1;
            var ench = res.get(DataComponents.STORED_ENCHANTMENTS);
            if (ench != null && !ench.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (var e : ench.entrySet()) {
                    int lv = e.getIntValue(), max = e.getKey().value().getMaxLevel();
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(e.getKey().value().description().getString()).append(max > 1 ? " " + roman(lv) : "").append(lv >= max ? " §a(max)" : " §7(max " + roman(max) + ")");
                    if (o.getBaseCostA().is(Items.EMERALD)) {
                        int[] r = priceRange(e.getKey(), lv);
                        rate = rating(o.getBaseCostA().getCount(), r);
                        sub = "§7Spanne " + r[0] + "–" + r[1] + " · gut bis " + (r[0] + (r[1] - r[0]) / 3) + " · schlecht ab " + (r[0] + 2 * (r[1] - r[0]) / 3 + 1);
                    }
                }
                name = sb.toString();
            }
            MenuFont.text(g, font, MenuFont.cut(font, "§f" + name, w - 230), x + 24, y + 4, 0xFFFFFFFF, false);
            if (!sub.isEmpty()) MenuFont.text(g, font, MenuFont.cut(font, sub, w - 230), x + 24, y + 14, 0xFFFFFFFF, false);
            // Preis
            int px = x + w - 200;
            g.item(o.getCostA(), px, y + 4);
            String price = "§f" + o.getCostA().getCount() + (o.getCostA().getCount() != o.getBaseCostA().getCount() ? " §8(" + o.getBaseCostA().getCount() + ")" : "");
            MenuFont.text(g, font, price, px + 18, y + 8, 0xFFFFFFFF, false);
            if (!o.getCostB().isEmpty()) { g.item(o.getCostB(), px + 50, y + 4); MenuFont.text(g, font, "§f" + o.getCostB().getCount(), px + 68, y + 8, 0xFFFFFFFF, false); }
            if (rate >= 0) {
                ClickGui.rr(g, px + 86, y + 6, px + 136, y + 18, 5, (RATE_COL[rate] & 0xFFFFFF) | 0xC0000000);
                MenuFont.centered(g, font, "§l" + RATE_TXT[rate], px + 111, y + 8, 0xFFFFFFFF);
            }
            if (o.isOutOfStock()) MenuFont.text(g, font, "§causverkauft", px + 86, y + 8, 0xFFFFFFFF, false);
            // Kaufen
            int bx = x + w - 56;
            boolean hb = mx >= bx && mx < bx + 50 && my >= y + 4 && my < y + 19 && my >= top && my < bottom;
            ClickGui.rr(g, bx, y + 4, bx + 50, y + 19, 5, hb ? ClickGui.ACCENT_HI : ClickGui.ACCENT);
            MenuFont.centered(g, font, "§lKaufen", bx + 25, y + 8, 0xFFFFFFFF);
            if (y + 19 > top && y + 4 < bottom) hits.add(new Object[]{bx, Math.max(top, y + 4), bx + 50, Math.min(bottom, y + 19), "buy" + i});
            y += rh;
        }
        return y - start;
    }

    private int drawCatalog(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my, int top, int bottom) {
        int start = y;
        Item filter = tab >= 0 ? (Item) SLOTS[tab][1] : null;
        // was dieser Villager anbietet
        java.util.Map<String, int[]> offered = new java.util.HashMap<>();
        for (MerchantOffer o : parent.getMenu().getOffers()) {
            var ench = o.getResult().get(DataComponents.STORED_ENCHANTMENTS);
            if (ench == null) continue;
            for (var e : ench.entrySet())
                offered.put(e.getKey().value().description().getString(), new int[]{e.getIntValue(), o.getBaseCostA().getCount()});
        }
        for (Holder<Enchantment> e : allEnchants()) {
            if (filter != null && !fits(e, filter)) continue;
            int max = e.value().getMaxLevel();
            String nm = e.value().description().getString();
            boolean trade = e.is(EnchantmentTags.TRADEABLE);
            int rh = 24;
            ClickGui.rr(g, x, y, x + w, y + rh - 2, 5, 0x14FFFFFF);
            g.item(new ItemStack(Items.ENCHANTED_BOOK), x + 4, y + 3);
            MenuFont.text(g, font, "§f" + nm + " §7max " + roman(max) + (e.is(EnchantmentTags.CURSE) ? " §c(Fluch)" : ""), x + 24, y + 3, 0xFFFFFFFF, false);
            // wofür
            StringBuilder fitsTxt = new StringBuilder();
            for (Object[] s : SLOTS) if (s[1] != null && fits(e, (Item) s[1])) fitsTxt.append(fitsTxt.length() > 0 ? ", " : "").append(s[0]);
            MenuFont.text(g, font, MenuFont.cut(font, "§8" + fitsTxt, w / 2 - 30), x + 24, y + 13, 0xFFFFFFFF, false);
            int px = x + w / 2;
            if (trade) {
                int[] r = priceRange(e, max);
                int good = r[0] + (r[1] - r[0]) / 3, bad = r[0] + 2 * (r[1] - r[0]) / 3 + 1;
                MenuFont.text(g, font, "§7Stufe " + roman(max) + ": §a" + r[0] + "–" + good + " gut §e· bis " + (bad - 1) + " mittel §c· ab " + bad + " schlecht", px, y + 3, 0xFFFFFFFF, false);
                int[] lo = priceRange(e, 1);
                MenuFont.text(g, font, "§8Stufe I: " + lo[0] + "–" + lo[1] + " Smaragde", px, y + 13, 0xFFFFFFFF, false);
            } else MenuFont.text(g, font, "§8gibt es nicht beim Villager (nur Truhen/Angeln)", px, y + 8, 0xFFFFFFFF, false);
            int[] off = offered.get(nm);
            if (off != null) {
                int rate = rating(off[1], priceRange(e, off[0]));
                ClickGui.rr(g, x + w - 92, y + 5, x + w - 4, y + 17, 5, (RATE_COL[rate] & 0xFFFFFF) | 0xC0000000);
                MenuFont.centered(g, font, "§lhier: " + roman(off[0]) + " für " + off[1], x + w - 48, y + 7, 0xFFFFFFFF);
            }
            y += rh;
        }
        return y - start;
    }

    // ------------------------------------------------------------ Bedienung

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        for (Object[] h : hits) {
            if (e.x() < (int) h[0] || e.x() >= (int) h[2] || e.y() < (int) h[1] || e.y() >= (int) h[3]) continue;
            Clicks.play(1f);
            Object a = h[4];
            if (a instanceof Integer t) { tab = t; scroll = 0; }
            else if ("back".equals(a)) onClose();
            else if (a instanceof String s && s.startsWith("buy")) buy(Integer.parseInt(s.substring(3)), true);
            return true;
        }
        return super.mouseClicked(e, dbl);
    }

    /** Angebot wählen (Items in die Felder legen) und auf Wunsch gleich kaufen (wie Shift-Klick aufs Ergebnis). */
    public boolean buy(int index, boolean take) {
        var mc = Minecraft.getInstance();
        MerchantMenu menu = parent.getMenu();
        if (index < 0 || index >= menu.getOffers().size() || mc.getConnection() == null || mc.player == null) return false;
        menu.setSelectionHint(index);
        menu.tryMoveItems(index);
        mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSelectTradePacket(index));
        if (take) mc.gameMode.handleContainerInput(menu.containerId, 2, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, mc.player);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, scroll - (int) (sy * 24));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == K.ESCAPE) { onClose(); return true; }
        return super.keyPressed(e);
    }

    @Override
    public void onClose() { Minecraft.getInstance().gui.setScreen(parent); }

    /** Selbsttest. */
    public void setTab(int t) { tab = t; scroll = 0; }
}
