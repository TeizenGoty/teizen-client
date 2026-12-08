package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.gui.Popup;
import net.minecraft.world.item.ItemStack;

/**
 * Werkzeug-Schutz: piept und zeigt ein Popup, wenn das Werkzeug in der Hand fast kaputt ist ("Spitzhacke noch 5 %").
 * In allen Bots (AutoMine, TreeBot, FeldBot, Ausbauer …) ist der Schutz immer drin: ein fast kaputtes Werkzeug wird
 * nicht mehr benutzt – gibt es kein anderes, hält der Bot an.
 */
public final class WerkzeugSchutz extends Module {
    private final Setting warn = add(Setting.number("warnenab", "Ab wie viel Prozent Haltbarkeit gewarnt wird", 10, 1, 50));
    private final Setting botLeft = add(Setting.number("botsstoppab", "Bots benutzen ein Werkzeug nicht mehr, wenn es nur noch so viele Schläge hat", 10, 1, 200));
    private final Setting beep = add(Setting.bool("piep", "Piepen bei der Warnung", true));
    private final Setting volume = add(Setting.number("lautstaerke", "Lautstärke vom Piep in Prozent", 80, 0, 100));
    private final Setting size = add(Setting.number("popupgroesse", "Größe vom Warn-Popup in Prozent", 130, 50, 300));

    private String lastKey = "";
    private int lastPct = 101;
    /** Selbsttest. */
    public static int warnings;
    public static String lastWarning;

    public WerkzeugSchutz() {
        super("WerkzeugSchutz", Category.SONSTIGES, "Warnt mit Piep + Popup, wenn dein Werkzeug fast kaputt ist. Bots benutzen fast kaputte Werkzeuge nie.");
        defaultOn = true;
    }

    private static WerkzeugSchutz self() {
        try { return TeizenClient.modules().get(WerkzeugSchutz.class); } catch (Throwable t) { return null; }
    }

    public static int left(ItemStack s) { return s.getMaxDamage() - s.getDamageValue(); }

    /** Darf ein Bot dieses Werkzeug noch benutzen? (fast kaputt = nein) – gilt immer, auch wenn die Warnung aus ist. */
    public static boolean unsafe(ItemStack s) {
        if (s == null || s.isEmpty() || !s.isDamageableItem()) return false;
        WerkzeugSchutz w = self();
        int min = w == null ? 10 : w.botLeft.integer();
        return left(s) <= min;
    }

    /** Ein Bot musste anhalten, weil kein heiles Werkzeug mehr da ist. */
    public static void botStopped(String bot, ItemStack tool) {
        String msg = "§c" + bot + " angehalten: " + tool.getHoverName().getString() + " fast kaputt (" + left(tool) + " Schläge)";
        dev.teizen.client.util.Chat.error(bot + " angehalten – " + tool.getHoverName().getString() + " ist fast kaputt. Anderes Werkzeug in die Hotbar oder reparieren.");
        WerkzeugSchutz w = self();
        Popup.show(msg, 0xFFEF4444, w == null ? 1.3f : (float) (w.size.num() / 100.0));
        if (w != null) w.playBeep();
    }

    private void playBeep() {
        if (!beep.on() || volume.num() <= 0) return;
        try {
            mc.getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(
                    net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING.value().location(), net.minecraft.sounds.SoundSource.MASTER,
                    (float) (volume.num() / 100.0), 1.6f, net.minecraft.util.RandomSource.create(), false, 0,
                    net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE, 0, 0, 0, true));
        } catch (Throwable ignored) {}
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        ItemStack s = mc.player.getMainHandItem();
        if (s.isEmpty() || !s.isDamageableItem()) { lastKey = ""; lastPct = 101; return; }
        String key = s.getItem().toString() + "#" + mc.player.getInventory().getSelectedSlot();
        int pct = (int) Math.ceil(left(s) * 100.0 / Math.max(1, s.getMaxDamage()));
        if (!key.equals(lastKey)) { lastKey = key; lastPct = pct; if (pct <= warn.integer()) warnNow(s, pct); return; }
        // jedes Prozent weniger unter der Grenze nochmal (ab 3 % bei jedem Schlag-Prozent)
        if (pct < lastPct && pct <= warn.integer()) warnNow(s, pct);
        lastPct = pct;
    }

    private void warnNow(ItemStack s, int pct) {
        warnings++;
        lastWarning = s.getHoverName().getString() + " noch " + pct + " %";
        Popup.show("§e⚠ " + s.getHoverName().getString() + " noch §c" + pct + " %§e (" + left(s) + " Schläge)", 0xFFF59E0B, (float) (size.num() / 100.0));
        playBeep();
    }

    /** Selbsttest: gleich prüfen. */
    public void checkNow() { lastKey = ""; lastPct = 101; onTick(); }
}
