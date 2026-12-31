package dev.horizon.modules;

import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.vehicle.ChestMinecartEntity;

/** Stops drawing the things traps are dressed up with. They are still there, only invisible to you. */
public final class AntiTrap extends Module {
    private static AntiTrap instance;

    private final BooleanSetting stands = addSetting(new BooleanSetting("Armor Stands", "Hide armor stands", true));
    private final BooleanSetting carts = addSetting(new BooleanSetting("Chest Minecarts", "Hide chest minecarts", true));
    private final BooleanSetting frames = addSetting(new BooleanSetting("Item Frames", "Hide item frames, glow ones too", true));

    public AntiTrap() {
        super("Anti Trap", "Hides armor stands, chest minecarts and item frames", Category.PLAYER, -1);
        instance = this;
    }

    public static boolean hides(Entity e) {
        AntiTrap m = instance;
        if (m == null || !m.isRuntimeActive()) return false;
        return m.stands.getValue() && e instanceof ArmorStandEntity
            || m.carts.getValue() && e instanceof ChestMinecartEntity
            || m.frames.getValue() && e instanceof ItemFrameEntity;
    }
}
