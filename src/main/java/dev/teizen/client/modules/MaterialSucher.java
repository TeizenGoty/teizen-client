package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Chests;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Schematic-Materialsucher: rechnet aus, welche Blöcke für deine Litematica-Schematic noch fehlen, und holt sie aus
 * den Kisten im Umkreis (Standard 100 Blöcke) – zu Fuß (baut sich hoch, wenn nötig), mit Fly oder mit Elytra.
 */
public final class MaterialSucher extends Module {
    private final Setting radius = add(Setting.number("radius", "Kisten in diesem Umkreis durchsuchen (Blöcke)", 100, 10, 200));
    private final Setting art = add(Setting.choice("art", "Wie er zu weiten Kisten kommt: laufen, fliegen (Fly) oder elytra (mit Raketen)", "laufen", "laufen", "fliegen", "elytra"));
    private final Setting place = add(Setting.bool("hochbauen", "Darf Blöcke setzen, um irgendwo hochzukommen", true));
    private final Setting dig = add(Setting.bool("abbauen", "Darf auf dem Weg Blöcke abbauen", false));

    private final Map<Item, Integer> need = new HashMap<>();
    private List<BlockPos> chests = new ArrayList<>();
    private Chests.Trip trip;
    private boolean flying;
    /** Selbsttest. */
    public int taken;
    public String needText = "";

    public MaterialSucher() {
        super("MaterialSucher", Category.BAUEN, "Holt aus den Kisten in der Nähe alles, was für deine Litematica-Schematic noch fehlt.");
    }

    public String debug() { return (trip == null ? "keine Fahrt" : trip.state()) + " | " + walker().debugState(); }

    private AutoMine walker() { return TeizenClient.modules().get(AutoMine.class); }

    /** Was fehlt noch (Item -> Anzahl), schon abzüglich Inventar. */
    public static Map<Item, Integer> missing() {
        Map<Item, Integer> m = new HashMap<>();
        if (!dev.teizen.client.util.SchematicCheck.available()) return m;
        int budget = 3_000_000;
        for (int[] b : dev.teizen.client.compat.LitematicaCompat.regionBoxes()) {
            for (int x = b[0]; x <= b[3]; x++) for (int y = b[1]; y <= b[4]; y++) for (int z = b[2]; z <= b[5]; z++) {
                if (--budget < 0) break;
                BlockPos p = new BlockPos(x, y, z);
                BlockState want = dev.teizen.client.compat.LitematicaCompat.schematicState(p);
                if (want == null || want.isAir()) continue;
                BlockState have = mc.level.getBlockState(p);
                if (have.getBlock() == want.getBlock()) continue;
                Item it = want.getBlock().asItem();
                if (it == Items.AIR) continue;
                m.merge(it, 1, Integer::sum);
            }
        }
        m.replaceAll((it, n) -> Math.max(0, n - Chests.count(it)));
        m.values().removeIf(n -> n <= 0);
        return m;
    }

    private String describe() {
        StringBuilder sb = new StringBuilder();
        int k = 0;
        for (var e : need.entrySet()) { if (k++ >= 6) { sb.append(" …"); break; } sb.append(k > 1 ? ", " : "").append(e.getValue()).append("× ").append(new ItemStack(e.getKey()).getHoverName().getString()); }
        return sb.toString();
    }

    @Override
    protected void onEnable() {
        if (!inGame()) { setEnabled(false); return; }
        if (!dev.teizen.client.util.SchematicCheck.available() || !dev.teizen.client.compat.LitematicaCompat.hasSchematic()) {
            Chat.error("MaterialSucher: keine Litematica-Schematic geladen."); setEnabled(false); return;
        }
        AutoMine m = walker();
        if (m.isEnabled() && !m.walkOnly) { Chat.error("MaterialSucher: erst AutoMine ausschalten."); setEnabled(false); return; }
        need.clear();
        need.putAll(missing());
        needText = describe();
        if (need.isEmpty()) { Chat.ok("MaterialSucher: es fehlt nichts – alles im Inventar oder schon gebaut."); setEnabled(false); return; }
        chests = Chests.find(radius.integer());
        taken = 0;
        trip = null;
        flying = false;
        Chat.info("MaterialSucher: fehlt " + needText + " – durchsuche " + chests.size() + " Kisten.");
        m.startWalk();
    }

    @Override
    protected void onDisable() {
        Chests.close();
        AutoMine m = walker();
        if (m.isEnabled() && m.walkOnly) m.setEnabled(false);
        trip = null;
    }

    /** Diese Kiste lohnt sich (laut Gedächtnis) – oder sie ist noch unbekannt. */
    private boolean worth(BlockPos p) {
        var c = Chests.MEMORY.get(p);
        if (c == null) return true;
        for (Item it : need.keySet()) if (c.items().containsKey(it)) return true;
        return false;
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (flying) {
            Autopilot ap = TeizenClient.modules().get(Autopilot.class);
            if (ap.isEnabled()) return;
            flying = false;
            walker().startWalk();
        }
        AutoMine m = walker();
        if (!m.isEnabled()) { Chat.error("MaterialSucher: angehalten."); setEnabled(false); return; }
        if (trip != null) {
            trip.tick(m, this::take);
            if (!trip.done()) return;
            trip = null;
        }
        need.values().removeIf(n -> n <= 0);
        if (need.isEmpty()) { Chat.ok("MaterialSucher: alles da! (" + taken + " Stapel geholt)"); setEnabled(false); return; }
        if (Chests.freeSlots() == 0) { Chat.error("MaterialSucher: Inventar voll. Noch fehlt: " + describe()); setEnabled(false); return; }
        chests.removeIf(p -> !worth(p));
        if (chests.isEmpty()) { Chat.error("MaterialSucher: keine Kiste mehr mit dem Rest. Noch fehlt: " + describe()); setEnabled(false); return; }
        BlockPos me = mc.player.blockPosition();
        chests.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(me)));
        BlockPos next = chests.remove(0);
        double far = Math.sqrt(next.distSqr(me));
        if (far > 48 && !art.is("laufen")) {
            m.setEnabled(false);
            flying = true;
            chests.add(0, next); // nach der Landung hinlaufen
            TeizenClient.modules().get(Autopilot.class).go(next.getX() + 0.5, next.getZ() + 0.5, "Kiste", art.is("fliegen") ? "fly" : "raketen", true);
            return;
        }
        trip = new Chests.Trip(next, dig.on(), place.on());
    }

    /** In der offenen Kiste: alles nehmen, was gebraucht wird. */
    private boolean take(AbstractContainerMenu menu) {
        int n = Chests.containerSlots(menu);
        for (int i = 0; i < n; i++) {
            ItemStack s = menu.getSlot(i).getItem();
            Integer want = need.get(s.getItem());
            if (s.isEmpty() || want == null || want <= 0) continue;
            if (Chests.freeSlots() == 0) return true;
            int cnt = s.getCount();
            Item it = s.getItem();
            Chests.quickMove(menu, i);
            need.put(it, want - cnt);
            taken++;
            return false;
        }
        return true;
    }

    @Override
    public String info() { return need.isEmpty() ? "" : need.size() + " Sorten fehlen"; }
}
