package dev.teizen.client.mixin;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.modules.Freecam;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Freecam wie bei Wurst: die echte Kamera wird verschoben (der Spieler bleibt Kamera-Objekt). Dadurch rechnet das Spiel
 * Sichtweite, Nebel und Chunks ganz normal von der Kamera aus.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private boolean detached;

    @Shadow public abstract boolean isPanoramicMode();
    @Shadow protected abstract void setPosition(Vec3 pos);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update(Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V", shift = At.Shift.AFTER))
    private void teizen$freecam(DeltaTracker delta, CallbackInfo ci) {
        if (TeizenClient.modules() == null) return;
        Freecam f = TeizenClient.modules().get(Freecam.class);
        var fl = dev.teizen.client.modules.FreeLook.active();
        if (fl != null && !isPanoramicMode()) {
            detached = true;
            setRotation(fl.yaw(), fl.pitch());
            setPosition(fl.camPos(delta.getGameTimeDeltaPartialTick(true)));
            return;
        }
        if (f == null || !f.active()) return;
        float pt = delta.getGameTimeDeltaPartialTick(true);
        detached = true;
        setPosition(f.camEye(pt));
        if (!isPanoramicMode()) setRotation(f.cam.getYRot(), f.cam.getXRot());
    }
}
