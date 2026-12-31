package dev.horizon;

import dev.horizon.gui.HorizonScreen;
import dev.horizon.modules.StorageEsp;
import dev.horizon.modules.BlockOverlay;
import dev.horizon.modules.CsKnife;
import dev.horizon.modules.CustomFov;
import dev.horizon.modules.FakePlayer;
import dev.horizon.modules.KillAura;
import dev.horizon.modules.Fullbright;
import dev.horizon.modules.AutoKit;
import dev.horizon.modules.AutoBuff;
import dev.horizon.modules.KeepSprint;
import dev.horizon.modules.MoveFix;
import dev.horizon.modules.Speed;
import dev.horizon.modules.AutoTotem;
import dev.horizon.modules.ModuleList;
import dev.horizon.modules.TargetHud;
import dev.zenoware.InteractionCoordinator;
import dev.zenoware.ModuleManager;
import dev.zenoware.Zenoware;
import dev.zenoware.module.AutoAnchor;
import dev.zenoware.module.AutoCrystal;
import dev.zenoware.module.MCFriend;
import dev.zenoware.module.Module;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class Horizon implements ClientModInitializer {
    private boolean openKeyDown;
    public static boolean hookRefreshed, hookCoordinated;
    private ModuleList moduleList;
    private TargetHud targetHud;

    @Override
    public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STARTED.register(this::start);
        ClientTickEvents.START_CLIENT_TICK.register(this::tick);
        // the Status HUD replaces these vanilla elements while it is on
        for (Identifier id : new Identifier[]{VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR,
            VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL}) {
            HudElementRegistry.replaceElement(id, vanilla -> (ctx, tickCounter) -> {
                if (!dev.horizon.modules.StatusHud.replacesVanilla()) vanilla.render(ctx, tickCounter);
            });
        }
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.MISC_OVERLAYS,
            Identifier.of("horizon", "elements"),
            (ctx, tickCounter) -> {
                for (Module m : Zenoware.getInstance().getModuleManager().all()) {
                    if (m instanceof dev.horizon.modules.HudModule hud && m.isEnabled()) hud.render(ctx);
                }
                dev.horizon.modules.StorageEsp.renderTracers(ctx);
            });
        Module.toggleListener = (module, on) -> {
            if (Theme.notifications) Notifications.push(module.getName(), on);
            Config.save();
        };
    }

    private void start(MinecraftClient client) {
        Module.bindClient(client);
        ModuleManager mm = Zenoware.getInstance().getModuleManager();
        moduleList = new ModuleList();
        targetHud = new TargetHud();
        mm.register(new AutoCrystal(), new dev.zenoware.module.AutoCrystalV2(), new AutoAnchor(), new AutoKit(), new AutoTotem(), new MCFriend(),
            moduleList, targetHud, new Fullbright(), new StorageEsp(), new FakePlayer(), new CustomFov(), new BlockOverlay(), new CsKnife(), new KillAura(),
            new MoveFix(), new KeepSprint(), new Speed(), new AutoBuff());
        mm.register(new dev.horizon.modules.KeyPearl(), new dev.horizon.modules.FeetPlace(), new dev.horizon.modules.SpeedMine(),
            dev.horizon.modules.CameraModules.SMOOTH, dev.horizon.modules.CameraModules.FREE_CAM, dev.horizon.modules.CameraModules.FREE_LOOK,
            new dev.horizon.modules.HandOutline(), new dev.horizon.modules.ViewClip(), new dev.horizon.modules.Sky(),
            new dev.horizon.modules.StatusHud(),
            new dev.horizon.modules.AntiTrap(), new dev.horizon.modules.NoRender());
        mm.register(dev.horizon.skin.SkinModule.all());
        dev.horizon.skin.SkinRender.register();
        mm.register(dev.horizon.modules.HudElements.create());
        Config.load();
        ClientLifecycleEvents.CLIENT_STOPPING.register(c -> Config.save());
        if (!moduleList.isEnabled() && !java.nio.file.Files.exists(
                net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("horizon.properties"))) {
            moduleList.setEnabled(true);
        }
        Runtime.getRuntime().addShutdownHook(new Thread(Config::save));
    }

    private void tick(MinecraftClient mc) {
        dev.horizon.modules.BackTrack.tick();
        if (mc.getWindow() == null) return;
        long handle = mc.getWindow().getHandle();
        boolean down = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
        if (down && !openKeyDown && mc.currentScreen == null) {
            mc.setScreen(new HorizonScreen());
        }
        openKeyDown = down;
        ModuleManager mm = Zenoware.getInstance().getModuleManager();
        // normally the player-tick mixin drives modules and the coordinator; this only covers a hook that did not fire
        boolean refreshed = hookRefreshed, coordinated = hookCoordinated;
        hookRefreshed = false;
        hookCoordinated = false;
        if (!refreshed) mm.refresh();
        if (!coordinated && mc.player != null && mc.world != null) {
            InteractionCoordinator.tick();
            InteractionCoordinator.process();
        }
    }
}
