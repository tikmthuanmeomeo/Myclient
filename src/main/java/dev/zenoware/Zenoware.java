package dev.zenoware;

public final class Zenoware {
    private static Zenoware instance;
    private final ModuleManager moduleManager = new ModuleManager();

    public static Zenoware getInstance() {
        if (instance == null) instance = new Zenoware();
        return instance;
    }

    public ModuleManager getModuleManager() { return moduleManager; }
    private Zenoware() { }
}
