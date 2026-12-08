package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.gui.ListScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Amboss-Planer: nimmt das Item in deiner Hand und alle Verzauberungsbücher aus deinem Inventar und rechnet aus,
 * in welcher Reihenfolge du sie im Amboss kombinieren musst, damit es am wenigsten Level kostet und nie
 * "Zu teuer!" kommt (jeder Schritt unter 40 Level).
 */
public final class AmbossPlaner extends Module {
    public AmbossPlaner() {
        super("AmbossPlaner", Category.SONSTIGES, "Rechnet die billigste Reihenfolge für Item + Bücher im Amboss aus (Item in die Hand, Bücher ins Inventar).");
    }

    /** Ein Teil im Amboss: Item oder Buch(-bündel). */
    private record Part(String label, Map<Holder<Enchantment>, Integer> ench, int repair, boolean book) {}

    private record Best(int total, int repair, Map<Holder<Enchantment>, Integer> ench, int left, int right, int step) {}

    private static Map<Holder<Enchantment>, Integer> enchOf(ItemStack s) {
        Map<Holder<Enchantment>, Integer> m = new LinkedHashMap<>();
        for (var comp : new net.minecraft.world.item.enchantment.ItemEnchantments[]{s.get(DataComponents.ENCHANTMENTS), s.get(DataComponents.STORED_ENCHANTMENTS)}) {
            if (comp == null) continue;
            for (var e : comp.entrySet()) m.merge(e.getKey(), e.getIntValue(), Math::max);
        }
        return m;
    }

    private static String enchText(Map<Holder<Enchantment>, Integer> m) {
        StringBuilder sb = new StringBuilder();
        for (var e : m.entrySet()) sb.append(sb.length() > 0 ? ", " : "").append(e.getKey().value().description().getString())
                .append(e.getKey().value().getMaxLevel() > 1 ? " " + dev.teizen.client.gui.Suggest.roman(e.getValue()) : "");
        return sb.toString();
    }

    /** Kosten, wenn {@code r} auf {@code l} kommt (Java-Amboss), und das Ergebnis. */
    private static Object[] combine(Map<Holder<Enchantment>, Integer> l, Map<Holder<Enchantment>, Integer> r, boolean rightIsBook, ItemStack target) {
        Map<Holder<Enchantment>, Integer> out = new LinkedHashMap<>(l);
        int cost = 0;
        for (var e : r.entrySet()) {
            Holder<Enchantment> h = e.getKey();
            boolean ok = target == null || target.is(Items.BOOK) || target.is(Items.ENCHANTED_BOOK) || h.value().isSupportedItem(target);
            for (var o : out.keySet()) if (!o.equals(h) && !Enchantment.areCompatible(o, h)) { ok = false; break; }
            if (!ok) { cost += 1; continue; }
            int a = out.getOrDefault(h, 0), b = e.getValue();
            int lv = a == b ? Math.min(a + 1, h.value().getMaxLevel()) : Math.max(a, b);
            out.put(h, lv);
            int mult = h.value().getAnvilCost();
            if (rightIsBook) mult = Math.max(1, mult / 2);
            cost += lv * mult;
        }
        return new Object[]{cost, out};
    }

    /** Plan für das Item in der Hand + alle Bücher im Inventar. */
    public static List<ListScreen.Line> plan() {
        List<ListScreen.Line> lines = new ArrayList<>();
        if (mc.player == null) return lines;
        ItemStack target = mc.player.getMainHandItem();
        if (target.isEmpty() || target.is(Items.ENCHANTED_BOOK)) {
            lines.add(ListScreen.Line.text("§cNimm das Item, das verzaubert werden soll, in die Hand (z.B. Diamantschwert)."));
            return lines;
        }
        List<Part> parts = new ArrayList<>();
        List<ItemStack> icons = new ArrayList<>();
        parts.add(new Part(target.getHoverName().getString(), enchOf(target), target.getOrDefault(DataComponents.REPAIR_COST, 0), false));
        icons.add(target);
        for (int i = 0; i < 36 && parts.size() < 9; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (!s.is(Items.ENCHANTED_BOOK)) continue;
            var m = enchOf(s);
            boolean useful = false;
            for (var h : m.keySet()) if (h.value().isSupportedItem(target)) useful = true;
            if (!useful) continue;
            parts.add(new Part("Buch: " + enchText(m), m, s.getOrDefault(DataComponents.REPAIR_COST, 0), true));
            icons.add(s);
        }
        int n = parts.size();
        if (n < 2) { lines.add(ListScreen.Line.text("§7Keine passenden Verzauberungsbücher im Inventar für " + target.getHoverName().getString() + ".")); return lines; }
        int full = (1 << n) - 1;
        Best[] dp = new Best[1 << n];
        for (int i = 0; i < n; i++) dp[1 << i] = new Best(0, parts.get(i).repair(), parts.get(i).ench(), -1, -1, 0);
        for (int mask = 1; mask <= full; mask++) {
            if (Integer.bitCount(mask) < 2) continue;
            boolean hasT = (mask & 1) != 0;
            for (int sub = (mask - 1) & mask; sub > 0; sub = (sub - 1) & mask) {
                int other = mask ^ sub;
                if (hasT && (sub & 1) == 0) continue; // das Item ist immer links
                Best L = dp[sub], R = dp[other];
                if (L == null || R == null) continue;
                Object[] c = combine(L.ench(), R.ench(), true, hasT ? target : null);
                int step = (int) c[0] + L.repair() + R.repair();
                if (step >= 40) continue; // "Zu teuer!"
                int total = L.total() + R.total() + step;
                int rep = Math.max(L.repair(), R.repair()) * 2 + 1;
                @SuppressWarnings("unchecked") Map<Holder<Enchantment>, Integer> res = (Map<Holder<Enchantment>, Integer>) c[1];
                Best cur = dp[mask];
                if (cur == null || total < cur.total() || total == cur.total() && rep < cur.repair()) dp[mask] = new Best(total, rep, res, sub, other, step);
            }
        }
        Best b = dp[full];
        lines.add(ListScreen.Line.of(target, "§f" + target.getHoverName().getString() + " §7+ " + (n - 1) + " Bücher"));
        if (b == null) {
            lines.add(ListScreen.Line.text("§cGeht nicht ohne \"Zu teuer!\" – zu viele/zu teure Bücher. Probier weniger Bücher auf einmal."));
            return lines;
        }
        List<String> steps = new ArrayList<>();
        String finalName = describe(dp, parts, full, steps);
        lines.add(ListScreen.Line.head("So kombinieren (der Reihe nach):"));
        int k = 1;
        for (String s : steps) lines.add(ListScreen.Line.text("§e" + k++ + ". §f" + s));
        lines.add(ListScreen.Line.head("Gesamt: " + b.total() + " Level"));
        lines.add(ListScreen.Line.text("§7Ergebnis: " + finalName));
        lines.add(ListScreen.Line.text("§8Links in den Amboss das Erste, rechts das Zweite. Jeder Schritt bleibt unter 40 Level."));
        return lines;
    }

    /** Schritte in Reihenfolge aufschreiben; gibt den Namen des Ergebnisses zurück. */
    private static String describe(Best[] dp, List<Part> parts, int mask, List<String> steps) {
        Best b = dp[mask];
        if (b.left() < 0) return parts.get(Integer.numberOfTrailingZeros(mask)).label();
        String l = describe(dp, parts, b.left(), steps);
        String r = describe(dp, parts, b.right(), steps);
        String res = (mask & 1) != 0 ? parts.get(0).label() + " (" + enchText(b.ench()) + ")" : "Buch: " + enchText(b.ench());
        steps.add("[" + l + "] §7+§f [" + r + "] §7→ §a" + b.step() + " Level");
        return res;
    }

    @Override
    public void toggle() { open(); }

    @Override
    protected void onEnable() { open(); setEnabled(false); }

    private void open() { ListScreen.open("Amboss-Planer", "ambossplaner", AmbossPlaner::plan); }
}
