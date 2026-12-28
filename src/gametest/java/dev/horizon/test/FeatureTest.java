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
            // open Skin from the sidebar button, tick all four with the mouse
            ctx.runOnClient(mc -> mc.setScreen(new dev.horizon.gui.HorizonScreen()));
            ctx.waitTicks(10);
            shot("gui");
            double sc = ctx.computeOnClient(mc -> (double) mc.getWindow().getScaleFactor());
            int w = ctx.computeOnClient(mc -> mc.getWindow().getScaledWidth());
            int h = ctx.computeOnClient(mc -> mc.getWindow().getScaledHeight());
            int ph = Math.min(h - 8, 300), py = (h - ph) / 2, pw = Math.min(w - 8, 500), px = (w - pw) / 2;
            click((px + 30) * sc, (py + ph - 55) * sc, 0);
            System.out.println("FEAT screen=" + ctx.computeOnClient(mc -> mc.currentScreen.getClass().getSimpleName()));
            int sx = Math.max(4, w / 2 - 168), top = Math.max(14, (h - (14 + 4 * 17 + 4)) / 2) + 14;
            for (int i = 0; i < 4; i++) click((sx + 60) * sc, (top + i * 17 + 8) * sc, 0);
            ctx.waitTicks(10);
            System.out.println("FEAT on=" + ctx.computeOnClient(mc -> module("Wings").isEnabled() + " " + module("Hat").isEnabled() + " "
                + module("Back Weapon").isEnabled() + " " + module("Companion").isEnabled()));
            shot("skin_back");
            ctx.getInput().setCursorPos((w / 2 + 60) * sc, (h / 2) * sc);
            ctx.waitTick();
            ctx.getInput().holdMouse(0);
            ctx.waitTick();
            for (int i = 1; i <= 8; i++) {
                ctx.getInput().setCursorPos((w / 2 + 60 + i * 10) * sc, (h / 2) * sc);
                ctx.waitTick();
            }
            ctx.getInput().releaseMouse(0);
            shot("skin_turned");
            mode("Wings", "Mode", "Demon");
            mode("Hat", "Mode", "Crown");
            ctx.waitTicks(5);
            shot("skin_demon");
            ctx.runOnClient(mc -> mc.setScreen(null));
            // in the world, seen from behind and in front
            ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK));
            mode("Wings", "Mode", "Angel");
            mode("Hat", "Mode", "Santa Hat");
            ctx.waitTicks(20);
            shot("world_back");
            ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT));
            ctx.waitTicks(10);
            shot("world_front");
            // moving: the companion has to stay with the player
            ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK));
            ctx.getInput().holdKey(o -> o.forwardKey);
            ctx.getInput().holdKey(o -> o.sprintKey);
            ctx.waitTicks(30);
            shot("world_run");
            ctx.getInput().releaseKey(o -> o.forwardKey);
            ctx.getInput().releaseKey(o -> o.sprintKey);
            // first person: nothing may cover the view; turn left to see the companion
            ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
            ctx.waitTicks(20);
            ctx.runOnClient(mc -> mc.player.setYaw(mc.player.getYaw() - 60));
            ctx.waitTicks(2);
            shot("first_left");
        }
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
