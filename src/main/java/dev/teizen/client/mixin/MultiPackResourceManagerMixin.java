package dev.teizen.client.mixin;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** Windows-Schriften fürs Menü direkt vom PC lesen (siehe WinFonts). */
@Mixin(MultiPackResourceManager.class)
public abstract class MultiPackResourceManagerMixin {
    @Inject(method = "getResource", at = @At("HEAD"), cancellable = true)
    private void teizen$winFont(Identifier id, CallbackInfoReturnable<Optional<Resource>> cir) {
        Path p = dev.teizen.client.util.WinFonts.forResource(id.getNamespace(), id.getPath());
        if (p == null) return;
        var pack = ((MultiPackResourceManager) (Object) this).listPacks().findFirst().orElse(null);
        if (pack == null) return;
        cir.setReturnValue(Optional.of(new Resource(pack, () -> Files.newInputStream(p))));
    }
}
