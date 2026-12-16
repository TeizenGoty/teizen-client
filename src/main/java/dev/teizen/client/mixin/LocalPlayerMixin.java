package dev.teizen.client.mixin;

import dev.teizen.client.modules.NoSlowdown;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NoSlowdown: Essen, Bogen und Blocken machen dich nicht langsamer. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "isSlowDueToUsingItem", at = @At("HEAD"), cancellable = true)
    private void teizen$noSlow(CallbackInfoReturnable<Boolean> cir) {
        NoSlowdown n = NoSlowdown.active();
        if (n != null && n.items.on()) cir.setReturnValue(false);
    }

    /** Das eigentliche Abbremsen beim Benutzen eines Items (normal 0.2 = 20 % Tempo). */
    @Inject(method = "itemUseSpeedMultiplier", at = @At("HEAD"), cancellable = true)
    private void teizen$fullSpeed(CallbackInfoReturnable<Float> cir) {
        NoSlowdown n = NoSlowdown.active();
        if (n != null && n.items.on()) cir.setReturnValue(1.0f);
    }

    /**
     * Eigenes Positions-Paket statt des normalen (nie zwei pro Tick, sonst Rauswurf auf 26.3):
     * Criticals (Krit-Ticks). Fly-AntiKick senkt vorher nur kurz die Höhe (kein eigenes Paket).
     */
    @Inject(method = "sendPosition", at = @At("HEAD"), cancellable = true)
    private void teizen$critPosition(CallbackInfo ci) {
        if (dev.teizen.client.modules.Criticals.onSendPosition()) { ci.cancel(); return; }
        if (dev.teizen.client.modules.MaceSwap.onSendPosition()) { ci.cancel(); return; }
        dev.teizen.client.modules.Fly.beforeSendPosition(); // ändert nur die Höhe, das normale Paket geht raus
        dev.teizen.client.modules.ElytraSchutz.beforeSend();
    }

    /** Fly: "am Boden" galt nur für dieses Paket. */
    @Inject(method = "sendPosition", at = @At("RETURN"))
    private void teizen$afterPosition(CallbackInfo ci) {
        dev.teizen.client.modules.Fly.afterSendPosition();
        dev.teizen.client.modules.ElytraSchutz.afterSend();
    }

    /** Portals: im Portal Menüs offen lassen. */
    @Inject(method = "handlePortalTransitionEffect", at = @At("HEAD"), cancellable = true)
    private void teizen$portals(boolean active, CallbackInfo ci) {
        if (dev.teizen.client.modules.Portals.keep()) ci.cancel();
    }

    /** Freecam: worauf man zeigt, wird von der Kamera aus berechnet (wie bei Wurst). */
    @Inject(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At("HEAD"), cancellable = true, require = 0)
    private static void teizen$freecamPick(net.minecraft.world.entity.Entity e, double blockRange, double entityRange, float pt,
                                           CallbackInfoReturnable<net.minecraft.world.phys.HitResult> cir) {
        net.minecraft.world.phys.HitResult r = dev.teizen.client.modules.Freecam.pickFromCamera(e, blockRange, entityRange, pt);
        if (r != null) cir.setReturnValue(r);
    }
}
