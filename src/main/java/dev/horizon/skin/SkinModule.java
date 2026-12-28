package dev.horizon.skin;

import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;

/** A cosmetic drawn on your own character on your screen only. It changes nothing about the game. */
public final class SkinModule extends Module {
    public static final SkinModule WINGS = new SkinModule("Wings", "Angel or demon wings", "Angel", "Demon");
    public static final SkinModule HAT = new SkinModule("Hat", "Something for your head", "Santa Hat", "Crown");
    public static final SkinModule BACK = new SkinModule("Back Weapon", "A katana slung on your back");
    public static final SkinModule COMPANION = new SkinModule("Companion", "A little angel flying at your left side");

    private final ModeSetting mode;
    private final NumberSetting size = addSetting(new NumberSetting("Size", "How big it is", 1.0, 0.5, 1.6, 0.05));

    private SkinModule(String name, String description, String... modes) {
        super(name, description, Category.SKIN, -1);
        this.mode = modes.length == 0 ? null : addSetting(new ModeSetting("Mode", "Which one", modes[0], modes));
    }

    public static SkinModule[] all() {
        return new SkinModule[]{WINGS, HAT, BACK, COMPANION};
    }

    boolean is(String value) {
        return mode != null && mode.is(value);
    }

    float size() {
        return size.getValue().floatValue();
    }
}
