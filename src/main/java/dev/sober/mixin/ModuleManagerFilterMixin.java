package dev.sober.mixin;

import dev.sober.module.Module;
import dev.sober.module.ModuleManager;
import dev.sober.modules.ModuleFilter;
import dev.sober.modules.ZioCrystal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skips registering the removed Combat / Base Finding modules, so they never show up or run. */
@Mixin(ModuleManager.class)
public class ModuleManagerFilterMixin {
    @Inject(method = "add", at = @At("HEAD"), cancellable = true, require = 0)
    private void sober$filterModules(Module module, CallbackInfo ci) {
        if (ModuleFilter.isRemoved(module)) {
            if (module.getClass().getName().equals("dev.sober.modules.AutoCrystal")) {
                // the old Auto Crystal slot now holds the zio port
                ((ModuleManager) (Object) this).add(new ZioCrystal());
            }
            ci.cancel();
        }
    }
}
