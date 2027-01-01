package dev.horizon.test;

import dev.zenoware.Zenoware;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Module;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class FeatureTest implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private TestSingleplayerContext sp;
    private int gy;
    private boolean silent;

    private static Module module(String name) {
        for (Module m : Zenoware.getInstance().getModuleManager().all()) if (m.getName().equals(name)) return m;
        throw new AssertionError(name);
    }

    private void cmd(String c) { sp.getServer().runCommand(c); }
    private void on(String name) { ctx.runOnClient(mc -> module(name).enable()); }
    private void off(String name) { ctx.runOnClient(mc -> module(name).disable()); }

    private String block(int x, int y, int z) {
        return sp.getServer().computeOnServer(s -> s.getOverworld().getBlockState(new BlockPos(x, y, z)).getBlock().getTranslationKey().replace("block.minecraft.", ""));
    }

    private void tp(double x, double y, double z) {
        cmd("tp @a " + x + " " + y + " " + z + " 0 0");
        ctx.waitTicks(15);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            sp = world;
            sp.getClientWorld().waitForChunksRender();
            cmd("difficulty peaceful");
            ctx.waitTicks(30);
            gy = ctx.computeOnClient(mc -> (int) Math.round(mc.player.getY()));
            ctx.runOnClient(mc -> {
                for (Module m : Zenoware.getInstance().getModuleManager().all()) m.disable();
                mc.setScreen(new dev.horizon.gui.HorizonScreen());
            });
            ctx.waitTicks(5);
            double sc = ctx.computeOnClient(mc -> (double) mc.getWindow().getScaleFactor());
            // open FeetPlace's settings with the module off
            ctx.runOnClient(mc -> {
                try {
                    var f = dev.horizon.gui.HorizonScreen.class.getDeclaredField("SELECTED");
                    f.setAccessible(true);
                    ((Module[]) f.get(null))[0] = module("FeetPlace");
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            ctx.waitTicks(10);
            shot("picker");
            // pick with the mouse: saturation square, then hue bar, then opacity bar
            click(350 * sc, 130 * sc, 0);
            System.out.println("FEAT colour square=" + colour("Fill"));
            click(270 * sc, 168 * sc, 0);
            System.out.println("FEAT colour hue=" + colour("Fill"));
            click(340 * sc, 177 * sc, 0);
            System.out.println("FEAT colour alpha=" + colour("Fill") + " outline=" + colour("Outline"));
            ctx.waitTicks(5);
            shot("pickers");
            System.out.println("FEAT colour reload=" + ctx.computeOnClient(mc -> {
                dev.horizon.Config.save();
                for (var st : module("FeetPlace").getSettings()) {
                    if (st instanceof dev.zenoware.module.ColorSetting c && st.getName().equals("Fill")) c.setValue(0);
                }
                dev.horizon.Config.load();
                return "ok";
            }) + " " + colour("Fill"));
        }
    }

    private String colour(String name) {
        return ctx.computeOnClient(mc -> {
            for (var s : module("FeetPlace").getSettings()) if (s.getName().equals(name)) return s.getValueAsString();
            return "?";
        });
    }

    private String offhand() {
        return ctx.computeOnClient(mc -> mc.player.getOffHandStack().getItem().toString());
    }

    private double zombieHealth() {
        return sp.getServer().computeOnServer(v -> {
            for (var e : v.getOverworld().iterateEntities()) {
                if (e instanceof net.minecraft.entity.mob.ZombieEntity z) return (double) z.getHealth();
            }
            return 0.0;
        });
    }

    private int serverSlot() {
        return sp.getServer().computeOnServer(v -> v.getPlayerManager().getPlayerList().get(0).getInventory().getSelectedSlot());
    }

    private int crystalsInHotbar() {
        return ctx.computeOnClient(mc -> mc.player.getInventory().getStack(0).getCount());
    }

    private void click(double x, double y, int button) {
        ctx.getInput().setCursorPos(x, y);
        ctx.waitTick();
        ctx.getInput().pressMouse(button);
        ctx.waitTicks(2);
    }

    private void mode(String module, String setting, String value) {
        ctx.runOnClient(mc -> {
            for (var st : module(module).getSettings()) {
                if (st.getName().equals(setting) && st instanceof dev.zenoware.module.ModeSetting m) m.setValue(value);
            }
        });
    }

    private String away() {
        return ctx.computeOnClient(mc -> String.format("%.2f", mc.gameRenderer.getCamera().getCameraPos().distanceTo(mc.player.getEyePos())));
    }

    private void shot(String name) {
        java.nio.file.Path p = ctx.takeScreenshot(name);
        try {
            String b = java.util.Base64.getEncoder().encodeToString(java.nio.file.Files.readAllBytes(p));
            for (int i = 0; i < b.length(); i += 4000) System.out.println("SHOT " + name + " " + b.substring(i, Math.min(b.length(), i + 4000)));
        } catch (Exception e) {
            System.out.println("FEAT shot error " + e);
        }
    }

}
