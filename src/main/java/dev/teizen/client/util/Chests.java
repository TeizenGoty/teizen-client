package dev.teizen.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Kisten-Hilfe für die Lager-Bots: Kisten in der Nähe finden, hinlaufen (AutoMine-Läufer), öffnen, Items rein/raus,
 * und sich merken, was in welcher Kiste liegt (Truhen-Gedächtnis).
 */
public final class Chests {
    private Chests() {}

    private static final Minecraft mc = Minecraft.getInstance();

    /** Kiste -> was drin ist (Item -> Anzahl) und wie viele Plätze frei sind. */
    public record Content(Map<Item, Integer> items, int free, int slots, long seenAt) {}

    /** Gedächtnis: was beim letzten Öffnen in welcher Kiste lag. */
    public static final Map<BlockPos, Content> MEMORY = new HashMap<>();

    /** Alle Kisten/Fässer/Shulker im Umkreis (Doppelkisten nur einmal). */
    public static List<BlockPos> find(int radius) {
        List<BlockPos> out = new ArrayList<>();
        if (mc.level == null || mc.player == null) return out;
        BlockPos c = mc.player.blockPosition();
        int cr = (radius >> 4) + 1;
        java.util.Set<BlockPos> skip = new java.util.HashSet<>();
        for (int cx = (c.getX() >> 4) - cr; cx <= (c.getX() >> 4) + cr; cx++)
            for (int cz = (c.getZ() >> 4) - cr; cz <= (c.getZ() >> 4) + cr; cz++) {
                if (!mc.level.hasChunk(cx, cz)) continue;
                for (BlockEntity be : mc.level.getChunk(cx, cz).getBlockEntities().values()) {
                    if (!(be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof ShulkerBoxBlockEntity)) continue;
                    BlockPos p = be.getBlockPos();
                    if (p.distSqr(c) > (double) radius * radius || skip.contains(p)) continue;
                    BlockState st = mc.level.getBlockState(p);
                    if (st.getBlock() instanceof ChestBlock && st.hasProperty(ChestBlock.TYPE)
                            && st.getValue(ChestBlock.TYPE) != net.minecraft.world.level.block.state.properties.ChestType.SINGLE)
                        skip.add(p.relative(ChestBlock.getConnectedDirection(st)));
                    out.add(p.immutable());
                }
            }
        out.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(c)));
        return out;
    }

    /** Ist gerade eine Kiste (kein eigenes Inventar) offen? */
    public static AbstractContainerMenu openMenu() {
        if (mc.player == null) return null;
        AbstractContainerMenu m = mc.player.containerMenu;
        if (m == null || m == mc.player.inventoryMenu) return null;
        return m;
    }

    /** Plätze der Kiste im offenen Menü (ohne Spieler-Inventar). */
    public static int containerSlots(AbstractContainerMenu m) { return Math.max(0, m.slots.size() - 36); }

    /** Kiste öffnen (Rechtsklick, wie ein Spieler). */
    public static void open(BlockPos p) {
        Vec3 c = Vec3.atCenterOf(p);
        float[] r = Rot.to(c);
        mc.player.setYRot(r[0]);
        mc.player.setXRot(r[1]);
        Direction face = Breaker.face(p);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(c.relative(face, 0.5), face, p, false));
        dev.teizen.client.compat.V.swing(InteractionHand.MAIN_HAND);
    }

    /** Inhalt der offenen Kiste ins Gedächtnis (für Kiste p und ihre zweite Hälfte). */
    public static Content remember(BlockPos p) {
        AbstractContainerMenu m = openMenu();
        if (m == null) return null;
        int n = containerSlots(m), free = 0;
        Map<Item, Integer> items = new HashMap<>();
        for (int i = 0; i < n; i++) {
            ItemStack s = m.getSlot(i).getItem();
            if (s.isEmpty()) free++;
            else items.merge(s.getItem(), s.getCount(), Integer::sum);
        }
        Content c = new Content(items, free, n, System.currentTimeMillis());
        MEMORY.put(p.immutable(), c);
        BlockState st = mc.level.getBlockState(p);
        if (st.getBlock() instanceof ChestBlock && st.hasProperty(ChestBlock.TYPE)
                && st.getValue(ChestBlock.TYPE) != net.minecraft.world.level.block.state.properties.ChestType.SINGLE)
            MEMORY.put(p.relative(ChestBlock.getConnectedDirection(st)).immutable(), c);
        return c;
    }

    /** Menü-Platz eines Spieler-Inventar-Platzes (0..35) in einem Kisten-Menü. */
    public static int playerSlotInMenu(AbstractContainerMenu m, int invSlot) {
        int base = containerSlots(m);
        return invSlot < 9 ? base + 27 + invSlot : base + invSlot - 9;
    }

    public static void quickMove(AbstractContainerMenu m, int menuSlot) {
        mc.gameMode.handleContainerInput(m.containerId, menuSlot, 0, ContainerInput.QUICK_MOVE, mc.player);
    }

    public static void close() {
        if (mc.player != null && openMenu() != null) mc.player.closeContainer();
        if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc.gui.setScreen(null);
    }

    /** Wie viele von diesem Item hat der Spieler? */
    public static int count(Item it) {
        int n = 0;
        for (int i = 0; i < 36; i++) { ItemStack s = mc.player.getInventory().getItem(i); if (s.is(it)) n += s.getCount(); }
        return n;
    }

    public static int freeSlots() {
        int n = 0;
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).isEmpty()) n++;
        return n;
    }

    /**
     * Ablauf für eine Kiste: hinlaufen -> öffnen -> warten bis offen -> {@code work} (darf mehrere Ticks dauern, gibt
     * true zurück wenn fertig) -> schließen. Jeden Tick {@link #tick} aufrufen.
     */
    public static final class Trip {
        public final BlockPos pos;
        public int stage; // 0 laufen, 1 öffnen, 2 warten, 3 arbeiten, 4 fertig, -1 fehlgeschlagen
        private int ticks;
        private final boolean dig, place;

        public Trip(BlockPos pos, boolean dig, boolean place) { this.pos = pos; this.dig = dig; this.place = place; }

        public boolean done() { return stage == 4 || stage == -1; }

        public String state() { return "kiste=" + pos.toShortString() + " stufe=" + stage + " ticks=" + ticks; }

        public void tick(dev.teizen.client.modules.AutoMine walker, java.util.function.Predicate<AbstractContainerMenu> work) {
            ticks++;
            switch (stage) {
                case 0 -> {
                    if (!walker.isEnabled()) walker.startWalk();
                    walker.walkTo(pos, Math.min(4.2, mc.player.blockInteractionRange()), dig, place);
                    if (walker.gotoState == 1) { walker.walkStop(); stage = 1; ticks = 0; }
                    else if (walker.gotoState == -1 || ticks > 20 * 90) { walker.walkStop(); stage = -1; }
                }
                case 1 -> {
                    if (ticks < 3) return;
                    open(pos);
                    stage = 2;
                    ticks = 0;
                }
                case 2 -> {
                    if (openMenu() != null && ticks >= 4) { remember(pos); stage = 3; ticks = 0; }
                    else if (ticks > 40) { if (ticks < 44) open(pos); else stage = -1; }
                }
                case 3 -> {
                    AbstractContainerMenu m = openMenu();
                    if (m == null) { stage = -1; return; }
                    if (ticks % 2 == 0 && work.test(m)) { remember(pos); close(); stage = 4; }
                    else if (ticks > 400) { close(); stage = 4; }
                }
                default -> { }
            }
        }
    }
}
