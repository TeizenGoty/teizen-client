package dev.teizen.client.gui;

import dev.teizen.client.compat.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Basis für alle Teizen-Fenster. 26.2/26.3 rufen extractRenderState(g, mx, my, partial) auf, 26.4 nur noch
 * extractRenderState(g) – die Ein-Wert-Methoden hier leiten auf die alte Form um, damit jedes Fenster nur eine
 * Zeichen-Methode braucht und dieselbe Jar überall läuft.
 */
public abstract class TeizenScreen extends Screen {
    protected TeizenScreen(Component title) { super(title); }

    private static final MethodHandle SUPER_RENDER = special("extractRenderState"), SUPER_BG = special("extractBackground");

    private static MethodHandle special(String name) {
        if (!Ui.NEW_RENDER) return null;
        try {
            return MethodHandles.lookup().findSpecial(Screen.class, name, MethodType.methodType(void.class, GuiGraphicsExtractor.class), TeizenScreen.class);
        } catch (Throwable t) {
            dev.teizen.client.TeizenClient.LOG.warn("Fenster 26.4: " + name, t);
            return null;
        }
    }

    // ---- 26.4 ruft diese auf (in 26.2/26.3 gibt es sie in Screen nicht, dann ungenutzt)
    public void extractRenderState(GuiGraphicsExtractor g) { extractRenderState(g, Ui.mouseX(g), Ui.mouseY(g), Ui.partial(g)); }

    public void extractBackground(GuiGraphicsExtractor g) { extractBackground(g, Ui.mouseX(g), Ui.mouseY(g), Ui.partial(g)); }

    // ---- alte Form (bleibt die eine Stelle, die die Fenster überschreiben)
    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        if (Ui.NEW_RENDER) { try { if (SUPER_RENDER != null) SUPER_RENDER.invoke(this, g); } catch (Throwable t) { throw new RuntimeException(t); } }
        else super.extractRenderState(g, mx, my, partial);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        if (Ui.NEW_RENDER) { try { if (SUPER_BG != null) SUPER_BG.invoke(this, g); } catch (Throwable t) { throw new RuntimeException(t); } }
        else super.extractBackground(g, mx, my, partial);
    }
}
