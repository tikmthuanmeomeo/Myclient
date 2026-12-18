package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;

/** Sends /k1 once every few ticks. */
public final class AutoKit extends Module {
    private final NumberSetting delay = addSetting(new NumberSetting("Delay", "Ticks between each /k1", 5.0, 1.0, 100.0, 1.0).withSuffix(" ticks"));
    private int ticks;

    public AutoKit() {
        super("AutoKit", "Use /k1 once every few ticks", Category.COMBAT, -1);
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.player.networkHandler == null) return;
        if (++ticks < delay.getValue().intValue()) return;
        ticks = 0;
        mc.player.networkHandler.sendChatCommand("k1");
    }

    @Override
    public void onDisable() {
        ticks = 0;
    }
}
