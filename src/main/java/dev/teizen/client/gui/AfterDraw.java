package dev.teizen.client.gui;

import dev.teizen.client.compat.Ui;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** "Nach dem Zeichnen eines Fensters" für 26.2/26.3 (mit Maus-Werten) und 26.4 (ohne). */
public final class AfterDraw implements ScreenEvents.AfterExtract {
    public interface Fn { void run(Screen s, GuiGraphicsExtractor g, int mx, int my, float delta); }

    private final Fn fn;
    private AfterDraw(Fn fn) { this.fn = fn; }
    public static AfterDraw of(Fn fn) { return new AfterDraw(fn); }

    @Override
    public void afterExtract(Screen s, GuiGraphicsExtractor g, int mx, int my, float delta) { fn.run(s, g, mx, my, delta); }

    /** 26.4 */
    public void afterExtract(Screen s, GuiGraphicsExtractor g) { fn.run(s, g, Ui.mouseX(g), Ui.mouseY(g), Ui.partial(g)); }
}
