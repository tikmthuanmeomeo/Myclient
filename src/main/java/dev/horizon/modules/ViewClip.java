package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;

/** The third person camera (F5 and Free Look) goes through walls and can sit further away. */
public final class ViewClip extends Module {
    private static ViewClip instance;
    private final NumberSetting distance = addSetting(new NumberSetting("Distance", "How far the camera sits (vanilla is 4)", 6.0, 1.0, 40.0, 0.5));

    public ViewClip() {
        super("View Clip", "Third person camera through walls, further out", Category.VISUAL, -1);
        instance = this;
    }

    /** The wanted camera distance, or null when the module is off. */
    public static Float distance() {
        return instance != null && instance.isRuntimeActive() ? instance.distance.getValue().floatValue() : null;
    }
}
