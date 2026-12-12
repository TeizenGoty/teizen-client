package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * TridentImmer: Trident mit Sog (Riptide) geht immer – auch ohne Wasser und ohne Regen. Dein Spiel denkt beim
 * Werfen, du stehst im Regen (wie ein Wetter-Wechsler, nur für den Trident). Auf Servern mit Anti-Cheat kann der
 * Schwung zurückgesetzt werden.
 */
public final class TridentImmer extends Module {
    /** Für den Selbsttest: so oft "Regen" vorgetäuscht. */
    public int faked;

    public TridentImmer() {
        super("TridentImmer", Category.BEWEGUNG, "Trident mit Sog geht immer, auch ohne Wasser oder Regen.");
    }

    private static boolean riptide(ItemStack s) {
        if (s == null || !s.is(Items.TRIDENT)) return false;
        var en = s.get(DataComponents.ENCHANTMENTS);
        if (en == null) return false;
        for (var e : en.keySet()) if (e.unwrapKey().map(k -> k.identifier().getPath().equals("riptide")).orElse(false)) return true;
        return false;
    }

    /** Vom Mixin (Entity.isInWaterOrRain): nur für dich, nur mit Sog-Trident in der Hand. */
    public static boolean fakeRain(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        if (e != mc.player || TeizenClient.modules() == null) return false;
        TridentImmer t = TeizenClient.modules().get(TridentImmer.class);
        if (t == null || !t.isEnabled()) return false;
        Player p = (Player) e;
        if (!riptide(p.getMainHandItem()) && !riptide(p.getOffhandItem())) return false;
        t.faked++;
        return true;
    }
}
