package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.gui.Suggest;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Müll wegwerfen: wirft Cobblestone, Erde, Granit … automatisch weg. Gesperrte Plätze (im Inventar mit der
 * Maus drüber + Taste L, oder in den Einstellungen) werden nie angefasst. Von jedem Müll bleibt auf Wunsch ein Vorrat
 * (z.B. 64 Cobblestone zum Hochbauen für die Bots).
 */
public final class MuellWeg extends Module {
    public static final String DEFAULT = "cobblestone,cobbled_deepslate,dirt,coarse_dirt,gravel,granite,diorite,andesite,tuff,netherrack,calcite,rotten_flesh,poisonous_potato";
    private final Setting items = add(Setting.text("muell", "Was weggeworfen wird (Komma-Liste, * = Teil vom Namen, z.B. *_seeds)", DEFAULT).suggest(Suggest.Source.ITEMS));
    private final Setting keep = add(Setting.number("behalten", "So viele von jedem Müll behalten (z.B. zum Hochbauen für die Bots)", 64, 0, 640));
    private final Setting safe = add(Setting.multi("sicher", "Gesperrte Plätze: hier wird nie etwas weggeworfen (oder im Inventar: Maus drauf + L)", "", slots())
            .labels(MuellWeg::slotLabel));
    private final Setting inScreens = add(Setting.bool("imInventar", "Auch wegwerfen, während das Inventar offen ist", false));

    private int cd;
    private boolean lWasDown;
    /** Wo zuletzt welches Item weggeworfen wurde (gegen endloses Wegwerfen/Aufheben). */
    private final Map<String, net.minecraft.world.phys.Vec3> thrownAt = new HashMap<>();
    private final Map<String, Integer> thrownTick = new HashMap<>();
    private final java.util.Set<String> thrownNow = new java.util.HashSet<>();
    /** Selbsttest. */
    public int dropped;

    public MuellWeg() {
        super("MuellWeg", Category.SONSTIGES, "Wirft Müll (Cobblestone, Erde …) automatisch weg. Gesperrte Plätze bleiben – im Inventar Maus drauf + L.");
    }

    private static String[] slots() {
        String[] s = new String[36];
        for (int i = 0; i < 36; i++) s[i] = String.valueOf(i + 1);
        return s;
    }

    private static String slotLabel(String o) {
        int i;
        try { i = Integer.parseInt(o) - 1; } catch (NumberFormatException e) { return o; }
        if (i < 9) return "Hotbar " + (i + 1);
        int r = (i - 9) / 9 + 1, c = (i - 9) % 9 + 1;
        return "Inventar Reihe " + r + ", Platz " + c;
    }

    /** Inventar-Platz 0..35 gesperrt? */
    public boolean locked(int invSlot) { return safe.isSelected(String.valueOf(invSlot + 1)); }

    public void toggleLock(int invSlot) { safe.toggleOption(String.valueOf(invSlot + 1)); dev.teizen.client.core.Config.save(); }

    private boolean isJunk(ItemStack st) {
        if (st.isEmpty()) return false;
        String id = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        for (String p : items.str().toLowerCase(Locale.ROOT).split(",")) {
            String t = p.trim();
            if (t.isEmpty()) continue;
            if (t.contains("*")) { if (id.matches(t.replace("*", ".*"))) return true; }
            else if (id.equals(t)) return true;
        }
        return false;
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        lockKey();
        if (mc.gui.screen() != null && !(inScreens.on() && mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen)) return;
        if (--cd > 0) return;
        cd = 3;
        var inv = mc.player.getInventory();
        Map<String, Integer> total = new HashMap<>();
        for (int i = 0; i < 36; i++) {
            ItemStack st = inv.getItem(i);
            if (isJunk(st)) total.merge(BuiltInRegistries.ITEM.getKey(st.getItem()).getPath(), st.getCount(), Integer::sum);
        }
        // kleinste Stapel zuerst weg, solange danach noch genug "behalten" übrig ist; gesperrte Plätze nie
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < 36; i++) if (isJunk(inv.getItem(i)) && !locked(i) && i != inv.getSelectedSlot()) order.add(i);
        order.sort((a, b) -> Integer.compare(inv.getItem(a).getCount(), inv.getItem(b).getCount()));
        for (int i : order) {
            ItemStack st = inv.getItem(i);
            String id = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
            int t = total.getOrDefault(id, 0);
            if (t - st.getCount() < keep.integer()) continue;
            // hier schon weggeworfen (und vielleicht wieder aufgehoben)? -> erst ein Stück weiterlaufen, sonst endlos wegwerfen + aufheben
            var spot = thrownAt.get(id);
            if (spot != null && spot.distanceTo(mc.player.position()) < 3.5 && mc.player.tickCount - thrownTick.getOrDefault(id, 0) < 1200 && !thrownNow.contains(id)) continue;
            int n = st.getCount();
            mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, dev.teizen.client.util.Inv.menuSlot(i), 1, ContainerInput.THROW, mc.player);
            dropped += n;
            total.put(id, t - n);
            thrownNow.add(id);
            thrownAt.put(id, mc.player.position());
            thrownTick.put(id, mc.player.tickCount);
        }
        thrownNow.clear();
    }

    /** Im Inventar: Maus über einem Platz + L = sperren/entsperren. */
    private void lockKey() {
        boolean down = mc.gui.screen() instanceof AbstractContainerScreen<?> && dev.teizen.client.compat.V.isKeyDown(dev.teizen.client.compat.K.letter('L'));
        if (down && !lWasDown) {
            Slot s = hovered((AbstractContainerScreen<?>) mc.gui.screen());
            if (s != null && s.container == mc.player.getInventory() && s.getContainerSlot() < 36) {
                toggleLock(s.getContainerSlot());
                dev.teizen.client.gui.Popup.show(locked(s.getContainerSlot()) ? "§aPlatz gesperrt – wird nie weggeworfen" : "§7Platz entsperrt");
            }
        }
        lWasDown = down;
    }

    private static java.lang.reflect.Field hoveredF, leftF, topF;

    private static Object field(AbstractContainerScreen<?> s, String name) {
        try {
            java.lang.reflect.Field f = switch (name) { case "hoveredSlot" -> hoveredF; case "leftPos" -> leftF; default -> topF; };
            if (f == null) {
                f = AbstractContainerScreen.class.getDeclaredField(name);
                f.setAccessible(true);
                switch (name) { case "hoveredSlot" -> hoveredF = f; case "leftPos" -> leftF = f; default -> topF = f; }
            }
            return f.get(s);
        } catch (Throwable t) { return null; }
    }

    private static Slot hovered(AbstractContainerScreen<?> s) { return field(s, "hoveredSlot") instanceof Slot sl ? sl : null; }

    /** Schlösser auf gesperrten Plätzen zeichnen (im Inventar). */
    public static void register() {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> cs)) return;
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register(dev.teizen.client.gui.AfterDraw.of((sc, g, mx, my, d) -> {
                MuellWeg mw = dev.teizen.client.TeizenClient.modules().get(MuellWeg.class);
                if (mw == null || !mw.isEnabled()) return;
                Object l = field(cs, "leftPos"), t = field(cs, "topPos");
                if (!(l instanceof Integer left) || !(t instanceof Integer top)) return;
                for (Slot s : cs.getMenu().slots) {
                    if (s.container != client.player.getInventory() || s.getContainerSlot() >= 36 || !mw.locked(s.getContainerSlot())) continue;
                    int x = left + s.x, y = top + s.y;
                    g.fill(x, y, x + 16, y + 1, 0xFFF59E0B);
                    g.fill(x, y + 15, x + 16, y + 16, 0xFFF59E0B);
                    g.fill(x, y, x + 1, y + 16, 0xFFF59E0B);
                    g.fill(x + 15, y, x + 16, y + 16, 0xFFF59E0B);
                    g.fill(x + 11, y + 1, x + 15, y + 5, 0xFFF59E0B); // kleines Schloss-Eck
                }
            }));
        });
    }
}
