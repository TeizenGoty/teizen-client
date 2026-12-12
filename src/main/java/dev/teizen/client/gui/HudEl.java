package dev.teizen.client.gui;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** HUD-Element für 26.2/26.3 (g, delta) und 26.4 (nur g). */
public final class HudEl implements net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement {
    @Override
    public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker d) { Hud.render(g, d); }

    /** 26.4 */
    public void extractRenderState(GuiGraphicsExtractor g) { Hud.render(g, dev.teizen.client.compat.Ui.delta(g)); }
}
