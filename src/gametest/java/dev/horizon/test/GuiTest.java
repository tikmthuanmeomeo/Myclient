package dev.horizon.test;

import dev.horizon.gui.HorizonScreen;
import dev.horizon.gui.HudEditorScreen;
import dev.horizon.modules.HudModule;
import dev.zenoware.Zenoware;
import dev.zenoware.module.Module;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.glfw.GLFW;

public class GuiTest implements FabricClientGameTest {
    private ClientGameTestContext ctx;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(2);
            mc.options.getSimulationDistance().setValue(5);
            mc.options.getMaxFps().setValue(30);
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            sp.getServer().runCommand("gamemode survival @a");
            sp.getServer().runCommand("item replace entity @a hotbar.0 with totem_of_undying");
            sp.getServer().runCommand("item replace entity @a weapon.offhand with totem_of_undying");
            sp.getServer().runCommand("item replace entity @a inventory.0 with end_crystal 64");
            sp.getServer().runCommand("item replace entity @a inventory.10 with obsidian 32");
            ctx.waitTicks(20);

            ctx.runOnClient(mc -> mc.setScreen(new HorizonScreen()));
            ctx.waitTicks(10);
            int row = index("COMBAT", "KillAura");
            click(150, 42 + 23 * row, 1);
            shot("popup");
            move(330, 120);
            ctx.getInput().scroll(-3);
            ctx.waitTicks(5);
            System.out.println("GUITEST popupScroll=" + settingScroll());
            click(150, 42 + 23 * row, 1);
            System.out.println("GUITEST closedByRightClick=" + ctx.computeOnClient(mc -> selected() == null));
            click(150, 42 + 23 * row, 1);
            click(4 + 419 - 6 - 10, 18, 0);
            System.out.println("GUITEST closedByX=" + ctx.computeOnClient(mc -> selected() == null));
            // beside the GUI on a wide screen
            ctx.runOnClient(mc -> { mc.options.getGuiScale().setValue(1); mc.onResolutionChanged(); });
            ctx.waitTicks(5);
            ctx.runOnClient(mc -> {
                try {
                    var f = HorizonScreen.class.getDeclaredField("SELECTED");
                    f.setAccessible(true);
                    ((Module[]) f.get(null))[0] = module("KillAura");
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            shot("beside");
            ctx.runOnClient(mc -> { mc.options.getGuiScale().setValue(0); mc.onResolutionChanged(); mc.setScreen(null); });
            ctx.waitTicks(5);

            // toggling by key bind writes a chat line and saves
            ctx.runOnClient(mc -> {
                module("KillAura").setKeyBind(GLFW.GLFW_KEY_R);
                module("Fullbright").setKeyBind(GLFW.GLFW_KEY_G);
                hud("Keybinds").enable();
                hud("TargetHUD").enable();
                hud("FPS").enable();
                module("Speed").toggle();
                module("Speed").toggle();
            });
            ctx.runOnClient(mc -> { module("KillAura").toggle(); module("Fullbright").toggle(); });
            ctx.waitTicks(10);
            System.out.println("GUITEST killAuraByKey=" + ctx.computeOnClient(mc -> module("KillAura").isEnabled()));
            ctx.runOnClient(mc -> mc.setScreen(new HudEditorScreen()));
            ctx.waitTicks(10);
            shot("editor");
            ctx.runOnClient(mc -> {
                var list = HudEditorScreen.elements();
                for (int a = 0; a < list.size(); a++) for (int b = a + 1; b < list.size(); b++) {
                    HudModule p = list.get(a), q = list.get(b);
                    if (p.isEnabled() && q.isEnabled() && p.x() < q.x() + q.width() && q.x() < p.x() + p.width()
                        && p.y() < q.y() + q.height() && q.y() < p.y() + p.height())
                        System.out.println("GUITEST overlap " + p.getName() + " / " + q.getName());
                }
            });
            // opacity 0 through the slider of the right-clicked card
            click(380, 200, 1);
            int py = ctx.computeOnClient(mc -> ((HudEditorScreen) mc.currentScreen).panelY());
            drag(190, 65, 100, 65);
            System.out.println("GUITEST opacity=" + ctx.computeOnClient(mc -> num("TargetHUD", "BG Opacity")));
            shot("nobg");
            ctx.runOnClient(mc -> mc.setScreen(null));
            ctx.waitTicks(10);
            shot("ingame");

            // what a restart would read back
            ctx.runOnClient(mc -> {
                dev.horizon.Config.save();
                module("KillAura").disable();
                module("Keybinds").disable();
                dev.horizon.Config.load();
                System.out.println("GUITEST reload KillAura=" + module("KillAura").isEnabled() + " Keybinds=" + module("Keybinds").isEnabled()
                    + " opacity=" + num("TargetHUD", "BG Opacity"));
            });
        }
    }

    private static Module module(String name) {
        for (Module m : Zenoware.getInstance().getModuleManager().all()) if (m.getName().equals(name)) return m;
        throw new AssertionError(name);
    }

    private static double num(String module, String setting) {
        for (var st : module(module).getSettings()) {
            if (st.getName().equals(setting) && st instanceof dev.zenoware.module.NumberSetting n) return n.getValue();
        }
        return -1;
    }

    private static Module selected() {
        try {
            var f = HorizonScreen.class.getDeclaredField("SELECTED");
            f.setAccessible(true);
            return ((Module[]) f.get(null))[0];
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static HudModule hud(String name) {
        return (HudModule) module(name);
    }

    private int index(String category, String name) {
        return ctx.computeOnClient(mc -> {
            int i = 0;
            for (Module m : Zenoware.getInstance().getModuleManager().all()) {
                if (!m.getCategory().name().equals(category)) continue;
                if (m.getName().replace(" ", "").equalsIgnoreCase(name)) return i;
                i++;
            }
            return 0;
        });
    }

    private String first(String category) {
        return ctx.computeOnClient(mc -> {
            for (Module m : Zenoware.getInstance().getModuleManager().all()) if (m.getCategory().name().equals(category)) return m.getName();
            return "";
        });
    }

    private double settingScroll() {
        return ctx.computeOnClient(mc -> {
            try {
                var f = HorizonScreen.class.getDeclaredField("SET_SCROLL");
                f.setAccessible(true);
                return ((double[]) f.get(null))[0];
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void screen(String label) {
        System.out.println("GUITEST " + label + " screen=" + ctx.computeOnClient(mc -> mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getName()));
    }

    private void move(int x, int y) {
        double s = ctx.computeOnClient(mc -> (double) mc.getWindow().getScaleFactor());
        ctx.getInput().setCursorPos(x * s, y * s);
        ctx.waitTick();
    }

    private void click(int x, int y, int button) {
        move(x, y);
        ctx.getInput().pressMouse(button);
        ctx.waitTicks(2);
    }

    private void drag(int x1, int y1, int x2, int y2) {
        move(x1, y1);
        ctx.getInput().holdMouse(0);
        ctx.waitTicks(2);
        move((x1 + x2) / 2, (y1 + y2) / 2);
        move(x2, y2);
        ctx.getInput().releaseMouse(0);
        ctx.waitTicks(2);
    }

    private void shot(String name) {
        ctx.waitTicks(3);
        Path p = ctx.takeScreenshot(name);
        try {
            System.out.println("GUITEST size=" + ctx.computeOnClient(mc -> mc.getWindow().getScaledWidth() + "x" + mc.getWindow().getScaledHeight()));
            String b = Base64.getEncoder().encodeToString(Files.readAllBytes(p));
            for (int i = 0; i < b.length(); i += 4000) System.out.println("SHOT " + name + " " + b.substring(i, Math.min(b.length(), i + 4000)));
        } catch (Exception e) {
            System.out.println("GUITEST shot error " + e);
        }
    }
}
