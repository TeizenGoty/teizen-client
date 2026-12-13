package dev.teizen.client.mixin;

import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** UltimateXRayPack (schnell): ausgeblendete Blöcke werden beim Chunk-Bau übersprungen – wie Wurst-XRay, ohne Texturen neu zu laden. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateXRayMixin {
    @Inject(method = "getRenderShape", at = @At("HEAD"), cancellable = true)
    private void teizen$xrayShape(CallbackInfoReturnable<RenderShape> cir) {
        if (!dev.teizen.client.modules.UltimateXRayPack.FAST) return;
        if (dev.teizen.client.modules.UltimateXRayPack.hidden((BlockBehaviour.BlockStateBase) (Object) this)) cir.setReturnValue(RenderShape.INVISIBLE);
    }
}
