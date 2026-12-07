package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import net.minecraft.world.effect.MobEffects;

/**
 * Anti-Levitation: Shulker-Geschosse (und Tränke) lassen dich nicht mehr hochschweben. Der Effekt wird bei dir
 * im Spiel sofort wieder entfernt – deine Bewegung rechnet dein Spiel selbst, also schwebst du nicht.
 */
public final class AntiLevitation extends Module {
    private final Setting slowFalling = add(Setting.bool("sanftfallen", "Auch den Sanftfallen-Effekt entfernen (normal fallen)", false));
    /** Für den Selbsttest: so oft entfernt. */
    public int removed;

    public AntiLevitation() {
        super("AntiLevitation", Category.BEWEGUNG, "Shulker-Treffer lassen dich nicht mehr hochschweben (Levitation wird sofort entfernt).");
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (mc.player.hasEffect(MobEffects.LEVITATION)) { mc.player.removeEffect(MobEffects.LEVITATION); removed++; }
        if (slowFalling.on() && mc.player.hasEffect(MobEffects.SLOW_FALLING)) mc.player.removeEffect(MobEffects.SLOW_FALLING);
    }
}
