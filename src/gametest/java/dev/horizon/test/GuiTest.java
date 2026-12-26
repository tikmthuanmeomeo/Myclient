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
            shot("gui");
            int row = index("COMBAT", "KillAura");
            click(150, 42 + 23 * row, 1);
            ctx.waitTicks(5);
            shot("settings");
            move(330, 120);
            ctx.getInput().scroll(-3);
            ctx.waitTicks(5);
            System.out.println("GUITEST setScrollWheel=" + settingScroll());
            click(150, 42 + 23 * row, 1);
            System.out.println("GUITEST panelClosed=" + ctx.computeOnClient(mc -> selected() == null));
            // module toggle by left click on the first combat module
            String first = first("COMBAT");
            boolean before = ctx.computeOnClient(mc -> module(first).isEnabled());
            click(150, 42, 0);
            System.out.println("GUITEST toggle " + first + " " + before + "->" + ctx.computeOnClient(mc -> module(first).isEnabled()));
            click(150, 42, 0);

            click(30, 200, 0);
            screen("afterHudClick");
            for (int i = 0; i < 10; i++) click(110, 48 + 17 * i, 0);
            ctx.waitTicks(30);
            ctx.runOnClient(mc -> {
                for (HudModule h : HudEditorScreen.elements()) {
                    System.out.println("GUITEST element " + h.getName() + " on=" + h.isEnabled() + " at " + h.x() + "," + h.y() + " " + h.width() + "x" + h.height());
                }
            });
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
            // right click the TargetHUD card itself, then drag its Opacity and Scale sliders
            click(380, 200, 1);
            shot("options");
            double[] before = ctx.computeOnClient(mc -> new double[]{num("TargetHUD", "Opacity"), num("TargetHUD", "Scale"), hud("TargetHUD").width()});
            drag(198, 82, 150, 82);
            drag(150, 116, 190, 116);
            ctx.waitTicks(10);
            System.out.println("GUITEST sliders opacity " + before[0] + "->" + ctx.computeOnClient(mc -> num("TargetHUD", "Opacity"))
                + " scale " + before[1] + "->" + ctx.computeOnClient(mc -> num("TargetHUD", "Scale"))
                + " width " + before[2] + "->" + ctx.computeOnClient(mc -> hud("TargetHUD").width()));
            shot("sliders");
            // drag the FPS element
            int[] fps = ctx.computeOnClient(mc -> new int[]{hud("FPS").x(), hud("FPS").y()});
            drag(fps[0] + 5, fps[1] + 5, fps[0] + 225, fps[1] + 45);
            System.out.println("GUITEST fpsDrag " + fps[0] + "," + fps[1] + " -> " + ctx.computeOnClient(mc -> hud("FPS").x() + "," + hud("FPS").y()));
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            ctx.waitTicks(5);
            screen("afterEsc");
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            ctx.waitTicks(30);
            screen("afterSecondEsc");
            ctx.getInput().holdKey(o -> o.forwardKey);
            ctx.waitTicks(5);
            shot("ingame");
            ctx.getInput().releaseKey(o -> o.forwardKey);
            Path cfg = FabricLoader.getInstance().getConfigDir().resolve("horizon.properties");
            try {
                for (String line : Files.readAllLines(cfg)) {
                    if (line.startsWith("FPS.") || line.startsWith("TargetHUD.enabled")) System.out.println("GUITEST cfg " + line);
                }
            } catch (Exception e) {
                System.out.println("GUITEST cfg error " + e);
            }
            ctx.runOnClient(mc -> mc.setScreen(new HorizonScreen()));
            click(30, 221, 0);
            ctx.waitTicks(10);
            shot("colors");
            ctx.runOnClient(mc -> mc.setScreen(null));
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
