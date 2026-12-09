package dev.teizen.client.gui;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Autokorrektur für alle Eingabefelder: tippt man z.B. "dia", kommen gleich passende Blöcke/Items/Verzauberungen –
 * auch bei Tippfehlern. Verzauberungen kommen erst ohne Stufe ("Schärfe"), die Stufe wählt man danach (nur bis zum
 * echten Maximum).
 */
public final class Suggest {
    private Suggest() {}

    public enum Source { BLOCKS, ITEMS, ENCHANTS, ITEMS_AND_ENCHANTS, PLAYERS, CHOICES, SMELTABLE, VILLAGER }

    /** Ein Vorschlag: was eingesetzt wird (id), was man sieht (label), Bild, höchste Stufe (Verzauberung). */
    public record Entry(String id, String label, ItemStack icon, int maxLevel, boolean enchant) {}

    private static final Map<Source, List<Entry>> CACHE = new HashMap<>();

    /** Welche Vorschläge passen zu dieser Einstellung? (null = keine Autokorrektur, z.B. freier Text) */
    public static Source sourceFor(Module m, Setting s) {
        if (s.suggest != null) return s.suggest;
        if (s.type == Setting.Type.MULTI) return Source.CHOICES;
        if (s.type == Setting.Type.CHOICE && s.choiceList().size() > 6) return Source.CHOICES;
        if (s.type != Setting.Type.TEXT) return null;
        String k = m.name + "/" + s.name;
        return switch (k) {
            case "BlockESP/bloecke", "NoInteract/bloecke", "Nuker/liste" -> Source.BLOCKS;
            case "ItemESP/filter", "ChestStealer/nie", "ChestStealer/zuerst", "AutoBrush/beute" -> Source.ITEMS;
            case "VillagerRoller/suche" -> Source.VILLAGER;
            case "AutoWasp/ziel" -> Source.PLAYERS;
            default -> null;
        };
    }

    /** Darf man mehrere Einträge mit Komma eingeben? */
    public static boolean multi(Setting s) {
        return s.type == Setting.Type.MULTI || s.type == Setting.Type.TEXT && !"ziel".equals(s.name);
    }

    public static List<Entry> all(Source src, Setting s) {
        if (src == Source.CHOICES) {
            List<Entry> out = new ArrayList<>();
            for (String c : s.choiceList()) out.add(new Entry(c, s.optionLabel(c), iconFor(c), 0, false));
            return out;
        }
        if (src == Source.PLAYERS) {
            List<Entry> out = new ArrayList<>();
            var mc = Minecraft.getInstance();
            if (mc.getConnection() != null)
                for (var p : mc.getConnection().getOnlinePlayers()) {
                    String n = p.getProfile().name();
                    out.add(new Entry(n, n, new ItemStack(Items.PLAYER_HEAD), 0, false));
                }
            return out;
        }
        if (src == Source.VILLAGER) {
            // nur was ein Bibliothekar wirklich verkaufen kann: handelbare Verzauberungen + seine Items
            List<Entry> out = new ArrayList<>();
            var mc = Minecraft.getInstance();
            if (mc.level != null) {
                try {
                    for (var h : mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().toList()) {
                        if (!h.is(net.minecraft.tags.EnchantmentTags.TRADEABLE)) continue;
                        out.add(new Entry(h.key().identifier().getPath(), h.value().description().getString(), new ItemStack(Items.ENCHANTED_BOOK), h.value().getMaxLevel(), true));
                    }
                } catch (Throwable t) { dev.teizen.client.TeizenClient.LOG.warn("Villager-Vorschläge", t); }
            }
            for (var it : new net.minecraft.world.item.Item[]{Items.BOOKSHELF, Items.LANTERN, Items.GLASS, Items.CLOCK, Items.COMPASS, Items.NAME_TAG}) {
                ItemStack st = new ItemStack(it);
                out.add(new Entry(BuiltInRegistries.ITEM.getKey(it).getPath(), st.getHoverName().getString(), st, 0, false));
            }
            out.sort(Comparator.comparing(Entry::id));
            return out;
        }
        if (src == Source.ITEMS_AND_ENCHANTS) {
            List<Entry> out = new ArrayList<>(all(Source.ENCHANTS, s));
            out.addAll(all(Source.ITEMS, s));
            return out;
        }
        List<Entry> c = CACHE.get(src);
        if (c != null && !c.isEmpty()) return c;
        List<Entry> out = new ArrayList<>();
        try {
            switch (src) {
                case BLOCKS -> {
                    for (var b : BuiltInRegistries.BLOCK) {
                        String id = BuiltInRegistries.BLOCK.getKey(b).getPath();
                        if (id.equals("air") || id.endsWith("_air")) continue;
                        out.add(new Entry(id, b.getName().getString(), new ItemStack(b.asItem()), 0, false));
                    }
                }
                case ITEMS, SMELTABLE -> {
                    for (var it : BuiltInRegistries.ITEM) {
                        String id = BuiltInRegistries.ITEM.getKey(it).getPath();
                        if (id.equals("air")) continue;
                        ItemStack st = new ItemStack(it);
                        if (src == Source.SMELTABLE && !dev.teizen.client.util.Smelting.anyFurnace(st)) continue;
                        out.add(new Entry(id, st.getHoverName().getString(), st, 0, false));
                    }
                }
                case ENCHANTS -> {
                    var mc = Minecraft.getInstance();
                    if (mc.level == null) return out; // Verzauberungen gibt es erst in einer Welt
                    var reg = mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
                    for (var h : reg.listElements().toList()) {
                        String id = h.key().identifier().getPath();
                        out.add(new Entry(id, h.value().description().getString(), new ItemStack(Items.ENCHANTED_BOOK), h.value().getMaxLevel(), true));
                    }
                }
                default -> { }
            }
        } catch (Throwable t) {
            dev.teizen.client.TeizenClient.LOG.warn("Vorschläge " + src, t);
        }
        out.sort(Comparator.comparing(Entry::id));
        if (!out.isEmpty()) CACHE.put(src, out);
        return out;
    }

    private static ItemStack iconFor(String id) {
        try {
            var it = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id));
            if (it != null && it != Items.AIR) return new ItemStack(it);
            var ore = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id + "_ore"));
            if (ore != null && ore != Items.AIR) return new ItemStack(ore);
        } catch (Throwable ignored) {}
        return ItemStack.EMPTY;
    }

    /** Prüft eine Komma-Liste: gibt den ersten Eintrag zurück, den es nicht gibt (oder null = alles gültig). */
    public static String invalid(Source src, Setting s, String text, boolean multi) {
        if (src == null || src == Source.PLAYERS || src == Source.CHOICES) return null;
        List<Entry> all = all(src, s);
        if (all.isEmpty()) return null; // (noch) nicht ladbar, z.B. Verzauberungen außerhalb einer Welt
        for (String raw : multi ? text.split(",") : new String[]{text}) {
            String t = raw.trim().toLowerCase(java.util.Locale.ROOT);
            if (t.isEmpty() || t.contains("*")) continue; // * = Teil vom Namen, erlaubt
            String name = t, lvl = null;
            int sp = t.lastIndexOf(' ');
            if (sp > 0 && t.substring(sp + 1).matches("[0-9]+|[ivx]+")) { name = t.substring(0, sp).trim(); lvl = t.substring(sp + 1); }
            String id = name.replace(' ', '_');
            Entry hit = null;
            for (Entry e : all) if (e.id().equals(id) || norm(e.label()).equals(norm(name))) { hit = e; break; }
            if (hit == null) return raw.trim();
            if (lvl != null) {
                int n = lvl.matches("[0-9]+") ? Integer.parseInt(lvl) : romanToInt(lvl);
                if (!hit.enchant() || n < 1 || n > Math.max(1, hit.maxLevel())) return raw.trim() + " (höchstens " + roman(Math.max(1, hit.maxLevel())) + ")";
            }
        }
        return null;
    }

    private static int romanToInt(String r) {
        String[] t = {"", "i", "ii", "iii", "iv", "v", "vi", "vii", "viii", "ix", "x"};
        for (int i = 0; i < t.length; i++) if (t[i].equals(r)) return i;
        return -1;
    }

    // ------------------------------------------------------------ Suchen

    /** Das Stück, das gerade getippt wird (nach dem letzten Komma). */
    public static String token(String buffer, boolean multi) {
        String t = multi && buffer.contains(",") ? buffer.substring(buffer.lastIndexOf(',') + 1) : buffer;
        return t.stripLeading();
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replace('ä', 'a').replace('ö', 'o').replace('ü', 'u').replace("ß", "ss").replace(' ', '_').replace("-", "_");
    }

    /**
     * Vorschläge für das Getippte. Ist es eine Verzauberung mit Leerzeichen danach ("mending "), kommen die Stufen.
     */
    public static List<Entry> match(List<Entry> all, String token) {
        String t = norm(token.trim());
        // Stufe wählen: "sharpness " oder "sharpness 3"
        int sp = token.indexOf(' ');
        if (sp > 0) {
            String first = norm(token.substring(0, sp));
            for (Entry e : all)
                if (e.enchant() && e.id().equals(first)) {
                    List<Entry> lv = new ArrayList<>();
                    for (int i = 1; i <= Math.max(1, e.maxLevel()); i++)
                        lv.add(new Entry(e.id() + " " + i, e.label() + " " + roman(i) + (i == e.maxLevel() ? " (max)" : ""), e.icon(), e.maxLevel(), true));
                    return lv;
                }
        }
        if (t.isEmpty()) return all.size() > 400 ? List.of() : all;
        record Scored(Entry e, int score) {}
        List<Scored> sc = new ArrayList<>();
        for (Entry e : all) {
            String id = e.id(), lb = norm(e.label());
            int s;
            if (id.equals(t) || lb.equals(t)) s = 0;
            else if (id.startsWith(t)) s = 1;
            else if (lb.startsWith(t)) s = 2;
            else if (id.contains("_" + t) || lb.contains("_" + t)) s = 3;
            else if (id.contains(t) || lb.contains(t)) s = 4;
            else {
                // Tippfehler: Anfang ähnlich genug
                int allowed = Math.max(1, t.length() / 4);
                int d1 = lev(t, id.substring(0, Math.min(id.length(), t.length())));
                int d2 = lev(t, lb.substring(0, Math.min(lb.length(), t.length())));
                if (t.length() >= 3 && Math.min(d1, d2) <= allowed) s = 5 + Math.min(d1, d2);
                else continue;
            }
            sc.add(new Scored(e, s));
        }
        sc.sort(Comparator.comparingInt(Scored::score).thenComparingInt(x -> x.e().id().length()).thenComparing(x -> x.e().id()));
        List<Entry> out = new ArrayList<>();
        for (Scored x : sc) out.add(x.e());
        return out;
    }

    /** Vorschlag einsetzen: ersetzt das gerade getippte Stück. Verzauberung -> danach Stufe wählen. */
    public static String apply(String buffer, Entry e, boolean multi, boolean wantLevel) {
        String head = multi && buffer.contains(",") ? buffer.substring(0, buffer.lastIndexOf(',') + 1) + " " : "";
        if (e.enchant() && wantLevel && !e.id().contains(" ") && e.maxLevel() > 1) return head + e.id() + " "; // jetzt Stufe wählen
        return head + e.id();
    }

    public static String roman(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
    }

    private static int lev(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }
}
