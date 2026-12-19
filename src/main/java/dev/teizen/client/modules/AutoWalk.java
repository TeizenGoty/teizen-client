package dev.teizen.client.modules;

import dev.teizen.client.core.Module;

/** AutoWalk: hält die Vorwärts-Taste (W) für dich gedrückt. Ausschalten (oder ein Menü öffnen) stoppt das Laufen. */
public final class AutoWalk extends Module {
    public AutoWalk() {
        super("AutoWalk", Category.BEWEGUNG, "Läuft von allein nach vorne. Nochmal ausschalten zum Stoppen.");
    }

    @Override
    public void onTick() {
        if (!inGame() || mc.gui.screen() != null) return;
        mc.options.keyUp.setDown(true);
    }

    @Override
    protected void onDisable() {
        // Taste loslassen (hältst du W selbst, merkt Minecraft das beim nächsten Tastendruck)
        if (mc.options != null) mc.options.keyUp.setDown(false);
    }
}
