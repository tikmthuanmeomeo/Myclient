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
            cmd("difficulty hard");
            cmd("time set noon");
            tp(0.5, gy, 0.5);
            cmd("fill -6 " + (gy - 1) + " -6 6 " + (gy - 1) + " 8 obsidian");
            cmd("setblock -3 " + gy + " 5 chest");
            cmd("gamemode survival @a");
            cmd("effect give @a resistance infinite 4");
            cmd("item replace entity @a hotbar.0 with end_crystal 64");
            cmd("item replace entity @a weapon.offhand with totem_of_undying");
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> { mc.player.setPitch(15); mc.onWindowFocusChanged(true); });
            on("Sky");
            ctx.waitTicks(20);
            shot("a_sky");
            on("Storage ESP");
            ctx.waitTicks(20);
            shot("b_sky_esp");
            off("Storage ESP");
            on("FakePlayer");
            ctx.waitTicks(10);
            tp(0.5, gy, -2.5);
            ctx.runOnClient(mc -> { mc.player.setPitch(20); mc.onWindowFocusChanged(true); });
            // the damage number is drawn through walls, which is what used to blank the screen
            ctx.runOnClient(mc -> {
                for (var st : module("AutoCrystal V2").getSettings()) {
                    if (st.getName().contains("Render") && st instanceof dev.zenoware.module.BooleanSetting b && !b.getValue()) b.toggle();
                }
            });
            on("AutoCrystal V2");
            ctx.waitTicks(8);
            shot("c_sky_crystal");
            ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK));
            ctx.waitTicks(3);
            shot("d_sky_crystal_f5");
            off("AutoCrystal V2");
            off("FakePlayer");
            off("Sky");
        }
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
