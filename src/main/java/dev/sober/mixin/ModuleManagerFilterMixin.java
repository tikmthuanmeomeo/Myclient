package dev.sober.mixin;

import dev.sober.module.Module;
import dev.sober.module.ModuleManager;
import dev.sober.modules.FakePlayer;
import dev.sober.modules.ModuleFilter;
import dev.sober.modules.ZenoAnchor;
import dev.sober.modules.ZenoCrystal;
import dev.sober.modules.ZenoWeb;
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
                // the old Auto Crystal slot now holds the Zenoware ports
                ModuleManager manager = (ModuleManager) (Object) this;
                manager.add(new ZenoCrystal());
                manager.add(new ZenoAnchor());
                manager.add(new ZenoWeb());
            }
            ci.cancel();
        }
    }

    /** Adds Fake Player right after Fake Stats, so it shows up with the other modules. */
    @Inject(method = "add", at = @At("RETURN"), require = 0)
    private void sober$addExtras(Module module, CallbackInfo ci) {
        if (module != null && module.getClass().getName().equals("dev.sober.modules.FakeStats")) {
            ((ModuleManager) (Object) this).add(new FakePlayer());
        }
    }
}
