package dev.zenoware;

import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import dev.zenoware.module.Setting;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

/** Placement target holder. The highlight rendering of the original client is not ported. */
public final class PlacementPreview {
    private final Module owner;
    private BlockPos target;

    public PlacementPreview(Module module, Consumer<Setting<?>> register) {
        this(module, register, -1.0, -1.0);
    }

    public PlacementPreview(Module module, Consumer<Setting<?>> register, double hold, double fade) {
        this.owner = module;
    }

    public static NumberSetting numberSetting(String name, String desc, double v, double min, double max, double step) {
        return new NumberSetting(name, desc, v, min, max, step);
    }

    public static NumberSetting secondsSetting(String name, String desc, double v, double min, double max) {
        return new NumberSetting(name, desc, v, min, max, 0.05);
    }

    public boolean isZ() { return false; }
    public String label() { return owner.getName() + " highlight"; }
    public List<Setting<?>> getSettings() { return List.of(); }
    public BlockPos getTarget() { return target; }
    public void setTarget(BlockPos pos) { this.target = pos == null ? null : pos.toImmutable(); }
    public void clearFades() { this.target = null; }
    public void onToggle() { this.target = null; }

    public interface Callback {
        PlacementPreview placementHighlight();
    }
}
