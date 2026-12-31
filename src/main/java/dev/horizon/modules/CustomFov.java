package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.client.MinecraftClient;

/** Port of Anubis Custom FOV: replaces the world field of view, keeps the hand/HUD scale consistent. */
public final class CustomFov extends Module {
    public static volatile CustomFov active;
    private static float screenEffectScale = 1.0f;

    private final NumberSetting fov = addSetting(new NumberSetting("FOV", "Field of view in degrees", 110, 30, 160, 1));
    private final NumberSetting handSize = addSetting(new NumberSetting("Hand Size", "Size of your hand and held item", 1.0, 0.3, 2.0, 0.05));
    private final NumberSetting mineSpeed = addSetting(new NumberSetting("Mine Swing", "Speed of the arm swing while mining", 1.0, 0.25, 3.0, 0.05));
    private final NumberSetting hitSpeed = addSetting(new NumberSetting("Hit Swing", "Speed of the arm swing when hitting", 1.0, 0.25, 3.0, 0.05));
    private int culledFov = Integer.MIN_VALUE;

    public CustomFov() {
        super("Custom FOV", "Field of view, hand size and swing speed", Category.PLAYER, -1);
        this.fov.onChanged(value -> this.onFovChanged());
    }

    @Override
    public void onEnable() {
        active = this;
        this.culledFov = this.fovInt();
        scheduleTerrainUpdate();
    }

    @Override
    public void onDisable() {
        active = null;
        this.culledFov = Integer.MIN_VALUE;
        scheduleTerrainUpdate();
    }

    /** 1 while the module is off. */
    public static float handSize() {
        CustomFov m = active;
        return m == null ? 1.0f : m.handSize.getValue().floatValue();
    }

    /** How much faster the arm swings right now; only the animation, never how fast blocks break or hits land. */
    public static float swingSpeed() {
        CustomFov m = active;
        if (m == null) return 1.0f;
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean mining = mc.interactionManager != null && mc.interactionManager.isBreakingBlock();
        return (mining ? m.mineSpeed : m.hitSpeed).getValue().floatValue();
    }

    private int fovInt() {
        return (int) Math.round(this.fov.getValue());
    }

    public float fov() {
        return this.fovInt();
    }

    public static void hudFovApplied(float vanilla, float applied) {
        screenEffectScale = vanilla == applied ? 1.0f : (float) (Math.tan(Math.toRadians(applied) * 0.5) / Math.tan(Math.toRadians(vanilla) * 0.5));
    }

    public static float screenEffectScale() {
        return screenEffectScale;
    }

    private void onFovChanged() {
        if (active != this) return;
        int value = this.fovInt();
        if (value == this.culledFov) return;
        this.culledFov = value;
        scheduleTerrainUpdate();
    }

    private static void scheduleTerrainUpdate() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        if (!mc.isOnThread()) {
            mc.execute(CustomFov::scheduleTerrainUpdate);
            return;
        }
        if (mc.world != null && mc.worldRenderer != null) {
            mc.worldRenderer.scheduleTerrainUpdate();
        }
    }
}
