package dev.teizen.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipePropertySet;

/** Was in welchen Ofen kann – so wie das Spiel es dem Client sagt (gleiche Prüfung wie im Ofen-Fenster). */
public final class Smelting {
    private Smelting() {}

    public enum Kind { OFEN, RAEUCHEROFEN, SCHMELZOFEN }

    private static boolean test(net.minecraft.resources.ResourceKey<RecipePropertySet> key, ItemStack st) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || st.isEmpty()) return false;
        try { return mc.level.recipeAccess().propertySet(key).test(st); } catch (Throwable t) { return false; }
    }

    public static boolean canSmelt(ItemStack st, Kind k) {
        return switch (k) {
            case OFEN -> test(RecipePropertySet.FURNACE_INPUT, st);
            case RAEUCHEROFEN -> test(RecipePropertySet.SMOKER_INPUT, st);
            case SCHMELZOFEN -> test(RecipePropertySet.BLAST_FURNACE_INPUT, st);
        };
    }

    public static boolean anyFurnace(ItemStack st) { return canSmelt(st, Kind.OFEN) || canSmelt(st, Kind.RAEUCHEROFEN) || canSmelt(st, Kind.SCHMELZOFEN); }

    /** FuelValues (Brennstoffe) – je nach Version an der Welt oder an der Verbindung, darum per Reflection. */
    private static Object fuel() {
        var mc = Minecraft.getInstance();
        for (Object o : new Object[]{mc.level, mc.getConnection()}) {
            if (o == null) continue;
            try {
                var m = o.getClass().getMethod("fuelValues");
                Object r = m.invoke(o);
                if (r != null) return r;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    public static boolean isFuel(ItemStack st) {
        if (st.isEmpty()) return false;
        var f = fuel();
        try { if (f != null) return (boolean) f.getClass().getMethod("isFuel", ItemStack.class).invoke(f, st); } catch (Throwable ignored) {}
        return knownBurn(st) > 0;
    }

    /** Falls das Spiel es nicht verrät (andere Version): die bekannten Brennstoffe mit Brenndauer in Ticks. */
    private static int knownBurn(ItemStack st) {
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        return switch (id) {
            case "coal", "charcoal" -> 1600;
            case "coal_block" -> 16000;
            case "blaze_rod" -> 2400;
            case "dried_kelp_block" -> 4001;
            case "lava_bucket" -> 20000;
            case "stick", "bamboo_mosaic" -> 100;
            case "bamboo", "scaffolding" -> 50;
            default -> id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_stem") || id.endsWith("_hyphae") || id.endsWith("_planks")
                    || id.endsWith("_fence") || id.endsWith("_fence_gate") || id.equals("crafting_table") || id.equals("chest") ? 300
                    : id.endsWith("_slab") && (id.contains("oak") || id.contains("spruce") || id.contains("birch") || id.contains("jungle") || id.contains("acacia")
                    || id.contains("cherry") || id.contains("mangrove") || id.contains("bamboo") || id.contains("crimson") || id.contains("warped")) ? 150 : 0;
        };
    }

    /** Brenndauer in Ticks (200 = ein Item). */
    public static int burnTime(ItemStack st) {
        if (st.isEmpty()) return 0;
        var f = fuel();
        try { if (f != null) return (int) f.getClass().getMethod("burnDuration", ItemStack.class).invoke(f, st); } catch (Throwable ignored) {}
        return knownBurn(st);
    }
}
