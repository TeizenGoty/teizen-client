package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.util.Chat;

/** WetterMelder: sagt dir im Chat, wenn es anfängt oder aufhört zu regnen oder zu gewittern. */
public final class WetterMelder extends Module {
    private int state = -1; // 0 klar, 1 Regen, 2 Gewitter

    public WetterMelder() {
        super("WetterMelder", Category.DONUT, "Meldet im Chat, wenn Regen oder Gewitter beginnt und endet.");
    }

    @Override
    protected void onEnable() { state = -1; }

    @Override
    public void onTick() {
        if (!inGame()) { state = -1; return; }
        int s = mc.level.isThundering() ? 2 : mc.level.isRaining() ? 1 : 0;
        if (state != -1 && s != state) Chat.ok(s == 2 ? "Wetter: Gewitter!" : s == 1 ? "Wetter: Es regnet." : "Wetter: Es ist wieder klar.");
        state = s;
    }

    @Override
    public String info() { return state == 2 ? "Gewitter" : state == 1 ? "Regen" : ""; }
}
