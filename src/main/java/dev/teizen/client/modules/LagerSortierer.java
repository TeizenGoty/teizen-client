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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lager-Einsortierer: läuft durch dein Lager, schaut in jede Kiste, und räumt dann jedes Item aus deinem Inventar
 * in die Kiste, in der schon dasselbe liegt. Hotbar, gesperrte Plätze (MuellWeg-Schloss), Rüstung und Werkzeuge
 * bleiben bei dir.
 */
public final class LagerSortierer extends Module {
    private final Setting radius = add(Setting.number("radius", "Wie weit Kisten gesucht werden (Blöcke)", 20, 4, 64));
    private final Setting hotbar = add(Setting.bool("hotbarbehalten", "Hotbar nicht einsortieren", true));
    private final Setting tools = add(Setting.bool("werkzeugbehalten", "Werkzeuge, Waffen, Rüstung und Essen behalten", true));
    private final Setting dig = add(Setting.bool("abbauen", "Darf auf dem Weg Blöcke abbauen (im Lager meist aus lassen)", false));

    private List<BlockPos> toVisit = new ArrayList<>();
    private final Set<BlockPos> visited = new HashSet<>();
    private Chests.Trip trip;
    private int phase; // 0 = anschauen, 1 = einsortieren
    private final Set<BlockPos> full = new HashSet<>();
    /** Selbsttest. */
    public int sorted, looked;

    public LagerSortierer() {
        super("LagerSortierer", Category.SONSTIGES, "Schaut in jede Kiste im Lager und räumt dein Inventar in die Kiste, in der schon dasselbe liegt.");
    }

    public String debug() { return (trip == null ? "keine Fahrt" : trip.state()) + " | " + walker().debugState(); }

    private AutoMine walker() { return TeizenClient.modules().get(AutoMine.class); }

    @Override
    protected void onEnable() {
        if (!inGame()) { setEnabled(false); return; }
        AutoMine m = walker();
        if (m.isEnabled() && !m.walkOnly) { Chat.error("LagerSortierer: erst AutoMine ausschalten."); setEnabled(false); return; }
        toVisit = Chests.find(radius.integer());
        visited.clear();
        full.clear();
        trip = null;
        phase = 0;
        sorted = 0;
        looked = 0;
        // schon bekannte Kisten (Gedächtnis) nicht nochmal anschauen
        toVisit.removeIf(Chests.MEMORY::containsKey);
        Chat.info("LagerSortierer: " + (toVisit.size() + countKnown()) + " Kisten, " + toVisit.size() + " noch unbekannt – schaue rein …");
        m.startWalk();
    }

    private int countKnown() {
        int n = 0;
        for (BlockPos p : Chests.find(radius.integer())) if (Chests.MEMORY.containsKey(p)) n++;
        return n;
    }

    @Override
    protected void onDisable() {
        Chests.close();
        AutoMine m = walker();
        if (m.isEnabled() && m.walkOnly) m.setEnabled(false);
        trip = null;
    }

    private boolean keepItem(int slot, ItemStack s) {
        if (s.isEmpty()) return true;
        if (hotbar.on() && slot < 9) return true;
        MuellWeg mw = TeizenClient.modules().get(MuellWeg.class);
        if (mw != null && mw.locked(slot)) return true;
        if (tools.on() && (s.isDamageableItem() || s.has(net.minecraft.core.component.DataComponents.FOOD) || s.has(net.minecraft.core.component.DataComponents.EQUIPPABLE))) return true;
        return false;
    }

    /** Beste Kiste für dieses Item: in der Nähe, enthält es schon, hat Platz. */
    private BlockPos chestFor(Item it) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (var e : Chests.MEMORY.entrySet()) {
            if (full.contains(e.getKey()) || !e.getValue().items().containsKey(it)) continue;
            if (e.getKey().distSqr(mc.player.blockPosition()) > Math.pow(radius.num() + 8, 2)) continue;
            double d = e.getKey().distSqr(mc.player.blockPosition());
            if (d < bd) { bd = d; best = e.getKey(); }
        }
        return best;
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        AutoMine m = walker();
        if (!m.isEnabled()) { Chat.error("LagerSortierer: angehalten."); setEnabled(false); return; }
        if (trip != null) {
            if (phase == 0) trip.tick(m, menu -> { looked++; return true; });
            else trip.tick(m, this::deposit);
            if (!trip.done()) return;
            if (trip.stage == -1) { visited.add(trip.pos); full.add(trip.pos); }
            trip = null;
        }
        if (phase == 0) {
            toVisit.removeIf(p -> visited.contains(p) || Chests.MEMORY.containsKey(p));
            if (!toVisit.isEmpty()) {
                BlockPos me = mc.player.blockPosition();
                toVisit.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(me)));
                BlockPos next = toVisit.remove(0);
                visited.add(next);
                trip = new Chests.Trip(next, dig.on(), false);
                return;
            }
            phase = 1;
        }
        // einsortieren: erstes Item, das in eine Kiste passt
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (keepItem(i, s)) continue;
            BlockPos c = chestFor(s.getItem());
            if (c == null) continue;
            trip = new Chests.Trip(c, dig.on(), false);
            return;
        }
        Chat.ok("LagerSortierer fertig: " + sorted + " Stapel einsortiert" + (looked > 0 ? ", " + looked + " Kisten angeschaut" : "") + ".");
        setEnabled(false);
    }

    /** In der offenen Kiste: alles reinlegen, was hier schon liegt. */
    private boolean deposit(AbstractContainerMenu menu) {
        var c = Chests.remember(trip.pos);
        if (c == null) return true;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (keepItem(i, s) || !c.items().containsKey(s.getItem())) continue;
            int before = s.getCount();
            Chests.quickMove(menu, Chests.playerSlotInMenu(menu, i));
            if (mc.player.getInventory().getItem(i).getCount() == before) { full.add(trip.pos); return true; } // Kiste voll
            sorted++;
            return false; // ein Stapel pro Durchgang (weiter im nächsten)
        }
        return true;
    }
}
