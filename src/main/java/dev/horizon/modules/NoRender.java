package dev.horizon.modules;

import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;

/** Switches off things that get in the way of seeing. */
public final class NoRender extends Module {
    private static NoRender instance;

    private final BooleanSetting items = addSetting(new BooleanSetting("Items", "Hide dropped items", true));
    private final BooleanSetting armor = addSetting(new BooleanSetting("Armor", "Hide worn armor", true));
    private final BooleanSetting fog = addSetting(new BooleanSetting("Fog", "No fog, also in water, lava and blindness", true));
    private final BooleanSetting wall = addSetting(new BooleanSetting("In-Wall Overlay", "No block covering the screen when a pearl puts you in a wall", true));
    private final BooleanSetting hurt = addSetting(new BooleanSetting("No Hurt Cam", "No screen shake when damaged", true));

    public NoRender() {
        super("NoRender", "Hides items, armor, fog, the in-wall overlay and hurt shake", Category.PLAYER, -1);
        instance = this;
    }

    private static boolean on() {
        return instance != null && instance.isRuntimeActive();
    }

    public static boolean items() { return on() && instance.items.getValue(); }
    public static boolean armor() { return on() && instance.armor.getValue(); }
    public static boolean fog() { return on() && instance.fog.getValue(); }
    public static boolean wallOverlay() { return on() && instance.wall.getValue(); }
    public static boolean hurtCam() { return on() && instance.hurt.getValue(); }
}
