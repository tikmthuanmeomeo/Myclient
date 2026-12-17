package dev.zenoware;

import dev.zenoware.module.Module;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

public final class ModuleManager {
    private final List<Module> modules = new ArrayList<>();
    private final java.util.Map<Module, Boolean> keyDown = new java.util.HashMap<>();
    private boolean wasInGame;

    public void register(Module... mods) {
        for (Module m : mods) modules.add(m);
    }

    public List<Module> all() { return modules; }

    public <T extends Module> T get(Class<T> type) {
        for (Module m : modules) if (type.isInstance(m)) return type.cast(m);
        return null;
    }

    public Module getModule(String name) {
        for (Module m : modules) if (m.getName().equalsIgnoreCase(name)) return m;
        return null;
    }

    public void refresh() {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean inGame = mc.player != null && mc.world != null;
        if (wasInGame && !inGame) {
            for (Module m : modules) m.suspendForDisconnect();
        }
        wasInGame = inGame;
        if (mc.getWindow() != null && mc.currentScreen == null) {
            long handle = mc.getWindow().getHandle();
            for (Module m : modules) {
                int key = m.getKeyBind();
                if (key <= 0) continue;
                boolean down = GLFW.glfwGetKey(handle, key) == GLFW.GLFW_PRESS;
                boolean was = keyDown.getOrDefault(m, false);
                if (down && !was) m.toggle();
                keyDown.put(m, down);
            }
        }
        if (!inGame) return;
        List<Module> active = new ArrayList<>();
        for (Module m : modules) {
            if (m.isEnabled()) {
                m.activatePending();
                if (m.isRuntimeActive()) active.add(m);
            }
        }
        active.sort(Comparator.comparingInt(m -> m.getTickPhase().ordinal()));
        for (Module m : active) {
            try {
                m.onTick();
            } catch (Throwable t) {
                ClientLog.errorOnce(m.getName(), "tick failed", t);
            }
        }
    }
}
