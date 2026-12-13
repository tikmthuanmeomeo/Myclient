package com.elysiaaddon.addon;

import com.elysiaaddon.addon.core.ConfigManager;
import com.elysiaaddon.addon.core.ModuleManager;
import com.elysiaaddon.addon.core.events.AttackEntityEvent;
import com.elysiaaddon.addon.core.events.EventBus;
import com.elysiaaddon.addon.gui.ClickGuiScreen;
import com.elysiaaddon.addon.gui.Hud;
import com.elysiaaddon.addon.modules.visual.SkyShaders;
import com.elysiaaddon.addon.modules.visual.TargetRender;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.ActionResult;
import org.lwjgl.glfw.GLFW;

public class ElysiaClient implements ClientModInitializer {
    public static final String MOD_ID = "elysia-client";
    public static final EventBus EVENT_BUS = new EventBus();

    /** Phím mở ClickGUI. */
    public static final int GUI_KEY = GLFW.GLFW_KEY_RIGHT_SHIFT;

    private boolean guiKeyWasDown;

    @Override
    public void onInitializeClient() {
        ModuleManager.get().register(new SkyShaders(), new TargetRender());

        ConfigManager.load();

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ConfigManager.save());
        HudRenderCallback.EVENT.register(Hud::render);

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient()) {
                EVENT_BUS.post(new AttackEntityEvent(entity));
            }
            return ActionResult.PASS;
        });
    }

    private void onTick(MinecraftClient mc) {
        ConfigManager.applyPending();
        boolean down = InputUtil.isKeyPressed(mc.getWindow(), GUI_KEY);
        // chỉ mở khi không có screen nào (chat, inventory... không bị ảnh hưởng)
        if (down && !guiKeyWasDown && mc.currentScreen == null && mc.world != null) {
            mc.setScreen(new ClickGuiScreen());
        }
        guiKeyWasDown = down;
    }
}
