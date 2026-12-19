package dev.zenoware;

import dev.zenoware.module.Module;

/** Only the part of Zenoware's InputUtil that Aura needs: is another module currently running. */
public final class InputUtil {
    private InputUtil() { }

    public static boolean isModuleActive(String name) {
        Zenoware zenoware = Zenoware.getInstance();
        if (zenoware == null || zenoware.getModuleManager() == null) return false;
        Module module = zenoware.getModuleManager().getModule(name);
        return module != null && module.isRuntimeActive();
    }
}
