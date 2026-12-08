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

    public static boolean isFuel(ItemStack st) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || st.isEmpty()) return false;
        try { return mc.level.fuelValues().isFuel(st); } catch (Throwable t) { return false; }
    }

    /** Brenndauer in Ticks (200 = ein Item). */
    public static int burnTime(ItemStack st) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || st.isEmpty()) return 0;
        try { return mc.level.fuelValues().burnDuration(st); } catch (Throwable t) { return 0; }
    }
}
