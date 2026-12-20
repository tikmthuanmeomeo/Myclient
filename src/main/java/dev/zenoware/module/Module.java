package dev.zenoware.module;

import dev.zenoware.ClientLog;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

public abstract class Module {
    private final String name;
    private final String description;
    private final Category category;
    private int keyBind;
    private boolean enabled;
    private boolean pendingEnable;
    private final List<Setting<?>> settings = new ArrayList<>();
    protected static MinecraftClient mc = null;

    public static void bindClient(MinecraftClient client) {
        mc = client;
    }

    protected static MinecraftClient getMc() {
        if (mc == null) {
            mc = MinecraftClient.getInstance();
        }
        return mc;
    }

    public Module(String name, String description, Category category, int keyBind) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.keyBind = keyBind;
    }

    /** Called after the player (GUI or keybind) toggles a module. */
    public static java.util.function.BiConsumer<Module, Boolean> toggleListener;

    public void toggle() {
        if (enabled) disable(); else enable();
        if (toggleListener != null) toggleListener.accept(this, enabled);
    }

    public void enable() {
        if (enabled) return;
        enabled = true;
        pendingEnable = true;
        activatePending();
    }

    public void activatePending() {
        if (enabled && pendingEnable && isInGame()) {
            pendingEnable = false;
            try {
                onEnable();
            } catch (RuntimeException e) {
                enabled = false;
                try { onDisable(); } catch (RuntimeException ignored) { }
                ClientLog.error("Module", "Enable failed: " + name, e);
            }
        }
    }

    public void disable() {
        if (!enabled) return;
        enabled = false;
        try {
            if (!pendingEnable) onDisable();
        } catch (RuntimeException e) {
            ClientLog.error("Module", "Disable failed: " + name, e);
        }
        pendingEnable = false;
    }

    public void suspendForDisconnect() {
        if (enabled && !pendingEnable) {
            try { onDisable(); } catch (RuntimeException e) { ClientLog.error("Module", "Disconnect cleanup failed: " + name, e); }
            pendingEnable = true;
        }
    }

    protected boolean canActivateWhileDead() { return false; }
    public void onEnable() { }
    public void onDisable() { }
    public void onTick() { }
    public boolean allowsScreenInteractions() { return false; }
    public TickPhase getTickPhase() { return TickPhase.SIMULATION; }

    protected <T extends Setting<?>> T addSetting(T setting) {
        settings.add(setting);
        return setting;
    }

    public List<Setting<?>> getSettings() { return settings; }
    public boolean hasSettings() { return !settings.isEmpty(); }

    protected ClientPlayerEntity getPlayer() {
        MinecraftClient c = getMc();
        return c != null ? c.player : null;
    }

    protected boolean isInGame() {
        MinecraftClient c = getMc();
        return c != null && c.player != null && c.world != null;
    }

    public String getName() { return name; }
    public String getDisplayName() { return name; }
    public List<String> getSearchAliases() { return List.of(); }
    public String getDescription() { return description; }
    public Category getCategory() { return category; }
    public int getKeyBind() { return keyBind; }
    public void setKeyBind(int key) { this.keyBind = key; }

    public void offerHoldKeybind() { }
    public ModeSetting keybindMode() { return null; }
    public boolean holdsKeybind() { return false; }
    public boolean activateHeldBind() { return false; }
    public void validateHeldBind() { }
    public boolean isEnabledPreference() { return enabled; }

    public boolean isRuntimeActive() { return enabled && !pendingEnable; }
    public boolean isOperational() { return enabled; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean value) { if (value) enable(); else disable(); }
    public String getStatus() { return ""; }
    public Set<NetworkImpact> getCurrentNetworkImpacts() { return getNetworkImpacts(); }
    public Set<NetworkImpact> getNetworkImpacts() { return Set.of(); }

    public enum TickPhase { CAMERA, INTENT, SIMULATION, CONSTRAINT }
}
