package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AuctionSniper: kauft im Auktionshaus (/ah) die Items aus deiner Liste, aber nur unter deinem Preis (inklusive Steuer),
 * und zwar immer nur ein Kauf auf einmal, so lange, bis die gewünschte Menge erreicht ist.
 * Liste: "elytra:500k, spawner:2m, netherite_ingot" (Name oder Teil davon, nach dem Doppelpunkt der Höchstpreis pro Stück).
 * Es klickt nur normale Menü-Felder an (Item anklicken, im Fenster bestätigen) – so, wie du es von Hand tun würdest.
 */
public final class AuctionSniper extends Module {
    private final Setting items = add(Setting.text("items", "Was kaufen? Komma-Liste, optional mit Preis: elytra:500k, spawner:2m", "elytra:500k").suggest(dev.teizen.client.gui.Suggest.Source.ITEMS));
    private final Setting price = add(Setting.text("preis", "Höchstpreis pro Stück, wenn keiner dabei steht (z.B. 1500, 2.5k, 1m)", "1000"));
    private final Setting tax = add(Setting.number("steuer", "Steuer in Prozent, die zum Preis dazukommt", 0, 0, 50));
    private final Setting amount = add(Setting.number("menge", "Wie viele Stück insgesamt kaufen, dann hört er auf", 64, 1, 10000));
    private final Setting pause = add(Setting.number("pause", "Ticks zwischen zwei Klicks", 6, 2, 40));
    private final Setting refresh = add(Setting.number("neuladen", "Ticks, bis er die Suche neu schickt, wenn nichts Passendes da ist", 40, 10, 400));
    private final Setting cmd = add(Setting.text("befehl", "Such-Befehl ohne Schrägstrich", "ah"));

    public int bought;
    private int wait, idle, itemIdx, menuId = -1, pendingCount, pendingAge, lastSearch;
    private boolean clickedItem;
    private static final Pattern NUM = Pattern.compile("([0-9][0-9.,]*)\\s*([kKmMbB])?");

    public AuctionSniper() {
        super("AuctionSniper", Category.DONUT, "Kauft Items aus deiner Liste im Auktionshaus, wenn sie unter deinem Preis (mit Steuer) sind – bis die Menge erreicht ist.");
    }

    @Override
    protected void onEnable() {
        bought = 0; wait = 0; idle = 0; itemIdx = 0; menuId = -1; pendingCount = 0; clickedItem = false; lastSearch = -100000;
        if (entries().isEmpty()) { Chat.error("AuctionSniper: Die Liste 'items' ist leer (///set auctionsniper items elytra:500k)."); setEnabled(false); return; }
        Chat.info("AuctionSniper: kaufe bis " + amount.integer() + " Stück. Ausschalten: Modul aus oder Esc.");
    }

    /** Einträge: [Name, Höchstpreis pro Stück]. */
    private List<Object[]> entries() {
        List<Object[]> out = new ArrayList<>();
        double def = parsePrice(price.str());
        for (String e : items.str().split(",")) {
            String s = e.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
            if (s.isEmpty()) continue;
            double p = def;
            int c = s.indexOf(':');
            if (c > 0) { double q = parsePrice(s.substring(c + 1)); if (q > 0) p = q; s = s.substring(0, c); }
            out.add(new Object[]{s, p});
        }
        return out;
    }

    /** "1.5k" -> 1500, "2,500" -> 2500, "1m" -> 1000000. */
    public static double parsePrice(String t) {
        if (t == null) return -1;
        Matcher m = NUM.matcher(t.replace("$", ""));
        if (!m.find()) return -1;
        String n = m.group(1);
        // Komma = Tausender, Punkt = Komma (englisch). Bei "1,5k"-Schreibweise ohne Tausender nehmen wir Komma als Dezimalpunkt.
        if (n.contains(",") && !n.contains(".") && m.group(2) != null && n.indexOf(',') == n.lastIndexOf(',') && n.length() - n.indexOf(',') <= 3) n = n.replace(',', '.');
        else n = n.replace(",", "");
        double v;
        try { v = Double.parseDouble(n); } catch (NumberFormatException e) { return -1; }
        String s = m.group(2);
        if (s != null) switch (s.toLowerCase(Locale.ROOT)) { case "k" -> v *= 1e3; case "m" -> v *= 1e6; case "b" -> v *= 1e9; default -> { } }
        return v;
    }

    private double listedPrice(ItemStack st) {
        List<Component> lines;
        try {
            lines = st.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
        } catch (Throwable t) {
            return -1;
        }
        double fallback = -1;
        for (Component c : lines) {
            String s = c.getString().toLowerCase(Locale.ROOT);
            if (s.contains("price") || s.contains("preis")) { double p = parsePrice(s.substring(Math.max(0, s.indexOf(':') + 1))); if (p > 0) return p; }
            else if (s.contains("$") && fallback < 0) fallback = parsePrice(s.substring(s.indexOf('$')));
        }
        return fallback;
    }

    private void click(AbstractContainerMenu menu, int slot) {
        mc.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, mc.player);
    }

    private static boolean isConfirmButton(ItemStack st) {
        if (st.isEmpty()) return false;
        String n = st.getHoverName().getString().toLowerCase(Locale.ROOT);
        String id = st.getItem().toString().toLowerCase(Locale.ROOT);
        return n.contains("confirm") || n.contains("bestätig") || n.contains("accept") || n.contains("kaufen") || id.contains("lime_stained_glass_pane") || id.contains("green_stained_glass_pane");
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (mc.gui.screen() != null && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) return; // Teizen-Menü offen: pausieren
        if (bought >= amount.integer()) {
            Chat.ok("AuctionSniper: fertig, " + bought + " Stück gekauft.");
            setEnabled(false);
            return;
        }
        if (wait-- > 0) return;
        int now = mc.player.tickCount;
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?>) || mc.gui.screen() instanceof InventoryScreen) {
            // kein Menü offen -> Suche schicken
            clickedItem = false; pendingCount = 0; menuId = -1;
            if (now - lastSearch >= refresh.integer()) {
                List<Object[]> es = entries();
                if (es.isEmpty()) return;
                itemIdx = (itemIdx + 1) % es.size();
                String c = cmd.str().trim();
                if (c.startsWith("/")) c = c.substring(1);
                mc.player.connection.sendCommand(c + " " + es.get(itemIdx)[0]);
                lastSearch = now;
                wait = 10;
            }
            return;
        }
        AbstractContainerMenu menu = mc.player.containerMenu;
        int n = menu.slots.size() - 36;
        if (n <= 0) return;
        boolean newMenu = menu.containerId != menuId;
        menuId = menu.containerId;

        if (clickedItem) {
            // Kauf-Fenster: Bestätigen-Knopf suchen
            if (newMenu) {
                for (int i = 0; i < n; i++) {
                    if (isConfirmButton(menu.slots.get(i).getItem())) {
                        click(menu, i);
                        bought += pendingCount;
                        Chat.info("AuctionSniper: gekauft " + bought + "/" + amount.integer());
                        pendingCount = 0; clickedItem = false;
                        // immer nur eins auf einmal: Menü zu, kurz warten, dann neu suchen
                        mc.player.closeContainer();
                        lastSearch = mc.player.tickCount - refresh.integer();
                        wait = Math.max(20, pause.integer() * 3);
                        return;
                    }
                }
            }
            if (++pendingAge > 40) { clickedItem = false; pendingCount = 0; mc.player.closeContainer(); }
            return;
        }

        // Liste: passendes Item unter dem Preis suchen
        List<Object[]> es = entries();
        int remaining = amount.integer() - bought;
        double taxF = 1.0 + tax.integer() / 100.0;
        for (int i = 0; i < n; i++) {
            Slot sl = menu.slots.get(i);
            ItemStack st = sl.getItem();
            if (st.isEmpty() || st.getCount() > remaining) continue;
            String name = st.getHoverName().getString().toLowerCase(Locale.ROOT).replace(' ', '_');
            String id = st.getItem().toString().toLowerCase(Locale.ROOT);
            for (Object[] e : es) {
                String want = (String) e[0];
                if (!name.contains(want) && !id.contains(want)) continue;
                double total = listedPrice(st);
                if (total <= 0) continue;
                double each = total * taxF / Math.max(1, st.getCount());
                if (each <= (double) e[1]) {
                    click(menu, i);
                    clickedItem = true; pendingCount = st.getCount(); pendingAge = 0;
                    wait = pause.integer();
                    return;
                }
            }
        }
        // nichts Passendes -> nach einer Weile schließen und neu suchen
        if (++idle >= refresh.integer() / Math.max(1, pause.integer())) {
            idle = 0;
            mc.player.closeContainer();
            wait = 4;
        }
    }

    @Override
    public String info() { return bought + "/" + amount.integer(); }
}
