package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chests;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;

/**
 * KistenKnöpfe: direkt an jeder Kiste (auch Fass, Ender-Truhe, Shulker, Trichter, Spender) die Knöpfe
 * "Alles nehmen" und "Alles reinlegen". Nehmen holt alles auf einmal (so viel ins Inventar passt);
 * Reinlegen legt dein Inventar ohne die Schnellleiste hinein.
 */
public final class KistenKnoepfe extends Module {
    private final Setting put = add(Setting.bool("reinlegen", "Auch Knopf \"Alles reinlegen\"", true));
    private final Setting hotbar = add(Setting.bool("schnellleiste", "Beim Reinlegen auch die Schnellleiste", false));
    /** Selbsttest: so viele Stapel bewegt. */
    public static int moved;

    public KistenKnoepfe() {
        super("KistenKnoepfe", Category.SONSTIGES, "Knöpfe \"Alles nehmen\" und \"Alles reinlegen\" direkt an der Kiste.");
        defaultOn = true;
    }

    private static boolean storage(AbstractContainerMenu m) {
        return m instanceof ChestMenu || m instanceof ShulkerBoxMenu || m instanceof HopperMenu || m instanceof DispenserMenu;
    }

    private static int field(Object o, String name, int def) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try { var f = c.getDeclaredField(name); f.setAccessible(true); return f.getInt(o); } catch (Throwable ignored) {}
        }
        return def;
    }

    public static void register() {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> cs) || !storage(cs.getMenu())) return;
            KistenKnoepfe k = TeizenClient.modules().get(KistenKnoepfe.class);
            if (k == null || !k.isEnabled()) return;
            int left = field(cs, "leftPos", (w - 176) / 2), top = field(cs, "topPos", (h - 166) / 2), iw = field(cs, "imageWidth", 176);
            int bw = k.put.on() ? (iw - 4) / 2 : iw, y = Math.max(2, top - 20);
            add(cs, Button.builder(Component.literal("§aAlles nehmen"), b -> takeAll(cs.getMenu())).bounds(left, y, bw, 18).build());
            if (k.put.on()) add(cs, Button.builder(Component.literal("§eAlles reinlegen"), b -> putAll(cs.getMenu(), k.hotbar.on())).bounds(left + bw + 4, y, bw, 18).build());
        });
    }

    private static void add(Screen s, Button b) {
        try {
            for (Class<?> c = Screen.class; c != null; c = c.getSuperclass())
                for (var m : c.getDeclaredMethods())
                    if (m.getName().equals("addRenderableWidget") && m.getParameterCount() == 1) { m.setAccessible(true); m.invoke(s, b); return; }
        } catch (Throwable t) {
            TeizenClient.LOG.warn("Kisten-Knopf", t);
        }
    }

    /** Anzahl Kisten-Slots (alles vor den 36 Spieler-Slots). */
    private static int size(AbstractContainerMenu m) { return m.slots.size() - 36; }

    public static int takeAll(AbstractContainerMenu m) {
        int n = 0;
        for (int i = 0; i < size(m); i++) if (m.getSlot(i).hasItem()) { Chests.quickMove(m, i); n++; }
        moved += n;
        return n;
    }

    public static int putAll(AbstractContainerMenu m, boolean withHotbar) {
        int n = 0, start = size(m), end = m.slots.size() - (withHotbar ? 0 : 9);
        for (int i = start; i < end; i++) if (m.getSlot(i).hasItem()) { Chests.quickMove(m, i); n++; }
        moved += n;
        return n;
    }
}
