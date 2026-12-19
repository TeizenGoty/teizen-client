package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Inv;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * TotemVerkauf: nimmt alle Totems aus deinen markierten Kisten (beliebig viele) und stellt jedes einzeln mit /ah sell für deinen Preis ein.
 * Sind deine Verkaufsplätze voll, wartet er und schaut alle 5 Sekunden, ob eine Verkaufs-Meldung im Chat kam. Dann geht es weiter.
 * Sind alle markierten Kisten leer und alle Totems eingestellt, schaltet er sich selbst aus und verlässt den Server (einstellbar).
 * Kisten markieren: Kiste anschauen und ///totem add. Du musst so stehen, dass alle Kisten in Reichweite sind (etwa 4 Blöcke).
 */
public final class TotemVerkauf extends Module {
    private final Setting price = add(Setting.text("preis", "Verkaufspreis pro Totem (z.B. 33k)", "33k"));
    private final Setting pause = add(Setting.number("pause", "Ticks zwischen zwei Klicks", 5, 2, 40));
    private final Setting check = add(Setting.number("pruefen", "Alle wie viele Sekunden er bei vollen Verkaufsplätzen im Chat nachschaut", 5, 1, 60));
    private final Setting keyword = add(Setting.text("meldung", "Wort im Chat, das einen Verkauf zeigt (z.B. sold)", "sold"));
    private final Setting leave = add(Setting.bool("verlassen", "Am Ende den Server verlassen", true));
    private final Setting sellCmd = add(Setting.text("verkaufsbefehl", "Verkaufs-Befehl ohne Schrägstrich (danach kommt der Preis)", "ah sell"));

    public static final List<BlockPos> chests = new ArrayList<>();
    private final Set<BlockPos> done = new HashSet<>();
    private int wait, sellSent, countBefore, nextCheck, soldSeen, soldAtBlock;
    private boolean sellPhase, blocked;
    public int taken, listed;
    private BlockPos open;
    private static boolean hooked;

    public TotemVerkauf() {
        super("TotemVerkauf", Category.DONUT, "Nimmt Totems aus deinen markierten Kisten und verkauft jedes einzeln im Auktionshaus. Kisten: ///totem add");
        if (!hooked) {
            hooked = true;
            ClientReceiveMessageEvents.GAME.register((m, overlay) -> {
                if (overlay || !isEnabled()) return;
                String t = m.getString().toLowerCase(Locale.ROOT);
                String k = keyword.str().trim().toLowerCase(Locale.ROOT);
                if (!k.isEmpty() && t.contains(k)) soldSeen++;
            });
        }
    }

    /** Befehl ///totem add|remove|clear|list */
    public static void command(String[] a) {
        String sub = a.length >= 2 ? a[1].toLowerCase(Locale.ROOT) : "list";
        var mc = net.minecraft.client.Minecraft.getInstance();
        switch (sub) {
            case "add", "an", "markieren" -> {
                if (!(mc.hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) { Chat.error("Schau eine Kiste an."); return; }
                BlockPos p = bhr.getBlockPos();
                BlockEntity be = mc.level.getBlockEntity(p);
                if (!(be instanceof ChestBlockEntity)) { Chat.error("Das ist keine Kiste."); return; }
                if (chests.contains(p)) { Chat.info("Diese Kiste ist schon markiert."); return; }
                chests.add(p.immutable());
                Chat.ok("Kiste " + chests.size() + " markiert (" + p.getX() + " " + p.getY() + " " + p.getZ() + ").");
            }
            case "remove", "weg" -> {
                if (!(mc.hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) { Chat.error("Schau die Kiste an."); return; }
                Chat.info(chests.remove(bhr.getBlockPos()) ? "Kiste entfernt." : "Diese Kiste war nicht markiert.");
            }
            case "clear", "leeren" -> { chests.clear(); Chat.ok("Alle Kisten-Markierungen gelöscht."); }
            default -> {
                Chat.info("Markierte Kisten: " + chests.size());
                for (BlockPos p : chests) Chat.raw("§7  " + p.getX() + " " + p.getY() + " " + p.getZ());
            }
        }
    }

    @Override
    protected void onEnable() {
        done.clear(); wait = 0; sellPhase = false; blocked = false; taken = 0; listed = 0; open = null; soldSeen = 0; nextCheck = 0;
        if (chests.isEmpty()) { Chat.error("TotemVerkauf: Keine Kisten markiert. Kiste anschauen und ///totem add"); setEnabled(false); return; }
        if (AuctionSniper.parsePrice(price.str()) <= 0) { Chat.error("TotemVerkauf: Preis ungültig."); setEnabled(false); return; }
        Chat.info("TotemVerkauf: " + chests.size() + " Kisten, Preis " + (long) AuctionSniper.parsePrice(price.str()) + " pro Totem. Stopp: Esc oder P.");
    }

    private static boolean isTotem(ItemStack s) { return !s.isEmpty() && s.is(Items.TOTEM_OF_UNDYING); }

    private int invTotems() {
        int n = 0;
        for (int i = 0; i < 36; i++) if (isTotem(mc.player.getInventory().getItem(i))) n += mc.player.getInventory().getItem(i).getCount();
        return n;
    }

    private boolean freeSlot() {
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).isEmpty()) return true;
        return false;
    }

    private static boolean isConfirm(ItemStack st) {
        if (st.isEmpty()) return false;
        String n = st.getHoverName().getString().toLowerCase(Locale.ROOT), id = st.getItem().toString().toLowerCase(Locale.ROOT);
        return n.contains("confirm") || n.contains("bestätig") || n.contains("accept") || id.contains("lime_stained_glass_pane") || id.contains("green_stained_glass_pane");
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        var scr = mc.gui.screen();
        if (scr != null && !(scr instanceof AbstractContainerScreen<?>)) return; // Menü offen: pausieren
        if (wait-- > 0) return;
        int now = mc.player.tickCount;
        boolean containerOpen = scr instanceof AbstractContainerScreen<?> && !(scr instanceof InventoryScreen);

        if (containerOpen) {
            AbstractContainerMenu menu = mc.player.containerMenu;
            int n = menu.slots.size() - 36;
            if (n <= 0) return;
            if (sellPhase) { // Bestätigen-Fenster beim Einstellen
                for (int i = 0; i < n; i++) if (isConfirm(menu.slots.get(i).getItem())) {
                    mc.gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.PICKUP, mc.player);
                    wait = pause.integer(); return;
                }
                if (now - sellSent > 60) mc.player.closeContainer();
                return;
            }
            // Kiste: Totems herausnehmen
            for (int i = 0; i < n; i++) {
                if (isTotem(menu.slots.get(i).getItem())) {
                    if (!freeSlot()) { mc.player.closeContainer(); wait = 4; return; }
                    mc.gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.QUICK_MOVE, mc.player);
                    taken++; wait = pause.integer(); return;
                }
            }
            // keine Totems mehr in dieser Kiste
            if (open != null) done.add(open);
            open = null;
            mc.player.closeContainer();
            wait = 6;
            return;
        }

        // Verkauf wurde gerade geschickt: Ergebnis prüfen
        if (sellPhase) {
            if (now - sellSent < 20) return;
            sellPhase = false;
            if (invTotems() < countBefore) { listed++; blocked = false; Chat.info("TotemVerkauf: eingestellt " + listed); }
            else { blocked = true; soldAtBlock = soldSeen; nextCheck = now + check.integer() * 20; Chat.info("TotemVerkauf: Verkaufsplätze voll – warte auf eine Verkaufs-Meldung."); }
            return;
        }

        // 1) Totems im Inventar verkaufen
        if (invTotems() > 0) {
            if (blocked) {
                if (now < nextCheck) return;
                nextCheck = now + check.integer() * 20;
                if (soldSeen == soldAtBlock) return; // noch keine Verkaufs-Meldung
                blocked = false;
            }
            if (!Inv.ensureInHand(TotemVerkauf::isTotem)) return;
            countBefore = invTotems();
            mc.player.connection.sendCommand(sellCmd.str().trim().replaceFirst("^/", "") + " " + (long) AuctionSniper.parsePrice(price.str()));
            sellPhase = true; sellSent = now; wait = 6;
            return;
        }

        // 2) nächste Kiste öffnen
        for (BlockPos p : chests) {
            if (done.contains(p)) continue;
            if (mc.player.getEyePosition().distanceTo(Vec3.atCenterOf(p)) > 4.6) {
                Chat.error("TotemVerkauf: Kiste " + p.getX() + " " + p.getY() + " " + p.getZ() + " ist außer Reichweite – übersprungen.");
                done.add(p); continue;
            }
            open = p;
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(p), Direction.UP, p, false));
            wait = 10;
            return;
        }
        Chat.ok("TotemVerkauf: fertig – " + listed + " Totems eingestellt, alle Kisten leer.");
        setEnabled(false);
        if (leave.on()) {
            CombatLog.loggedOut = true; // damit AutoReconnect nicht gleich wieder verbindet
            mc.player.connection.getConnection().disconnect(net.minecraft.network.chat.Component.literal("TotemVerkauf: fertig, Server verlassen"));
        }
    }

    @Override
    public String info() { return listed + " drin"; }
}
