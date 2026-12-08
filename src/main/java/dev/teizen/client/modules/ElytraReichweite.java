package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.gui.HudLayout;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Elytra-Reichweite: zeigt, wie lange deine Elytra noch hält und wie weit du ungefähr kommst – mit deinen Raketen
 * und nur gleitend aus der jetzigen Höhe.
 */
public final class ElytraReichweite extends Module {
    private final Setting onlyFlying = add(Setting.bool("nurfliegen", "Nur anzeigen, wenn du gerade fliegst", false));

    public ElytraReichweite() {
        super("ElytraReichweite", Category.SICHT, "Zeigt, wie weit du mit Elytra + Raketen noch kommst (und wie lange die Elytra hält).");
    }

    /** {Elytra-Sekunden, Raketen, Raketen-Sekunden, Strecke mit Raketen (m), Gleitstrecke (m)} */
    public double[] estimate() {
        ItemStack el = mc.player.getItemBySlot(EquipmentSlot.CHEST);
        if (!el.is(Items.ELYTRA)) return null;
        int sec = el.getMaxDamage() - el.getDamageValue(); // 1 Haltbarkeit je Sekunde Flug
        int rockets = 0;
        double rocketSec = 0;
        for (int i = 0; i < 41; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (!s.is(Items.FIREWORK_ROCKET)) continue;
            rockets += s.getCount();
            var fw = s.get(DataComponents.FIREWORKS);
            int dur = fw == null ? 1 : Math.max(1, fw.flightDuration());
            rocketSec += s.getCount() * (0.6 * dur + 0.7);
        }
        double flySec = Math.min(sec, rocketSec * 1.6); // nach jeder Rakete noch ein Stück gleiten
        double withRockets = flySec * 30;               // ~30 Blöcke/s mit Raketen
        int ground = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, mc.player.getBlockX(), mc.player.getBlockZ());
        double glide = Math.max(0, mc.player.getY() - ground) * 9.5;   // Gleitzahl ~ 1:9,5
        glide = Math.min(glide, sec * 20.0);
        return new double[]{sec, rockets, rocketSec, withRockets, glide};
    }

    private static String km(double m) { return m >= 1000 ? String.format(java.util.Locale.GERMANY, "%.1f km", m / 1000) : Math.round(m) + " m"; }

    @Override
    public void onHud(GuiGraphicsExtractor g, float partial) {
        if (!inGame() || onlyFlying.on() && !mc.player.isFallFlying()) return;
        double[] e = estimate();
        if (e == null) return;
        int min = (int) e[0] / 60, s = (int) e[0] % 60;
        String t = "§dElytra §f" + min + ":" + String.format("%02d", s) + " Flug §7· §f" + (int) e[1] + " Raketen ≈ " + km(e[3]) + " §7· gleiten ≈ " + km(e[4]);
        int x = g.guiWidth() / 2 - mc.font.width(t) / 2, y = g.guiHeight() - 72;
        HudLayout.report("elytra", x - 2, y - 2, x + mc.font.width(t) + 2, y + 10);
        HudLayout.push(g, "elytra");
        g.text(mc.font, t, x, y, 0xFFFFFFFF, true);
        HudLayout.pop(g);
    }
}
