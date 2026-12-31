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
            tp(0.5, gy, 0.5);
            cmd("time set noon");
            cmd("gamemode survival @a");
            cmd("item replace entity @a hotbar.0 with diamond_sword");
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> mc.setScreen(new dev.horizon.gui.HorizonScreen()));
            ctx.waitTicks(5);
            double sc = ctx.computeOnClient(mc -> (double) mc.getWindow().getScaleFactor());
            int w = ctx.computeOnClient(mc -> mc.getWindow().getScaledWidth());
            int h = ctx.computeOnClient(mc -> mc.getWindow().getScaledHeight());
            int ph = Math.min(h - 8, 300), py = (h - ph) / 2, pw = Math.min(w - 8, 500), px = (w - pw) / 2;
            // fifth sidebar entry
            click((px + 30) * sc, (py + 36 + 4 * 20 + 9) * sc, 0);
            shot("player_tab");
            ctx.runOnClient(mc -> mc.setScreen(null));
            ctx.waitTicks(10);
            shot("hand_1");
            System.out.println("FEAT swing off=" + swingTicks());
            on("Custom FOV");
            number("Custom FOV", "Hand Size", 0.5);
            ctx.waitTicks(10);
            shot("hand_small");
            number("Custom FOV", "Hand Size", 1.6);
            ctx.waitTicks(10);
            shot("hand_big");
            number("Custom FOV", "Hand Size", 1.0);
            number("Custom FOV", "Hit Swing", 0.5);
            System.out.println("FEAT swing hit0.5=" + swingTicks());
            number("Custom FOV", "Hit Swing", 2.0);
            System.out.println("FEAT swing hit2=" + swingTicks());
            off("Custom FOV");
            System.out.println("FEAT swing offAgain=" + swingTicks());
            on("Free Cam");
            ctx.waitTicks(5);
            System.out.println("FEAT freecam=" + ctx.computeOnClient(mc -> mc.options.getPerspective().name()));
            off("Free Cam");
        }
    }

    private void number(String module, String setting, double value) {
        ctx.runOnClient(mc -> {
            for (var st : module(module).getSettings()) {
                if (st.getName().equals(setting) && st instanceof dev.zenoware.module.NumberSetting n) n.setClampedValue(value);
            }
        });
    }

    /** Ticks one swing of the main hand takes. */
    private int swingTicks() {
        ctx.waitTicks(30);
        ctx.runOnClient(mc -> mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND));
        int n = 0;
        while (n < 40 && ctx.computeOnClient(mc -> mc.player.handSwinging)) {
            ctx.waitTick();
            n++;
        }
        return n;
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
