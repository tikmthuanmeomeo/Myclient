package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;

/** Which way WASD goes while KillAura turns the head. Replaces the movement side of its Rotation setting. */
public final class MoveFix extends Module {
    private static MoveFix instance;
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Free: move where your camera looks. Focus: move where the head aims", "Free", "Free", "Focus"));

    public MoveFix() {
        super("Move Fix", "Movement direction while aiming", Category.MOVEMENT, -1);
        instance = this;
    }

    /** null when the module is off. */
    public static Boolean freeMode() {
        return instance != null && instance.isEnabled() ? instance.mode.is("Free") : null;
    }
}
