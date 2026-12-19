package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Inv;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * ItemFlip: kauft ein Item im Auktionshaus für höchstens deinen Kaufpreis und stellt es sofort einzeln für deinen
 * Verkaufspreis wieder rein (z.B. Anker für 90k kaufen, für 100k verkaufen). Immer nur ein Stück auf einmal.
 * Sind deine Verkaufsplätze voll, wartet er mit dem Verkaufen, probiert es immer wieder neu und snipt weiter.
 * Gekauft werden nur Einträge mit genau 1 Stück, damit jedes Stück einzeln verkauft wird.
 */
public final class ItemFlip extends Module {
    private final Setting item = add(Setting.text("item", "Welches Item (z.B. respawn_anchor)", "respawn_anchor").suggest(dev.teizen.client.gui.Suggest.Source.ITEMS));
    private final Setting buy = add(Setting.text("kaufpreis", "Höchster Kaufpreis pro Stück (z.B. 90k)", "90k"));
    private final Setting sell = add(Setting.text("verkaufspreis", "Dafür wieder verkaufen (z.B. 100k)", "100k"));
    private final Setting tax = add(Setting.number("steuer", "Steuer in Prozent, die beim Kaufpreis dazukommt", 0, 0, 50));
    private final Setting amount = add(Setting.number("menge", "Wie viele Stück insgesamt kaufen", 16, 1, 10000));
    private final Setting pause = add(Setting.number("pause", "Ticks zwischen zwei Klicks", 6, 2, 40));
    private final Setting refresh = add(Setting.number("neuladen", "Ticks, bis er die Suche neu schickt", 40, 10, 400));
    private final Setting retry = add(Setting.number("warten", "Sekunden, bis er es bei vollen Verkaufsplätzen neu versucht", 30, 5, 600));
    private final Setting searchCmd = add(Setting.text("suchbefehl", "Such-Befehl ohne Schrägstrich", "ah"));
    private final Setting sellCmd = add(Setting.text("verkaufsbefehl", "Verkaufs-Befehl ohne Schrägstrich (danach kommt der Preis)", "ah sell"));

    public int bought, listed, sold;
    private int wait, lastSearch, menuId = -1, pendingAge, idle, sellSent, countBefore, sellRetryAt;
    private boolean clickedItem, sellPhase, blockedShown;
    private static boolean hooked;

    public ItemFlip() {
        super("ItemFlip", Category.DONUT, "Kauft ein Item unter deinem Kaufpreis im Auktionshaus und verkauft es einzeln für deinen Verkaufspreis.");
        if (!hooked) {
            hooked = true;
            ClientReceiveMessageEvents.GAME.register((m, overlay) -> {
                if (!overlay && isEnabled()) onChat(m.getString().toLowerCase(Locale.ROOT));
            });
        }
    }

    private void onChat(String t) {
        if (t.contains(" sold") || t.contains("verkauft") && !t.contains("nicht")) { sold++; if (blockedShown) { sellRetryAt = 0; blockedShown = false; } }
    }

    @Override
    protected void onEnable() {
        bought = 0; listed = 0; sold = 0; wait = 0; menuId = -1; clickedItem = false; sellPhase = false; blockedShown = false; sellRetryAt = 0; lastSearch = -100000;
        double b = AuctionSniper.parsePrice(buy.str()), s = AuctionSniper.parsePrice(sell.str());
        if (b <= 0 || s <= 0 || want().isEmpty()) { Chat.error("ItemFlip: Item, Kaufpreis oder Verkaufspreis fehlt."); setEnabled(false); return; }
        if (s <= b * (1 + tax.integer() / 100.0)) Chat.error("ItemFlip: Achtung, der Verkaufspreis ist nicht höher als der Kaufpreis mit Steuer – kein Gewinn!");
        Chat.info("ItemFlip: kaufe bis " + amount.integer() + " Stück für höchstens " + (long) b + ", verkaufe für " + (long) s + ".");
    }

    private String want() { return item.str().trim().toLowerCase(Locale.ROOT).replace(' ', '_'); }

    private boolean matches(ItemStack st) {
        if (st.isEmpty()) return false;
        String w = want();
        return st.getItem().toString().toLowerCase(Locale.ROOT).contains(w) || st.getHoverName().getString().toLowerCase(Locale.ROOT).replace(' ', '_').contains(w);
    }

    private int invCount() {
        int n = 0;
        for (int i = 0; i < 36; i++) { ItemStack s = mc.player.getInventory().getItem(i); if (matches(s)) n += s.getCount(); }
        return n;
    }

    private boolean hasFreeSlot() {
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).isEmpty()) return true;
        return false;
    }

    private double listedPrice(ItemStack st) {
        List<Component> lines;
        try { lines = st.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL); } catch (Throwable t) { return -1; }
        double fb = -1;
        for (Component c : lines) {
            String s = c.getString().toLowerCase(Locale.ROOT);
            if (s.contains("price") || s.contains("preis")) { double p = AuctionSniper.parsePrice(s.substring(Math.max(0, s.indexOf(':') + 1))); if (p > 0) return p; }
            else if (s.contains("$") && fb < 0) fb = AuctionSniper.parsePrice(s.substring(s.indexOf('$')));
        }
        return fb;
    }

    private static boolean isConfirm(ItemStack st) {
        if (st.isEmpty()) return false;
        String n = st.getHoverName().getString().toLowerCase(Locale.ROOT), id = st.getItem().toString().toLowerCase(Locale.ROOT);
        return n.contains("confirm") || n.contains("bestätig") || n.contains("accept") || n.contains("kaufen") || id.contains("lime_stained_glass_pane") || id.contains("green_stained_glass_pane");
    }

    private void click(AbstractContainerMenu menu, int slot) {
        mc.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, mc.player);
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (mc.gui.screen() != null && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) return; // Teizen-Menü offen: pausieren
        int now = mc.player.tickCount;
        if (bought >= amount.integer() && invCount() == 0 && !sellPhase) {
            Chat.ok("ItemFlip: fertig – " + bought + " gekauft, " + listed + " eingestellt, " + sold + " verkauft.");
            setEnabled(false);
            return;
        }
        if (wait-- > 0) return;
        boolean screen = mc.gui.screen() instanceof AbstractContainerScreen<?> && !(mc.gui.screen() instanceof InventoryScreen);

        if (!screen) {
            clickedItem = false; menuId = -1;
            // 1) Ergebnis eines Verkaufs prüfen
            if (sellPhase) {
                if (now - sellSent < 20) return;
                sellPhase = false;
                if (invCount() < countBefore) { listed++; blockedShown = false; Chat.info("ItemFlip: eingestellt " + listed + " (verkauft " + sold + ")"); }
                else { sellRetryAt = now + retry.integer() * 20; if (!blockedShown) { blockedShown = true; Chat.info("ItemFlip: Verkaufsplätze voll – warte und snipe weiter."); } }
                return;
            }
            // 2) Verkaufen
            if (invCount() > 0 && now >= sellRetryAt) {
                Predicate<ItemStack> p = this::matches;
                if (Inv.ensureInHand(p)) {
                    long price = (long) AuctionSniper.parsePrice(sell.str());
                    countBefore = invCount();
                    mc.player.connection.sendCommand(sellCmd.str().trim().replaceFirst("^/", "") + " " + price);
                    sellPhase = true; sellSent = now; wait = 6;
                    return;
                }
            }
            // 3) Snipen
            if (bought < amount.integer() && hasFreeSlot() && now - lastSearch >= refresh.integer()) {
                mc.player.connection.sendCommand(searchCmd.str().trim().replaceFirst("^/", "") + " " + want());
                lastSearch = now; wait = 10;
            }
            return;
        }

        AbstractContainerMenu menu = mc.player.containerMenu;
        int n = menu.slots.size() - 36;
        if (n <= 0) return;
        boolean fresh = menu.containerId != menuId;
        menuId = menu.containerId;

        if (sellPhase || clickedItem) {
            if (fresh) {
                for (int i = 0; i < n; i++) {
                    if (isConfirm(menu.slots.get(i).getItem())) {
                        click(menu, i);
                        if (clickedItem) {
                            bought++; clickedItem = false;
                            Chat.info("ItemFlip: gekauft " + bought + "/" + amount.integer());
                            mc.player.closeContainer();
                            lastSearch = now - refresh.integer();
                            wait = Math.max(20, pause.integer() * 3);
                        } else { sellSent = now; wait = pause.integer(); }
                        return;
                    }
                }
            }
            if (++pendingAge > 40) { clickedItem = false; mc.player.closeContainer(); }
            return;
        }

        // Liste: Eintrag mit genau 1 Stück unter dem Kaufpreis suchen
        if (bought >= amount.integer() || !hasFreeSlot()) { mc.player.closeContainer(); return; }
        double max = AuctionSniper.parsePrice(buy.str());
        double taxF = 1.0 + tax.integer() / 100.0;
        for (int i = 0; i < n; i++) {
            ItemStack st = menu.slots.get(i).getItem();
            if (st.getCount() != 1 || !matches(st)) continue;
            double total = listedPrice(st);
            if (total > 0 && total * taxF <= max) {
                click(menu, i);
                clickedItem = true; pendingAge = 0; wait = pause.integer();
                return;
            }
        }
        if (++idle >= refresh.integer() / Math.max(1, pause.integer())) { idle = 0; mc.player.closeContainer(); wait = 4; }
    }

    @Override
    public String info() { return bought + "/" + amount.integer() + " · " + listed + " drin"; }
}
