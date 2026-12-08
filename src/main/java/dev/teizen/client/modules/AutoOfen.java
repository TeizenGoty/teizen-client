package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.gui.Suggest;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Chests;
import dev.teizen.client.util.Smelting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AutoOfen: verteilt alles Schmelzbare aus deinem Inventar (oder nur bestimmte Items, auch eine genaue Anzahl) auf
 * die Öfen, Räucheröfen und Schmelzöfen in der Nähe, legt passend Brennstoff dazu und holt am Ende alles wieder ab.
 */
public final class AutoOfen extends Module {
    private final Setting items = add(Setting.text("items", "Was geschmolzen wird (Komma-Liste). Leer = alles Schmelzbare aus dem Inventar", "").suggest(Suggest.Source.SMELTABLE));
    private final Setting amount = add(Setting.number("anzahl", "Wie viele insgesamt (0 = alles, was du dabei hast)", 0, 0, 2304));
    private final Setting radius = add(Setting.number("radius", "Öfen in diesem Umkreis benutzen (Blöcke)", 16, 3, 48));
    private final Setting types = add(Setting.multi("oefen", "Welche Öfen benutzt werden", "ofen,raeucherofen,schmelzofen", "ofen", "raeucherofen", "schmelzofen")
            .labels(o -> switch (o) { case "ofen" -> "Ofen"; case "raeucherofen" -> "Räucherofen"; default -> "Schmelzofen"; }));
    private final Setting fuelChoice = add(Setting.choice("brennstoff", "Brennstoff: auto = Kohle/Holzkohle zuerst, dann Holz; lava = auch Lavaeimer", "auto", "auto", "kohle", "holz", "lava"));
    private final Setting collect = add(Setting.bool("abholen", "Am Ende warten und alles Fertige wieder abholen", true));
    private final Setting dig = add(Setting.bool("abbauen", "Darf auf dem Weg Blöcke abbauen", false));

    private List<BlockPos> furnaces = new ArrayList<>();
    private final Map<BlockPos, Smelting.Kind> kind = new HashMap<>();
    private int idx, phase; // 0 befüllen, 1 warten, 2 abholen
    private Chests.Trip trip;
    private int quota, put, waitTicks, round;
    private boolean anyLeft;
    /** Laufende Aktion im Ofen (über mehrere Ticks). */
    private int[] job;
    /** Selbsttest. */
    public int smelted, fuelUsed;

    public AutoOfen() {
        super("AutoOfen", Category.SONSTIGES, "Verteilt Erz/Essen/Holz … auf alle Öfen in der Nähe, legt Brennstoff dazu und holt am Ende alles ab.");
    }

    public String debug() { return (trip == null ? "keine Fahrt" : trip.state()) + " | " + walker().debugState(); }

    private AutoMine walker() { return TeizenClient.modules().get(AutoMine.class); }

    private boolean wanted(ItemStack s, Smelting.Kind k) {
        if (s.isEmpty() || !Smelting.canSmelt(s, k)) return false;
        String list = items.str().trim().toLowerCase(Locale.ROOT);
        if (list.isEmpty()) return !s.isDamageableItem(); // alles (aber keine Werkzeuge/Rüstung einschmelzen)
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        for (String p : list.split(",")) {
            String t = p.trim();
            if (t.isEmpty()) continue;
            if (t.contains("*") ? id.matches(t.replace("*", ".*")) : id.equals(t)) return true;
        }
        return false;
    }

    private int haveWanted() {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            for (Smelting.Kind k : Smelting.Kind.values()) if (wanted(s, k)) { n += s.getCount(); break; }
        }
        return n;
    }

    @Override
    protected void onEnable() {
        if (!inGame()) { setEnabled(false); return; }
        AutoMine m = walker();
        if (m.isEnabled() && !m.walkOnly) { Chat.error("AutoOfen: erst AutoMine ausschalten."); setEnabled(false); return; }
        furnaces = new ArrayList<>();
        kind.clear();
        BlockPos c = mc.player.blockPosition();
        int r = radius.integer(), cr = (r >> 4) + 1;
        for (int cx = (c.getX() >> 4) - cr; cx <= (c.getX() >> 4) + cr; cx++)
            for (int cz = (c.getZ() >> 4) - cr; cz <= (c.getZ() >> 4) + cr; cz++) {
                if (!mc.level.hasChunk(cx, cz)) continue;
                for (BlockEntity be : mc.level.getChunk(cx, cz).getBlockEntities().values()) {
                    if (!(be instanceof AbstractFurnaceBlockEntity) || be.getBlockPos().distSqr(c) > (double) r * r) continue;
                    Smelting.Kind k = be instanceof SmokerBlockEntity ? Smelting.Kind.RAEUCHEROFEN : be instanceof BlastFurnaceBlockEntity ? Smelting.Kind.SCHMELZOFEN : Smelting.Kind.OFEN;
                    String key = k == Smelting.Kind.OFEN ? "ofen" : k == Smelting.Kind.RAEUCHEROFEN ? "raeucherofen" : "schmelzofen";
                    if (!types.isSelected(key)) continue;
                    furnaces.add(be.getBlockPos().immutable());
                    kind.put(be.getBlockPos().immutable(), k);
                }
            }
        furnaces.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(c)));
        if (furnaces.isEmpty()) { Chat.error("AutoOfen: kein Ofen in " + r + " Blöcken."); setEnabled(false); return; }
        int have = haveWanted();
        quota = amount.integer() <= 0 ? have : Math.min(have, amount.integer());
        if (quota <= 0) { Chat.error("AutoOfen: nichts zum Schmelzen im Inventar" + (items.str().isBlank() ? "." : " (" + items.str() + ").")); setEnabled(false); return; }
        idx = 0; phase = 0; put = 0; smelted = 0; fuelUsed = 0; trip = null; job = null; round = 0;
        Chat.info("AutoOfen: " + quota + " Items auf " + furnaces.size() + " Öfen verteilen …");
        m.startWalk();
    }

    @Override
    protected void onDisable() {
        Chests.close();
        AutoMine m = walker();
        if (m.isEnabled() && m.walkOnly) m.setEnabled(false);
        trip = null;
        job = null;
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        AutoMine m = walker();
        if (phase == 1) { // warten, bis die Öfen fertig sind
            if (--waitTicks > 0) return;
            phase = 2;
            idx = 0;
            anyLeft = false;
            round++;
        }
        if (!m.isEnabled()) m.startWalk();
        if (trip != null) {
            trip.tick(m, phase == 0 ? this::fill : this::takeOut);
            if (!trip.done()) return;
            trip = null;
            job = null;
            idx++;
        }
        if (idx < furnaces.size()) {
            if (phase == 0 && put >= quota) { idx = furnaces.size(); return; }
            trip = new Chests.Trip(furnaces.get(idx), dig.on(), false);
            return;
        }
        if (phase == 0) {
            Chat.info("AutoOfen: " + put + " Items in den Öfen" + (collect.on() ? " – hole sie gleich ab." : "."));
            if (!collect.on()) { setEnabled(false); return; }
            phase = 1;
            int per = (put + furnaces.size() - 1) / Math.max(1, furnaces.size());
            waitTicks = Math.min(20 * 60, per * 10 + 60); // ~10 s je Item im Ofen (Schmelzofen schneller)
            m.walkStop();
            return;
        }
        // abholen fertig
        if (anyLeft && round < 12) { phase = 1; waitTicks = 20 * 15; m.walkStop(); return; }
        Chat.ok("AutoOfen fertig: " + smelted + " Items abgeholt" + (fuelUsed > 0 ? ", " + fuelUsed + " Brennstoff benutzt" : "") + ".");
        setEnabled(false);
    }

    // ------------------------------------------------------------ im Ofen

    private void click(AbstractContainerMenu m, int slot, int button) {
        mc.gameMode.handleContainerInput(m.containerId, slot, button, ContainerInput.PICKUP, mc.player);
    }

    /** Genau {@code n} Items aus Spieler-Platz {@code inv} in Ofen-Platz {@code to} legen (Rest zurück). */
    private int moveExact(AbstractContainerMenu m, int inv, int to, int n) {
        int from = Chests.playerSlotInMenu(m, inv);
        ItemStack st = m.getSlot(from).getItem();
        if (st.isEmpty() || n <= 0) return 0;
        int have = st.getCount(); // vor dem Aufnehmen merken (danach ist der Stapel leer)
        click(m, from, 0); // aufnehmen
        int moved;
        if (n >= have) { click(m, to, 0); moved = have; }
        else { for (int i = 0; i < n; i++) click(m, to, 1); moved = n; }
        if (!m.getCarried().isEmpty()) click(m, from, 0); // Rest zurück
        return moved;
    }

    private static int cookTime(Smelting.Kind k) { return k == Smelting.Kind.OFEN ? 200 : 100; }

    private boolean goodFuel(ItemStack s) {
        if (s.isEmpty() || !Smelting.isFuel(s) || s.isDamageableItem()) return false;
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        for (Smelting.Kind k : Smelting.Kind.values()) if (wanted(s, k)) return false; // nicht das verbrennen, was geschmolzen werden soll
        boolean coal = id.equals("coal") || id.equals("charcoal") || id.equals("coal_block") || id.equals("blaze_rod") || id.equals("dried_kelp_block");
        boolean wood = id.endsWith("_planks") || id.endsWith("_log") || id.endsWith("_wood") || id.equals("stick") || id.endsWith("_stem") || id.equals("bamboo");
        return switch (fuelChoice.str()) {
            case "kohle" -> coal;
            case "holz" -> wood;
            case "lava" -> coal || wood || id.equals("lava_bucket");
            default -> coal || wood;
        };
    }

    private int fuelSlot() {
        int best = -1, bestRank = 99;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (!goodFuel(s)) continue;
            String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
            int rank = id.contains("coal") ? 0 : id.equals("blaze_rod") ? 1 : id.endsWith("_planks") ? 3 : id.equals("lava_bucket") ? 5 : 2;
            if (rank < bestRank) { bestRank = rank; best = i; }
        }
        return best;
    }

    /** Befüllen: erst Fertiges raus, dann Input (fairer Anteil), dann so viel Brennstoff wie nötig. */
    private boolean fill(AbstractContainerMenu m) {
        if (m.slots.size() < 39) return true;
        Smelting.Kind k = kind.getOrDefault(trip.pos, Smelting.Kind.OFEN);
        ItemStack out = m.getSlot(2).getItem();
        if (!out.isEmpty()) { int c = out.getCount(); Chests.quickMove(m, 2); smelted += c; return false; }
        ItemStack in = m.getSlot(0).getItem();
        int left = quota - put;
        int share = (int) Math.ceil(left / (double) Math.max(1, furnaces.size() - idx));
        if (left > 0 && (in.isEmpty() || in.getCount() < 64) && share > 0) {
            for (int i = 0; i < 36; i++) {
                ItemStack s = mc.player.getInventory().getItem(i);
                if (!wanted(s, k)) continue;
                if (!in.isEmpty() && !ItemStack.isSameItemSameComponents(in, s)) continue;
                int room = in.isEmpty() ? s.getMaxStackSize() : in.getMaxStackSize() - in.getCount();
                int n = Math.min(Math.min(share, left), Math.min(room, s.getCount()));
                if (n <= 0) continue;
                put += moveExact(m, i, 0, n);
                return false;
            }
        }
        // Brennstoff: reicht der für alles im Input?
        in = m.getSlot(0).getItem();
        if (!in.isEmpty()) {
            ItemStack fuel = m.getSlot(1).getItem();
            int needTicks = in.getCount() * cookTime(k);
            int haveTicks = fuel.isEmpty() ? 0 : fuel.getCount() * Math.max(1, Smelting.burnTime(fuel));
            if (haveTicks < needTicks) {
                int fs = fuelSlot();
                if (fs < 0) { Chat.error("AutoOfen: kein Brennstoff im Inventar (Kohle oder Holz mitnehmen)."); return true; }
                ItemStack f = mc.player.getInventory().getItem(fs);
                if (!fuel.isEmpty() && !ItemStack.isSameItemSameComponents(fuel, f)) return true; // anderer Brennstoff drin – lassen
                int per = Math.max(1, Smelting.burnTime(f));
                int n = (int) Math.ceil((needTicks - haveTicks) / (double) per);
                n = Math.min(n, (fuel.isEmpty() ? f.getMaxStackSize() : fuel.getMaxStackSize() - fuel.getCount()));
                if (n > 0) { fuelUsed += moveExact(m, fs, 1, n); return false; }
            }
        }
        return true;
    }

    /** Abholen: Fertiges raus; ist noch etwas im Input, später nochmal vorbeikommen. */
    private boolean takeOut(AbstractContainerMenu m) {
        if (m.slots.size() < 39) return true;
        ItemStack out = m.getSlot(2).getItem();
        if (!out.isEmpty()) { int c = out.getCount(); Chests.quickMove(m, 2); smelted += c; return false; }
        if (!m.getSlot(0).getItem().isEmpty()) anyLeft = true;
        return true;
    }

    @Override
    public String info() { return phase == 0 ? put + "/" + quota : phase == 1 ? "wartet " + waitTicks / 20 + " s" : "holt ab"; }
}
