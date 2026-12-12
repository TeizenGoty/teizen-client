package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;

/**
 * AntiBlind: Blindheit, Dunkelheit (Warden/Sculk-Kreischer) und Übelkeit sind bei dir weg – du siehst normal weiter.
 * Nur auf deinem Bildschirm: der Server weiß nichts davon (z.B. Sprinten bleibt bei Blindheit trotzdem gesperrt).
 */
public final class AntiBlind extends Module {
    private final Setting blind = add(Setting.bool("blindheit", "Blindheit entfernen", true));
    private final Setting dark = add(Setting.bool("dunkelheit", "Dunkelheit (Warden) entfernen", true));
    private final Setting nausea = add(Setting.bool("uebelkeit", "Übelkeit (Bild wackelt) entfernen", true));
    /** Für den Selbsttest: so oft entfernt. */
    public int removed;

    public AntiBlind() {
        super("AntiBlind", Category.SICHT, "Keine Blindheit, Dunkelheit oder Übelkeit mehr.");
    }

    private void strip(Holder<MobEffect> e) {
        if (mc.player.hasEffect(e)) { mc.player.removeEffectNoUpdate(e); removed++; }
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (blind.on()) strip(MobEffects.BLINDNESS);
        if (dark.on()) strip(MobEffects.DARKNESS);
        if (nausea.on()) strip(MobEffects.NAUSEA);
    }
}
